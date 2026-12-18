package com.example.users

import com.example.common.error.*
import com.example.users.application.UserService
import com.example.users.domain.User
import com.example.users.infrastructure.persistence.UserRepository
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito.*
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

class UserServiceTest {
    private val users =
        mock(UserRepository::class.java) { invocation ->
            if (invocation.method.name == "save") {
                invocation.getArgument<User>(0)
            } else {
                org.mockito.Answers.RETURNS_DEFAULTS
                    .answer(invocation)
            }
        }
    private val encoder = BCryptPasswordEncoder(4)
    private val clock = Clock.fixed(Instant.parse("2030-01-01T00:00:00Z"), ZoneOffset.UTC)
    private val service = UserService(users, encoder, clock)

    @Test
    fun `registration normalizes fields and stores salted hash`() {
        val user = service.register("  OWNER@EXAMPLE.COM  ", "  Алексей  ", "test-password")
        assertEquals("owner@example.com", user.email)
        assertEquals("Алексей", user.name)
        assertEquals(clock.instant(), user.createdAt)
        assertNotEquals("test-password", user.passwordHash)
        assertTrue(encoder.matches("test-password", user.passwordHash))
    }

    @Test
    fun `invalid registration and duplicate email are rejected`() {
        assertThrows(ValidationException::class.java) { service.register("bad", "Name", "test-password") }
        assertThrows(ValidationException::class.java) { service.register("a@example.com", "A", "test-password") }
        assertThrows(ValidationException::class.java) { service.register("a@example.com", "Name", "short") }
        assertThrows(ValidationException::class.java) { service.register("a@example.com", "Name", "я".repeat(37)) }
        `when`(users.findByEmail("a@example.com")).thenReturn(User(UUID.randomUUID(), "a@example.com", "Name", "hash", clock.instant()))
        assertThrows(ConflictException::class.java) { service.register("A@example.com", "Name", "test-password") }
    }
}
