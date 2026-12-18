package com.example.events.config

import com.example.common.error.DependencyException
import com.example.common.error.UnauthorizedException
import com.example.common.error.problem
import com.example.events.infrastructure.grpc.UsersClient
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.*
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.core.Authentication
import org.springframework.security.web.SecurityFilterChain
import java.util.UUID

data class UserPrincipal(
    val id: UUID,
    val email: String,
    val name: String,
)

@Configuration
class SecurityConfig {
    @Bean
    fun authenticationProvider(users: UsersClient): AuthenticationProvider =
        object : AuthenticationProvider {
            override fun supports(authentication: Class<*>): Boolean = UsernamePasswordAuthenticationToken::class.java.isAssignableFrom(authentication)

            override fun authenticate(authentication: Authentication): Authentication {
                try {
                    val user = users.authenticate(authentication.name, authentication.credentials.toString(), MDC.get("correlationId") ?: UUID.randomUUID().toString())
                    return UsernamePasswordAuthenticationToken.authenticated(UserPrincipal(UUID.fromString(user.id), user.email, user.name), null, emptyList())
                } catch (error: UnauthorizedException) {
                    throw BadCredentialsException("Неверные учётные данные")
                } catch (error: DependencyException) {
                    throw AuthenticationServiceException(error.message, error)
                }
            }
        }

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        mapper: ObjectMapper,
    ): SecurityFilterChain {
        val unauthorized =
            org.springframework.security.web.AuthenticationEntryPoint { _, response, error ->
                val dependency = error.cause as? DependencyException
                val status =
                    when {
                        dependency?.timeout == true -> HttpStatus.GATEWAY_TIMEOUT
                        dependency != null -> HttpStatus.SERVICE_UNAVAILABLE
                        else -> HttpStatus.UNAUTHORIZED
                    }
                if (status == HttpStatus.UNAUTHORIZED) response.setHeader("WWW-Authenticate", "Basic realm=\"sobralis\"")
                writeError(response, mapper, status, dependency?.message ?: "Требуется корректный email и пароль")
            }
        http
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .requestCache { it.disable() }
            .formLogin { it.disable() }
            .logout { it.disable() }
            .authorizeHttpRequests {
                it.requestMatchers(HttpMethod.POST, "/api/v1/users").permitAll()
                it.requestMatchers(HttpMethod.GET, "/api/v1/events", "/api/v1/events/*").permitAll()
                it.requestMatchers("/error", "/actuator/health", "/actuator/health/**").permitAll()
                it.anyRequest().authenticated()
            }.httpBasic { it.authenticationEntryPoint(unauthorized) }
            .exceptionHandling {
                it.authenticationEntryPoint(unauthorized)
                it.accessDeniedHandler { _, response, _ -> writeError(response, mapper, HttpStatus.FORBIDDEN, "Недостаточно прав") }
            }
        return http.build()
    }

    private fun writeError(
        response: HttpServletResponse,
        mapper: ObjectMapper,
        status: HttpStatus,
        message: String,
    ) {
        response.status = status.value()
        response.contentType = "application/problem+json"
        response.characterEncoding = "UTF-8"
        mapper.writeValue(response.writer, problem(status, message))
    }
}
