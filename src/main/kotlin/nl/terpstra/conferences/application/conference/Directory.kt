package nl.terpstra.conferences.application.conference

import nl.terpstra.conferences.domain.ChildId
import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.SchoolId
import nl.terpstra.conferences.domain.TeacherId

/** Port to look up who belongs to whom. The people themselves are fixed test data. */
interface Directory {
    fun schoolOf(teacher: TeacherId): SchoolId?

    fun isParentOf(parent: ParentId, child: ChildId): Boolean

    fun teaches(teacher: TeacherId, child: ChildId): Boolean

    /** Whether [teacher] teaches at least one child of [parent]. */
    fun teachesChildOf(teacher: TeacherId, parent: ParentId): Boolean
}
