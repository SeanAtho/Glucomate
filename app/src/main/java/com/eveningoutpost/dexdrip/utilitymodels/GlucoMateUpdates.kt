package com.eveningoutpost.dexdrip.utilitymodels

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Fork: GlucoMate's own updates come from its GitHub releases, not xDrip's update server, which
 * would offer official xDrip+ builds that can't install over GlucoMate.
 *
 * Only tagged releases count (tags like `v1.0.0` or `v1.0.0-beta.2`); the rolling `fork-latest`
 * build is never offered. The stable channel sees full releases only; other channels also see
 * pre-releases. Pure logic, so it's unit-tested without Android.
 */
object GlucoMateUpdates {
    const val REPO = "SeanAtho/Glucomate"
    const val RELEASES_API = "https://api.github.com/repos/$REPO/releases?per_page=30"
    const val REPO_URL = "https://github.com/$REPO"
    const val NEW_ISSUE_URL = "$REPO_URL/issues/new"

    data class Version(val major: Int, val minor: Int, val patch: Int, val pre: List<String>) : Comparable<Version> {
        val isPrerelease get() = pre.isNotEmpty()

        override fun compareTo(other: Version): Int {
            compareValues(major, other.major).let { if (it != 0) return it }
            compareValues(minor, other.minor).let { if (it != 0) return it }
            compareValues(patch, other.patch).let { if (it != 0) return it }
            // A release outranks any pre-release of the same number (SemVer 11.3).
            if (pre.isEmpty() || other.pre.isEmpty()) return compareValues(other.pre.size, pre.size)
            for (i in 0 until minOf(pre.size, other.pre.size)) {
                val a = pre[i]; val b = other.pre[i]
                val an = a.toLongOrNull(); val bn = b.toLongOrNull()
                val c = when {
                    an != null && bn != null -> compareValues(an, bn)
                    an != null -> -1          // numeric identifiers sort before text (SemVer 11.4.3)
                    bn != null -> 1
                    else -> a.compareTo(b)
                }
                if (c != 0) return c
            }
            return compareValues(pre.size, other.pre.size)
        }

        override fun toString() = "$major.$minor.$patch" + if (pre.isEmpty()) "" else "-" + pre.joinToString(".")
    }

    private val SEMVER = Regex("""^[vV]?(\d{1,6})\.(\d{1,6})\.(\d{1,6})(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?(?:\+[0-9A-Za-z.-]+)?$""")

    fun parseVersion(text: String?): Version? {
        val m = SEMVER.matchEntire(text?.trim() ?: return null) ?: return null
        val (a, b, c, pre) = m.destructured
        return Version(a.toInt(), b.toInt(), c.toInt(), if (pre.isEmpty()) emptyList() else pre.split('.'))
    }

    data class Release(
        val version: Version,
        val tag: String,
        val title: String,
        val notes: String,
        val apkUrl: String,
        val apkSize: Long,
        /** Lower-case hex SHA-256 of the APK from GitHub's asset digest, or "" when GitHub gave none. */
        val sha256: String,
        val prerelease: Boolean,
    )

    /** Every usable release in a GitHub `/releases` reply. Malformed entries are skipped, never thrown. */
    fun parseReleases(json: String): List<Release> {
        val array: JsonArray = try {
            JsonParser.parseString(json).takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        } catch (e: Exception) {
            return emptyList()
        }
        return array.mapNotNull { element ->
            try {
                val o = element.asJsonObject
                if (o.bool("draft")) return@mapNotNull null
                val tag = o.str("tag_name")
                val version = parseVersion(tag) ?: return@mapNotNull null
                val apk = o.getAsJsonArray("assets")?.map { it.asJsonObject }
                    ?.filter { it.str("name").endsWith(".apk", ignoreCase = true) && it.str("browser_download_url").startsWith("https://") }
                    ?.sortedByDescending { it.str("name").startsWith("GlucoMate", ignoreCase = true) }
                    ?.firstOrNull() ?: return@mapNotNull null
                val digest = apk.str("digest").lowercase()
                Release(
                    version = version,
                    tag = tag,
                    title = o.str("name").ifBlank { "GlucoMate $version" },
                    notes = o.str("body"),
                    apkUrl = apk.str("browser_download_url"),
                    apkSize = apk.get("size")?.takeIf { it.isJsonPrimitive }?.asLong ?: -1L,
                    sha256 = if (digest.startsWith("sha256:")) digest.removePrefix("sha256:") else "",
                    prerelease = o.bool("prerelease") || version.isPrerelease,
                )
            } catch (e: Exception) {
                null
            }
        }
    }

    /** The newest release newer than [currentVersion] on this channel, or null when up to date. */
    fun newerRelease(json: String, currentVersion: String, channel: String): Release? {
        val current = parseVersion(currentVersion) ?: return null
        // Someone running a beta wants the next beta or the final release, whatever the channel says.
        val includePre = !channel.equals("stable", ignoreCase = true) || current.isPrerelease
        return parseReleases(json)
            .filter { includePre || !it.prerelease }
            .maxByOrNull { it.version }
            ?.takeIf { it.version > current }
    }

    /** xDrip adds a cache-busting parameter to download links; only do that where the link already has a query. */
    fun downloadUrl(url: String, now: Long): String = if ('?' in url) "$url&rr=$now" else url

    private fun JsonObject.str(name: String): String =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString ?: ""

    private fun JsonObject.bool(name: String): Boolean =
        get(name)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
}
