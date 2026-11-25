package nl.terpstra.conferences.application.conference

import nl.terpstra.conferences.domain.ConferenceEvening
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime

/**
 * The period in which parents can book, move and cancel: until [cutoff] before the evening starts.
 * That gives the teacher a stable overview shortly before the evening.
 */
class BookingWindow(private val clock: Clock, private val cutoff: Duration) {
    /** @throws ConflictException if the evening is too close or already started */
    fun requireOpen(evening: ConferenceEvening) {
        val now = LocalDateTime.now(clock)
        if (evening.isBookingOpen(now, cutoff)) return
        if (!now.isBefore(evening.date.atTime(evening.start))) {
            throw ConflictException("This evening has already started")
        }
        throw ConflictException("Booking for this evening closed ${describe(cutoff)} before it starts")
    }

    private fun describe(duration: Duration): String {
        val minutes = duration.toMinutes()
        return when {
            minutes % 60 != 0L -> "$minutes minutes"
            minutes == 60L -> "1 hour"
            else -> "${minutes / 60} hours"
        }
    }
}
