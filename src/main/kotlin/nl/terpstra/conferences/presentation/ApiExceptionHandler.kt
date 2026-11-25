package nl.terpstra.conferences.presentation

import nl.terpstra.conferences.application.conference.ConflictException
import nl.terpstra.conferences.application.conference.ForbiddenException
import nl.terpstra.conferences.application.conference.NotFoundException
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice

/**
 * Translates exceptions into [ProblemDetail] responses: 401 for a missing identity, 403 when the actor may not do
 * it, 404 when something doesn't exist, 409 when the request clashes with the current state, and 400 for
 * [IllegalArgumentException], which the domain throws for invalid input.
 */
@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(UnauthorizedException::class)
    fun unauthorized(e: UnauthorizedException) = problem(HttpStatus.UNAUTHORIZED, e.message, "Unauthorized")

    @ExceptionHandler(ForbiddenException::class)
    fun forbidden(e: ForbiddenException) = problem(HttpStatus.FORBIDDEN, e.message, "Forbidden")

    @ExceptionHandler(NotFoundException::class)
    fun notFound(e: NotFoundException) = problem(HttpStatus.NOT_FOUND, e.message, "Not found")

    @ExceptionHandler(ConflictException::class)
    fun conflict(e: ConflictException) = problem(HttpStatus.CONFLICT, e.message, "Conflict")

    @ExceptionHandler(IllegalArgumentException::class)
    fun badRequest(e: IllegalArgumentException) = problem(HttpStatus.BAD_REQUEST, e.message, "Bad request")

    private fun problem(status: HttpStatus, detail: String?, fallback: String): ProblemDetail =
        ProblemDetail.forStatusAndDetail(status, detail ?: fallback)
}
