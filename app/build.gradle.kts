plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.dasisiheung.android"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.dasisiheung.android"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        // 백엔드 서버(Swagger: <주소>/swagger-ui/index.html). 끝에 /를 붙이지 않는다.
        buildConfigField("String", "API_BASE_URL", "\"https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation(project(":core-ui"))
    implementation(project(":core-data"))
    implementation(project(":feature-common"))
    implementation(project(":feature-explore"))
    implementation(project(":feature-activity"))
    implementation(project(":feature-community"))

    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    debugImplementation(libs.compose.ui.tooling)
}