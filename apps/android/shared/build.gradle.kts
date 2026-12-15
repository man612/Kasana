plugins {
    alias(libs.plugins.kmp)
    alias(libs.plugins.android.mpp)
    alias(libs.plugins.compose.mpp)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    androidLibrary {
        namespace = "id.lajur.mobile"
        compileSdk = 35
        minSdk = 26
        withHostTest {}
    }
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "LajurShared"
            isStatic = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.ui)
        }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile>().configureEach {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

// The simulator workflow has already booted the exact UDID passed via --device.
if (providers.environmentVariable("LAJUR_IOS_EXPECTED_SHA").isPresent) {
    tasks.withType<org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest>().configureEach {
        standalone.set(false)
    }
}
