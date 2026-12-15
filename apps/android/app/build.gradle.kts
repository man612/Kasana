plugins {
    alias(libs.plugins.android.app)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

val labVersion = providers.gradleProperty("labVersionCode").orElse("1").get().toInt()
require(labVersion in 1..2_100_000_000)
val ledgerAssets = layout.buildDirectory.dir("generated/fixtures/lab")
val previews = layout.buildDirectory.dir("previews")

android {
    namespace = "id.lajur.lab"
    compileSdk = 35
    defaultConfig {
        applicationId = "id.lajur.lab"
        minSdk = 26
        targetSdk = 35
        versionCode = labVersion
        versionName = "0.1.$labVersion"
    }
    flavorDimensions += "channel"
    productFlavors {
        create("lab") { dimension = "channel" }
    }
    sourceSets["lab"].assets.srcDir(ledgerAssets)
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.systemProperty("lajur.previews", previews.get().asFile.absolutePath)
            it.systemProperty("lajur.fixture", ledgerAssets.get().file("ledger.json").asFile.absolutePath)
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            it.outputs.dir(previews)
            it.maxHeapSize = "2g"
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

val freezeLedger by tasks.registering(Exec::class) {
    val generator = rootProject.file("tools/freeze-ledger.mjs")
    inputs.files(generator,
        rootProject.file("../../scripts/lab/worthful/native-fixtures.mjs"),
        rootProject.file("../../scripts/lab/worthful/native-planning-fixtures.mjs"),
        rootProject.file("../../packages/shared/src/goals/goal-math.ts"))
    outputs.dir(ledgerAssets)
    commandLine("node", generator.absolutePath, ledgerAssets.get().asFile.absolutePath)
}
tasks.named("preBuild") { dependsOn(freezeLedger) }

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material)
    implementation(libs.compose.activity)
    implementation(libs.lifecycle.vm)
    implementation(libs.lifecycle.compose)
    testImplementation(libs.junit)
    testImplementation(libs.test.json)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.test)
}
