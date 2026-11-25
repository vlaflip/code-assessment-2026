package nl.terpstra.conferences.application.conference

import nl.terpstra.conferences.domain.Booking
import nl.terpstra.conferences.domain.BookingId
import nl.terpstra.conferences.domain.SlotId

/**
 * Write-side port for bookings.
 *
 * The store enforces that a child has one conversation per teacher and never two at the same time. [add] and
 * [move] throw [ConflictException] when one of those rules is broken.
 *
 * [move] and [delete] only change the booking while it is still in the slot the caller read. Two requests that
 * change the same booking at the same time can therefore never both succeed, so a place is never given back twice.
 */
interface BookingRepository {
    /** @throws ConflictException if the child already has a booking with this teacher or at this time */
    fun add(booking: Booking)

    fun findById(id: BookingId): Booking?

    /**
     * Stores the new slot of a moved booking, if the booking is still in [from]. Returns `false` if it was moved or
     * cancelled in the meantime.
     *
     * @throws ConflictException if the child is busy at the new time
     */
    fun move(booking: Booking, from: SlotId): Boolean

    /** Deletes the booking if it is still in [slot]. Returns `false` if it is gone or was moved in the meantime. */
    fun delete(id: BookingId, slot: SlotId): Boolean
}
