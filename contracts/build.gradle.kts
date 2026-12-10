import com.google.protobuf.gradle.*

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.spring.dependency.management)
    id("com.google.protobuf")
    `java-library`
}
kotlin { jvmToolchain(21) }
dependencyManagement { imports { mavenBom("org.springframework.boot:spring-boot-dependencies:3.4.0") } }
dependencies {
    api("io.grpc:grpc-protobuf:1.84.0")
    api("io.grpc:grpc-stub:1.84.0")
    api("io.grpc:grpc-netty-shaded:1.84.0")
    api("io.grpc:grpc-kotlin-stub:1.4.1")
    api("com.google.protobuf:protobuf-java:3.25.5")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-core")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-reactor")
    compileOnly("javax.annotation:javax.annotation-api:1.3.2")
    implementation("org.slf4j:slf4j-api")
    api("org.springframework:spring-context")
    testImplementation("org.junit.jupiter:junit-jupiter")
}
protobuf {
    protoc { artifact = "com.google.protobuf:protoc:3.25.5" }
    plugins {
        id("grpc") { artifact = "io.grpc:protoc-gen-grpc-java:1.84.0" }
        id("grpckt") { artifact = "io.grpc:protoc-gen-grpc-kotlin:1.4.1:jdk8@jar" }
    }
    generateProtoTasks {
        all().forEach { task ->
            task.plugins {
                id("grpc")
                id("grpckt")
            }
        }
    }
}
