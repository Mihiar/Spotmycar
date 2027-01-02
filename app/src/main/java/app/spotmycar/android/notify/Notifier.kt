package app.spotmycar.android.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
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
import app.spotmycar.android.MainActivity
import app.spotmycar.android.R
import app.spotmycar.android.bluetooth.BluetoothLog
import app.spotmycar.android.bluetooth.ParkingCommitReceiver
import app.spotmycar.android.ui.theme.Smc
import androidx.compose.ui.graphics.toArgb

/** Les notifications de l'app : « Place enregistrée » et les alertes de stationnement. */
object Notifier {
    const val EXTRA_OPEN_DETAILS = "app.spotmycar.android.OPEN_DETAILS"
    const val EXTRA_OPEN_GUIDE = "app.spotmycar.android.OPEN_GUIDE"

    private const val CHANNEL_SPOT = "parking_spot"
    private const val CHANNEL_ALERTS = "parking_alerts"
    private const val NOTIFICATION_SAVED = 1001
    private const val NOTIFICATION_ASK = 1002
    private const val NOTIFICATION_TEST = 1003

    const val NOTIFICATION_LOCATING = 1004
    private const val CHANNEL_LOCATING = "parking_locating"

    /** Pendant les quelques secondes de GPS qui suivent la coupure : discrète, sans son. */
    fun locating(context: Context): Notification {
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_LOCATING,
                context.getString(R.string.notification_locating),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        return NotificationCompat.Builder(context, CHANNEL_LOCATING)
            .setSmallIcon(R.drawable.ic_stat_pin)
            .setColor(Smc.Blue.toArgb())
            .setContentTitle(context.getString(R.string.notification_locating))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun canNotify(context: Context): Boolean {
        val permissionOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return permissionOk && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Après un enregistrement automatique : propose d'ajouter le niveau. */
    fun showAutoSaved(context: Context, hasPosition: Boolean) {
        val text = context.getString(
            if (hasPosition) R.string.notification_saved_text else R.string.notification_saved_text_no_gps,
        )
        post(
            context = context,
            channel = CHANNEL_SPOT,
            id = NOTIFICATION_SAVED,
            title = context.getString(R.string.notification_saved_title),
            text = text,
            extra = EXTRA_OPEN_DETAILS,
        )
    }

    /**
     * « Nouvelle place ? » : la voiture a de nouveau coupé le Bluetooth, mais la place
     * enregistrée a un niveau ou une photo. On ne la remplace qu'avec l'accord de l'utilisateur.
     */
    @SuppressLint("MissingPermission")
    fun showAskNewSpot(context: Context) {
        if (!canNotify(context)) return
        ensureChannels(context)
        val text = context.getString(R.string.notification_ask_text)
        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_SPOT)
            .setSmallIcon(R.drawable.ic_stat_pin)
            .setColor(Smc.Blue.toArgb())
            .setContentTitle(context.getString(R.string.notification_ask_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    NOTIFICATION_ASK,
                    openApp,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .addAction(0, context.getString(R.string.notification_ask_new), answer(context, ParkingCommitReceiver.ACTION_ACCEPT_NEW))
            .addAction(0, context.getString(R.string.notification_ask_keep), answer(context, ParkingCommitReceiver.ACTION_KEEP_OLD))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ASK, notification)
        } catch (e: SecurityException) {
            // Autorisation retirée entre-temps : la question reste posée dans l'app.
        }
    }

    /** Mode test : chaque signal Bluetooth reçu s'affiche tout de suite, avec ce que l'app en fait. */
    fun showTestEvent(context: Context, connected: Boolean, deviceName: String?, outcome: BluetoothLog.Outcome) {
        val name = deviceName ?: context.getString(R.string.bt_device_unknown)
        val text = context.getString(
            if (connected) R.string.notification_test_connected else R.string.notification_test_disconnected,
            name,
            context.getString(outcomeText(outcome)),
        )
        post(
            context = context,
            channel = CHANNEL_SPOT,
            id = NOTIFICATION_TEST,
            title = context.getString(R.string.notification_test_title),
            text = text,
            extra = EXTRA_OPEN_DETAILS,
        )
    }

    /** La phrase qui dit ce que l'app a fait d'un signal Bluetooth (notification et Réglages). */
    fun outcomeText(outcome: BluetoothLog.Outcome): Int = when (outcome) {
        BluetoothLog.Outcome.AUTO_OFF -> R.string.bt_outcome_auto_off
        BluetoothLog.Outcome.NO_CAR -> R.string.bt_outcome_no_car
        BluetoothLog.Outcome.OTHER_DEVICE -> R.string.bt_outcome_other
        BluetoothLog.Outcome.WAITING -> R.string.bt_outcome_waiting
        BluetoothLog.Outcome.RECONNECTED -> R.string.bt_outcome_reconnected
    }

    fun cancelAskNewSpot(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ASK)
    }

    private fun answer(context: Context, action: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            Intent(context, ParkingCommitReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Une alerte (fermeture, durée, gratuité) : ouvre le guidage vers la voiture. */
    fun showAlert(context: Context, id: Int, title: String, text: String) {
        post(
            context = context,
            channel = CHANNEL_ALERTS,
            id = id,
            title = title,
            text = text,
            extra = EXTRA_OPEN_GUIDE,
        )
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, channel: String, id: Int, title: String, text: String, extra: String) {
        if (!canNotify(context)) return
        ensureChannels(context)

        val openApp = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(extra, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            id,
            openApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_pin)
            .setColor(Smc.Blue.toArgb())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // Autorisation retirée entre-temps : rien à faire.
        }
    }

    private fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_SPOT) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_SPOT,
                    context.getString(R.string.notification_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
        if (manager.getNotificationChannel(CHANNEL_ALERTS) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALERTS,
                    context.getString(R.string.notification_channel_alerts),
                    NotificationManager.IMPORTANCE_HIGH,
                ),
            )
        }
    }
}
