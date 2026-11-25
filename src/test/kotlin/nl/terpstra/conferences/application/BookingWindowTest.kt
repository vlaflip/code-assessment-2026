package nl.terpstra.conferences.application

import nl.terpstra.conferences.application.conference.BookingWindow
import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.domain.ConferenceEvening
import nl.terpstra.conferences.domain.SchoolId
import nl.terpstra.conferences.domain.TeacherId
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import kotlin.test.assertEquals

class BookingWindowTest {
    private val evening = ConferenceEvening.plan(
        SchoolId(UUID.randomUUID()),
        LocalDate.of(2026, 12, 10),
        LocalTime.of(18, 0),
        LocalTime.of(20, 0),
        15,
        TeacherId(UUID.randomUUID()),
    )

    /** A clock at [localTime] on 10 December 2026, in the Netherlands. */
    private fun clockAt(localTime: String): Clock {
        val zone = ZoneId.of("Europe/Amsterdam")
        val instant = LocalDate.of(2026, 12, 10).atTime(LocalTime.parse(localTime)).atZone(zone).toInstant()
        return Clock.fixed(instant, zone)
    }

    @Test
    fun `a cutoff under an hour is reported in minutes`() {
        val window = BookingWindow(clockAt("17:45"), Duration.ofMinutes(30))
        val e = assertThrows<ConflictException> { window.requireOpen(evening) }
        assertEquals("Booking for this evening closed 30 minutes before it starts", e.message)
    }

    @Test
    fun `a cutoff in whole hours is reported in hours`() {
        val window = BookingWindow(clockAt("12:00"), Duration.ofHours(24))
        val e = assertThrows<ConflictException> { window.requireOpen(evening) }
        assertEquals("Booking for this evening closed 24 hours before it starts", e.message)
    }

    @Test
    fun `an evening that has started says so`() {
        val window = BookingWindow(clockAt("18:30"), Duration.ofHours(24))
        val e = assertThrows<ConflictException> { window.requireOpen(evening) }
        assertEquals("This evening has already started", e.message)
    }

    @Test
    fun `the window compares in the zone of the clock, not of the server`() {
        // 17:20 in Amsterdam is 16:20 UTC. With a 30-minute cutoff booking is still open in Amsterdam.
        val utcInstant = Instant.parse("2026-12-10T16:20:00Z")
        val window = BookingWindow(Clock.fixed(utcInstant, ZoneId.of("Europe/Amsterdam")), Duration.ofMinutes(30))
        window.requireOpen(evening)
    }
}
