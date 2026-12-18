package com.example.events.infrastructure.web

import com.example.contracts.UserProfile
import com.example.events.config.UserPrincipal
import com.example.events.infrastructure.grpc.UsersClient
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.*

class RegisterRequest(
    val email: String,
    val name: String,
    val password: String,
)

data class UserResponse(
    val id: String,
    val email: String,
    val name: String,
    val createdAt: String,
) {
    companion object {
        fun from(user: UserProfile) = UserResponse(user.id, user.email, user.name, user.createdAt)
    }
}

@RestController
@RequestMapping("/api/v1/users")
class UserController(
    private val users: UsersClient,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    suspend fun register(
        @RequestBody request: RegisterRequest,
        http: HttpServletRequest,
    ): UserResponse = UserResponse.from(users.register(request.email, request.name, request.password, http.getAttribute("correlationId").toString()))

    @GetMapping("/me")
    suspend fun me(
        @AuthenticationPrincipal principal: UserPrincipal,
        http: HttpServletRequest,
    ): UserResponse = UserResponse.from(users.get(principal.id, http.getAttribute("correlationId").toString()))
}
