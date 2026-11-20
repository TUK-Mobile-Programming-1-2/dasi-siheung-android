import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// google-services.json is not in git: without it the app still builds, and push stays off.
if (file("google-services.json").exists()) apply(plugin = libs.plugins.google.services.get().pluginId)

val releaseApplicationId = providers.gradleProperty("dasiApplicationId")
    .getOrElse("com.dasisiheung.android").trim()
require(releaseApplicationId.matches(Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$"))) {
    "dasiApplicationId must be a valid Android applicationId (e.g. com.dasisiheung.android)."
}
val releaseVersionCode = providers.gradleProperty("dasiVersionCode")
    .getOrElse("1").trim().toIntOrNull()?.takeIf { it >= 1 }
    ?: error("dasiVersionCode must be a positive integer.")
val releaseVersionName = providers.gradleProperty("dasiVersionName")
    .getOrElse("0.1.0-dev").trim()
require(releaseVersionName.isNotEmpty() && releaseVersionName.none { it == '\"' || it == '\\' || it.isISOControl() }) {
    "dasiVersionName must be non-empty and free of quotes, backslashes, or control characters."
}

val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}
fun signingValue(propKey: String, envKey: String): String =
    providers.gradleProperty(envKey).orNull?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable(envKey).orNull?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: ""

val uploadStoreFilePath = signingValue("storeFile", "DASI_UPLOAD_STORE_FILE").trim()
val uploadStorePassword = signingValue("storePassword", "DASI_UPLOAD_STORE_PASSWORD")
val uploadKeyAlias = signingValue("keyAlias", "DASI_UPLOAD_KEY_ALIAS").trim()
val uploadKeyPassword = signingValue("keyPassword", "DASI_UPLOAD_KEY_PASSWORD")
val signingValues = listOf(uploadStoreFilePath, uploadStorePassword, uploadKeyAlias, uploadKeyPassword)
val hasAnyUploadSigning = signingValues.any { it.isNotBlank() }
val hasFullUploadSigning = signingValues.all { it.isNotBlank() }
require(!hasAnyUploadSigning || hasFullUploadSigning) {
    "Incomplete release upload signing config: provide all four of storeFile, storePassword, keyAlias, keyPassword (or none for unsigned CI)."
}
val debugSignRelease = providers.gradleProperty("dasi.debugSignRelease").orNull == "true"
require(!(debugSignRelease && hasAnyUploadSigning)) {
    "Do not combine -Pdasi.debugSignRelease=true with production upload signing credentials."
}
val uploadStoreFile = if (hasFullUploadSigning) {
    val f = rootProject.file(uploadStoreFilePath)
    require(f.isFile) { "Upload keystore file does not exist at configured storeFile path." }
    f
} else null

android {
    // Development namespace only; production package name can be supplied via -PdasiApplicationId.
    namespace = "com.dasisiheung.android"
    compileSdk = 37
    defaultConfig {
        applicationId = releaseApplicationId
        minSdk = 26
        targetSdk = 36
        versionCode = releaseVersionCode
        versionName = releaseVersionName
        // Keys live in the gitignored root .env (template: .env.example); empty means the map is not initialised.
        // ponytail: Properties parses plain KEY=value lines; quotes/`export` prefixes in .env are not supported.
        val kakaoKey = rootProject.file(".env").takeIf { it.exists() }
            ?.let { f -> Properties().apply { f.inputStream().use { load(it) } }.getProperty("KAKAO_NATIVE_APP_KEY") }.orEmpty()
        require(kakaoKey.isEmpty() || kakaoKey.matches(Regex("[0-9a-fA-F]{32}"))) {
            "KAKAO_NATIVE_APP_KEY must be empty or a 32-character hexadecimal native app key (plain KEY=value)."
        }
        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoKey\"")
    }
    if (uploadStoreFile != null) {
        signingConfigs {
            create("release") {
                storeFile = uploadStoreFile
                storePassword = uploadStorePassword
                keyAlias = uploadKeyAlias
                keyPassword = uploadKeyPassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
            // Release is unsigned unless upload signing is configured; CI therefore builds it unsigned.
            // Local phone QA only: ./gradlew assembleRelease -Pdasi.debugSignRelease=true installs with the debug key (never distribute).
            if (uploadStoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            } else if (debugSignRelease) {
                signingConfig = signingConfigs.getByName("debug")
            }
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
    implementation(libs.coil.singleton)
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
