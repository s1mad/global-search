plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.baselineprofile)
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

val releaseVersion = providers
    .fileContents(rootProject.layout.projectDirectory.file("version.txt"))
    .asText
    .get()
    .trim()
require(releaseVersion.matches(Regex("[1-9][0-9]*\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)"))) {
    "version.txt must contain a stable SemVer, starting at 1.0.0."
}
val (releaseMajor, releaseMinor, releasePatch) = releaseVersion.split('.').map(String::toInt)
require(releaseMajor <= 2100 && releaseMinor < 1000 && releasePatch < 1000) {
    "Version exceeds the Android versionCode range."
}
val androidVersionCode = (releaseMajor - 1) * 1_000_000 + releaseMinor * 1_000 + releasePatch + 1

val licenseAssetsDir = layout.buildDirectory
    .dir("generated/assets/appLicense")
    .get()
    .asFile
val prepareLicenseAssets by tasks.registering(Sync::class) {
    from(rootProject.layout.projectDirectory.file("LICENSE"))
    into(licenseAssetsDir)
}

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
        applicationId = "com.simad.global_search"
        minSdk = 26
        targetSdk = 37
        versionCode = androidVersionCode
        versionName = releaseVersion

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
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        create("uiTest") {
            initWith(getByName("release"))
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
