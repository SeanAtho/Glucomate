package com.eveningoutpost.dexdrip.utilitymodels

import java.net.URLEncoder

/**
 * Fork: feedback and log reports go to GlucoMate's GitHub issues instead of xDrip's developers.
 * A link can only carry a few thousand characters, so long logs are left out of the link (the
 * screen copies the full report to the clipboard to paste in). Pure logic, unit-tested.
 */
object GlucoMateReport {
    /** Keeps the whole link comfortably under the ~8 KB that browsers and GitHub accept. */
    const val MAX_ENCODED_BODY = 6000

    fun title(type: String, text: String): String {
        val kind = when (type) {
            "Log Push" -> "Logs"
            "Unknown", "" -> "Feedback"
            else -> type
        }
        val firstLine = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith("Attached ") && !it.startsWith("Please describe") }
            ?: return kind
        return "$kind: " + if (firstLine.length > 70) firstLine.take(69).trimEnd() + "…" else firstLine
    }

    fun body(text: String, type: String, logs: String, version: String, phone: String, android: String, dataSource: String): String =
        buildString {
            append(text.trim())
            append("\n\n---\n")
            append("Type: ").append(type).append('\n')
            append("GlucoMate: ").append(version).append('\n')
            append("Phone: ").append(phone).append(" (Android ").append(android).append(")\n")
            append("Data source: ").append(dataSource).append('\n')
            if (logs.isNotBlank()) append("\n<details><summary>Logs</summary>\n\n```\n").append(logs.trim()).append("\n```\n</details>\n")
        }

    /** The new-issue link. Falls back to a shorter body (without logs, then with the text cut) when the full one won't fit. */
    fun issueUrl(baseUrl: String, title: String, fullBody: String, shortBody: String): String {
        val body = listOf(fullBody, shortBody).firstOrNull { encode(it).length <= MAX_ENCODED_BODY }
            ?: shortBody.take(500) + "\n\n(Cut short: the full report is on your clipboard.)"
        return "$baseUrl?title=${encode(title)}&body=${encode(body)}"
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
