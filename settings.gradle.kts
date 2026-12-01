pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "mindgrid"

include(":app")

// Pure Kotlin/JVM puzzle engines. Each game lives in its own module and depends only on :engine:core,
// so every generator, solver and rule set is unit-tested on a plain JVM without Android.
val engines = listOf(
    "core",
    "catalog",
    // Path puzzles
    "dotconnect", "zip", "numbertrail", "oneline", "maze",
    // Number puzzles
    "sudoku", "numberpath", "game2048", "patches",
    // Logic & strategy
    "queens", "lightup", "nonogram", "memory", "pattern", "colorsort",
)
engines.forEach { include(":engine:$it") }
