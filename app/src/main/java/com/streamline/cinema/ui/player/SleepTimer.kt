package com.streamline.cinema.ui.player

object SleepTimer {
    fun options(isLive: Boolean): List<String> =
        if (isLive) listOf("Off", "15", "30", "45", "60", "90", "End of programme")
        else listOf("Off", "15", "30", "45", "60", "90")

    fun deadlineFor(
        choice: String,
        nowElapsedMs: Long,
        nowEpochMs: Long,
        programmeStopMs: Long
    ): Long = when (choice) {
        "Off" -> 0L
        "End of programme" -> {
            val delta = programmeStopMs - nowEpochMs
            if (delta <= 0L) 0L else nowElapsedMs + delta
        }
        else -> {
            val minutes = choice.toIntOrNull() ?: 0
            if (minutes <= 0) 0L else nowElapsedMs + minutes * 60_000L
        }
    }

    fun cycle(current: String, isLive: Boolean, programmeStopMs: Long): String {
        val opts = options(isLive)
        val index = opts.indexOf(current).let { if (it < 0) 0 else it }
        var nextIndex = (index + 1) % opts.size
        if (isLive && opts[nextIndex] == "End of programme" && programmeStopMs <= 0L) {
            nextIndex = (nextIndex + 1) % opts.size
        }
        return opts[nextIndex]
    }

    fun label(choice: String): String = when (choice) {
        "Off" -> "Off"
        "End of programme" -> "End of programme"
        else -> "$choice min"
    }

    fun isExpired(deadlineElapsedMs: Long, nowElapsedMs: Long): Boolean =
        deadlineElapsedMs > 0L && nowElapsedMs >= deadlineElapsedMs
}