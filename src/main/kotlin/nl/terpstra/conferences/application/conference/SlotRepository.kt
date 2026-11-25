package nl.terpstra.conferences.application.conference

import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TimeSlot

/**
 * Write-side port for slots.
 *
 * The methods that change the booking count or the capacity must be atomic in the store: two requests that
 * compete for the last place can never both succeed. That is why they ask for an outcome ([Boolean]) instead of
 * letting the caller read, check and write.
 */
interface SlotRepository {
    /** Stores [slots]. A slot that the teacher already has at the same start time is skipped. */
    fun addAll(slots: List<TimeSlot>)

    fun findById(id: SlotId): TimeSlot?

    /** Takes one place in the slot. Returns `false` if the slot is full, closed or gone. */
    fun tryReserve(id: SlotId): Boolean

    /** Gives one place in the slot back. */
    fun release(id: SlotId)

    /** Sets the capacity. Returns `false` if the slot has more bookings than [capacity] or is gone. */
    fun changeCapacity(id: SlotId, capacity: Int): Boolean

    /** Deletes the slot. Returns `false` if it still has bookings or is gone. */
    fun deleteIfEmpty(id: SlotId): Boolean
}
