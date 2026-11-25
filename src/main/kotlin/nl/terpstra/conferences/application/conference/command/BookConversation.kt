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
import nl.terpstra.conferences.domain.Booking
import nl.terpstra.conferences.domain.BookingId
import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.SlotId

data class BookConversationCommand(val parent: ParentId, val slotId: SlotId, val childId: ChildId)

/**
 * Use case: a parent books a slot for their child.
 *
 * The place is taken first with an atomic update and the booking is inserted in the same transaction, so a failed
 * insert gives the place back.
 *
 * @throws NotFoundException if the slot doesn't exist
 * @throws ForbiddenException if the parent is not a parent of the child, or the slot's teacher doesn't teach the child
 * @throws ConflictException if booking is closed, the slot is full, or the child is already booked with this
 *   teacher or at this time
 */
class BookConversationHandler(
    private val evenings: EveningRepository,
    private val slots: SlotRepository,
    private val bookings: BookingRepository,
    private val directory: Directory,
    private val window: BookingWindow,
    private val transaction: TransactionRunner,
) {
    fun handle(command: BookConversationCommand): BookingId {
        val slot = slots.findById(command.slotId) ?: throw NotFoundException("Slot not found")
        if (!directory.isParentOf(command.parent, command.childId)) throw ForbiddenException("This is not your child")
        if (!directory.teaches(slot.teacherId, command.childId)) {
            throw ForbiddenException("This teacher does not teach your child")
        }
        window.requireOpen(evenings.findById(slot.eveningId) ?: throw NotFoundException("Evening not found"))

        val booking = Booking.create(slot, command.childId, command.parent)
        transaction.run {
            if (!slots.tryReserve(slot.id)) throw ConflictException("The slot is full or closed")
            bookings.add(booking)
        }
        return booking.id
    }
}
