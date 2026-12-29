plugins {
    kotlin("multiplatform")
    id("com.android.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}
kotlin {
    androidTarget { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8) } }
    jvm("desktop")
    if (System.getProperty("os.name").contains("Mac")) {
        iosArm64()
        iosSimulatorArm64()
    }
    sourceSets {
        commonMain.dependencies {
            api(project(":lajur"))
            api(compose.runtime)
            api(compose.foundation)
            api(compose.animation)
            api(compose.ui)
        }
        commonTest.dependencies { implementation(kotlin("test")) }
        val desktopTest by getting {
            kotlin.srcDirs("../integration/kasana","../verification/contract")
            dependencies { implementation(compose.desktop.currentOs) }
        }
    }
}
android {
    namespace = "id.lajur.design"
    compileSdk = 35
    defaultConfig { minSdk = 26 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_1_8; targetCompatibility = JavaVersion.VERSION_1_8 }
}
