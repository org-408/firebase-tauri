import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.org408.tauri.firebase.messaging"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    implementation(project(":tauri-android"))
    implementation("androidx.appcompat:appcompat:1.7.1")
    // GoogleApiAvailability for isAvailable(), as @capacitor-firebase/messaging 9.0.0 names it
    implementation("com.google.android.gms:play-services-base:18.11.1")
    // The same Firebase Android SDK version as @capacitor-firebase/messaging 9.0.0
    implementation("com.google.firebase:firebase-messaging:26.0.3")
}
