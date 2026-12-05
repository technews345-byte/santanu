package com.priceraahi.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.priceraahi.app.MainActivity
import com.priceraahi.app.R

class Notifier(private val context: Context) {
    companion object {
        const val CHANNEL_ALERTS = "price_alerts"
        const val CHANNEL_QUIET = "price_alerts_quiet"
        const val CHANNEL_BUBBLE = "floating_assistant"
        const val EXTRA_PRODUCT_ID = "product_id"
    }

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ALERTS, "Price alerts", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Target price reached, price drops, back in stock"
        })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_QUIET, "Price alerts during quiet hours", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Alerts that arrive during your quiet hours, delivered silently"
        })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_BUBBLE, "Floating assistant", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Shown while the floating price bubble is on"
        })
    }

    fun priceAlert(productId: Long, title: String, text: String, quiet: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val open = PendingIntent.getActivity(context, productId.toInt(),
            Intent(context, MainActivity::class.java).putExtra(EXTRA_PRODUCT_ID, productId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, if (quiet) CHANNEL_QUIET else CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_price)
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
            .setSilent(quiet)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(("alert$productId$title").hashCode(), n) }
    }
}
