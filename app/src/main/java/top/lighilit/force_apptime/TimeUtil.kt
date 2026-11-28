package top.lighilit.force_apptime

object TimeUtil {

    fun formatSeconds(totalSeconds: Int): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        val parts = mutableListOf<String>()
        if (hours > 0) parts += "${hours}h"
        if (minutes > 0) parts += "${minutes}m"
        if (seconds > 0) parts += "${seconds}s"
        return if (parts.isEmpty()) "0s" else parts.joinToString(" ")
    }

    fun parseDurationSeconds(input: String): Int? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val unitRegex = Regex("(\\d+(?:[.,]\\d+)?)\\s*([hmsHMS])")
        val matches = unitRegex.findAll(trimmed).toList()
        if (matches.isEmpty()) {
            return trimmed.replace(',', '.').toDoubleOrNull()?.times(60)?.takeIf { it > 0 }?.toInt()
        }
        val remaining = matches.fold(trimmed) { acc, match -> acc.replaceFirst(match.value, "") }
        if (remaining.any { !it.isWhitespace() }) return null
        var sum = 0.0
        for (match in matches) {
            val value = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            sum += when (match.groupValues[2].lowercase()) {
                "h" -> value * 3600
                "m" -> value * 60
                "s" -> value
                else -> return null
            }
        }
        val seconds = sum.toInt()
        return if (seconds > 0) seconds else null
    }
}
