pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Keep Maven Central as the primary source, with repo1 as a fallback
        // endpoint for transient Central CDN/edge resolution failures in CI.
        mavenCentral()
        maven { url = uri("https://repo1.maven.org/maven2") }
    }
}
rootProject.name = "EinthusanTV"
include(":app")
