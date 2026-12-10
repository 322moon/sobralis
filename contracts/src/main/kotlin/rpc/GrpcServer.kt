package com.example.rpc

import io.grpc.BindableService
import io.grpc.Server
import io.grpc.ServerBuilder
import io.grpc.ServerInterceptors
import org.springframework.context.SmartLifecycle
import java.util.concurrent.TimeUnit

class GrpcServer(
    port: Int,
    token: String,
    vararg services: BindableService,
) : SmartLifecycle {
    private val server: Server =
        ServerBuilder
            .forPort(port)
            .apply {
                services.forEach { addService(ServerInterceptors.intercept(it, GrpcSupport.interceptor(token))) }
                maxInboundMessageSize(1_048_576)
            }.build()

    @Volatile private var running = false

    override fun start() {
        server.start()
        running = true
    }

    override fun isRunning(): Boolean = running && !server.isShutdown

    override fun getPhase(): Int = Int.MAX_VALUE - 100

    override fun stop() {
        running = false
        server.shutdown()
        if (!server.awaitTermination(15, TimeUnit.SECONDS)) server.shutdownNow()
    }
}
