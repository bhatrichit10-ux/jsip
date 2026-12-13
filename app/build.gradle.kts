plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keyPass: String? = System.getenv("KEY_PASS")
val hasKey = !keyPass.isNullOrEmpty() && file("jiosip.keystore").length() > 0

android {
    namespace = "com.example.jiosip"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.richit.jsip"
        minSdk = 24
        targetSdk = 34
        versionCode = providers.environmentVariable("JSIP_VERSION_CODE").orNull?.toInt() ?: 11
        versionName = providers.environmentVariable("JSIP_VERSION_NAME").orNull ?: "1.0.0-rc1"
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    signingConfigs {
        if (hasKey) {
            create("fixed") {
                storeFile = file("jiosip.keystore")
                storePassword = keyPass
                keyAlias = "jiosip"
                keyPassword = keyPass
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (hasKey) signingConfig = signingConfigs.getByName("fixed")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = if (hasKey) signingConfigs.getByName("fixed") else signingConfigs.getByName("debug")
        }
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
}
