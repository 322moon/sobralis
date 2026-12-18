package com.example.common.error

sealed class BusinessException(
    message: String,
    val code: String,
) : RuntimeException(message)

class ValidationException(
    message: String,
    code: String = "VALIDATION_ERROR",
) : BusinessException(message, code)

class NotFoundException(
    message: String,
    code: String = "NOT_FOUND",
) : BusinessException(message, code)

class ForbiddenException(
    message: String,
    code: String = "FORBIDDEN",
) : BusinessException(message, code)

class ConflictException(
    message: String,
    code: String = "CONFLICT",
) : BusinessException(message, code)

class UnauthorizedException(
    message: String = "Неверный email или пароль",
) : BusinessException(message, "INVALID_CREDENTIALS")

class DependencyException(
    message: String,
    val timeout: Boolean = false,
) : BusinessException(message, if (timeout) "DEPENDENCY_TIMEOUT" else "DEPENDENCY_UNAVAILABLE")
