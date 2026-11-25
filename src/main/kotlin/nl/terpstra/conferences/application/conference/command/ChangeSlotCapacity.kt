package nl.terpstra.conferences.application.conference.command

import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.application.conference.ForbiddenException
import nl.terpstra.conferences.application.conference.NotFoundException
import nl.terpstra.conferences.application.conference.SlotRepository
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.SlotId
import nl.terpstra.conferences.domain.TeacherId

data class ChangeSlotCapacityCommand(
    val teacher: TeacherId,
    val eveningId: EveningId,
    val slotId: SlotId,
    val capacity: Int,
)

/**
 * Use case: a teacher changes how many conversations fit in one of their slots. A capacity of 0 closes the slot,
 * which gives the teacher free time without removing the slot or its bookings.
 *
 * @throws NotFoundException if the slot doesn't exist on this evening
 * @throws ForbiddenException if the slot is not the teacher's
 * @throws ConflictException if the slot has more bookings than the new capacity
 */
class ChangeSlotCapacityHandler(private val slots: SlotRepository) {
    fun handle(command: ChangeSlotCapacityCommand) {
        require(command.capacity >= 0) { "Capacity must not be negative" }
        val slot = slots.findById(command.slotId)?.takeIf { it.eveningId == command.eveningId }
            ?: throw NotFoundException("Slot not found")
        if (slot.teacherId != command.teacher) throw ForbiddenException("This is not your slot")
        if (!slots.changeCapacity(slot.id, command.capacity)) {
            throw ConflictException("The slot has more bookings than the new capacity")
        }
    }
}
