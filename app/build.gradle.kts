import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21"
    jacoco
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

fun resolveSigningProp(propName: String, envName: String): String? {
    val fromFile = keystoreProperties.getProperty(propName)?.trim()
    if (!fromFile.isNullOrEmpty()) return fromFile
    val fromEnv = System.getenv(envName)?.trim()
    return if (!fromEnv.isNullOrEmpty()) fromEnv else null
}

val releaseStorePath = resolveSigningProp("storeFile", "ANNAPURNA_KEYSTORE_PATH")
val releaseStorePassword = resolveSigningProp("storePassword", "ANNAPURNA_KEYSTORE_PASSWORD")
val releaseKeyAlias = resolveSigningProp("keyAlias", "ANNAPURNA_KEY_ALIAS")
val releaseKeyPassword = resolveSigningProp("keyPassword", "ANNAPURNA_KEY_PASSWORD")
val hasReleaseSigning = releaseStorePath != null
        && rootProject.file(releaseStorePath).exists()
        && releaseStorePassword != null
        && releaseKeyAlias != null
        && releaseKeyPassword != null

val isFossBuild = project.findProperty("foss")?.toString()?.toBoolean() == true

android {
    namespace = "com.example.annapurna"
    compileSdk = 37
        compileSdkMinor = 1
    defaultConfig {
        applicationId = "io.github.shashanks1011.annapurna"
        minSdk = 24
        targetSdk = 37
        versionCode = 39
        versionName = "3.0.2"
        buildConfigField("boolean", "IS_FOSS_BUILD", "$isFossBuild")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        javaCompileOptions {
            annotationProcessorOptions {
                arguments["room.schemaLocation"] = "$projectDir/schemas"
            }
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // No package suffix in any build type: one stable applicationId so updates install over the existing app and keep its data (see docs/UPDATING.md).
            isDebuggable = true
            // JaCoCo coverage for unit tests; report via the custom
            // testDebugUnitTestCoverage task (uploaded as a CI
            // artifact). No coverage threshold gate yet: establish a
            // baseline first, then ratchet.
            enableUnitTestCoverage = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }

    sourceSets {
        getByName("main") {
            java.directories.add(if (isFossBuild) "src/foss/java" else "src/full/java")
        }
    }

    // Per-ABI release splits plus a universal APK. The universal APK bundles
    // native libraries for every ABI (including ML Kit translation), so it is
    // much larger; the splits let most users download only their ABI.
    splits {
        abi {
            isEnable = !project.hasProperty("disableAbiSplits")
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = true
        }
    }

    lint { disable += listOf("GradleDependency", "NewerVersionAvailable")
        abortOnError = true
        warningsAsErrors = true
        baseline = file("lint-baseline.xml")
    }

    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    tasks.withType<JavaCompile>().configureEach {
        options.isIncremental = true
        options.isFork = true
    }

    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

// Room 2.8.x's room-migration (pulled in by room-testing, used by
// MigrationTestHelper to parse the exported schema JSON) pins
// kotlinx-serialization to 1.8.1 through kotlinx-serialization-bom, but Room's
// bundle serializers (FieldBundle$serializer etc.) were compiled with a 1.9+
// serialization plugin, which no longer generates typeParametersSerializers().
// That method is still abstract in the 1.8.1 GeneratedSerializer interface, so
// parsing a schema at runtime fails with AbstractMethodError. Align every
// configuration (app, unit/instrumented tests, annotation processor) on a
// 1.9+ serialization runtime. resolutionStrategy.force is required here: a
// plain dependency/constraint does not override Room's BOM pin.
configurations.configureEach {
    resolutionStrategy {
        val serializationVersion = libs.versions.kotlinxSerialization.get()
        force(
            "org.jetbrains.kotlinx:kotlinx-serialization-bom:$serializationVersion",
            "org.jetbrains.kotlinx:kotlinx-serialization-core:$serializationVersion",
            "org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:$serializationVersion",
            "org.jetbrains.kotlinx:kotlinx-serialization-json:$serializationVersion",
            "org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:$serializationVersion"
        )
    }
}

dependencies {

    // UI & Layout Libraries
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.core.splashscreen)

    // Installs the Baseline Profile in src/release/generated/baselineProfiles
    // on first run (API 24-32; newer Android versions and Play handle it).
    // See docs/startup-measurement.md.
    implementation(libs.profileinstaller)
    implementation(libs.material)
    implementation(libs.recyclerview)
    implementation(libs.cardview)

    // Lifecycle components
    implementation(libs.lifecycle.livedata)
    implementation(libs.lifecycle.viewmodel)

    // Room Database for local offline storage
    implementation(libs.room.runtime)
    annotationProcessor(libs.room.compiler)

    // Media3 ExoPlayer for video streaming and local video playback
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)

    // Jetpack Compose M3
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.lifecycle.runtime.compose)

    // Optional on-device ML Kit translation and receipt OCR.
    // Excluded automatically when building with -Pfoss=true for F-Droid and IzzyOnDroid.
    if (!isFossBuild) {
        implementation(libs.mlkit.translate)
        implementation(libs.mlkit.language.id)
        implementation(libs.mlkit.text.recognition)
    }

    // Glide for thumbnails and images
    implementation(libs.glide)
    annotationProcessor(libs.glide.compiler)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.espresso.intents)
    androidTestImplementation(libs.uiautomator)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.fastlane.screengrab)
}

tasks.register<JacocoReport>("testDebugUnitTestCoverage") {
    dependsOn("testDebugUnitTest")
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
    val fileFilter = listOf(
        "**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/Manifest*.*",
        "**/*Test*.*", "android/**/*"
    )
    val javaClasses = fileTree(layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")) {
        exclude(fileFilter)
    }
    sourceDirectories.setFrom(files("$projectDir/src/main/java"))
    classDirectories.setFrom(files(javaClasses))
    executionData.setFrom(fileTree(layout.buildDirectory.dir("outputs")) { include("**/*.ec", "**/*.exec") })
}

tasks.register<JacocoCoverageVerification>("testDebugUnitTestCoverageVerification") {
    dependsOn("testDebugUnitTestCoverage")
    val fileFilter = listOf(
        "**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/Manifest*.*",
        "**/*Test*.*", "android/**/*"
    )
    val javaClasses = fileTree(layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")) {
        exclude(fileFilter)
    }
    sourceDirectories.setFrom(files("$projectDir/src/main/java"))
    classDirectories.setFrom(files(javaClasses))
    executionData.setFrom(fileTree(layout.buildDirectory.dir("outputs")) { include("**/*.ec", "**/*.exec") })

    violationRules {
        rule {
            limit {
                minimum = "0.20".toBigDecimal()
            }
        }
    }
}



