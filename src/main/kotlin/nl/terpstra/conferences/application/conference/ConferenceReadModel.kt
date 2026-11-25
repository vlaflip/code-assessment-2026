package nl.terpstra.conferences.application.conference

import nl.terpstra.conferences.domain.EveningId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.TeacherId

/** Read-side port, returns flat DTOs without going through the domain model. */
interface ConferenceReadModel {
    /** The evenings of the school of [teacher]. */
    fun eveningsOfSchoolOf(teacher: TeacherId): List<EveningDto>

    /** The evenings in which a teacher of one of the children of [parent] takes part. */
    fun eveningsForParent(parent: ParentId): List<EveningDto>

    /** The slots of [teacher] on [evening] that still have room, earliest first. */
    fun freeSlots(evening: EveningId, teacher: TeacherId): List<SlotDto>

    /** The bookings for all children of [parent], whichever parent made them. */
    fun bookingsOf(parent: ParentId): List<BookingDto>

    /** The overview of [teacher] on [evening], or `null` if the evening doesn't exist or is not of their school. */
    fun overview(evening: EveningId, teacher: TeacherId): OverviewDto?
}
