package com.recall.app.updates

import org.junit.Assert.*
import org.junit.Test

class VersionComparisonTest {

    @Test
    fun parseStandardSemVer() {
        val v = parseSemVersion("v3.0.0")
        assertEquals(3, v.major)
        assertEquals(0, v.minor)
        assertEquals(0, v.patch)
        assertFalse(v.isPrerelease)
    }

    @Test
    fun parseTwoPartSemVer() {
        val v = parseSemVersion("3.0")
        assertEquals(3, v.major)
        assertEquals(0, v.minor)
        assertEquals(0, v.patch)
        assertFalse(v.isPrerelease)
    }

    @Test
    fun parsePrereleaseSemVer() {
        val beta = parseSemVersion("v3.0.0-beta2")
        assertTrue(beta.isPrerelease)
        assertEquals("beta", beta.prereleaseTag)
        assertEquals(2, beta.prereleaseRank)

        val stable = parseSemVersion("v3.0.0")
        assertTrue(stable > beta)
    }

    @Test
    fun stableHigherThanPrereleaseOfSameVersion() {
        val vStable = parseSemVersion("3.0.0")
        val vBeta = parseSemVersion("3.0.0-beta")
        assertTrue(vStable > vBeta)
        assertTrue(vBeta < vStable)
    }

    @Test
    fun semVerOrderingAcrossMajorAndMinor() {
        assertTrue(parseSemVersion("3.0.1") > parseSemVersion("3.0.0"))
        assertTrue(parseSemVersion("3.1.0") > parseSemVersion("3.0.9"))
        assertTrue(parseSemVersion("4.0.0") > parseSemVersion("3.9.9"))
    }

    @Test
    fun isNewerRequiresBothSemVerAndTagCodeWhenPresent() {
        val currentSem = parseSemVersion("3.0.0")
        val currentVersionCode = 4

        // 1. Target semver is newer AND tag code is newer -> TRUE
        val targetSem1 = parseSemVersion("3.1.0")
        val tagCode1 = 5
        val newer1 = targetSem1 > currentSem && tagCode1 > currentVersionCode
        assertTrue(newer1)

        // 2. Target semver is newer, but tag code is older or equal -> FALSE (downgrade prevention)
        val targetSem2 = parseSemVersion("3.1.0")
        val tagCode2 = 3
        val newer2 = targetSem2 > currentSem && tagCode2 > currentVersionCode
        assertFalse(newer2)

        // 3. Target semver is older, but tag code is newer -> FALSE
        val targetSem3 = parseSemVersion("2.9.0")
        val tagCode3 = 10
        val newer3 = targetSem3 > currentSem && tagCode3 > currentVersionCode
        assertFalse(newer3)

        // 4. No tag code present -> only semver governs
        val tagCodeNull: Int? = null
        val targetSem4 = parseSemVersion("3.0.1")
        val newer4 = targetSem4 > currentSem && (tagCodeNull == null || tagCodeNull > currentVersionCode)
        assertTrue(newer4)
    }
}
