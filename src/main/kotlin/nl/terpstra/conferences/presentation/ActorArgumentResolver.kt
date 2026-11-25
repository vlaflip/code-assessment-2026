package nl.terpstra.conferences.presentation

import nl.terpstra.conferences.application.conference.Actor
import nl.terpstra.conferences.application.conference.Role
import org.springframework.core.MethodParameter
import org.springframework.web.bind.support.WebDataBinderFactory
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.method.support.ModelAndViewContainer
import java.util.UUID

const val USER_ID_HEADER = "X-User-Id"
const val USER_ROLE_HEADER = "X-User-Role"

/** The request has no usable identity. Becomes a 401. */
class UnauthorizedException(message: String) : RuntimeException(message)

/**
 * Builds the [Actor] of a request from the `X-User-Id` and `X-User-Role` headers. There is no login: the headers
 * stand in for what an authentication layer would tell us.
 */
class ActorArgumentResolver : HandlerMethodArgumentResolver {
    override fun supportsParameter(parameter: MethodParameter) = parameter.parameterType == Actor::class.java

    override fun resolveArgument(
        parameter: MethodParameter,
        mavContainer: ModelAndViewContainer?,
        webRequest: NativeWebRequest,
        binderFactory: WebDataBinderFactory?,
    ): Actor {
        val id = webRequest.getHeader(USER_ID_HEADER)?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?: throw UnauthorizedException("Header $USER_ID_HEADER must contain a user ID")
        val role = webRequest.getHeader(USER_ROLE_HEADER)?.let { value ->
            Role.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
        } ?: throw UnauthorizedException("Header $USER_ROLE_HEADER must be one of ${Role.entries.joinToString()}")
        return Actor(id, role)
    }
}
