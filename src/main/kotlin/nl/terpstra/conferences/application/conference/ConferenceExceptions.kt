package nl.terpstra.conferences.application.conference

/** Something the request refers to does not exist, or is not visible to the actor. Becomes a 404. */
class NotFoundException(message: String) : RuntimeException(message)

/** The actor is known but may not do this. Becomes a 403. */
class ForbiddenException(message: String) : RuntimeException(message)

/** The request is valid but clashes with the current state, for example a full slot. Becomes a 409. */
class ConflictException(message: String) : RuntimeException(message)
