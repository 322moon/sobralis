import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.spring) apply false
    alias(libs.plugins.kotlin.jpa) apply false
    alias(libs.plugins.kotlin.allopen) apply false
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
    id("com.google.protobuf") version "0.9.4" apply false
    id("org.jlleitschuh.gradle.ktlint") version "12.1.2" apply false
}

subprojects {
    extra["kotlin.version"] = "2.0.21"
    group = "com.example"
    version = "0.2.0"
    repositories { mavenCentral() }
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    configure<KtlintExtension> {
        version.set("1.5.0")
        filter { exclude { it.file.invariantSeparatorsPath.contains("/build/") } }
    }
    tasks.withType<Test>().configureEach { useJUnitPlatform() }
}
