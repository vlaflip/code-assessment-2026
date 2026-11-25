package nl.terpstra.conferences.application.conference.command

import nl.terpstra.conferences.application.conference.BookingRepository
import nl.terpstra.conferences.application.conference.BookingWindow
import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.application.conference.Directory
import nl.terpstra.conferences.application.conference.EveningRepository
import nl.terpstra.conferences.application.conference.ForbiddenException
import nl.terpstra.conferences.application.conference.NotFoundException
import nl.terpstra.conferences.application.conference.SlotRepository
import nl.terpstra.conferences.application.conference.TransactionRunner
import nl.terpstra.conferences.domain.BookingId
import nl.terpstra.conferences.domain.ParentId

data class CancelBookingCommand(val parent: ParentId, val bookingId: BookingId)

/**
 * Use case: a parent cancels a booking of their child and the place becomes free again.
 * Cancelling an already cancelled booking is a 404: the booking is gone.
 *
 * @throws NotFoundException if the booking doesn't exist
 * @throws ForbiddenException if the parent is not a parent of the child
 * @throws ConflictException if booking is closed, or the booking was moved while this request ran
 */
class CancelBookingHandler(
    private val evenings: EveningRepository,
    private val slots: SlotRepository,
    private val bookings: BookingRepository,
    private val directory: Directory,
    private val window: BookingWindow,
    private val transaction: TransactionRunner,
) {
    fun handle(command: CancelBookingCommand) {
        val booking = bookings.findById(command.bookingId) ?: throw NotFoundException("Booking not found")
        if (!directory.isParentOf(command.parent, booking.childId)) throw ForbiddenException("This is not your child")
        window.requireOpen(evenings.findById(booking.eveningId) ?: throw NotFoundException("Evening not found"))

        transaction.run {
            // Only deletes while the booking is still in the slot we read, so we release the right slot.
            if (!bookings.delete(booking.id, booking.slotId)) {
                if (bookings.findById(booking.id) == null) throw NotFoundException("Booking not found")
                throw ConflictException("The booking was changed at the same time, please try again")
            }
            slots.release(booking.slotId)
        }
    }
}
