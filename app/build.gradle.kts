// Switch on the plugins this module needs
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
     
     // Package name, must match the folder names of the Kotlin files
    namespace = "com.example.lecturenotes"

    // Build against Android API 37, minor version 1
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // Unique id of the app on the phone
        applicationId = "com.example.lecturenotes"

        // Oldest Android version allowed (Android 8)
        minSdk = 26

        // Android version the app is tested against
        targetSdk = 37

        // Version of this app
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        // Turn on Jetpack Compose
        compose = true
    }
}

dependencies {
    // The BOM picks matching versions for all Compose libraries
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons)

    // Lets MainActivity show Compose screens
    implementation(libs.androidx.activity.compose)

    // Moving between screens
    implementation(libs.androidx.navigation.compose)

    // Gives viewModel() inside Compose
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Room database; KSP runs the compiler that writes the database code
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Camera
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)

    // Background cleanup job
    implementation(libs.androidx.work.runtime)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.room.testing)
}
