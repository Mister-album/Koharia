import com.android.build.api.variant.FilterConfiguration
import koharia.gradle.Config
import koharia.gradle.getBuildTime
import koharia.gradle.getLatestCommitCount
import koharia.gradle.getLatestCommitSha
import koharia.gradle.tasks.ReplaceShortcutsPlaceholderTask
import java.util.Properties

plugins {
    alias(kohariax.plugins.android.application)
    alias(kohariax.plugins.compose)
    alias(kohariax.plugins.spotless)

    alias(libs.plugins.aboutLibraries)
    alias(libs.plugins.kotlin.serialization)
}

if (Config.includeTelemetry) {
    pluginManager.apply {
        apply(libs.plugins.google.services.get().pluginId)
        apply(libs.plugins.firebase.crashlytics.get().pluginId)
    }
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
val hasReleaseKeystore = keystorePropertiesFile.exists().also { exists ->
    if (exists) {
        keystorePropertiesFile.inputStream().use(keystoreProperties::load)
    }
}

val devReadOnlyValidation = providers.gradleProperty("devReadOnlyValidation")
    .map(String::toBoolean)
    .getOrElse(false)

val useEInkDeviceFixture = providers.gradleProperty("einkDeviceFixture")
    .map(String::toBoolean)
    .getOrElse(false)
val useDeviceTestFixture = providers.gradleProperty("deviceTestFixture")
    .map(String::toBoolean)
    .getOrElse(false)
val useMinifiedDeviceTestFixture = providers.gradleProperty("minifiedDeviceTestFixture")
    .map(String::toBoolean)
    .getOrElse(false)
val collectBaselineProfileFixture = providers.gradleProperty("baselineProfileFixture")
    .map(String::toBoolean)
    .getOrElse(false)
check(!collectBaselineProfileFixture || (useDeviceTestFixture && !useEInkDeviceFixture)) {
    "Baseline profile collection requires -PdeviceTestFixture=true."
}
check(!useMinifiedDeviceTestFixture || (useDeviceTestFixture && !useEInkDeviceFixture)) {
    "Minified device tests require -PdeviceTestFixture=true and cannot target the E-Ink fixture."
}
val optimizeResamplingBenchmark = providers.gradleProperty("resamplingBenchmarkOptimized")
    .map(String::toBoolean)
    .getOrElse(false)
check(!optimizeResamplingBenchmark || useDeviceTestFixture) {
    "Resampling benchmark optimization requires -PdeviceTestFixture=true."
}

tasks.matching { it.name.startsWith("connected") && it.name.endsWith("AndroidTest") }.configureEach {
    inputs.property("isolatedDeviceFixture", useDeviceTestFixture || useEInkDeviceFixture)
    doFirst {
        check(inputs.properties["isolatedDeviceFixture"] == true) {
            "Device tests must use -PdeviceTestFixture=true (or -PeinkDeviceFixture=true). " +
                "Refusing to test against the manually used app package."
        }
    }
}

fun requireKeystoreProperty(name: String): String {
    return keystoreProperties.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: error("Missing `$name` in ${keystorePropertiesFile.name}")
}

android {
    namespace = "eu.kanade.tachiyomi"
    if (useMinifiedDeviceTestFixture) testBuildType = "minifiedFixture"

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                val releaseStoreFile = rootProject.file(requireKeystoreProperty("storeFile"))
                check(releaseStoreFile.exists()) {
                    "Release keystore not found at `${releaseStoreFile.path}`"
                }

                storeFile = releaseStoreFile
                storePassword = requireKeystoreProperty("storePassword")
                keyAlias = requireKeystoreProperty("keyAlias")
                keyPassword = requireKeystoreProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "app.koharia"
        manifestPlaceholders["kohariaAppLabel"] = "@string/app_name"

        versionCode = 15
        versionName = "0.7.5"

        buildConfigField("String", "COMMIT_COUNT", "\"${getLatestCommitCount()}\"")
        buildConfigField("String", "COMMIT_SHA", "\"${getLatestCommitSha()}\"")
        buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLatestCommitTime = false)}\"")
        buildConfigField("boolean", "TELEMETRY_INCLUDED", "${Config.includeTelemetry}")
        buildConfigField("boolean", "UPDATER_ENABLED", "${Config.enableUpdater}")
        buildConfigField("boolean", "LANRARAGI_DIAGNOSTICS", "false")
        buildConfigField("boolean", "DEV_READ_ONLY_VALIDATION", "false")

        testInstrumentationRunner = "koharia.testing.KohariaDeviceTestRunner"
        if (optimizeResamplingBenchmark) {
            externalNativeBuild {
                ndkBuild {
                    arguments += "KOHARIA_RESAMPLING_OPTIMIZED=1"
                }
            }
        }
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            all {
                it.systemProperty(
                    "koharia.networkTests",
                    (project.findProperty("kohariaNetworkTests") as? String) ?: "false",
                )
            }
        }
    }

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/cpp/pdf/Android.mk")
        }
    }

    buildTypes {
        val debug = getByName("debug") {
            buildConfigField("boolean", "LANRARAGI_DIAGNOSTICS", "true")
            buildConfigField("boolean", "DEV_READ_ONLY_VALIDATION", "$devReadOnlyValidation")
            if (!useDeviceTestFixture && !useEInkDeviceFixture) {
                externalNativeBuild {
                    ndkBuild {
                        arguments += "KOHARIA_RESAMPLING_OPTIMIZED=1"
                    }
                }
            }
            applicationIdSuffix = when {
                useEInkDeviceFixture -> ".dev.einkfixture"
                useDeviceTestFixture -> ".dev.devicefixture"
                else -> ".dev"
            }
            if (useEInkDeviceFixture || useDeviceTestFixture) {
                manifestPlaceholders["kohariaAppLabel"] =
                    if (useEInkDeviceFixture) "Koharia E-Ink Tests" else "Koharia Auto Tests"
            }
            versionNameSuffix = "-${getLatestCommitCount()}" + if (devReadOnlyValidation) "-readonly" else ""
            isPseudoLocalesEnabled = true
        }
        val release = getByName("release") {
            isMinifyEnabled = Config.enableCodeShrink
            isShrinkResources = Config.enableCodeShrink
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }

            proguardFiles("proguard-android-optimize.txt", "proguard-rules.pro")

            buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLatestCommitTime = true)}\"")
        }

        val commonMatchingFallbacks = listOf(release.name)

        if (useMinifiedDeviceTestFixture) {
            create("minifiedFixture") {
                initWith(release)
                applicationIdSuffix = ".dev.devicefixture"
                manifestPlaceholders["kohariaAppLabel"] = "Koharia Auto Tests"
                signingConfig = debug.signingConfig
                isDebuggable = false
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles("proguard-device-fixture.pro")
                matchingFallbacks.addAll(commonMatchingFallbacks)
            }
        }

        create("foss") {
            initWith(release)

            applicationIdSuffix = ".foss"
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }

            matchingFallbacks.addAll(commonMatchingFallbacks)
        }
        create("preview") {
            initWith(release)

            applicationIdSuffix = ".debug"

            versionNameSuffix = debug.versionNameSuffix
            signingConfig = debug.signingConfig

            matchingFallbacks.addAll(commonMatchingFallbacks)

            buildConfigField("String", "BUILD_TIME", "\"${getBuildTime(useLatestCommitTime = false)}\"")
        }
        create("benchmark") {
            initWith(release)

            isDebuggable = false
            isProfileable = true
            versionNameSuffix = "-benchmark"
            applicationIdSuffix = ".benchmark"
            if (useDeviceTestFixture) {
                applicationIdSuffix = ".dev.devicefixture"
                manifestPlaceholders["kohariaAppLabel"] = "Koharia Auto Tests"
            }
            if (collectBaselineProfileFixture) {
                // Source profiles need original symbols; timing runs keep release shrinking.
                isMinifyEnabled = false
                isShrinkResources = false
            }

            signingConfig = debug.signingConfig

            matchingFallbacks.addAll(commonMatchingFallbacks)
        }
    }

    sourceSets {
        getByName("preview").res.directories.add("src/debug/res")
        getByName("benchmark").res.directories.add("src/debug/res")
        if (useMinifiedDeviceTestFixture) {
            getByName("minifiedFixture") {
                kotlin.directories.add("src/debug/java")
                res.directories.add("src/debug/res")
                manifest.srcFile("src/debug/AndroidManifest.xml")
            }
        }
    }

    splits {
        abi {
            isEnable = true
            isUniversalApk = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
        }
    }

    packaging {
        jniLibs {
            keepDebugSymbols += listOf(
                "libandroidx.graphics.path",
                "libarchive-jni",
                "libconscrypt_jni",
                "libsqlite3x",
            )
                .map { "**/$it.so" }
        }
        resources {
            excludes += setOf(
                "kotlin-tooling-metadata.json",
                "LICENSE.txt",
                "META-INF/**/*.properties",
                "META-INF/**/LICENSE.txt",
                "META-INF/*.properties",
                "META-INF/*.version",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/NOTICE",
                "META-INF/README.md",
            )
        }
    }

    dependenciesInfo {
        includeInApk = Config.includeDependencyInfo
        includeInBundle = Config.includeDependencyInfo
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        aidl = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
            "-opt-in=coil3.annotation.ExperimentalCoilApi",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.FlowPreview",
            "-opt-in=kotlinx.coroutines.InternalCoroutinesApi",
            "-opt-in=kotlinx.serialization.ExperimentalSerializationApi",
            "-Xannotation-default-target=param-property",
        )
    }
}

dependencies {
    implementation(libs.pdfium.core)
    implementation(libs.smbj)
    implementation(libs.smb.rpc)
    implementation(projects.i18n)
    implementation(projects.core.archive)
    implementation(projects.core.common)
    implementation(projects.coreMetadata)
    implementation(projects.sourceApi)
    implementation(projects.data)
    implementation(projects.domain)
    implementation(projects.presentationCore)
    implementation(projects.presentationWidget)
    implementation(projects.telemetry)

    // Compose
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation("androidx.compose.material:material")
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.materialIcons)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.animationGraphics)
    debugImplementation(libs.androidx.compose.uiTooling)
    implementation(libs.androidx.compose.uiToolingPreview)
    implementation(libs.androidx.compose.uiUtil)

    implementation(libs.androidx.interpolator)

    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)

    implementation(libs.androidx.sqlite.bundled)

    implementation(libs.kotlin.reflect)
    implementation(libs.kotlinx.collections.immutable)

    implementation(libs.bundles.kotlinx.coroutines)
    implementation(libs.readium.shared)
    implementation(libs.readium.streamer)
    implementation(libs.readium.navigator)

    implementation(libs.sqldelight.async)

    // AndroidX libraries
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.appCompat)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.constraintLayout)
    implementation(libs.androidx.core)
    implementation(libs.androidx.fragment.compose)
    implementation(libs.androidx.coreSplashScreen)
    implementation(libs.androidx.recyclerView)
    implementation(libs.androidx.viewPager)
    implementation(libs.androidx.profileInstaller)
    implementation(libs.androidx.media)

    implementation(libs.bundles.androidx.lifecycle)

    // Job scheduling
    implementation(libs.androidx.work)

    // RxJava
    implementation(libs.rxJava)

    // Networking
    implementation(libs.bundles.okhttp)
    implementation(libs.okio)
    implementation(libs.conscrypt) // TLS 1.3 support for Android < 10

    // Data serialization (JSON, protobuf, xml)
    implementation(libs.bundles.serialization)

    // HTML parser
    implementation(libs.jsoup)

    // Disk
    implementation(libs.diskLruCache)
    implementation(libs.unifile)

    // Preferences
    implementation(libs.androidx.preference)

    // Dependency injection
    implementation(libs.injekt)

    // Image loading
    implementation(libs.bundles.coil)
    implementation(projects.readerImageView)
    implementation(projects.core.imageDecoder)

    // UI libraries
    implementation(libs.material)
    implementation(libs.flexibleAdapter)
    implementation(libs.directionalViewPager) {
        exclude(group = "androidx.viewpager", module = "viewpager")
    }
    implementation(projects.pageflip)
    implementation(libs.composeRichEditor)
    implementation(libs.aboutLibraries.compose)
    implementation(libs.bundles.voyager)
    implementation(libs.composeMaterialMotion)
    implementation(libs.swipe)
    implementation(libs.composeWebview)
    implementation(libs.composeGrid)
    implementation(libs.reorderable)
    implementation(libs.bundles.markdown)
    implementation(libs.materialKolor)

    // Logging
    implementation(libs.logcat)

    // Shizuku
    implementation(libs.bundles.shizuku)

    // String similarity
    implementation(libs.stringSimilarity)

    // Tests
    testImplementation(libs.bundles.test)
    testImplementation(libs.kxml)
    testRuntimeOnly(libs.junit.platform.launcher)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.compose.uiTestJunit4)
    debugImplementation(libs.androidx.compose.uiTestManifest)
    if (useMinifiedDeviceTestFixture) {
        add("minifiedFixtureImplementation", libs.androidx.compose.uiTestManifest)
    }

    // For detecting memory leaks; see https://square.github.io/leakcanary/
    // debugImplementation(libs.leakCanary.android)
    implementation(libs.leakCanary.plumber)

    testImplementation(libs.kotlinx.coroutines.test)
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val versionName = output.versionName.orNull ?: "0.0.0"
            val abiSuffix = output.filters
                .find { it.filterType == FilterConfiguration.FilterType.ABI }
                ?.identifier
                ?.let { "-$it" }
                ?: ""

            output.outputFileName.set("${rootProject.name}-v$versionName-${variant.name}$abiSuffix.apk")
        }

        val resSource = variant.sources.res ?: return@onVariants

        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val replaceShortcutsPlaceholderTask = tasks.register<ReplaceShortcutsPlaceholderTask>(
            "replace${variantName}ShortcutPlaceholder",
        ) {
            applicationId.set(variant.applicationId)
            shortcutsFile.set(projectDir.resolve("src/main/shortcuts.xml"))
        }
        resSource.addGeneratedSourceDirectory(replaceShortcutsPlaceholderTask) { it.outputDir }
    }

    onVariants(selector().withFlavor("default" to "standard")) {
        // Only excluding in standard flavor because this breaks
        // Layout Inspector's Compose tree
        it.packaging.resources.excludes.add("META-INF/*.version")
    }
}

composeCompiler {
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose_stability_config.conf"))
}
