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
import nl.terpstra.conferences.domain.SlotId

data class MoveBookingCommand(val parent: ParentId, val bookingId: BookingId, val newSlotId: SlotId)

/**
 * Use case: a parent moves a booking of their child to another slot of the same teacher. Moving to the slot the
 * booking is already in does nothing, so a repeated request is harmless.
 *
 * @throws NotFoundException if the booking or the slot doesn't exist
 * @throws ForbiddenException if the parent is not a parent of the child
 * @throws IllegalArgumentException if the slot belongs to another teacher or evening
 * @throws ConflictException if booking is closed, the new slot is full, or the child is busy at that time
 */
class MoveBookingHandler(
    private val evenings: EveningRepository,
    private val slots: SlotRepository,
    private val bookings: BookingRepository,
    private val directory: Directory,
    private val window: BookingWindow,
    private val transaction: TransactionRunner,
) {
    fun handle(command: MoveBookingCommand) {
        val booking = bookings.findById(command.bookingId) ?: throw NotFoundException("Booking not found")
        if (!directory.isParentOf(command.parent, booking.childId)) throw ForbiddenException("This is not your child")
        val newSlot = slots.findById(command.newSlotId) ?: throw NotFoundException("Slot not found")
        val moved = booking.movedTo(newSlot)
        window.requireOpen(evenings.findById(booking.eveningId) ?: throw NotFoundException("Evening not found"))
        if (moved.slotId == booking.slotId) return

        transaction.run {
            if (!slots.tryReserve(newSlot.id)) throw ConflictException("The slot is full or closed")
            // Fails when another request moved or cancelled this booking after we read it. Throwing rolls back the
            // reservation above, and the old slot is not released twice.
            if (!bookings.move(moved, booking.slotId)) {
                throw ConflictException("The booking was changed at the same time, please try again")
            }
            slots.release(booking.slotId)
        }
    }
}
