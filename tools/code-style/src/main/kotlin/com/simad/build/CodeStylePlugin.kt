package com.simad.build

import com.diffplug.gradle.spotless.SpotlessExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension

class CodeStylePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        project.pluginManager.apply("com.diffplug.spotless")
        val versions = project.extensions
            .getByType(
                VersionCatalogsExtension::class.java,
            ).named("libs")
        val ktlintVersion = versions.findVersion("ktlint").orElseThrow().requiredVersion
        val ruleSets = listOf("com.simad.build:code-style:1")
        val rules = mapOf("ktlint_standard_no-unused-imports" to "enabled")
        project.extensions.configure(SpotlessExtension::class.java) { spotless ->
            spotless.isEnforceCheck = false
            spotless.kotlin { kotlin ->
                kotlin.target(
                    "app/src/**/*.kt",
                    "benchmark/src/**/*.kt",
                    "tools/code-style/src/**/*.kt",
                )
                kotlin.ktlint(ktlintVersion).editorConfigOverride(rules).customRuleSets(ruleSets)
            }
            spotless.kotlinGradle { kotlin ->
                kotlin.target(
                    "*.gradle.kts",
                    "app/*.gradle.kts",
                    "benchmark/*.gradle.kts",
                    "tools/code-style/*.gradle.kts",
                )
                kotlin.ktlint(ktlintVersion).editorConfigOverride(rules).customRuleSets(ruleSets)
            }
        }
    }
}
