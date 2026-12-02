plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

android {
    namespace = "dev.ehssan.nextlevel"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.ehssan.nextlevel"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    // "full" is the normal app (choose recorder or viewer at setup, like today).
    // "viewerOnly" is a locked-down build for a device that should only ever follow
    // someone else's hours: the recorder choice doesn't exist in its setup screen at
    // all, so there's no way on that device to start recording, by mistake or on purpose.
    flavorDimensions += "mode"
    productFlavors {
        create("full") {
            dimension = "mode"
            buildConfigField("boolean", "VIEWER_ONLY", "false")
        }
        create("viewerOnly") {
            dimension = "mode"
            versionNameSuffix = "-viewer"
            buildConfigField("boolean", "VIEWER_ONLY", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = false
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    implementation(platform("com.google.firebase:firebase-bom:33.1.2"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
}
