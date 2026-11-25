package nl.terpstra.conferences.domain

import java.time.LocalTime
import java.util.UUID

@JvmInline
value class BookingId(val value: UUID) {
    companion object {
        fun generate() = BookingId(UUID.randomUUID())
    }
}

/**
 * A conversation of one child with one teacher in one slot.
 *
 * Every parent of the child can see, move and cancel it. [bookedBy] is the parent who made it.
 */
class Booking private constructor(
    val id: BookingId,
    val eveningId: EveningId,
    val slotId: SlotId,
    val teacherId: TeacherId,
    val childId: ChildId,
    val slotStart: LocalTime,
    val bookedBy: ParentId,
) {
    /**
     * Returns this booking moved to [slot]. A booking only moves to another slot of the same teacher on the same
     * evening, so the conversation partner stays the same.
     *
     * @throws IllegalArgumentException if [slot] belongs to another teacher or evening
     */
    fun movedTo(slot: TimeSlot): Booking {
        require(slot.teacherId == teacherId && slot.eveningId == eveningId) {
            "A booking can only move to another slot of the same teacher on the same evening"
        }
        return Booking(id, eveningId, slot.id, teacherId, childId, slot.start, bookedBy)
    }

    companion object {
        fun create(slot: TimeSlot, childId: ChildId, bookedBy: ParentId) =
            Booking(BookingId.generate(), slot.eveningId, slot.id, slot.teacherId, childId, slot.start, bookedBy)

        fun restore(
            id: BookingId,
            eveningId: EveningId,
            slotId: SlotId,
            teacherId: TeacherId,
            childId: ChildId,
            slotStart: LocalTime,
            bookedBy: ParentId,
        ) = Booking(id, eveningId, slotId, teacherId, childId, slotStart, bookedBy)
    }
}
