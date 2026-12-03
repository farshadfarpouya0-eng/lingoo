plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.lingorain.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lingorain.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 4
        versionName = "1.0.3"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.capacitorjs:core:7.4.3")
    // Capacitor exposes AppCompatActivity as the BridgeActivity superclass.
    implementation("androidx.appcompat:appcompat:1.7.0")
}
