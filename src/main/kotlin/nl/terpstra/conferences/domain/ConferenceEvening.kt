package nl.terpstra.conferences.domain

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

@JvmInline
value class EveningId(val value: UUID) {
    companion object {
        fun generate() = EveningId(UUID.randomUUID())
    }
}

/**
 * A conference evening of a school.
 *
 * All teachers of the evening share one time grid: it starts at [start] and is cut into conversations of
 * [slotMinutes] minutes. Because of that, two conversations of a child overlap exactly when they start at the same
 * time, which the database can enforce with a unique constraint.
 *
 * The constructor is private: build a new evening with [plan] and rebuild a stored one with [restore].
 * Times are local to the school, so there are no time zones.
 */
class ConferenceEvening private constructor(
    val id: EveningId,
    val schoolId: SchoolId,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val slotMinutes: Int,
    val createdBy: TeacherId,
) {
    /** The start times of the conversations. A partial conversation at the end of the evening is dropped. */
    fun grid(): List<LocalTime> {
        val count = ChronoUnit.MINUTES.between(start, end) / slotMinutes
        return (0 until count).map { start.plusMinutes(it * slotMinutes) }
    }

    /** The slots of [teacher] on this evening's grid, each with the given [capacity]. */
    fun slotsFor(teacher: TeacherId, capacity: Int): List<TimeSlot> {
        require(capacity >= 1) { "Capacity must be at least 1" }
        return grid().map { TimeSlot.create(id, teacher, it, it.plusMinutes(slotMinutes.toLong()), capacity) }
    }

    /** Parents may book, move and cancel until [cutoff] before the evening starts. */
    fun isBookingOpen(now: LocalDateTime, cutoff: Duration): Boolean = now.isBefore(date.atTime(start).minus(cutoff))

    companion object {
        /**
         * Plans a new evening.
         *
         * @throws IllegalArgumentException if the times don't make sense or no conversation fits in the evening
         */
        fun plan(
            schoolId: SchoolId,
            date: LocalDate,
            start: LocalTime,
            end: LocalTime,
            slotMinutes: Int,
            createdBy: TeacherId,
        ): ConferenceEvening {
            require(end.isAfter(start)) { "The evening must end after it starts" }
            require(slotMinutes in MIN_SLOT_MINUTES..MAX_SLOT_MINUTES) {
                "A conversation takes between $MIN_SLOT_MINUTES and $MAX_SLOT_MINUTES minutes"
            }
            require(ChronoUnit.MINUTES.between(start, end) >= slotMinutes) {
                "The evening is too short for one conversation"
            }
            return ConferenceEvening(EveningId.generate(), schoolId, date, start, end, slotMinutes, createdBy)
        }

        fun restore(
            id: EveningId,
            schoolId: SchoolId,
            date: LocalDate,
            start: LocalTime,
            end: LocalTime,
            slotMinutes: Int,
            createdBy: TeacherId,
        ) = ConferenceEvening(id, schoolId, date, start, end, slotMinutes, createdBy)

        private const val MIN_SLOT_MINUTES = 5
        private const val MAX_SLOT_MINUTES = 60
    }
}
