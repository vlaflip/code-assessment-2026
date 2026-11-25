package nl.terpstra.conferences.application.conference

import nl.terpstra.conferences.domain.ParentId
import nl.terpstra.conferences.domain.TeacherId
import java.util.UUID

enum class Role { TEACHER, PARENT }

/**
 * Who makes a request. There is no login: the presentation layer reads the ID and the role from the request
 * headers and this service trusts them.
 */
data class Actor(val id: UUID, val role: Role) {
    /** @throws ForbiddenException if the actor is not a teacher */
    fun teacher(): TeacherId {
        if (role != Role.TEACHER) throw ForbiddenException("Only teachers can do this")
        return TeacherId(id)
    }

    /** @throws ForbiddenException if the actor is not a parent */
    fun parent(): ParentId {
        if (role != Role.PARENT) throw ForbiddenException("Only parents can do this")
        return ParentId(id)
    }
}
