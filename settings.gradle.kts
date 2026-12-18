pluginManagement {
    repositories {
        google()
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
rootProject.name = "HyperBack"
include(":backdrop")
project(":backdrop").projectDir = file("third-party/backdrop")

include(":mmgg")
project(":mmgg").projectDir = file("third-party/mmgg")
