package com.dasisiheung.android

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.core.net.toUri
import com.dasisiheung.android.feature.explore.SpaceShareLink

/**
 * Exported entry for shared space links (`dasi-siheung://space/<id>`). Another app may start it inside its own task
 * without FLAG_ACTIVITY_NEW_TASK, so it never shows UI there: it validates the ID and forwards to [MainActivity] in the
 * app's own task, reusing the running instance (onNewIntent) instead of creating a second one in the caller's task.
 *
 * Keeping this off [MainActivity] lets MainActivity stay singleTop: a launcher relaunch then does not close activities
 * the user left open above it (photo picker, camera), which singleTask would.
 */
class ShareLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val spaceId = SpaceShareLink.spaceId(intent?.dataString)
        val forward = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        // Only the validated, canonical link travels on; anything else just opens the app.
        if (spaceId != null) forward.setAction(Intent.ACTION_VIEW).setData(SpaceShareLink.uri(spaceId).toUri())
        startActivity(forward)
        finish()
    }
}
