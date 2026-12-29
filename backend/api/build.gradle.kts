plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    application
}

group = "app.chessmind"
version = "0.1.0"

val ktor = "3.6.2"

kotlin {
    jvmToolchain(21)
    compilerOptions { allWarningsAsErrors = true }
}

application {
    mainClass = "app.chessmind.api.ApplicationKt"
}

dependencies {
    implementation("app.chessmind:chess")
    implementation("io.ktor:ktor-server-core:$ktor")
    implementation("io.ktor:ktor-server-cio:$ktor")
    implementation("io.ktor:ktor-server-auth:$ktor")
    implementation("io.ktor:ktor-server-auth-jwt:$ktor")
    implementation("io.ktor:ktor-server-content-negotiation:$ktor")
    implementation("io.ktor:ktor-serialization-kotlinx-json:$ktor")
    implementation("io.ktor:ktor-server-status-pages:$ktor")
    implementation("io.ktor:ktor-server-call-id:$ktor")
    implementation("io.ktor:ktor-server-call-logging:$ktor")
    implementation("io.ktor:ktor-server-default-headers:$ktor")
    implementation("ch.qos.logback:logback-classic:1.6.8")
    implementation("net.logstash.logback:logstash-logback-encoder:9.0")

    testImplementation(kotlin("test"))
    testImplementation("io.ktor:ktor-server-test-host:$ktor")
    testImplementation("io.ktor:ktor-client-content-negotiation:$ktor")
}

// Prompts are reviewed like code and live outside the source tree (docs/AI_PROVIDER_ARCHITECTURE.md §5).
sourceSets.main { resources.srcDir("../ai") }

tasks.test { useJUnitPlatform() }
