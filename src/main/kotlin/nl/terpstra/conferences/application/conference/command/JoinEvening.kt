package nl.terpstra.conferences.application.conference.command

import nl.terpstra.conferences.application.conference.Directory
import nl.terpstra.conferences.application.conference.EveningRepository
import nl.terpstra.conferences.application.conference.ForbiddenException
import nl.terpstra.conferences.application.conference.NotFoundException
import nl.terpstra.conferences.application.conference.SlotRepository
import nl.terpstra.conferences.application.conference.TransactionRunner
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.TeacherId

data class JoinEveningCommand(val teacher: TeacherId, val eveningId: EveningId, val capacityPerSlot: Int)

/**
 * Use case: a teacher of the school takes part in an evening, which creates their slots on the evening's grid.
 * Joining again is harmless: slots the teacher already has are left alone.
 *
 * @throws NotFoundException if the evening doesn't exist
 * @throws ForbiddenException if the teacher is not from the school of the evening
 */
class JoinEveningHandler(
    private val evenings: EveningRepository,
    private val slots: SlotRepository,
    private val directory: Directory,
    private val transaction: TransactionRunner,
) {
    fun handle(command: JoinEveningCommand) {
        val evening = evenings.findById(command.eveningId) ?: throw NotFoundException("Evening not found")
        if (directory.schoolOf(command.teacher) != evening.schoolId) {
            throw ForbiddenException("This evening is organised by another school")
        }
        val teacherSlots = evening.slotsFor(command.teacher, command.capacityPerSlot)
        transaction.run { slots.addAll(teacherSlots) }
    }
}
