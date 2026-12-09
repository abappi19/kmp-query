plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.mavenPublish)
}

group = "io.github.abappi19"
version = providers.gradleProperty("releaseVersion").getOrElse("2.0.0-SNAPSHOT") // the release workflow passes the tag

kotlin {
    explicitApi()
    compilerOptions { optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi") } // test virtual-time APIs
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation {}

    jvm()
    @OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            testTask { useKarma { useChromeHeadless() } }
        }
    }
    android {
        namespace = "io.github.abappi19.kmpquery"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }
    iosX64()
    iosArm64()
    iosSimulatorArm64()
    linuxX64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json) // KSerializer is in the public API
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

mavenPublishing {
    publishToMavenCentral()

    signAllPublications()

    coordinates(group.toString(), "kmp-query", version.toString())

    pom {
        name = "KMP Query"
        description = "A powerful data fetching and caching library for Kotlin Multiplatform, built for speed, simplicity, and reliability."
        //The missing query & caching solution for Kotlin Multiplatform. Fetch, cache, and persist data seamlessly across platforms.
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
