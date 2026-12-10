pluginManagement { repositories { gradlePluginPortal(); mavenCentral() } }
rootProject.name = "sobralis"
include("contracts", "users-service", "events-service", "notifications-service", "integration-tests")
