plugins {
    alias(libs.plugins.android.app)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

val labVersion = providers.gradleProperty("labVersionCode").orElse("1").get().toInt()
require(labVersion in 1..2_100_000_000)
val profileTrack = providers.gradleProperty("labProfileTrack").orElse("sample").get()
require(profileTrack in setOf("sample", "stable"))
// Provisioned only by the owner of a dedicated synthetic HTTPS service.
// No default host, no runtime URL override, and no staging variant in preview.
val stagingOrigin = providers.environmentVariable("LAJUR_APPROVED_SYNTHETIC_ORIGIN").orNull
if (stagingOrigin != null) {
    require(stagingOrigin.length <= 261 &&
        stagingOrigin.matches(Regex("https://(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?[.])+[a-z]{2,63}")) &&
        !stagingOrigin.endsWith(".localhost") && !stagingOrigin.endsWith(".invalid")) {
        "Supply the approved synthetic HTTPS origin only"
    }
}
val ledgerAssets = layout.buildDirectory.dir("generated/fixtures/lab")
val transferContract = rootProject.file("../../packages/backend/src/tests/fixtures/lajur-transfer.json")
val previews = layout.buildDirectory.dir("previews")

android {
    namespace = "id.lajur.lab"
    compileSdk = 36
    defaultConfig {
        applicationId = "id.lajur.lab.garasi.motion57"
        minSdk = 26
        targetSdk = 36
        versionCode = labVersion
        versionName = "0.1.$labVersion"
        buildConfigField("boolean", "LAB_CAPTURE_ALLOWED", "false")
    }
    flavorDimensions += "channel"
    productFlavors {
        create("lab") { dimension = "channel" }
    }
    buildTypes {
        getByName("debug") { buildConfigField("boolean", "LAB_CAPTURE_ALLOWED", "true") }
        if (stagingOrigin != null) create("staging") {
            initWith(getByName("release"))
            signingConfig = null
            isDebuggable = false
            applicationIdSuffix = ".staging"
            matchingFallbacks += "release"
            buildConfigField("String", "STAGING_ORIGIN", "\"" + stagingOrigin + "\"")
        }
        // Optimized local measurement fixture, not a production Android release.
        create("profile") {
            initWith(getByName("release"))
            isDebuggable = false
            buildConfigField("boolean", "LAB_CAPTURE_ALLOWED", (profileTrack == "sample").toString())
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = null
            matchingFallbacks += "release"
            applicationIdSuffix = if (profileTrack == "stable") ".profile" else ".profile.sample"
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "profile-runtime-rules.pro")
        }
    }
    sourceSets["lab"].assets.srcDir(ledgerAssets)
    // Local trial branch only. Read KMP sources without running the playground build or publishing a module.
    val motionRoot = file(providers.gradleProperty("garageMotionDir").get())
    sourceSets["lab"].java.srcDirs(
        motionRoot.resolve("motion/src/commonMain/kotlin"),
        motionRoot.resolve("playground/src/main/kotlin")
    )
    // Debug and Profile package neither the HTTP transport nor the staging bootstrap.
    if (stagingOrigin != null) sourceSets.maybeCreate("staging").java.srcDir("src/connected/kotlin")
    sourceSets.maybeCreate("testLab").java.srcDir("src/connected/kotlin")
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.inputs.file(transferContract)
            it.systemProperty("lajur.transferContract", transferContract.absolutePath)
            it.systemProperty("lajur.previews", previews.get().asFile.absolutePath)
            it.systemProperty("lajur.fixture", ledgerAssets.get().file("ledger.json").asFile.absolutePath)
            it.systemProperty("robolectric.dependency.repo.url",
                if (System.getenv("LAJUR_HOST_CENTRAL_MIRROR") == "1")
                    "https://maven-central.storage-download.googleapis.com/maven2/"
                else "https://repo.maven.apache.org/maven2")
            it.outputs.dir(previews)
            it.maxHeapSize = "2g"
        }
    }
}

// Never enable an ordinary release variant in this lab.
androidComponents.beforeVariants(androidComponents.selector().withBuildType("release")) {
    it.enable = false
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
    implementation(libs.serialization.json)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.backdrop)
    implementation(libs.compose.material)
    implementation(libs.compose.activity)
    implementation(libs.lifecycle.vm)
    implementation(libs.lifecycle.compose)
    testImplementation(libs.junit)
    testImplementation(libs.test.json)
    if (stagingOrigin != null) add("stagingImplementation", "com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.test)
}

// Android 16's Robolectric runtime needs a Java 21 VM. Only the host
// test process changes. Android compilation and bytecode stay on 17.
val hostTestLauncher = extensions.getByType<org.gradle.jvm.toolchain.JavaToolchainService>()
    .launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) }
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    javaLauncher.set(hostTestLauncher)
    // One isolated API process, independent host render classes, distinct PNG names.
    // Keep local defaults and use the existing two-worker budget in preview CI.
    if (name == "testLabDebugUnitTest" &&
        System.getenv("GITHUB_WORKFLOW") == "Lajur Motion Integration Preview" &&
        System.getenv("RUNNER_ENVIRONMENT") == "github-hosted") {
        maxParallelForks = 2
        val metrics = logger
        addTestOutputListener(object : org.gradle.api.tasks.testing.TestOutputListener {
            override fun onOutput(testDescriptor: org.gradle.api.tasks.testing.TestDescriptor,
                                  outputEvent: org.gradle.api.tasks.testing.TestOutputEvent) {
                val line = outputEvent.message.trim()
                if (line.matches(Regex("LAJUR_(METRIC|BACKEND|LEGACY_WEB_TYPE_ERRORS) [0-9 ]{1,160}"))) metrics.lifecycle(line)
            }
        })
    }
}
