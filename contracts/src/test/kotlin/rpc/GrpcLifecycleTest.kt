package com.example.rpc

import com.example.common.error.DependencyException
import com.example.contracts.*
import io.grpc.Status
import kotlinx.coroutines.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.net.ServerSocket
import java.util.concurrent.TimeUnit

class GrpcLifecycleTest {
    private val token = "test-internal-token-123456789012345"

    @Test
    fun `deadline maps to dependency timeout and shutdown drains active RPC`() =
        runBlocking {
            val entered = CompletableDeferred<Unit>()
            val service =
                object : UsersGrpcKt.UsersCoroutineImplBase() {
                    override suspend fun getProfile(request: ProfileRequest): UserProfile {
                        if (request.id == "drained") entered.complete(Unit)
                        delay(300)
                        return UserProfile.newBuilder().setId(request.id).build()
                    }
                }
            val port = ServerSocket(0).use { it.localPort }
            val server = GrpcServer(port, token, service)
            server.start()
            val channel = GrpcSupport.channel("localhost:$port")
            val stub = GrpcSupport.authenticated(UsersGrpcKt.UsersCoroutineStub(channel), token, "test")
            try {
                val timeout =
                    assertThrows(DependencyException::class.java) {
                        runBlocking { GrpcSupport.request { stub.withDeadlineAfter(50, TimeUnit.MILLISECONDS).getProfile(ProfileRequest.newBuilder().setId("test").build()) } }
                    }
                assertTrue(timeout.timeout)
                val inFlight = async { stub.withDeadlineAfter(3, TimeUnit.SECONDS).getProfile(ProfileRequest.newBuilder().setId("drained").build()) }
                entered.await()
                delay(100)
                val stopped = async(Dispatchers.IO) { server.stop() }
                assertEquals("drained", inFlight.await().id)
                stopped.await()
                assertFalse(server.isRunning)
            } finally {
                server.stop()
                GrpcSupport.close(channel)
            }
        }

    @Test
    fun `internal RPC rejects requests without service credentials`() =
        runBlocking {
            val port = ServerSocket(0).use { it.localPort }
            val service =
                object : UsersGrpcKt.UsersCoroutineImplBase() {
                    override suspend fun getProfile(request: ProfileRequest) = UserProfile.getDefaultInstance()
                }
            val server = GrpcServer(port, token, service)
            server.start()
            val channel = GrpcSupport.channel("localhost:$port")
            try {
                val failure =
                    assertThrows(io.grpc.StatusException::class.java) {
                        runBlocking { UsersGrpcKt.UsersCoroutineStub(channel).getProfile(ProfileRequest.getDefaultInstance()) }
                    }
                assertEquals(Status.Code.UNAUTHENTICATED, failure.status.code)
            } finally {
                server.stop()
                GrpcSupport.close(channel)
            }
        }
}
