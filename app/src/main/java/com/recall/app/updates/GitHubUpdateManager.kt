package com.recall.app.updates

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.recall.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

data class GitHubRelease(
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val downloadUrl: String?,
    val assetName: String?,
    val assetSize: Long,
    val expectedSha256: String? = null
) {
    val formattedDate: String
        get() = runCatching {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            val outputFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            val date = inputFormat.parse(publishedAt)
            if (date != null) outputFormat.format(date) else publishedAt.take(10)
        }.getOrDefault(publishedAt.take(10))
}

data class UpdateCheckResult(
    val isUpdateAvailable: Boolean,
    val currentVersion: String,
    val latestRelease: GitHubRelease?,
    val isPrerelease: Boolean,
    val error: String? = null
)

internal data class SemVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val isPrerelease: Boolean,
    val prereleaseTag: String = "",
    val prereleaseRank: Int = 0
) : Comparable<SemVersion> {
    override fun compareTo(other: SemVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        // SemVer spec: a normal (stable) version has higher precedence than a pre-release version of the same normal version
        if (!isPrerelease && other.isPrerelease) return 1
        if (isPrerelease && !other.isPrerelease) return -1
        if (isPrerelease && other.isPrerelease) {
            val tagCmp = prereleaseTag.compareTo(other.prereleaseTag)
            if (tagCmp != 0) return tagCmp
            return prereleaseRank.compareTo(other.prereleaseRank)
        }
        return 0
    }
}

internal fun parseSemVersion(v: String): SemVersion {
    val clean = v.trim().removePrefix("v").removePrefix("V")
    val hasDash = clean.contains("-")
    val basePart = if (hasDash) clean.substringBefore("-") else clean.substringBefore(" ")
    val suffixPart = if (hasDash) clean.substringAfter("-") else clean.substringAfter(" ", "")
    val nums = basePart.split(".", "_").mapNotNull { it.toIntOrNull() }
    val major = nums.getOrElse(0) { 0 }
    val minor = nums.getOrElse(1) { 0 }
    val patch = nums.getOrElse(2) { 0 }
    val isPre = suffixPart.contains("beta", true) || suffixPart.contains("alpha", true) ||
                suffixPart.contains("rc", true) || suffixPart.contains("dev", true) ||
                suffixPart.contains("preview", true)
    val preTag = when {
        suffixPart.contains("alpha", true) -> "alpha"
        suffixPart.contains("beta", true) -> "beta"
        suffixPart.contains("rc", true) -> "rc"
        else -> suffixPart.filter { it.isLetter() }.lowercase(Locale.ROOT)
    }
    val preRank = suffixPart.filter { it.isDigit() }.toIntOrNull() ?: 1
    return SemVersion(major, minor, patch, isPre, preTag, preRank)
}

object GitHubUpdateManager {
    private const val REPO_OWNER = "SeNsXD"
    private const val REPO_NAME = "Recall"
    private const val GITHUB_API_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases"

    /**
     * Checks GitHub for the latest release.
     * Offline-safe: network errors, HTTP 403 rate limits, and missing releases are caught and handled.
     * Evaluates all releases and picks the highest version according to Semantic Versioning.
     */
    suspend fun checkForUpdates(
        context: Context,
        includePrerelease: Boolean = false
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = BuildConfig.VERSION_NAME
        try {
            val url = URL(GITHUB_API_URL)
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "Recall-Android/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "application/vnd.github.v3+json")
            }

            val responseCode = connection.responseCode
            if (responseCode == 403) {
                val remaining = connection.getHeaderField("X-RateLimit-Remaining")
                return@withContext UpdateCheckResult(
                    isUpdateAvailable = false,
                    currentVersion = currentVersion,
                    latestRelease = null,
                    isPrerelease = false,
                    error = if (remaining == "0") "GitHub rate limit exceeded. Please try again later."
                    else "Access denied by GitHub (HTTP 403)."
                )
            } else if (responseCode !in 200..299) {
                return@withContext UpdateCheckResult(
                    isUpdateAvailable = false,
                    currentVersion = currentVersion,
                    latestRelease = null,
                    isPrerelease = false,
                    error = "Could not reach GitHub (HTTP $responseCode)."
                )
            }

            val responseText = connection.inputStream.bufferedReader().use { it.readText() }
            val array = JSONArray(responseText)
            if (array.length() == 0) {
                return@withContext UpdateCheckResult(
                    isUpdateAvailable = false,
                    currentVersion = currentVersion,
                    latestRelease = null,
                    isPrerelease = false,
                    error = "No releases published yet on GitHub."
                )
            }

            val candidates = mutableListOf<GitHubRelease>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val isDraft = obj.optBoolean("draft", false)
                if (isDraft) continue

                val isPrerelease = obj.optBoolean("prerelease", false)
                if (isPrerelease && !includePrerelease) continue

                val tagName = obj.optString("tag_name", "")
                val name = obj.optString("name", tagName)
                val body = obj.optString("body", "")
                val publishedAt = obj.optString("published_at", "")
                val htmlUrl = obj.optString("html_url", "")

                // Find APK asset and optional SHA-256 asset
                var downloadUrl: String? = null
                var assetName: String? = null
                var assetSize: Long = 0
                var sha256Found: String? = null

                val assets = obj.optJSONArray("assets")
                if (assets != null) {
                    for (j in 0 until assets.length()) {
                        val asset = assets.getJSONObject(j)
                        val aName = asset.optString("name", "")
                        val bUrl = asset.optString("browser_download_url", "")
                        val expectedRepoPrefix = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/download/"
                        if (aName.endsWith(".apk", ignoreCase = true) && downloadUrl == null &&
                            bUrl.startsWith(expectedRepoPrefix, ignoreCase = true)) {
                            downloadUrl = bUrl
                            assetName = aName
                            assetSize = asset.optLong("size", 0L)
                        }
                    }
                }

                // Look for per-asset digest or targeted SHA-256 in release
                val assetDigest = obj.optJSONArray("assets")?.let { arr ->
                    var found: String? = null
                    for (k in 0 until arr.length()) {
                        val ast = arr.getJSONObject(k)
                        if (ast.optString("name", "") == assetName) {
                            val d = ast.optString("digest", "")
                            if (d.isNotBlank()) found = d.removePrefix("sha256:")
                        }
                    }
                    found
                }

                // If not in asset digest, look specifically for sha256 associated with the apk or sha256 section
                val shaRegex = if (assetName != null) {
                    Regex("""(?i)${Regex.escape(assetName)}\s*[:=]?\s*([a-f0-9]{64})""")
                } else null
                val match = shaRegex?.find(body)
                    ?: Regex("""(?i)\b(?:sha-?256|checksum|digest)\s*[:=]?\s*([a-f0-9]{64})\b""").find(body)
                if (assetDigest != null) {
                    sha256Found = assetDigest
                } else if (match != null) {
                    sha256Found = match.groupValues[1]
                }

                if (downloadUrl != null) {
                    candidates.add(
                        GitHubRelease(
                            tagName = tagName,
                            name = name.ifBlank { tagName },
                            body = body,
                            publishedAt = publishedAt,
                            htmlUrl = htmlUrl,
                            isPrerelease = isPrerelease,
                            downloadUrl = downloadUrl,
                            assetName = assetName,
                            assetSize = assetSize,
                            expectedSha256 = sha256Found
                        )
                    )
                }
            }

            if (candidates.isEmpty()) {
                return@withContext UpdateCheckResult(
                    isUpdateAvailable = false,
                    currentVersion = currentVersion,
                    latestRelease = null,
                    isPrerelease = false,
                    error = "No suitable release found on GitHub."
                )
            }

            // Pick the release with the highest semantic version
            val chosenRelease = candidates.maxByOrNull { parseSemVersion(it.tagName) }
                ?: candidates.first()

            val currentSem = parseSemVersion(currentVersion)
            val targetSem = parseSemVersion(chosenRelease.tagName)
            val tagCode = Regex("(?i)(?:vc|vcode|code)[-_]?(\\d+)").find(chosenRelease.tagName)?.groupValues?.get(1)?.toIntOrNull()
                ?: Regex("(?i)(?:vc|vcode|code)[-_]?(\\d+)").find(chosenRelease.assetName.orEmpty())?.groupValues?.get(1)?.toIntOrNull()

            val isNewer = targetSem > currentSem && (tagCode == null || tagCode > BuildConfig.VERSION_CODE)
            UpdateCheckResult(
                isUpdateAvailable = isNewer,
                currentVersion = currentVersion,
                latestRelease = chosenRelease,
                isPrerelease = chosenRelease.isPrerelease,
                error = null
            )
        } catch (e: Exception) {
            UpdateCheckResult(
                isUpdateAvailable = false,
                currentVersion = currentVersion,
                latestRelease = null,
                isPrerelease = false,
                error = "Network error: ${e.localizedMessage ?: "Check your internet connection"}"
            )
        }
    }

    private fun isAllowedGitHubHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT)
        return h == "github.com" || h == "api.github.com" ||
               h == "objects.githubusercontent.com" || h == "raw.githubusercontent.com" ||
               h == "github-releases.githubusercontent.com"
    }

    /**
     * Download the APK asset with progress reporting, strict HTTPS & GitHub domain verification,
     * SHA-256 integrity check, redirect re-verification, and rejection of truncated downloads.
     */
    suspend fun downloadApk(
        context: Context,
        release: GitHubRelease,
        onProgress: (percent: Int, bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val expectedSha = release.expectedSha256?.trim()
        if (expectedSha.isNullOrBlank()) {
            android.util.Log.e("GitHubUpdateManager", "Rejecting download: release has no published SHA-256 checksum.")
            return@withContext null
        }

        val initialUrl = release.downloadUrl ?: return@withContext null
        val expectedRepoPrefix = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/download/"
        if (!initialUrl.startsWith(expectedRepoPrefix, ignoreCase = true)) {
            android.util.Log.e("GitHubUpdateManager", "Rejecting download: URL is not from configured releases repository: $initialUrl")
            return@withContext null
        }

        var currentUrl = initialUrl
        try {
            // Clean up older APKs in cache/updates before starting
            val updateDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updateDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".apk", ignoreCase = true)) {
                    file.delete()
                }
            }

            // Follow redirects manually with strict host and HTTPS verification
            var conn: HttpURLConnection
            var redirects = 0
            while (true) {
                val u = URL(currentUrl)
                if (!u.protocol.equals("https", ignoreCase = true)) return@withContext null
                if (!isAllowedGitHubHost(u.host)) return@withContext null

                conn = (u.openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "Recall-Android/${BuildConfig.VERSION_NAME}")
                }

                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: return@withContext null
                    conn.disconnect()
                    currentUrl = if (loc.startsWith("http", ignoreCase = true)) loc else URL(u, loc).toString()
                    if (++redirects > 5) return@withContext null
                } else if (code in 200..299) {
                    break
                } else {
                    conn.disconnect()
                    return@withContext null
                }
            }

            val rawName = release.assetName?.ifBlank { null } ?: "recall-update.apk"
            val fileName = File(rawName).name
            val targetFile = File(updateDir, fileName)
            if (targetFile.exists()) targetFile.delete()

            val totalBytes = if (conn.contentLengthLong > 0) conn.contentLengthLong else release.assetSize
            var downloaded = 0L
            val digest = MessageDigest.getInstance("SHA-256")

            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        digest.update(buffer, 0, bytesRead)
                        downloaded += bytesRead
                        val pct = if (totalBytes > 0) ((downloaded * 100) / totalBytes).toInt() else 0
                        onProgress(pct, downloaded, totalBytes)
                    }
                    output.flush()
                }
            }
            conn.disconnect()

            // Reject truncated downloads (require full size when known)
            if (totalBytes > 0 && targetFile.length() != totalBytes) {
                targetFile.delete()
                return@withContext null
            }

            // Verify SHA-256 integrity against the published release checksum
            val computedHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!computedHash.equals(expectedSha, ignoreCase = true)) {
                android.util.Log.e("GitHubUpdateManager", "SHA-256 mismatch! Expected: $expectedSha, got: $computedHash")
                targetFile.delete()
                return@withContext null
            }

            targetFile
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Computes the SHA-256 hex digest of [file].
     */
    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var bytesRead: Int
            while (input.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Returns true if user has granted install unknown apps permission on Android 8+.
     */
    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    /**
     * Launches unknown sources permission settings if needed.
     */
    fun getManageUnknownAppsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    /**
     * Creates an install intent for a downloaded APK.
     */
    fun createInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Compares release tag with current app version string using SemVer.
     */
    internal fun isVersionNewer(releaseTag: String, currentVersion: String): Boolean {
        return parseSemVersion(releaseTag) > parseSemVersion(currentVersion)
    }

    /**
     * Verifies package archive before installation:
     * - SHA-256 checksum matches the published release hash (mandatory when expectedSha256 provided)
     * - Package name matches current app
     * - versionCode >= current running app (prevents downgrade)
     * - Signing certificate matches current running app (or debuggable)
     */
    fun verifyPackageArchive(context: Context, apkFile: File, expectedSha256: String? = null): PackageVerificationResult {
        if (!expectedSha256.isNullOrBlank()) {
            val computedSha = try {
                computeSha256(apkFile)
            } catch (e: Exception) {
                return PackageVerificationResult(false, "Could not compute file checksum: ${e.message}")
            }
            if (!computedSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                return PackageVerificationResult(
                    false,
                    "SHA-256 checksum mismatch: downloaded APK does not match published release digest."
                )
            }
        }

        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return PackageVerificationResult(false, "Could not parse downloaded APK archive.")

        // 1. Verify package name
        if (archiveInfo.packageName != context.packageName) {
            return PackageVerificationResult(
                false,
                "Package mismatch: update is '${archiveInfo.packageName}', expected '${context.packageName}'."
            )
        }

        // 2. Verify versionCode (must be >= current versionCode)
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archiveInfo.versionCode.toLong()
        }
        if (archiveVersionCode < BuildConfig.VERSION_CODE) {
            return PackageVerificationResult(
                false,
                "Downgrade not allowed: update versionCode ($archiveVersionCode) is older than current (${BuildConfig.VERSION_CODE})."
            )
        }

        // 3. Verify signing certificate
        try {
            val currentInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            }

            val currentSigners = currentInfo.signingInfo?.let {
                if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory
            }
            val archiveSigners = archiveInfo.signingInfo?.let {
                if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory
            }

            if (currentSigners != null && archiveSigners != null) {
                val currentCertBytes = currentSigners.map { it.toByteArray() }
                val archiveCertBytes = archiveSigners.map { it.toByteArray() }
                val matches = currentCertBytes.any { c1 ->
                    archiveCertBytes.any { c2 -> c1.contentEquals(c2) }
                }
                val isDebuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
                if (!matches && !isDebuggable) {
                    return PackageVerificationResult(
                        false,
                        "Signing certificate mismatch: the update is not signed with the official key."
                    )
                }
            }
        } catch (e: Exception) {
            return PackageVerificationResult(false, "Failed to verify certificate: ${e.message}")
        }

        return PackageVerificationResult(true)
    }

    /**
     * Cleans up cached update APK files in cache/updates.
     */
    fun deleteOldApks(context: Context, exceptFile: File? = null) {
        try {
            val updateDir = File(context.cacheDir, "updates")
            if (updateDir.exists()) {
                updateDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.endsWith(".apk", ignoreCase = true)) {
                        if (exceptFile == null || file.absolutePath != exceptFile.absolutePath) {
                            file.delete()
                        }
                    }
                }
            }
        } catch (_: Exception) {}
    }
}

data class PackageVerificationResult(
    val isValid: Boolean,
    val errorMessage: String? = null
)
