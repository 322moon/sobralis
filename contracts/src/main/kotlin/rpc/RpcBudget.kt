package com.example.rpc

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeout

suspend fun <T> rpcBudget(
    milliseconds: Long = 3_500,
    action: suspend () -> T,
): T =
    try {
        withTimeout(milliseconds) { action() }
    } catch (error: kotlinx.coroutines.TimeoutCancellationException) {
        if (!currentCoroutineContext().isActive) throw error
        throw com.example.common.error
            .DependencyException("Превышено время ожидания сервиса", timeout = true)
    }
