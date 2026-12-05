// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    base
    id("global-search.code-style")
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    id("com.google.dagger.hilt.android") version "2.60.1" apply false
}

tasks.named("check") {
    dependsOn(
        "spotlessApply",
        ":app:lintRelease",
        ":app:testDebugUnitTest",
        ":benchmark:assembleBenchmarkRelease",
    )
}
