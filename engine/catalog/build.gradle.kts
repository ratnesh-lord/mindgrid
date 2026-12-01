import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin/JVM module: no Android dependencies, tested on a plain JVM.
plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    api(project(":engine:core"))
    listOf(
        "dotconnect", "zip", "numbertrail", "oneline", "maze",
        "sudoku", "numberpath", "game2048", "patches",
        "queens", "lightup", "nonogram", "memory", "pattern", "colorsort",
    ).forEach { api(project(":engine:$it")) }
    testImplementation(libs.junit)
}

tasks.test {
    maxHeapSize = "2g"
    testLogging {
        events("failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
}
