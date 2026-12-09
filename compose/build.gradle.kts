@file:OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)

import com.vanniktech.maven.publish.SonatypeHost
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.androidLibrary)
    alias(libs.plugins.vanniktech.mavenPublish)
}

group = "io.github.abappi19"
version = "2.0.0-SNAPSHOT"

kotlin {
    explicitApi()
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation { enabled.set(true) }
    jvm()
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs { browser() }
    androidTarget {
        publishLibraryVariants("release")
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }
    iosX64()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":library"))
            implementation(compose.runtime)
            implementation(libs.androidx.lifecycle.runtime.compose)
        }
        // Compose UI tests run on the desktop JVM, where they need no emulator.
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(compose.uiTest)
            implementation(compose.foundation)
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing) // Dispatchers.Main on desktop
        }
    }
}

android {
    namespace = "io.github.abappi19.kmpquery.compose"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig { minSdk = libs.versions.android.minSdk.get().toInt() }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

mavenPublishing {
    publishToMavenCentral(SonatypeHost.CENTRAL_PORTAL)

    signAllPublications()

    coordinates(group.toString(), "kmp-query-compose", version.toString())

    pom {
        name = "KMP Query Compose"
        description = "Jetpack Compose and Compose Multiplatform bindings for KMP Query: rememberQuery and rememberMutation."
        inceptionYear = "2025"
        url = "https://github.com/abappi19/kmp-query/"
        licenses {
            license {
                name = "The Apache License, Version 2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                distribution = "https://www.apache.org/licenses/LICENSE-2.0.txt"
            }
        }
        developers {
            developer {
                id = "abappi19"
                name = "Muhammad Bappi"
                url = "https://github.com/abappi19"
            }
        }
        scm {
            url = "https://github.com/abappi19/kmp-query/"
            connection = "scm:git:git://github.com/abappi19/kmp-query.git"
            developerConnection = "scm:git:ssh://git@github.com/abappi19/kmp-query.git"
        }
    }
}
