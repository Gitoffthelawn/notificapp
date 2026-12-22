import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.spotless)
    alias(libs.plugins.detekt)
    alias(libs.plugins.aboutlibraries)
    id("architecture-check")
}

// App version, kept in `version.properties` at the repo root (bumped by scripts/release.sh).
val versionProperties =
    Properties().apply {
        rootProject.file("version.properties").inputStream().use { load(it) }
    }
val appVersionCode = versionProperties.getProperty("versionCode").toInt()
val appVersionName: String = versionProperties.getProperty("versionName")

// Release signing credentials, in priority order:
//   1. A gitignored `keystore.properties` file at the repo root (local release builds).
//   2. UPLOAD_STORE_FILE / UPLOAD_STORE_PASSWORD / UPLOAD_KEY_ALIAS / UPLOAD_KEY_PASSWORD env vars (CI).
//   3. Neither present: releaseSigningConfig is null and the release build type is left unsigned,
//      so `assembleRelease` still configures and runs for contributors without the keystore.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties =
    Properties().apply {
        if (keystorePropertiesFile.exists()) {
            keystorePropertiesFile.inputStream().use { load(it) }
        }
    }

fun envOrProperty(
    propertyKey: String,
    envKey: String,
): String? =
    (keystoreProperties.getProperty(propertyKey) ?: System.getenv(envKey))
        // CI passes unset secrets as empty strings; treat them as absent so the build stays unsigned.
        ?.takeIf { it.isNotBlank() }

val uploadStoreFile = envOrProperty("storeFile", "UPLOAD_STORE_FILE")
val uploadStorePassword = envOrProperty("storePassword", "UPLOAD_STORE_PASSWORD")
val uploadKeyAlias = envOrProperty("keyAlias", "UPLOAD_KEY_ALIAS")
val uploadKeyPassword = envOrProperty("keyPassword", "UPLOAD_KEY_PASSWORD")

val hasReleaseSigningCredentials =
    uploadStoreFile != null &&
        uploadStorePassword != null &&
        uploadKeyAlias != null &&
        uploadKeyPassword != null

// Open-source licenses: the generated JSON must be byte-identical across builds (F-Droid reproducible
// builds), so it carries no timestamp and the plugin never touches the network.
aboutLibraries {
    offlineMode = true
    collect {
        fetchRemoteLicense = false
        fetchRemoteFunding = false
    }
    export {
        excludeFields.addAll("generated")
        prettyPrint = true
    }
}

android {
    namespace = "dev.gaferneira.notificapp"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.gaferneira.notificapp"
        minSdk = 26
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasReleaseSigningCredentials) {
            create("release") {
                storeFile = file(uploadStoreFile!!)
                storePassword = uploadStorePassword
                keyAlias = uploadKeyAlias
                keyPassword = uploadKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Keeps META-INF/version-control-info.textproto out of the APK (reproducible builds).
            vcsInfo.include = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Only signed when release credentials are available (keystore.properties or CI env
            // vars) — otherwise this stays unsigned so assembleRelease still configures locally.
            if (hasReleaseSigningCredentials) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Reproducible builds (F-Droid verifies its build against the upstream-signed APK):
    // no Google-encrypted dependency metadata in the signing block, no git info in the APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // Reproducible builds: package native libraries exactly as the AARs ship them. AGP only
        // strips them when an NDK is installed, which differs between machines (F-Droid has none).
        jniLibs {
            keepDebugSymbols += "**/*.so"
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.useJUnitPlatform()
            // E2eMapTest reads these sources, so a change there must rerun the unit tests.
            it.inputs
                .dir("src/androidTest/kotlin/dev/gaferneira/notificapp/e2e")
                .withPropertyName("e2eSources")
                .withPathSensitivity(PathSensitivity.RELATIVE)
        }
        // Compose preview screenshot tests via AGP test suites (the standalone
        // com.android.compose.screenshot plugin is no longer maintained). Experimental.
        screenshotTests.create("screenshotTest") {
            engineVersion = "0.0.1-alpha17"
            targetVariants.add("debug")

            dependencies {
                implementation(libs.androidx.compose.ui.tooling)
                implementation("com.android.tools.screenshot:screenshot-validation-api:0.0.1-alpha17")
            }
        }
    }

    sourceSets {
        getByName("androidTest") {
            // Exported Room schemas, so MigrationTestHelper can validate migrations against them.
            assets.srcDirs("$projectDir/schemas")
        }
        getByName("test") {
            // Makes app/src/main/assets/rules/*.json (starter rule templates) visible on the JVM
            // unit test classpath, same trick app/src/test/resources already relies on.
            resources.srcDirs("$projectDir/src/main/assets")
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-opt-in=androidx.compose.foundation.style.ExperimentalFoundationStyleApi")
    }
}

dependencies {
    // Core AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.activity.compose)

    // Compose BOM - Use platform to get consistent versions
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.bundles.compose)

    // Navigation
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)

    // Open-source licenses screen
    implementation(libs.aboutlibraries.core)

    // Accompanist
    implementation(libs.accompanist.permissions)

    // Lifecycle
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Hilt DI
    implementation(libs.bundles.hilt)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Room Database
    implementation(libs.bundles.room)
    ksp(libs.room.compiler)
    // SQLCipher for encrypted database (DATA-02)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite)

    // WorkManager - webhook delivery retry/queue (Phase 4 PR2), first use of WorkManager in the app
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // DataStore
    implementation(libs.bundles.datastore)

    // Serialization
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.collections.immutable)

    // Coroutines
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Logging
    implementation(libs.timber)

    // Image Loading
    implementation(libs.bundles.coil)

    // Network - plain OkHttp Call for the webhook test-payload egress (no Retrofit; URLs are
    // fully user-entered/dynamic)
    implementation(libs.okhttp)
    // Debug-only HTTP logging (gated on BuildConfig.DEBUG in NetworkModule; stripped by R8 in release)
    implementation(libs.okhttp.logging.interceptor)

    // Linear-time regex engine for user-written patterns (ADR 016)
    implementation(libs.re2j)

    // Debug/Preview
    debugImplementation(libs.bundles.compose.debug)

    // Testing
    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.bundles.test.runtime)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.okhttp.mockwebserver)

    // Android Testing
    androidTestImplementation(libs.bundles.android.test)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.kotest.assertions.core)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.androidx.work.testing)
    kspAndroidTest(libs.hilt.compiler)
}

// Spotless configuration
spotless {
    kotlin {
        target("src/**/*.kt")
        ktlint("1.5.0")
            .editorConfigOverride(
                mapOf(
                    "indent_size" to "4",
                    "continuation_indent_size" to "4",
                    "insert_final_newline" to "true",
                    "trim_trailing_whitespace" to "true",
                    "ktlint_function_naming_ignore_when_annotated_with" to "Composable",
                ),
            )
    }

    kotlinGradle {
        target("*.gradle.kts")
        ktlint("1.5.0")
    }

    format("xml") {
        target("src/**/*.xml")
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// Detekt configuration
detekt {
    buildUponDefaultConfig = true
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    baseline = file("$rootDir/config/detekt/baseline.xml")
    source.setFrom("src/main/kotlin", "src/test/kotlin", "src/androidTest/kotlin")
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    reports {
        html.required.set(true)
        txt.required.set(false)
        xml.required.set(false)
        sarif.required.set(false)
    }
}
