package com.example.events.infrastructure.web

import com.example.common.error.ValidationException
import com.example.events.config.UserPrincipal
import com.example.events.infrastructure.grpc.NotificationView
import com.example.events.infrastructure.grpc.NotificationsClient
import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController(
    private val notifications: NotificationsClient,
) {
    @GetMapping
    suspend fun list(
        @AuthenticationPrincipal actor: UserPrincipal,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
        http: HttpServletRequest,
    ): List<NotificationView> {
        if (page !in 0..10000 || size !in 1..100) throw ValidationException("page: 0..10000, size: 1..100")
        return notifications.list(actor.id, page, size, http.getAttribute("correlationId").toString())
    }
}
