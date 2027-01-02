plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "com.nafees.carhome.radio"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nafees.carhome.radio"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        create("fixed") {
            storeFile = file("../app/carhome.jks")
            storePassword = "carhome123"
            keyAlias = "carhome"
            keyPassword = "carhome123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("androidx.media:media:1.7.0")
}
