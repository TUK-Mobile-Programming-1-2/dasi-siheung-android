import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// google-services.json is not in git: without it the app still builds, and push stays off.
if (file("google-services.json").exists()) apply(plugin = libs.plugins.google.services.get().pluginId)

android {
    // Development namespace only; not a confirmed Play application identity.
    namespace = "com.dasisiheung.android"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.dasisiheung.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0-dev"
        // Keys live in the gitignored root .env (template: .env.example); empty means the map is not initialised.
        // ponytail: Properties parses plain KEY=value lines; quotes/`export` prefixes in .env are not supported.
        val kakaoKey = rootProject.file(".env").takeIf { it.exists() }
            ?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("KAKAO_NATIVE_APP_KEY") }.orEmpty()
        require(kakaoKey.isEmpty() || kakaoKey.matches(Regex("[0-9a-fA-F]{32}"))) {
            "KAKAO_NATIVE_APP_KEY must be empty or a 32-character hexadecimal native app key (plain KEY=value)."
        }
        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoKey\"")
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            // Release is unsigned unless production signing is configured elsewhere; CI therefore builds it unsigned.
            // Local phone QA only: ./gradlew assembleRelease -Pdasi.debugSignRelease=true installs with the debug key (never distribute).
            if (providers.gradleProperty("dasi.debugSignRelease").orNull == "true") signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
}

dependencies {
    implementation(project(":core-ui"))
    implementation(project(":core-data"))
    implementation(project(":feature-auth"))
    implementation(project(":feature-common"))
    implementation(project(":feature-provider"))
    implementation(project(":feature-activity"))
    implementation(project(":feature-community"))
    implementation(project(":feature-explore"))
    debugImplementation(platform(libs.compose.bom))
    debugImplementation(libs.compose.material3) // ServerCheckActivity
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.hilt.android)
    implementation(libs.kakao.map)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.kotlinx.serialization.json) // DasiApi의 VoidResult(JsonElement)를 app에서 호출하려면 필요
    implementation(libs.firebase.analytics)
    // Firebase Measurement still brings guava 31.1-android, which has published advisories; 33.7.2-android is the first fix of all three.
    constraints { implementation("com.google.guava:guava:33.7.2-android") { because("GHSA-xxph-c9ww-hj94 and related advisories") } }
    ksp(libs.hilt.compiler)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
}
