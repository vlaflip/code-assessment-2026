package nl.terpstra.conferences.application.conference.command

import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.application.conference.ForbiddenException
import nl.terpstra.conferences.application.conference.NotFoundException
import nl.terpstra.conferences.application.conference.SlotRepository
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TeacherId

data class RemoveSlotCommand(val teacher: TeacherId, val eveningId: EveningId, val slotId: SlotId)

/**
 * Use case: a teacher removes one of their slots, for example for a break.
 *
 * @throws NotFoundException if the slot doesn't exist on this evening
 * @throws ForbiddenException if the slot is not the teacher's
 * @throws ConflictException if the slot has bookings. Parents have to move or cancel first, or the teacher
 *   closes the slot by setting its capacity to 0.
 */
class RemoveSlotHandler(private val slots: SlotRepository) {
    fun handle(command: RemoveSlotCommand) {
        val slot = slots.findById(command.slotId)?.takeIf { it.eveningId == command.eveningId }
            ?: throw NotFoundException("Slot not found")
        if (slot.teacherId != command.teacher) throw ForbiddenException("This is not your slot")
        if (!slots.deleteIfEmpty(slot.id)) throw ConflictException("The slot has bookings, so it can't be removed")
    }
}
