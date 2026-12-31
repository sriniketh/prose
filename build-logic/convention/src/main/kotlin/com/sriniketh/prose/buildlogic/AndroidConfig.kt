package com.sriniketh.prose.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Project

internal fun Project.configureAndroidCommon(extension: CommonExtension) {
    with(extension) {
        compileSdk = libs.version("compileSdkVersion").toInt()
        compileSdkMinor = libs.version("compileSdkMinorVersion").toInt()

        defaultConfig.apply {
            minSdk = libs.version("minSdkVersion").toInt()
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }

        buildTypes.getByName("debug") {
            enableAndroidTestCoverage = true
        }

        buildTypes.getByName("release") {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }

        lint.apply {
            abortOnError = true
            warningsAsErrors = true
            disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
            file("lint-baseline.xml").takeIf { it.exists() }?.let { baseline = it }
        }
    }
}
