plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.dasisiheung.android.core.data"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(libs.datastore.preferences)
}