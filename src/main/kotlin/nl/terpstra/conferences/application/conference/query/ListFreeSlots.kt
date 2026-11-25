package nl.terpstra.conferences.application.conference.query

import nl.terpstra.conferences.application.conference.ConferenceReadModel
import nl.terpstra.conferences.application.conference.Directory
import nl.terpstra.conferences.application.conference.ForbiddenException
import nl.terpstra.conferences.application.conference.SlotDto
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.TeacherId

data class ListFreeSlotsQuery(val parent: ParentId, val eveningId: EveningId, val teacher: TeacherId)

/**
 * Query: the free slots of a teacher on an evening, for a parent of one of that teacher's children.
 *
 * @throws ForbiddenException if the teacher doesn't teach a child of the parent
 */
class ListFreeSlotsHandler(private val readModel: ConferenceReadModel, private val directory: Directory) {
    fun handle(query: ListFreeSlotsQuery): List<SlotDto> {
        if (!directory.teachesChildOf(query.teacher, query.parent)) {
            throw ForbiddenException("This teacher does not teach your child")
        }
        return readModel.freeSlots(query.eveningId, query.teacher)
    }
}
