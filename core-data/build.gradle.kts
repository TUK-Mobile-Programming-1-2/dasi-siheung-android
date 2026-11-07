import java.net.URI

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// Validate supplied configuration without echoing a potentially credential-bearing value.
// Defaults to the Cloudtype backend; -PdasiApiBaseUrl overrides it.
val releaseApiBaseUrl = providers.gradleProperty("dasiApiBaseUrl")
    .getOrElse("https://port-0-dasi-siheung-backend-mvi7gzqc5a140e65.sel3.cloudtype.app/")
// Debug defaults to the emulator host; -PdasiDebugApiBaseUrl=<https base URL ending in /> points a device build at a real server.
val debugApiBaseUrl = providers.gradleProperty("dasiDebugApiBaseUrl").getOrElse("http://10.0.2.2:8080/")
require(debugApiBaseUrl.endsWith("/") && debugApiBaseUrl.none { it == '\"' || it == '\\' || it.isISOControl() }) {
    "dasiDebugApiBaseUrl must end in / and contain no quotes, backslashes or control characters."
}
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
        debug { buildConfigField("String", "API_BASE_URL", "\"$debugApiBaseUrl\"") }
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

// DemoAccountsTest scans these sources, so a change in them must rerun the tests instead of skipping them as up to date.
tasks.matching { it.name == "testDebugUnitTest" }.configureEach {
    inputs.files(rootProject.fileTree(rootDir) {
        rootDir.listFiles().orEmpty().filter { File(it, "src/main").isDirectory }.forEach { module ->
            include("${module.name}/src/main/**/*.kt", "${module.name}/src/main/**/*.java", "${module.name}/src/main/**/*.xml")
            include("${module.name}/src/release/**/*.kt", "${module.name}/src/release/**/*.java", "${module.name}/src/release/**/*.xml")
        }
    }).withPropertyName("releaseSourcesScannedByDemoAccountsTest").withPathSensitivity(PathSensitivity.RELATIVE)
}
