rootProject.name = "sunbird-patches"

pluginManagement {
    repositories {
        if (System.getenv("GITHUB_ACTIONS") == "true") {
            // Avoid Maven Central rate limits on shared GitHub-hosted runners.
            maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2") }
            google {
                content {
                    includeGroupByRegex("com\\.android(\\..*)?")
                    includeGroupByRegex("androidx(\\..*)?")
                    includeGroup("com.google.testing.platform")
                }
            }
            gradlePluginPortal()
        } else {
            gradlePluginPortal()
            google()
        }
        maven {
            // The plugin marker app.morphe.patches only ever lived on GitHub Packages, which needs
            // credentials even for public packages. The portal publishes software.morphe.patches,
            // and Morphe Patcher itself is on Maven Central, so no token is required to build.
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/MorpheApp/registry")
            credentials {
                username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
                password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
            }
        }
        maven { url = uri("https://jitpack.io") }
    }
}

plugins {
    id("software.morphe.patches") version "2.3.0"
}

if (System.getenv("GITHUB_ACTIONS") == "true") {
    dependencyResolutionManagement.repositories.named<MavenArtifactRepository>("MavenRepo") {
        url = uri("https://maven-central.storage-download.googleapis.com/maven2")
    }
}
