package com.dasisiheung.android

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import java.util.concurrent.atomic.AtomicReference

/**
 * Non-exported entry for taps on notifications this app posted. Only this app's PendingIntents can start it, so its
 * target is trusted; it hands the target to [MainActivity] in memory, never as extras. The exported launcher therefore
 * reads no navigation from its own intent: a legacy FCM notification the system drew (raw data extras) just opens the app.
 */
class NotificationTapActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) NotificationTapInbox.post(NotificationTap.parse(intent?.dataString))
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    companion object {
        /** Content intent for a posted notification; a null [tap] only opens the app. */
        internal fun pendingIntent(context: Context, tap: NotificationTap?): PendingIntent {
            val intent = Intent(context, NotificationTapActivity::class.java).setData(tap?.let { Uri.parse(it.uri()) })
            return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
    }
}

/** Latest trusted tap, waiting for [MainActivity] to take it. Same process as the tap entry, so nothing is persisted here. */
internal object NotificationTapInbox {
    private val tap = AtomicReference<NotificationTap?>(null)
    fun post(value: NotificationTap?) { if (value != null) tap.set(value) }
    fun take(): NotificationTap? = tap.getAndSet(null)
}
