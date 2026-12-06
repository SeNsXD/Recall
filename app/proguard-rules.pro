# ProGuard / R8 Configuration for Recall

# Preserve Room database entities, DAOs, and migrations
-keep class com.recall.app.data.local.** { *; }
-keep interface com.recall.app.data.local.** { *; }
-dontwarn androidx.room.paging.**

# Preserve WorkManager Workers
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Preserve Data Models serialized to/from JSON or used across encryption containers
-keep class com.recall.app.data.SecureCardFields { *; }
-keep class com.recall.app.data.SecureCardDraft { *; }
-keep class com.recall.app.data.SecureCardBack { *; }
-keep class com.recall.app.data.WarrantyMeta { *; }
-keep class com.recall.app.data.WarrantyDraft { *; }
-keep class com.recall.app.data.SubscriptionCandidate { *; }
-keep class com.recall.app.data.AlertSettings { *; }
-keep class com.recall.app.backup.CloudBackup { *; }
-keep class com.recall.app.updates.GitHubRelease { *; }
-keep class com.recall.app.updates.UpdateCheckResult { *; }

# Keep enums used across database and UI
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve ViewModels
-keep class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}

# Google Play Services Auth & ML Kit Text Recognition
-keep class com.google.android.gms.auth.api.** { *; }
-keep class com.google.mlkit.vision.** { *; }
-dontwarn com.google.android.gms.**
-dontwarn com.google.mlkit.**

# Keep Compose reflection and inspection if needed
-keepclassmembers class * extends androidx.compose.ui.Modifier { *; }

# Preserve Password Vault Entry models
-keep class com.recall.app.data.PasswordVaultEntry { *; }
-keep class com.recall.app.data.PasswordImportSaveResult { *; }

# Preserve AppWidgets and BroadcastReceivers
-keep class * extends android.appwidget.AppWidgetProvider { *; }
-keep class * extends android.content.BroadcastReceiver { *; }
-keep class com.recall.app.widget.** { *; }

# Stack trace de-obfuscation and line numbers for crash analysis
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-printmapping build/outputs/mapping/release/mapping.txt

# Smart Notes Models
-keep class com.recall.app.data.SmartFolderRules { *; }
-keep class com.recall.app.data.SmartNote* { *; }
