package nl.terpstra.conferences.application.conference

import nl.terpstra.conferences.domain.Booking
import nl.terpstra.conferences.domain.BookingId

/**
 * Write-side port for bookings.
 *
 * The store enforces that a child has one conversation per teacher and never two at the same time. [add] and
 * [update] throw [ConflictException] when one of those rules is broken.
 */
interface BookingRepository {
    /** @throws ConflictException if the child already has a booking with this teacher or at this time */
    fun add(booking: Booking)

    fun findById(id: BookingId): Booking?

    /** Stores the new slot of a moved booking. @throws ConflictException if the child is busy at that time */
    fun update(booking: Booking)

    /** Deletes the booking. Returns `false` if there was nothing to delete. */
    fun delete(id: BookingId): Boolean
}
