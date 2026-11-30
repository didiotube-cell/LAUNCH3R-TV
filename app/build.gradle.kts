plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "br.com.tvlauncher"
    compileSdk = 34

    defaultConfig {
        applicationId = "br.com.tvlauncher"
        minSdk = 23
        targetSdk = 34
        versionCode = 10
        versionName = "2.6"
    }

    // chave fixa: assim cada APK novo instala por cima do anterior, sem desinstalar
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("launcher.jks")
            storePassword = "launcher123"
            keyAlias = "launcher"
            keyPassword = "launcher123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
