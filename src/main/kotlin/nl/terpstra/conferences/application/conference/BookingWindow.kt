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
    /** @throws ConflictException if the evening is too close or already over */
    fun requireOpen(evening: ConferenceEvening) {
        if (!evening.isBookingOpen(LocalDateTime.now(clock), cutoff)) {
            throw ConflictException("Booking for this evening closed ${cutoff.toHours()} hours before it starts")
        }
    }
}
