pluginManagement {
    repositories {
        google()
        // Opt in only from the isolated synthetic host CI; normal builds retain Central.
        if (System.getenv("LAJUR_HOST_CENTRAL_MIRROR") == "1") {
            maven {
                name = "GoogleHostedCentralMirror"
                url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
            }
        } else mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        if (System.getenv("LAJUR_HOST_CENTRAL_MIRROR") == "1") {
            maven {
                name = "GoogleHostedCentralMirror"
                url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
            }
        } else {
            // Existing narrowly scoped host-only artifact mirror.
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
}
rootProject.name = "LajurLab"
include(":app")
include(":shared")
