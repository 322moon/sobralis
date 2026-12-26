package com.example.events.config

import com.zaxxer.hikari.HikariDataSource
import io.r2dbc.spi.ConnectionFactory
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Primary
import org.springframework.orm.jpa.JpaTransactionManager
import org.springframework.r2dbc.connection.R2dbcTransactionManager
import org.springframework.transaction.reactive.TransactionalOperator

@Configuration
class DatabaseConfig {
    // R2DBC disables Boot's default DataSource configuration, so JDBC is configured explicitly.
    @Bean @Primary
    @ConfigurationProperties("spring.datasource")
    fun jdbcProperties() = DataSourceProperties()

    @Bean @Primary
    @ConfigurationProperties("spring.datasource.hikari")
    fun dataSource(properties: DataSourceProperties): HikariDataSource = properties.initializeDataSourceBuilder().type(HikariDataSource::class.java).build()

    @Bean("transactionManager")
    @Primary
    fun jpaTransactionManager(factory: EntityManagerFactory) = JpaTransactionManager(factory)

    @Bean("r2dbcTransactionManager")
    fun r2dbcTransactionManager(factory: ConnectionFactory) = R2dbcTransactionManager(factory)

    @Bean
    fun outboxTransaction(
        @Qualifier("r2dbcTransactionManager") manager: R2dbcTransactionManager,
    ) = TransactionalOperator.create(manager)
}
