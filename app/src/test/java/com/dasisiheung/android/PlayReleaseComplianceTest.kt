package com.dasisiheung.android

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Verifies Google Play Store release configuration invariants in app source files and resources.
 */
class PlayReleaseComplianceTest {
    private fun repoRoot(): File = if (File("settings.gradle.kts").isFile) File(".") else File("..")

    @Test
    fun manifestRemovesAdvertisingIdsAndDisablesBackupAndBroadMediaPermissions() {
        val manifest = File(repoRoot(), "app/src/main/AndroidManifest.xml").readText()

        assertTrue(manifest.contains("""android:allowBackup="false""""))
        assertTrue(manifest.contains("""android:label="@string/app_name""""))

        // Advertising ID permissions added by Firebase Analytics must be explicitly stripped
        assertTrue(manifest.contains("""com.google.android.gms.permission.AD_ID" tools:node="remove""""))
        assertTrue(manifest.contains("""android.permission.ACCESS_ADSERVICES_AD_ID" tools:node="remove""""))
        assertTrue(manifest.contains("""android.permission.ACCESS_ADSERVICES_ATTRIBUTION" tools:node="remove""""))
        assertTrue(manifest.contains("""google_analytics_adid_collection_enabled" android:value="false""""))
        assertTrue(manifest.contains("""google_analytics_default_allow_ad_personalization_signals" android:value="false""""))

        // Broad media/storage permissions are banned; Photo Picker / SAF must be used instead
        val forbidden = listOf(
            "READ_MEDIA_IMAGES",
            "READ_MEDIA_VIDEO",
            "READ_EXTERNAL_STORAGE",
            "WRITE_EXTERNAL_STORAGE",
            "MANAGE_EXTERNAL_STORAGE",
        )
        for (perm in forbidden) {
            assertFalse("Unexpected broad permission $perm", manifest.contains(perm))
        }
    }

    @Test
    fun adaptiveLauncherIconsUseBrandedAssetsWithoutObsoleteV26Duplicates() {
        val res = File(repoRoot(), "app/src/main/res")
        assertFalse(File(res, "mipmap-anydpi-v26").exists())

        val launcher = File(res, "mipmap-anydpi/ic_launcher.xml").readText()
        val round = File(res, "mipmap-anydpi/ic_launcher_round.xml").readText()
        for (xml in listOf(launcher, round)) {
            assertTrue(xml.contains("@color/ic_launcher_background"))
            assertTrue(xml.contains("@mipmap/ic_launcher_foreground"))
            assertTrue(xml.contains("<monochrome android:drawable=\"@mipmap/ic_launcher_foreground\""))
        }

        // minSdk >= 26 uses adaptive XML icons exclusively; legacy square PNG fallbacks trigger Lint warnings.
        assertTrue(File(res, "mipmap-xxxhdpi/ic_launcher_foreground.png").isFile)
        for (density in listOf("mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi")) {
            assertFalse(File(res, "mipmap-$density/ic_launcher.png").exists())
            assertFalse(File(res, "mipmap-$density/ic_launcher_round.png").exists())
        }
    }

    @Test
    fun releaseProguardRulesCoverKakaoMapAndSerialization() {
        val rules = File(repoRoot(), "app/proguard-rules.pro").readText()
        assertTrue(rules.contains("com.kakao.vectormap.**"))
        assertTrue(rules.contains("kotlinx.serialization.KSerializer"))
        assertTrue(rules.contains("**\$\$serializer"))
    }
}
