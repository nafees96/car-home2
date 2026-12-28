plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nafees.carhome"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.nafees.carhome"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    // A fixed key is committed on purpose so every build can be installed over the previous one.
    signingConfigs {
        create("fixed") {
            storeFile = file("carhome.jks")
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
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("org.osmdroid:osmdroid-android:6.1.18")
}
