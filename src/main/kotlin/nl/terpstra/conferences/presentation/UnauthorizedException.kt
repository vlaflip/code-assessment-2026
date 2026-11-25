package nl.terpstra.conferences.presentation

/** The request has no usable identity. Becomes a 401. */
class UnauthorizedException(message: String) : RuntimeException(message)
