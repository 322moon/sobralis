package com.example.users.config

import com.example.rpc.GrpcServer
import com.example.users.infrastructure.grpc.UsersGrpcService
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import java.time.Clock

@Configuration
class UsersConfig {
    @Bean fun clock(): Clock = Clock.systemUTC()

    @Bean fun passwordEncoder(): PasswordEncoder = BCryptPasswordEncoder()

    @Bean fun grpcServer(
        @Value("\${grpc.port:9091}") port: Int,
        @Value("\${internal.token}") token: String,
        service: UsersGrpcService,
    ) = GrpcServer(port, token, service)
}
