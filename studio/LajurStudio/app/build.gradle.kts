plugins {
    id("com.android.application")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "lajur.studio"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.lajur.studio.preview"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "0.5.0"
    }
    sourceSets["main"].java.srcDirs("../integration/kasana","../verification/contract")
    buildFeatures { compose = true }
    buildTypes {
        release {
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}
dependencies {
    implementation(project(":design"))
    implementation("androidx.activity:activity-compose:1.10.1")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) } }
