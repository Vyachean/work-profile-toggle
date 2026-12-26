import org.gradle.api.GradleException

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.android.compose.screenshot")
}

android {
    namespace = "io.github.vyachean.workprofiletoggle"
    compileSdk = 36

    experimentalProperties["android.experimental.enableScreenshotTest"] = true

    defaultConfig {
        applicationId = "io.github.vyachean.workprofiletoggle"
        minSdk = 28
        targetSdk = 36
        versionCode = 10
        versionName = "0.5.0"
    }

    packaging {
        resources.excludes += setOf("**/*.kotlin_builtins", "DebugProbesKt.bin")
    }

    androidResources {
        // Keep in sync with res/values-* and res/xml/locales_config.xml.
        localeFilters += listOf(
            "en", "ar", "bn", "de", "es", "fr", "hi", "in", "it",
            "ja", "ko", "pt-rBR", "ru", "tr", "vi", "zh-rCN",
        )
    }

    dependenciesInfo {
        includeInApk = false
    }

    buildFeatures {
        aidl = true
        buildConfig = true
        compose = true
    }

    signingConfigs {
        getByName("debug") {
            val ciDebugKeystorePath = providers.gradleProperty("ciDebugKeystorePath")
            if (ciDebugKeystorePath.isPresent) {
                storeFile = file(ciDebugKeystorePath.get())
                storePassword = "android"
                keyAlias = "AndroidDebugKey"
                keyPassword = "android"
            }
        }

        create("release") {
            val releaseKeystorePath = providers.gradleProperty("releaseKeystorePath")
            if (releaseKeystorePath.isPresent) {
                storeFile = file(releaseKeystorePath.get())
                storePassword = requiredGradleProperty("releaseKeystorePassword")
                keyAlias = requiredGradleProperty("releaseKeyAlias")
                keyPassword = requiredGradleProperty("releaseKeyPassword")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (providers.gradleProperty("releaseKeystorePath").isPresent) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.ui:ui:1.11.4")
    implementation("androidx.compose.ui:ui-tooling-preview:1.11.4")

    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    debugImplementation("androidx.compose.ui:ui-tooling:1.11.4")

    testImplementation("junit:junit:4.13.2")

    screenshotTestImplementation("com.android.tools.screenshot:screenshot-validation-api:0.0.1-alpha15")
    screenshotTestImplementation("androidx.compose.ui:ui-tooling:1.11.4")
}

fun requiredGradleProperty(name: String): String {
    return providers.gradleProperty(name).orNull
        ?: throw GradleException("Gradle property '$name' is required for release signing.")
}
