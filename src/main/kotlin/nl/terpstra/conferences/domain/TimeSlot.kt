package nl.terpstra.conferences.domain

import java.time.LocalTime
import java.util.UUID

@JvmInline
value class SlotId(val value: UUID) {
    companion object {
        fun generate() = SlotId(UUID.randomUUID())
    }
}

/**
 * One conversation slot of a teacher. A [capacity] of 0 closes the slot, for example for a break.
 *
 * The number of bookings is deliberately not part of this class. It lives in the database and changes only
 * through the atomic statements of `SlotRepository`, because the capacity check has to be atomic.
 */
class TimeSlot private constructor(
    val id: SlotId,
    val eveningId: EveningId,
    val teacherId: TeacherId,
    val start: LocalTime,
    val end: LocalTime,
    val capacity: Int,
) {
    companion object {
        fun create(eveningId: EveningId, teacherId: TeacherId, start: LocalTime, end: LocalTime, capacity: Int) =
            TimeSlot(SlotId.generate(), eveningId, teacherId, start, end, capacity)

        fun restore(
            id: SlotId,
            eveningId: EveningId,
            teacherId: TeacherId,
            start: LocalTime,
            end: LocalTime,
            capacity: Int,
        ) = TimeSlot(id, eveningId, teacherId, start, end, capacity)
    }
}
