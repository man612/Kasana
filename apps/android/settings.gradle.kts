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
        // Official Google-hosted Central mirror, limited to the single pinned
        // host-only artifact that repeatedly hit HTTP 429 on Central.
        exclusiveContent {
            forRepository {
                maven {
                    name = "RobolectricNativeRuntimeCentralMirror"
                    url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
                }
            }
            filter { includeVersion("org.robolectric", "nativeruntime-dist-compat", "1.0.16") }
        }
        mavenCentral()
    }
}
rootProject.name = "LajurLab"
include(":app")
include(":shared")
