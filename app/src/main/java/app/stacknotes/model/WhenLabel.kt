package app.stacknotes.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** "Just now", "10 min ago", "1 h ago", "Yesterday", "Oct 12": how long ago a note was finished. */
object WhenLabel {
    private val sameYear = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
    private val otherYear = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

    fun format(now: Long, then: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val minutes = (now - then) / 60_000
        if (minutes < 1) return "Just now"
        if (minutes < 60) return "$minutes min ago"
        val nowDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val thenDate = Instant.ofEpochMilli(then).atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(thenDate, nowDate)
        if (days == 0L) return "${minutes / 60} h ago"
        if (days == 1L) return "Yesterday"
        return (if (thenDate.year == nowDate.year) sameYear else otherYear).format(thenDate)
    }
}
