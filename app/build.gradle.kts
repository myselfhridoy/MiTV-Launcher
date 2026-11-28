plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.tx3mini.mitvlauncher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.tx3mini.mitvlauncher"
        minSdk = 23
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/mitv-release.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "mitv123456"
            keyAlias = System.getenv("KEY_ALIAS") ?: "mitvkey"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "mitv123456"
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val ksFile = rootProject.file("keystore/mitv-release.jks")
            signingConfig = if (ksFile.exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/*.kotlin_module"
            excludes += "kotlin/**"
            excludes += "DebugProbesKt.bin"
        }
    }
}

dependencies {
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
