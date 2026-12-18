package com.example.events.config

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestLoggingFilter : OncePerRequestFilter() {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val id = request.getHeader("X-Correlation-ID")?.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,100}")) } ?: UUID.randomUUID().toString()
        request.setAttribute("correlationId", id)
        response.setHeader("X-Correlation-ID", id)
        MDC.put("correlationId", id)
        val started = System.nanoTime()
        try {
            chain.doFilter(request, response)
        } finally {
            val elapsedMs = (System.nanoTime() - started) / 1_000_000
            log.info("{} {} -> {} ({} ms), correlationId={}", request.method, request.requestURI, response.status, elapsedMs, id)
            MDC.remove("correlationId")
        }
    }
}
