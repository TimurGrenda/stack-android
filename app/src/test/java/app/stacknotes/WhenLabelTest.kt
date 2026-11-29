package app.stacknotes

import app.stacknotes.model.WhenLabel
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class WhenLabelTest {
    private val zone = ZoneOffset.UTC
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = LocalDateTime.of(y, mo, d, h, mi).toInstant(zone).toEpochMilli()
    private val now = at(2026, 11, 29, 15, 0)

    @Test fun labels() {
        assertEquals("Just now", WhenLabel.format(now, now - 20_000, zone))
        assertEquals("10 min ago", WhenLabel.format(now, at(2026, 11, 29, 14, 50), zone))
        assertEquals("1 h ago", WhenLabel.format(now, at(2026, 11, 29, 14, 0), zone))
        assertEquals("14 h ago", WhenLabel.format(now, at(2026, 11, 29, 0, 30), zone))
        assertEquals("Yesterday", WhenLabel.format(now, at(2026, 11, 28, 23, 30), zone))
        assertEquals("Oct 12", WhenLabel.format(now, at(2026, 10, 12, 9, 0), zone))
        assertEquals("Aug 3, 2025", WhenLabel.format(now, at(2025, 8, 3, 9, 0), zone))
    }
}
