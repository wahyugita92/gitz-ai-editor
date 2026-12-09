plugins {
    id("com.android.application")
}

android {
    namespace = "com.gitz.crashdetective"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gitz.crashdetective"
        minSdk = 27
        targetSdk = 28
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
