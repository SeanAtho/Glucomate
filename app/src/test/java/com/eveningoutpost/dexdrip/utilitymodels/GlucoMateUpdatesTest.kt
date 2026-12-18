package com.eveningoutpost.dexdrip.utilitymodels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork: GlucoMate's own update check against its GitHub releases, and problem reports. */
class GlucoMateUpdatesTest {

    private fun v(s: String) = GlucoMateUpdates.parseVersion(s)!!

    private fun release(tag: String, prerelease: Boolean = false, draft: Boolean = false,
                        asset: String = "GlucoMate-${tag.removePrefix("v")}.apk", digest: String? = "sha256:ABC123") = """
        {"tag_name":"$tag","name":"GlucoMate ${tag.removePrefix("v")}","body":"Notes","draft":$draft,"prerelease":$prerelease,
         "assets":[{"name":"$asset","size":27000000,${if (digest != null) "\"digest\":\"$digest\"," else ""}
                    "browser_download_url":"https://github.com/SeanAtho/Glucomate/releases/download/$tag/$asset"}]}
    """.trimIndent()

    private fun list(vararg r: String) = "[" + r.joinToString(",") + "]"

    @Test
    fun parsesTagsAndRejectsNonVersions() {
        assertEquals("1.0.0-beta.2", v("v1.0.0-beta.2").toString())
        assertEquals("1.2.3", v("1.2.3+build.7").toString())
        assertNull(GlucoMateUpdates.parseVersion("fork-latest"))
        assertNull(GlucoMateUpdates.parseVersion("v1.0"))
        assertNull(GlucoMateUpdates.parseVersion(null))
    }

    @Test
    fun ordersVersionsLikeSemVer() {
        val ordered = listOf("1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-beta", "1.0.0-beta.2", "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0", "1.0.1", "1.1.0", "2.0.0")
            .map { v(it) }
        assertEquals(ordered, ordered.shuffled(java.util.Random(4)).sorted())
        assertTrue(v("1.0.0") > v("1.0.0-rc.1"))
        assertEquals(0, v("v1.0.0").compareTo(v("1.0.0")))
    }

    @Test
    fun offersNewerStableRelease() {
        val r = GlucoMateUpdates.newerRelease(list(release("v1.0.1"), release("v1.0.0")), "1.0.0", "stable")!!
        assertEquals("1.0.1", r.version.toString())
        assertEquals("https://github.com/SeanAtho/Glucomate/releases/download/v1.0.1/GlucoMate-1.0.1.apk", r.apkUrl)
        assertEquals(27000000L, r.apkSize)
        assertEquals("abc123", r.sha256)
    }

    @Test
    fun upToDateGivesNothing() {
        assertNull(GlucoMateUpdates.newerRelease(list(release("v1.0.0")), "1.0.0", "beta"))
        assertNull(GlucoMateUpdates.newerRelease(list(release("v0.9.0")), "1.0.0", "beta"))
        assertNull(GlucoMateUpdates.newerRelease("[]", "1.0.0", "beta"))
    }

    @Test
    fun stableChannelSkipsBetasUnlessRunningOne() {
        val json = list(release("v1.1.0-beta.1", prerelease = true), release("v1.0.0"))
        assertNull(GlucoMateUpdates.newerRelease(json, "1.0.0", "stable"))
        assertEquals("1.1.0-beta.1", GlucoMateUpdates.newerRelease(json, "1.0.0", "beta")!!.version.toString())
        // Someone on a beta gets the next beta or the final release, whatever the channel says.
        assertEquals("1.1.0-beta.1", GlucoMateUpdates.newerRelease(json, "1.0.0-beta.3", "stable")!!.version.toString())
        // A version with a pre-release part counts as a beta even if GitHub's flag wasn't set.
        assertNull(GlucoMateUpdates.newerRelease(list(release("v1.1.0-rc.1")), "1.0.0", "stable"))
    }

    @Test
    fun ignoresRollingBuildDraftsAndReleasesWithoutAnApk() {
        val json = list(
            release("fork-latest", prerelease = true, asset = "xdrip-fork.apk"),
            release("v9.0.0", draft = true),
            release("v8.0.0", asset = "notes.txt"),
            release("v1.0.1"),
        )
        assertEquals("1.0.1", GlucoMateUpdates.newerRelease(json, "1.0.0", "beta")!!.version.toString())
    }

    @Test
    fun prefersTheGlucoMateApkAndCopesWithMissingDigest() {
        val json = """[{"tag_name":"v1.0.1","prerelease":false,"assets":[
            {"name":"other.apk","size":1,"browser_download_url":"https://example.com/other.apk"},
            {"name":"GlucoMate-1.0.1.apk","size":2,"browser_download_url":"https://example.com/GlucoMate-1.0.1.apk"}]}]"""
        val r = GlucoMateUpdates.newerRelease(json, "1.0.0", "stable")!!
        assertEquals("https://example.com/GlucoMate-1.0.1.apk", r.apkUrl)
        assertEquals("", r.sha256)
        assertEquals("GlucoMate 1.0.1", r.title)
    }

    @Test
    fun malformedRepliesNeverThrow() {
        for (bad in listOf("", "not json", "{}", "{\"message\":\"API rate limit exceeded\"}", "[1, null, {\"tag_name\":5}]", "[{\"tag_name\":\"v2.0.0\",\"assets\":\"x\"}]")) {
            assertNull(bad, GlucoMateUpdates.newerRelease(bad, "1.0.0", "beta"))
        }
        assertNull(GlucoMateUpdates.newerRelease(list(release("v2.0.0")), "not-a-version", "beta"))
    }

    @Test
    fun onlyHttpsDownloadsAreOffered() {
        val json = """[{"tag_name":"v1.0.1","assets":[{"name":"GlucoMate.apk","browser_download_url":"http://example.com/GlucoMate.apk"}]}]"""
        assertNull(GlucoMateUpdates.newerRelease(json, "1.0.0", "beta"))
    }

    @Test
    fun cacheBusterOnlyWhereTheLinkHasAQuery() {
        assertEquals("https://x/a.apk", GlucoMateUpdates.downloadUrl("https://x/a.apk", 5))
        assertEquals("https://x/a?f=1&rr=5", GlucoMateUpdates.downloadUrl("https://x/a?f=1", 5))
    }

    @Test
    fun reportTitleUsesTheFirstRealLine() {
        assertEquals("Bug Report: G7 stops after an hour", GlucoMateReport.title("Bug Report", "\n  G7 stops after an hour\nmore"))
        assertEquals("Logs", GlucoMateReport.title("Log Push", "\n\nPlease describe what you think these logs may show.\n\nAttached 900 characters"))
        assertTrue(GlucoMateReport.title("Question", "x".repeat(200)).length <= "Question: ".length + 70)
    }

    @Test
    fun reportBodyCarriesDetailsAndFitsInALink() {
        val logs = "line\n".repeat(5000)
        val full = GlucoMateReport.body("It broke", "Log Push", logs, "1.0.0-beta.1", "samsung SM-S931B", "15", "G7")
        assertTrue(full.contains("GlucoMate: 1.0.0-beta.1") && full.contains("Phone: samsung SM-S931B (Android 15)") && full.contains("Data source: G7"))
        assertTrue(full.contains(logs.trim()))
        val short = GlucoMateReport.body("It broke", "Log Push", "", "1.0.0-beta.1", "samsung SM-S931B", "15", "G7") + "\nLogs: on your clipboard\n"
        val url = GlucoMateReport.issueUrl(GlucoMateUpdates.NEW_ISSUE_URL, "Logs", full, short)
        assertTrue(url.startsWith("https://github.com/SeanAtho/Glucomate/issues/new?title=Logs&body="))
        assertTrue(url.length < 8000)
        assertFalse(url.contains("line%0Aline%0Aline"))   // logs too long for the link: short body used
        assertFalse(url.contains("+"))                       // spaces encoded as %20

        val small = GlucoMateReport.issueUrl(GlucoMateUpdates.NEW_ISSUE_URL, "Logs", "short report", "x")
        assertTrue(small.endsWith("body=short%20report"))

        // Even a short body that's too long still gives a usable link.
        val huge = "é".repeat(20000)
        assertTrue(GlucoMateReport.issueUrl(GlucoMateUpdates.NEW_ISSUE_URL, "T", huge, huge).length < 8000)
    }
}
