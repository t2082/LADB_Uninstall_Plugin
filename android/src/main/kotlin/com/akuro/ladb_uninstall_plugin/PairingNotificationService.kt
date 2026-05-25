package com.akuro.ladb_uninstall_plugin

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.util.Log
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class PairingNotificationService : Service() {
    companion object {
        const val ACTION_START = "com.akuro.ladb_uninstall_plugin.action.START_PAIRING_NOTIFICATION"
        private const val ACTION_PAIR = "com.akuro.ladb_uninstall_plugin.action.PAIR_FROM_NOTIFICATION"
        private const val ACTION_STOP = "com.akuro.ladb_uninstall_plugin.action.STOP_PAIRING_NOTIFICATION"
        private const val CHANNEL_ID = "adb_pairing"
        private const val FLUTTER_SHARED_PREFS = "FlutterSharedPreferences"
        private const val FLUTTER_LOCALE_KEY = "flutter.app_locale_code"
        private const val KEY_PAIRING_CODE = "pairing_code"
        private const val NOTIFICATION_ID = 7302
        private const val REQUEST_CONTENT = 1
        private const val REQUEST_PAIR = 2
        private const val REQUEST_STOP = 4
        private const val TAG = "PairingNotification"
    }

    private val executor: ExecutorService = Executors.newSingleThreadExecutor()

    private lateinit var adbTcpClient: AdbTcpClient
    private lateinit var notificationManager: NotificationManager

    @Volatile
    private var isPairing = false

    override fun onCreate() {
        super.onCreate()
        adbTcpClient = AdbTcpClient(applicationContext)
        notificationManager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        when (intent?.action) {
            ACTION_PAIR -> pairFromNotification(intent)
            ACTION_STOP -> {
                notificationManager.cancel(NOTIFICATION_ID)
                stopSelf()
            }
            else -> {
                showNotification(
                    title = localizedString(R.string.pairing_notification_start_title),
                    text = localizedString(R.string.pairing_notification_start_text),
                    includeReplyAction = true,
                )
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun pairFromNotification(intent: Intent) {
        if (isPairing) {
            return
        }

        val pairingCode = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(KEY_PAIRING_CODE)
            ?.toString()
            ?.trim()
            .orEmpty()

        if (pairingCode.length != 6 || pairingCode.any { !it.isDigit() }) {
            showNotification(
                title = localizedString(R.string.pairing_notification_invalid_title),
                text = localizedString(R.string.pairing_notification_invalid_text),
                includeReplyAction = true,
            )
            return
        }

        isPairing = true
        showNotification(
            title = localizedString(R.string.pairing_notification_progress_title),
            text = localizedString(R.string.pairing_notification_progress_text),
            ongoing = true,
        )

        executor.execute {
            val result = adbTcpClient.pairDevice(pairingCode)
            isPairing = false

            if (result.success) {
                showNotification(
                    title = localizedString(R.string.pairing_notification_success_title),
                    text = result.message,
                    autoCancel = true,
                )
                stopSelf()
            } else {
                showNotification(
                    title = localizedString(R.string.pairing_notification_failure_title),
                    text = result.message,
                    includeReplyAction = true,
                )
            }
        }
    }

    private fun showNotification(
        title: String,
        text: String,
        ongoing: Boolean = false,
        autoCancel: Boolean = false,
        includeReplyAction: Boolean = false,
    ) {
        if (!canPostNotifications()) {
            stopSelf()
            return
        }

        val notification = buildNotification(
            title = title,
            text = text,
            ongoing = ongoing,
            autoCancel = autoCancel,
            includeReplyAction = includeReplyAction,
        )

        try {
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (error: SecurityException) {
            Log.w(TAG, "Notification permission is not granted", error)
            stopSelf()
        }
    }

    private fun buildNotification(
        title: String,
        text: String,
        ongoing: Boolean,
        autoCancel: Boolean,
        includeReplyAction: Boolean,
    ): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setSmallIcon(R.drawable.ic_adb_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(contentPendingIntent())
            .setOngoing(ongoing)
            .setAutoCancel(autoCancel)
            .setOnlyAlertOnce(true)
            .setColor(Color.rgb(15, 118, 110))
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            builder.setPriority(Notification.PRIORITY_DEFAULT)
        }

        if (includeReplyAction) {
            builder.addAction(replyAction())
        }

        builder.addAction(
            serviceAction(
                ACTION_STOP,
                REQUEST_STOP,
                localizedString(R.string.pairing_notification_close_action),
            ),
        )

        return builder.build()
    }

    private fun replyAction(): Notification.Action {
        val replyLabel = localizedString(R.string.pairing_notification_reply_action)
        val remoteInput = RemoteInput.Builder(KEY_PAIRING_CODE)
            .setLabel(replyLabel)
            .build()
        val pendingIntent = PendingIntent.getService(
            this,
            REQUEST_PAIR,
            Intent(this, PairingNotificationService::class.java).apply {
                action = ACTION_PAIR
            },
            mutablePendingIntentFlags(),
        )

        return Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_send),
            replyLabel,
            pendingIntent,
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(false)
            .build()
    }

    private fun serviceAction(
        action: String,
        requestCode: Int,
        title: String,
    ): Notification.Action {
        val pendingIntent = PendingIntent.getService(
            this,
            requestCode,
            Intent(this, PairingNotificationService::class.java).apply {
                this.action = action
            },
            immutablePendingIntentFlags(),
        )

        return Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_manage),
            title,
            pendingIntent,
        ).build()
    }

    private fun contentPendingIntent(): PendingIntent {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(Intent.ACTION_MAIN).setPackage(packageName)

        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        return PendingIntent.getActivity(
            this,
            REQUEST_CONTENT,
            intent,
            immutablePendingIntentFlags(),
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }

        val channel = NotificationChannel(
            CHANNEL_ID,
            localizedString(R.string.pairing_notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = localizedString(R.string.pairing_notification_channel_description)
        }

        notificationManager.createNotificationChannel(channel)
    }

    private fun localizedString(resId: Int): String {
        return localizedContext().getString(resId)
    }

    private fun localizedContext(): Context {
        val localeCode = getSharedPreferences(FLUTTER_SHARED_PREFS, Context.MODE_PRIVATE)
            .getString(FLUTTER_LOCALE_KEY, null)
            ?.takeIf { it == "en" || it == "vi" }
            ?: return this

        val configuration = Configuration(resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(localeCode))
        return createConfigurationContext(configuration)
    }

    private fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun mutablePendingIntentFlags(): Int {
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            flags = flags or PendingIntent.FLAG_MUTABLE
        }
        return flags
    }

    private fun immutablePendingIntentFlags(): Int {
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags = flags or PendingIntent.FLAG_IMMUTABLE
        }
        return flags
    }
}
