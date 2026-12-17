plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.baselineprofile)
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

abstract class GenerateShortcutResources : DefaultTask() {
    @get:Input
    abstract val applicationId: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val file = outputDirectory.file("xml/shortcuts.xml").get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            <shortcuts xmlns:android="http://schemas.android.com/apk/res/android">
                <shortcut android:shortcutId="search" android:shortcutShortLabel="@string/search_shortcut" android:icon="@mipmap/ic_launcher">
                    <intent android:action="android.search.action.GLOBAL_SEARCH" android:targetPackage="${applicationId.get()}" android:targetClass="com.simad.global_search.SearchActivity" />
                </shortcut>
            </shortcuts>
            """.trimIndent(),
        )
    }
}

val releaseVersion = providers
    .fileContents(rootProject.layout.projectDirectory.file("version.txt"))
    .asText
    .get()
    .trim()
require(releaseVersion.matches(Regex("(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)"))) {
    "version.txt must contain a stable SemVer."
}
val releaseVersionCode = providers
    .fileContents(rootProject.layout.projectDirectory.file("version-code.txt"))
    .asText
    .get()
    .trim()
val androidVersionCode = requireNotNull(releaseVersionCode.toIntOrNull()) {
    "version-code.txt must contain an integer from 1 to 2100000000."
}
require(
    androidVersionCode in 1..2_100_000_000 &&
        androidVersionCode.toString() == releaseVersionCode,
) {
    "version-code.txt must contain an integer from 1 to 2100000000."
}

val nightlyVersion = providers.gradleProperty("nightlyVersion").orNull
val nightlyVersionCode = providers.gradleProperty("nightlyVersionCode").orNull
require((nightlyVersion == null) == (nightlyVersionCode == null)) {
    "Set both nightlyVersion and nightlyVersionCode for a Nightly build."
}
val nightlyCode = nightlyVersionCode?.toIntOrNull()
if (nightlyVersion != null) {
    require(
        nightlyVersion.matches(
            Regex(Regex.escape(releaseVersion) + "-nightly\\.[0-9]{8}\\+[a-f0-9]{7}"),
        ),
    ) {
        "nightlyVersion must use the format <stable version>-nightly.YYYYMMDD+shortSHA."
    }
    require(
        nightlyCode != null && nightlyCode > androidVersionCode && nightlyCode <= 2_100_000_000 &&
            nightlyCode.toString() == nightlyVersionCode,
    ) {
        "nightlyVersionCode must be greater than version-code.txt and at most 2100000000."
    }
}

val licenseAssetsDir = layout.buildDirectory
    .dir("generated/assets/appLicense")
    .get()
    .asFile
val prepareLicenseAssets by tasks.registering(Sync::class) {
    from(rootProject.layout.projectDirectory.file("LICENSE"))
    into(licenseAssetsDir)
}

val reviewApplicationId = providers.gradleProperty("reviewApplicationId").orNull
val reviewAppName = providers.gradleProperty("reviewAppName").orNull
require((reviewApplicationId == null) == (reviewAppName == null)) {
    "Set both reviewApplicationId and reviewAppName for a review build."
}
require(
    reviewApplicationId == null ||
        reviewApplicationId.matches(Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")),
) {
    "reviewApplicationId must be a valid Android application ID."
}
require(reviewAppName == null || reviewAppName.isNotBlank()) { "reviewAppName must not be blank." }
val baseApplicationId = reviewApplicationId ?: "com.simad.global_search"

android {
    sourceSets.named("main") {
        assets.srcDir(licenseAssetsDir)
    }

    namespace = "com.simad.global_search"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        manifestPlaceholders["launcherLabel"] = "@string/launcher_name"
        applicationId = baseApplicationId
        if (reviewAppName != null) manifestPlaceholders["launcherLabel"] = reviewAppName
        minSdk = 26
        targetSdk = 37
        versionCode = nightlyCode ?: androidVersionCode
        versionName = nightlyVersion ?: releaseVersion

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testBuildType = providers.gradleProperty("testBuildType").getOrElse("debug")
    require(
        testBuildType in
            setOf(
                "debug",
                "uiTest",
            ),
    ) {
        "Use -PtestBuildType=uiTest for minified Compose tests; :benchmark tests the optimized release externally."
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            if (reviewAppName != null) {
                manifestPlaceholders["launcherLabel"] = "$reviewAppName Debug"
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        create("uiTest") {
            initWith(getByName("release"))
            applicationIdSuffix = ".test"
            if (reviewAppName != null) manifestPlaceholders["launcherLabel"] = "$reviewAppName Test"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            proguardFiles("compose-test-rules.pro")
            testProguardFile("instrumentation-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    androidResources {
        localeFilters += listOf("en", "ru")
    }
}

androidComponents {
    onVariants { variant ->
        val generateShortcuts = tasks.register<GenerateShortcutResources>(
            "generate${variant.name.replaceFirstChar(Char::uppercase)}Shortcuts",
        ) {
            applicationId.set(variant.applicationId)
        }
        variant.sources.res?.addGeneratedSourceDirectory(
            generateShortcuts,
            GenerateShortcutResources::outputDirectory,
        )
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(libs.navigation3.runtime)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":benchmark"))
    implementation(composeBom)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp.core)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(composeBom)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    add("uiTestImplementation", libs.androidx.compose.ui.test.manifest)
}

tasks.named("preBuild") {
    dependsOn(prepareLicenseAssets)
}

baselineProfile {
    automaticGenerationDuringBuild = false
    saveInSrc = true
    mergeIntoMain = false
}
