package nl.terpstra.conferences.application.conference

import nl.terpstra.conferences.domain.ConferenceEvening
import nl.terpstra.conferences.domain.EveningId

/** Write-side port for evenings. */
interface EveningRepository {
    fun add(evening: ConferenceEvening)

    fun findById(id: EveningId): ConferenceEvening?
}
