// AGP 9 provides Kotlin support itself ("built-in Kotlin"), so :app does not apply
// org.jetbrains.kotlin.android. Declaring the Kotlin plugins here pins one Kotlin version for the build.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.room) apply false
}

// ./gradlew engineTests runs the JVM test suite of every puzzle engine module.
tasks.register("engineTests") {
    group = "verification"
    description = "Runs the unit tests of every :engine:* module."
    dependsOn(subprojects.filter { it.path.startsWith(":engine:") }.map { "${it.path}:test" })
}
