import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import dev.detekt.gradle.Detekt
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jlleitschuh.gradle.ktlint.reporter.ReporterType
import org.jlleitschuh.gradle.ktlint.tasks.BaseKtLintCheckTask

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
    `maven-publish`
}

group = "dev.kdroid"
version = "0.2.0"

// The Android target needs an installed SDK (compileSdk 37). Anyone without one can build every
// other target with -Pkolhalashon.android=false instead of editing this file, which is also how
// JitPack builds this repo.
val androidTargetEnabled = providers.gradleProperty("kolhalashon.android").orNull?.toBoolean() ?: true

if (androidTargetEnabled) {
    apply(plugin = "com.android.kotlin.multiplatform.library")
}

kotlin {
    explicitApi()

    if (androidTargetEnabled) {
        // Applying the plugin conditionally costs the generated `android { }` accessor, so the
        // target it registers is reached by name instead. Same object, same DSL.
        val androidTarget = (this as ExtensionAware).extensions
            .getByName("android") as KotlinMultiplatformAndroidLibraryTarget
        androidTarget.namespace = "dev.kdroid.kolhalashon"
        androidTarget.compileSdk = 37
        androidTarget.minSdk = 26
        androidTarget.compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    js {
        browser()
        nodejs()
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.ktor.client.core)
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.datetime)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.kotlinx.serialization.json)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }

        jvmMain.dependencies {
            implementation(libs.ktor.client.okhttp)
        }

        jsMain.dependencies {
            implementation(libs.ktor.client.js)
        }

        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
        }

        if (androidTargetEnabled) {
            named("androidMain").dependencies {
                implementation(libs.ktor.client.okhttp)
            }
        }
    }
}

// Fixtures live as .json so they stay byte-faithful captures that a reviewer can diff against a
// real response. Kotlin/JS and Kotlin/Wasm have no common way to read a resource file, so the
// same bytes are lifted into a generated source file that every target can see.
val generateFixtures by tasks.registering {
    val fixtureDir = layout.projectDirectory.dir("fixtures")
    val outputDir = layout.buildDirectory.dir("generated/fixtures/kotlin")
    inputs.dir(fixtureDir).withPropertyName("fixtures")
    outputs.dir(outputDir).withPropertyName("generatedSources")
    doLast {
        val files = fixtureDir.asFile.listFiles().orEmpty()
            .filter { it.isFile && it.extension in setOf("json", "html") }
            .sortedBy { it.name }
        val target = outputDir.get().asFile.resolve("dev/kdroid/kolhalashon/Fixtures.kt")
        target.parentFile.mkdirs()
        val entries = files.joinToString("\n") { file ->
            val name = file.nameWithoutExtension.replaceFirstChar { it.lowercase() }
            val escaped = file.readText(Charsets.UTF_8)
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("$", "\${'$'}")
                .replace("\r\n", "\\n")
                .replace("\n", "\\n")
            "    val $name: String = \"$escaped\""
        }
        target.writeText(
            buildString {
                appendLine("// Generated from fixtures/*.json by the generateFixtures Gradle task. Do not edit.")
                appendLine("package dev.kdroid.kolhalashon")
                appendLine()
                appendLine("internal object Fixtures {")
                appendLine(entries)
                appendLine("}")
            },
            Charsets.UTF_8,
        )
    }
}

kotlin.sourceSets.commonTest {
    kotlin.srcDir(generateFixtures)
}

// Browser test runs need a real Chrome that CI does not reliably have. The same commonTest suite
// runs headlessly on jvmTest and jsNodeTest, so nothing goes unverified.
tasks.matching { it.name == "jsBrowserTest" || it.name == "wasmJsBrowserTest" }.configureEach {
    enabled = false
}

detekt {
    toolVersion = libs.versions.detekt.get()
    parallel = true
    buildUponDefaultConfig = false
    disableDefaultRuleSets = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    source.setFrom("src/commonMain/kotlin", "src/commonTest/kotlin", "src/jvmTest/kotlin")
}

ktlint {
    version.set(libs.versions.ktlint.cli.get())
    android.set(false)
    outputToConsole.set(true)
    ignoreFailures.set(false)
    reporters {
        reporter(ReporterType.PLAIN)
        reporter(ReporterType.CHECKSTYLE)
    }
    filter {
        exclude { element ->
            val path = element.file.path.replace('\\', '/')
            path.contains("/generated/") || path.contains("/build/")
        }
    }
}

dependencies {
    detektPlugins(libs.detekt.compose.rules)
    ktlintRuleset(libs.ktlint.compose.rules)
}

tasks.withType<Detekt>().configureEach {
    jvmTarget.set("17")
    exclude("**/build/**")
    exclude("**/generated/**")
}

tasks.withType<BaseKtLintCheckTask>().configureEach {
    exclude { it.file.absolutePath.replace('\\', '/').contains("/generated/") }
}

publishing {
    publications.withType<MavenPublication>().configureEach {
        pom {
            name.set("kolhalashon")
            description.set(
                "Kotlin Multiplatform client for the public Kol Halashon (kolhalashon.com) content API.",
            )
            url.set("https://github.com/kdroidFilter/kolhalashon-kmp")
            inceptionYear.set("2026")
            licenses {
                license {
                    name.set("MIT License")
                    url.set("https://opensource.org/licenses/MIT")
                    distribution.set("repo")
                }
            }
            developers {
                developer {
                    id.set("kdroidFilter")
                    name.set("kdroidFilter")
                    url.set("https://github.com/kdroidFilter")
                }
            }
            scm {
                url.set("https://github.com/kdroidFilter/kolhalashon-kmp")
                connection.set("scm:git:https://github.com/kdroidFilter/kolhalashon-kmp.git")
                developerConnection.set("scm:git:ssh://git@github.com/kdroidFilter/kolhalashon-kmp.git")
            }
        }
    }

    repositories {
        maven {
            name = "GitHubPackages"
            url = uri("https://maven.pkg.github.com/kdroidFilter/kolhalashon-kmp")
            credentials {
                username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
                password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
            }
        }
    }
}
