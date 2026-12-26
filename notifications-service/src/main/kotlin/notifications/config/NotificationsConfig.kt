package com.example.notifications.config

import com.example.notifications.infrastructure.NotificationsGrpcService
import com.example.rpc.GrpcServer
import io.r2dbc.spi.ConnectionFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.r2dbc.connection.R2dbcTransactionManager
import org.springframework.transaction.reactive.TransactionalOperator

@Configuration
class NotificationsConfig {
    @Bean fun transactionManager(factory: ConnectionFactory) = R2dbcTransactionManager(factory)

    @Bean fun transaction(manager: R2dbcTransactionManager) = TransactionalOperator.create(manager)

    @Bean fun grpcServer(
        @Value("\${grpc.port:9092}") port: Int,
        @Value("\${internal.token}") token: String,
        service: NotificationsGrpcService,
    ) = GrpcServer(port, token, service)
}
