package nl.terpstra.conferences.application.conference.query

import nl.terpstra.conferences.application.conference.Actor
import nl.terpstra.conferences.application.conference.ConferenceReadModel
import nl.terpstra.conferences.application.conference.EveningDto
import nl.terpstra.conferences.application.conference.Role

data class ListEveningsQuery(val actor: Actor)

/**
 * Query: the evenings an actor is interested in. A teacher gets the evenings of their school, a parent gets the
 * evenings in which a teacher of one of their children takes part.
 */
class ListEveningsHandler(private val readModel: ConferenceReadModel) {
    fun handle(query: ListEveningsQuery): List<EveningDto> = when (query.actor.role) {
        Role.TEACHER -> readModel.eveningsOfSchoolOf(query.actor.teacher())
        Role.PARENT -> readModel.eveningsForParent(query.actor.parent())
    }
}
