plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.example.livewallpaper"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.example.livewallpaper"
        minSdk = 24
        targetSdk = 34
        versionCode = 4
        versionName = "2.2"
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.activity:activity-ktx:1.9.0")
}
