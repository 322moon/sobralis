plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.spring.dependency.management)
}
kotlin { jvmToolchain(21) }
dependencyManagement { imports { mavenBom("org.springframework.boot:spring-boot-dependencies:3.4.0") } }

extra["testcontainers.version"] = "1.21.4"

dependencies {
    testImplementation(project(":contracts"))
    testImplementation(project(":users-service"))
    testImplementation(project(":events-service"))
    testImplementation(project(":notifications-service"))
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-web")
    testImplementation("org.springframework.boot:spring-boot-starter-data-jpa")
    testImplementation("org.springframework.boot:spring-boot-starter-data-r2dbc")
    testImplementation("org.springframework.kafka:spring-kafka")
    testImplementation("org.springframework.security:spring-security-crypto")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("org.testcontainers:kafka")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test")
    testImplementation("org.flywaydb:flyway-core")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { maxHeapSize = "1024m" }
