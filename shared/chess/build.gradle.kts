// Pure Kotlin/JVM chess rules shared by the Android app and the backend (ARCHITECTURE.md AD-1).
plugins {
    kotlin("jvm") version "2.4.21"
}

group = "app.chessmind"
version = "0.1.0"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    testImplementation(kotlin("test"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "2g"
    // Deep perft runs only when asked: ./gradlew test -Pperft.deep=true
    systemProperty("perft.deep", (findProperty("perft.deep") ?: "false").toString())
}
