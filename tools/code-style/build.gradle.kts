plugins {
    `java-gradle-plugin`
    alias(libs.plugins.kotlin.jvm)
}

group = "com.simad.build"
version = "1"

gradlePlugin {
    plugins {
        create("codeStyle") {
            id = "global-search.code-style"
            implementationClass = "com.simad.build.CodeStylePlugin"
        }
    }
}

dependencies {
    implementation(libs.spotless.plugin.gradle)
    compileOnly(libs.ktlint.cli.ruleset.core)
    compileOnly(libs.ktlint.rule.engine.core)
}
