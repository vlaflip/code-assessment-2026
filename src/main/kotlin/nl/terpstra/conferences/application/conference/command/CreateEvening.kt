package nl.terpstra.conferences.application.conference.command

import nl.terpstra.conferences.application.conference.Directory
import nl.terpstra.conferences.application.conference.EveningRepository
import nl.terpstra.conferences.application.conference.ForbiddenException
import nl.terpstra.conferences.application.conference.SlotRepository
import nl.terpstra.conferences.application.conference.TransactionRunner
import nl.terpstra.conferences.domain.ConferenceEvening
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.TeacherId
import java.time.LocalDate
import java.time.LocalTime

data class CreateEveningCommand(
    val teacher: TeacherId,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val slotMinutes: Int,
    val capacityPerSlot: Int,
)

/**
 * Use case: a teacher creates a conference evening for their school and joins it, which creates their slots.
 *
 * @throws ForbiddenException if the teacher is unknown
 * @throws IllegalArgumentException if the times or the capacity are invalid
 */
class CreateEveningHandler(
    private val evenings: EveningRepository,
    private val slots: SlotRepository,
    private val directory: Directory,
    private val transaction: TransactionRunner,
) {
    fun handle(command: CreateEveningCommand): EveningId {
        val school = directory.schoolOf(command.teacher) ?: throw ForbiddenException("Unknown teacher")
        val evening = ConferenceEvening.plan(
            school,
            command.date,
            command.start,
            command.end,
            command.slotMinutes,
            command.teacher,
        )
        val teacherSlots = evening.slotsFor(command.teacher, command.capacityPerSlot)
        transaction.run {
            evenings.add(evening)
            slots.addAll(teacherSlots)
        }
        return evening.id
    }
}
