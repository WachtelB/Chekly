package com.nordix.chekly.sync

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
import com.nordix.chekly.MainActivity
import com.nordix.chekly.R
import com.nordix.chekly.core.R as CoreR
import com.nordix.chekly.data.model.sync.ReceiptBudgetCheck

private const val SYNC_CHANNEL_ID = "receipt_sync_budget"
private const val SYNC_NOTIFICATION_ID = 1

internal fun showReceiptSyncNotification(context: Context, workId: String, budget: ReceiptBudgetCheck) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return

    val manager = NotificationManagerCompat.from(context)
    if (!manager.areNotificationsEnabled()) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        manager.createNotificationChannel(NotificationChannel(
            SYNC_CHANNEL_ID,
            context.getString(R.string.receipt_sync_notification_channel),
            NotificationManager.IMPORTANCE_DEFAULT
        ))
    }

    val title = if (budget.excessRub > 0) R.string.receipt_sync_budget_exceeded_title else CoreR.string.receipt_sync_done
    val limit = budget.limitRub
    val body = when {
        budget.excessRub > 0 -> context.getString(CoreR.string.receipt_sync_budget_exceeded, budget.excessRub)
        limit == null -> context.getString(CoreR.string.receipt_sync_budget_no_limit, budget.spentRub)
        else -> context.getString(CoreR.string.receipt_sync_budget_summary, budget.spentRub, limit)
    }
    val openApp = PendingIntent.getActivity(
        context, SYNC_NOTIFICATION_ID, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )
    val notification = NotificationCompat.Builder(context, SYNC_CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_sync_notification)
        .setContentTitle(context.getString(title))
        .setContentText(body)
        .setContentIntent(openApp)
        .setAutoCancel(true)
        .setOnlyAlertOnce(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .build()

    try {
        manager.notify(workId, SYNC_NOTIFICATION_ID, notification)
    } catch (_: SecurityException) {
        return
    }
}
