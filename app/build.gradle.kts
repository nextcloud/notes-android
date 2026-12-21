/*
 * Nextcloud Notes - Android Client
 *
 * SPDX-FileCopyrightText: 2026 Alper Ozturk <alper.ozturk@nextcloud.com>
 * SPDX-FileCopyrightText: 2015-2024 Nextcloud GmbH and Nextcloud contributors
 * SPDX-FileCopyrightText: 2015-2024 Stefan Niedermann <info@niedermann.it>
 * SPDX-FileCopyrightText: 2020 Hui-Ouyang16 <11710106@mail.sustech.edu.cn>
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
@file:Suppress("MagicNumber")

plugins {
    id("com.android.application")
    id("com.google.devtools.ksp")
}

val conscryptFlavors = listOf("generic", "dev", "qa")

android {
    namespace = "it.niedermann.owncloud.notes"
    compileSdk = 37

    defaultConfig {
        applicationId = "it.niedermann.owncloud.notes"
        minSdk = 28
        targetSdk = 36
        versionCode = 350200009
        versionName = "35.20.0 Alpha 09"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        javaCompileOptions {
            annotationProcessorOptions {
                arguments(mapOf("room.schemaLocation" to "$projectDir/schemas"))
            }
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            enableUnitTestCoverage = true
            enableAndroidTestCoverage = true
        }
    }

    testCoverage.jacocoVersion = "0.8.13"

    flavorDimensions += "version"

    productFlavors {
        create("generic") {
            dimension = "version"
        }
        create("gplay") {
            dimension = "version"
        }
        create("dev") {
            dimension = "version"
            applicationIdSuffix = ".dev"
        }

        create("qa") {
            applicationIdSuffix = ".qa"
            dimension = "version"
            versionCode = 11
            versionName = "1"
        }
    }

    sourceSets {
        conscryptFlavors.forEach { flavor ->
            named(flavor) {
                kotlin.directories += "src/conscrypt/kotlin"
            }
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.jvmArgs(
                    "--add-opens=java.base/java.lang=ALL-UNNAMED",
                    "--add-opens=java.base/java.util=ALL-UNNAMED",
                    "--add-opens=java.base/java.io=ALL-UNNAMED",
                    "--add-opens=java.base/java.net=ALL-UNNAMED",
                    "--add-opens=java.base/java.security=ALL-UNNAMED",
                    "--add-opens=java.base/java.text=ALL-UNNAMED",
                    "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                    "--add-opens=java.desktop/java.awt.font=ALL-UNNAMED",
                    "--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
                )
            }
        }
    }

    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        resources {
            excludes += "META-INF/LICENSE*"
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST*"
            pickFirsts += "MANIFEST.MF" // workaround for duplicated manifest on some dependencies
        }
    }
    lint {
        abortOnError = false
        disable += "MissingTranslation"
    }
}

kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.commons.httpclient) {
        exclude(group = "commons-logging", module = "commons-logging")
    }
    implementation(libs.jackrabbit.webdav)

    implementation(libs.nextcloud.android.library) {
        exclude(group = "org.ogce", module = "xpp3")
    }

    implementation(libs.nextcloud.android.common.ui)
    implementation(libs.nextcloud.android.common.core)

    conscryptFlavors.forEach { add("${it}Implementation", libs.conscrypt.android) }

    implementation(libs.nextcloud.single.sign.on)

    implementation(libs.niedermann.android.commons.shared.preferences)
    implementation(libs.niedermann.android.commons.reactive.livedata)
    implementation(libs.niedermann.android.commons.util)
    implementation(libs.niedermann.nextcloud.commons.sso.glide)
    implementation(libs.niedermann.nextcloud.commons.exception)
    implementation(libs.niedermann.nextcloud.commons.markdown) {
        exclude(group = "org.jetbrains", module = "annotations-java5")
    }

    // Glide
    implementation(libs.glide.core)
    ksp(libs.glide.ksp)
    implementation(libs.androidsvg)

    // Android X
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.recyclerviewSelection)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.work.runtime)
    implementation(libs.material)

    // Vanitech
    implementation(libs.emoji.google)

    // Database
    implementation(libs.androidx.room.runtime)
    annotationProcessor(libs.androidx.room.compiler)
    annotationProcessor(libs.kotlin.metadata.jvm)

    // Retrofit
    implementation(libs.retrofit)

    // Gson
    implementation(libs.gson)

    // ReactiveX
    implementation(libs.rxjava)
    implementation(libs.rxandroid)

    // Testing
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.arch.core.testing)
    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.robolectric)
}

configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "com.github.nextcloud.android-common") {
            useVersion(libs.versions.nextcloudAndroidCommon.get())
        }
    }
}

// Run the compiler as a separate process
tasks.withType<JavaCompile>().configureEach {
    options.isFork = true

    // Enable Incremental Compilation
    options.isIncremental = true
}

tasks.withType<Test>().configureEach {
    // Run tests in parallel
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).takeIf { it > 0 } ?: 1
}
