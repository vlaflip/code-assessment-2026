package nl.terpstra.conferences.application.conference.query

import nl.terpstra.conferences.application.conference.ConferenceReadModel
import nl.terpstra.conferences.application.conference.NotFoundException
import nl.terpstra.conferences.application.conference.OverviewDto
import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.TeacherId

data class GetOverviewQuery(val teacher: TeacherId, val eveningId: EveningId)

/**
 * Query: the overview of an evening for a teacher: which child comes when, and with which parent.
 *
 * @throws NotFoundException if the evening doesn't exist or is not of the teacher's school
 */
class GetOverviewHandler(private val readModel: ConferenceReadModel) {
    fun handle(query: GetOverviewQuery): OverviewDto =
        readModel.overview(query.eveningId, query.teacher) ?: throw NotFoundException("Evening not found")
}
