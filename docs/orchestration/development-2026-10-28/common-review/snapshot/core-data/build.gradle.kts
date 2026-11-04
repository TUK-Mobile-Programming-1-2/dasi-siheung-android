import java.net.URI

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// Validate supplied configuration without echoing a potentially credential-bearing value.
// The placeholder preserves local builds until a production origin is confirmed.
val releaseApiBaseUrl = providers.gradleProperty("dasiApiBaseUrl").getOrElse("https://api.invalid/")
val releaseApiUri = runCatching { URI(releaseApiBaseUrl) }.getOrNull()
require(releaseApiUri != null && releaseApiUri.scheme == "https" &&
    !releaseApiUri.host.isNullOrBlank() && releaseApiUri.rawUserInfo == null &&
    releaseApiUri.rawQuery == null && releaseApiUri.rawFragment == null &&
    releaseApiBaseUrl.endsWith("/") && releaseApiBaseUrl.none { it == '\"' || it == '\\' || it.isISOControl() }) {
    "dasiApiBaseUrl must be an HTTPS base URL ending in /, without credentials, query or fragment."
}

android {
    namespace = "com.dasisiheung.android.core.data"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    buildFeatures { buildConfig = true }
    buildTypes {
        // Emulator reaches the host machine's local backend at 10.0.2.2.
        debug { buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8080/\"") }
        // ponytail: production URL is not confirmed (Cloudtype returned 404); pass -PdasiApiBaseUrl=... once it is.
        release { buildConfigField("String", "API_BASE_URL", "\"$releaseApiBaseUrl\"") }
    }
}

dependencies {
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
