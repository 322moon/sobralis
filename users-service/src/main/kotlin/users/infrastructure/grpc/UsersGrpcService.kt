package com.example.users.infrastructure.grpc

import com.example.common.error.*
import com.example.contracts.*
import com.example.rpc.GrpcSupport
import com.example.users.application.UserService
import com.example.users.domain.User
import com.example.users.infrastructure.persistence.UserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import java.util.Locale
import java.util.UUID

@Component
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class UsersGrpcService(
    private val service: UserService,
    private val users: UserRepository,
    private val passwords: PasswordEncoder,
) : UsersGrpcKt.UsersCoroutineImplBase() {
    private val databaseDispatcher = Dispatchers.IO.limitedParallelism(8)

    override suspend fun register(request: RegisterUserRequest): UserProfile =
        GrpcSupport.boundary {
            withContext(databaseDispatcher) {
                try {
                    profile(service.register(request.email, request.name, request.password))
                } catch (_: DataIntegrityViolationException) {
                    throw ConflictException("Этот email уже зарегистрирован", "EMAIL_ALREADY_EXISTS")
                }
            }
        }

    override suspend fun authenticate(request: Credentials): UserProfile =
        GrpcSupport.boundary {
            withContext(databaseDispatcher) {
                val user = users.findByEmail(request.email.trim().lowercase(Locale.ROOT))
                val matches = passwords.matches(request.password, user?.passwordHash ?: dummyHash)
                if (user == null || !matches) throw UnauthorizedException()
                profile(user)
            }
        }

    override suspend fun getProfile(request: ProfileRequest): UserProfile =
        GrpcSupport.boundary {
            withContext(databaseDispatcher) { profile(service.get(UUID.fromString(request.id))) }
        }

    private val dummyHash = passwords.encode("not-a-user-password")

    private fun profile(user: User): UserProfile =
        UserProfile
            .newBuilder()
            .setId(user.id.toString())
            .setEmail(user.email)
            .setName(user.name)
            .setCreatedAt(user.createdAt.toString())
            .build()
}
