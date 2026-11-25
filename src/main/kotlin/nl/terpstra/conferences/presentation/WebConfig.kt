package nl.terpstra.conferences.presentation

import io.swagger.v3.oas.models.parameters.HeaderParameter
import org.springdoc.core.customizers.OperationCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration
class WebConfig : WebMvcConfigurer {
    override fun addArgumentResolvers(resolvers: MutableList<HandlerMethodArgumentResolver>) {
        resolvers.add(ActorArgumentResolver())
    }

    /** Shows the two identity headers on every operation in Swagger UI, so they can be filled in there. */
    @Bean
    fun identityHeaders() = OperationCustomizer { operation, _ ->
        operation.addParametersItem(
            HeaderParameter().name(USER_ID_HEADER).required(true).description("ID of the teacher or parent"),
        )
        operation.addParametersItem(
            HeaderParameter().name(USER_ROLE_HEADER).required(true).description("TEACHER or PARENT"),
        )
        operation
    }
}
