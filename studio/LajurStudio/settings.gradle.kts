pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "LajurStudio"
include(":design", ":lajur", ":app")
if (!file("lajur").isDirectory) project(":lajur").projectDir = file("../LajurMotion/lajur")
