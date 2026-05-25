package com.akuro.ladb_uninstall_plugin

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.MethodChannel.MethodCallHandler
import io.flutter.plugin.common.MethodChannel.Result
import io.flutter.plugin.common.PluginRegistry
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class AdbPlugin :
    FlutterPlugin,
    MethodCallHandler,
    ActivityAware,
    PluginRegistry.ActivityResultListener {
    private lateinit var channel: MethodChannel
    private lateinit var applicationContext: Context
    private lateinit var adbTcpClient: AdbTcpClient

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val adbExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val packageExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var activity: Activity? = null
    private var activityBinding: ActivityPluginBinding? = null
    private var pendingUninstallResult: Result? = null
    private var pendingUninstallPackageName: String? = null

    companion object {
        private const val TAG = "AdbPlugin"
        private const val CHANNEL_NAME = "adb_plugin"
        private const val APP_ICON_SIZE = 56
        private const val UNKNOWN_VALUE = "-"
        private const val REQUEST_POST_NOTIFICATIONS = 7301
        private const val REQUEST_UNINSTALL_APP = 7302
    }

    override fun onAttachedToEngine(flutterPluginBinding: FlutterPlugin.FlutterPluginBinding) {
        applicationContext = flutterPluginBinding.applicationContext
        adbTcpClient = AdbTcpClient(applicationContext)
        channel = MethodChannel(flutterPluginBinding.binaryMessenger, CHANNEL_NAME)
        channel.setMethodCallHandler(this)
    }

    override fun onMethodCall(call: MethodCall, result: Result) {
        when (call.method) {
            "getPlatformVersion" -> result.success("Android ${Build.VERSION.RELEASE}")
            "getAdbPrerequisiteStatus" -> {
                result.success(
                    mapOf(
                        "developerOptionsEnabled" to isDeveloperOptionsEnabled(),
                        "usbDebuggingEnabled" to isUsbDebuggingEnabled(),
                    ),
                )
            }
            "openDeveloperOptionsSettings" -> result.success(openDeveloperOptionsSettings())
            "openDeviceInfoSettings" -> result.success(openDeviceInfoSettings())
            "getAdbTcpConfig" -> {
                val config = adbTcpClient.getConfig()
                result.success(mapOf("host" to config.host, "port" to config.port))
            }
            "saveAdbTcpConfig" -> saveAdbTcpConfig(call, result)
            "testAdbTcpConnection" -> {
                runAdbTask(
                    result = result,
                    errorCode = "test_adb_connection_failed",
                    errorLog = "testAdbTcpConnection failed",
                    task = { adbTcpClient.testConnection() },
                    mapResult = { mapOf("success" to it.first, "message" to it.second) },
                )
            }
            "pairLocalAdbDevice" -> pairLocalAdbDevice(call, result)
            "startPairingNotificationFlow" -> {
                try {
                    result.success(startPairingNotificationFlow())
                } catch (error: Exception) {
                    Log.e(TAG, "startPairingNotificationFlow failed", error)
                    result.error(
                        "start_pairing_notification_failed",
                        error.toFlutterErrorMessage(),
                        error.toFlutterErrorDetails(),
                    )
                }
            }
            "uninstallAppOverAdb" -> uninstallAppOverAdb(call, result)
            "uninstallApp" -> uninstallApp(call, result)
            "restoreAppOverAdb" -> restoreAppOverAdb(call, result)
            "getInstalledApps" -> {
                val offset = call.argument<Int>("offset") ?: 0
                val limit = call.argument<Int>("limit") ?: 30
                val query = call.argument<String>("query").orEmpty()
                runPackageTask(
                    result = result,
                    errorCode = "get_installed_apps_failed",
                    errorLog = "getInstalledApps failed",
                    task = { getInstalledApps(offset, limit, query) },
                )
            }
            "getAppDetails" -> {
                val packageName = call.argument<String>("packageName")
                if (packageName.isNullOrBlank()) {
                    result.error("invalid_package", "Package name is required.", null)
                } else {
                    runPackageTask(
                        result = result,
                        errorCode = "get_app_details_failed",
                        errorLog = "getAppDetails failed",
                        task = { getAppDetails(packageName) },
                    )
                }
            }
            else -> result.notImplemented()
        }
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        channel.setMethodCallHandler(null)
        adbExecutor.shutdownNow()
        packageExecutor.shutdownNow()
    }

    override fun onAttachedToActivity(binding: ActivityPluginBinding) {
        activity = binding.activity
        activityBinding = binding
        binding.addActivityResultListener(this)
    }

    override fun onDetachedFromActivityForConfigChanges() {
        detachActivity()
    }

    override fun onReattachedToActivityForConfigChanges(binding: ActivityPluginBinding) {
        onAttachedToActivity(binding)
    }

    override fun onDetachedFromActivity() {
        detachActivity()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQUEST_UNINSTALL_APP) {
            return false
        }

        val channelResult = pendingUninstallResult
        val packageName = pendingUninstallPackageName ?: UNKNOWN_VALUE
        val packageRemoved = packageName != UNKNOWN_VALUE && !isPackageInstalled(packageName)
        val uninstallSucceeded = resultCode == Activity.RESULT_OK || packageRemoved
        pendingUninstallResult = null
        pendingUninstallPackageName = null

        channelResult?.success(
            mapOf(
                "success" to uninstallSucceeded,
                "message" to if (uninstallSucceeded) {
                    "Da go cai dat $packageName."
                } else {
                    "Ban da huy go cai dat hoac Android khong cho phep go app nay."
                },
            ),
        )
        return true
    }

    private fun detachActivity() {
        activityBinding?.removeActivityResultListener(this)
        activityBinding = null
        activity = null
    }

    private fun saveAdbTcpConfig(call: MethodCall, result: Result) {
        try {
            val host = call.argument<String>("host")
            val port = call.argument<Int>("port")
            if (host.isNullOrBlank() || port == null || port <= 0) {
                result.error("invalid_adb_config", "Host va port khong hop le.", null)
            } else {
                adbTcpClient.saveConfig(host, port)
                result.success(null)
            }
        } catch (error: Exception) {
            result.error("save_adb_config_failed", error.message, null)
        }
    }

    private fun pairLocalAdbDevice(call: MethodCall, result: Result) {
        val pairingPort = call.argument<Int>("pairingPort")
        val pairingCode = call.argument<String>("pairingCode")
        if (pairingCode.isNullOrBlank()) {
            result.error("invalid_pairing_input", "Pairing code la bat buoc.", null)
            return
        }

        runAdbTask(
            result = result,
            errorCode = "pair_local_adb_failed",
            errorLog = "pairLocalAdbDevice failed",
            task = {
                if (pairingPort != null && pairingPort > 0) {
                    adbTcpClient.pairDevice(pairingPort, pairingCode)
                } else {
                    adbTcpClient.pairDevice(pairingCode)
                }
            },
            mapResult = { mapOf("success" to it.success, "message" to it.message) },
        )
    }

    private fun uninstallAppOverAdb(call: MethodCall, result: Result) {
        val packageName = call.argument<String>("packageName")
        if (packageName.isNullOrBlank()) {
            result.error("invalid_package", "Package name is required.", null)
            return
        }

        runAdbTask(
            result = result,
            errorCode = "uninstall_app_failed",
            errorLog = "uninstallAppOverAdb failed",
            task = { adbTcpClient.uninstallAppForUser0(packageName) },
            mapResult = { mapOf("success" to it.first, "message" to it.second) },
        )
    }

    private fun uninstallApp(call: MethodCall, result: Result) {
        val packageName = call.argument<String>("packageName")
        if (packageName.isNullOrBlank()) {
            result.error("invalid_package", "Package name is required.", null)
        } else {
            startRegularUninstall(packageName, result)
        }
    }

    private fun restoreAppOverAdb(call: MethodCall, result: Result) {
        val packageName = call.argument<String>("packageName")
        if (packageName.isNullOrBlank()) {
            result.error("invalid_package", "Package name is required.", null)
            return
        }

        runAdbTask(
            result = result,
            errorCode = "restore_app_failed",
            errorLog = "restoreAppOverAdb failed",
            task = { adbTcpClient.restoreApp(packageName) },
            mapResult = { mapOf("success" to it.first, "message" to it.second) },
        )
    }

    private fun getInstalledApps(
        offset: Int,
        limit: Int,
        query: String,
    ): Map<String, Any?> {
        val normalizedOffset = offset.coerceAtLeast(0)
        val normalizedLimit = if (limit > 0) limit else 30
        val normalizedQuery = query.trim().lowercase(Locale.getDefault())
        val packages = getInstalledPackagesCompat()
        val apps = packages.map { packageInfo ->
            val appInfo = packageInfo.applicationInfo
            AppListEntry(
                label = getApplicationLabel(appInfo),
                packageName = packageInfo.packageName,
                sourceDirectory = appInfo?.sourceDir ?: UNKNOWN_VALUE,
                isSystemApp = isSystemApp(appInfo),
            )
        }.filter { entry ->
            normalizedQuery.isEmpty() ||
                entry.label.lowercase(Locale.getDefault()).contains(normalizedQuery) ||
                entry.packageName.lowercase(Locale.getDefault()).contains(normalizedQuery)
        }.sortedWith(
            compareBy<AppListEntry> { it.isSystemApp }
                .thenBy { it.label.lowercase(Locale.getDefault()) }
                .thenBy { it.packageName },
        )

        val pageItems = apps.drop(normalizedOffset).take(normalizedLimit)
        return mapOf(
            "items" to pageItems.map { entry ->
                val appInfo = try {
                    getPackageInfoCompat(entry.packageName).applicationInfo
                } catch (_: Exception) {
                    null
                }
                mapOf(
                    "label" to entry.label,
                    "packageName" to entry.packageName,
                    "sourceDirectory" to entry.sourceDirectory,
                    "isSystemApp" to entry.isSystemApp,
                    "iconBytes" to getApplicationIconBytes(appInfo),
                )
            },
            "totalCount" to apps.size,
            "hasMore" to (normalizedOffset + pageItems.size < apps.size),
        )
    }

    private data class AppListEntry(
        val label: String,
        val packageName: String,
        val sourceDirectory: String,
        val isSystemApp: Boolean,
    )

    private fun startRegularUninstall(packageName: String, result: Result) {
        val currentActivity = activity
        if (currentActivity == null) {
            result.error("activity_missing", "Android activity is not attached.", null)
            return
        }
        if (pendingUninstallResult != null) {
            result.error("uninstall_in_progress", "Dang co lenh go cai dat khac dang chay.", null)
            return
        }

        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName")).apply {
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }

        try {
            pendingUninstallResult = result
            pendingUninstallPackageName = packageName
            currentActivity.startActivityForResult(intent, REQUEST_UNINSTALL_APP)
        } catch (error: ActivityNotFoundException) {
            pendingUninstallResult = null
            pendingUninstallPackageName = null
            result.error(
                "uninstall_activity_missing",
                "Thiet bi khong co trinh go cai dat Android.",
                error.toFlutterErrorDetails(),
            )
        } catch (error: Exception) {
            pendingUninstallResult = null
            pendingUninstallPackageName = null
            result.error(
                "uninstall_activity_failed",
                error.toFlutterErrorMessage(),
                error.toFlutterErrorDetails(),
            )
        }
    }

    private fun getAppDetails(packageName: String): Map<String, Any?> {
        val packageInfo = getPackageInfoCompat(packageName)
        val appInfo = packageInfo.applicationInfo
            ?: throw IllegalStateException("ApplicationInfo not found for $packageName")
        val systemApp = isSystemApp(appInfo)

        return mapOf(
            "label" to getApplicationLabel(appInfo),
            "packageName" to packageInfo.packageName,
            "appInfo" to if (systemApp) "System app" else "User app",
            "versionName" to (packageInfo.versionName ?: UNKNOWN_VALUE),
            "versionCode" to getVersionCode(packageInfo).toString(),
            "targetSdk" to appInfo.targetSdkVersion.toString(),
            "minimumSdk" to appInfo.minSdkVersion.toString(),
            "firstInstallTime" to formatTimestamp(packageInfo.firstInstallTime),
            "lastUpdateTime" to formatTimestamp(packageInfo.lastUpdateTime),
            "dataDirectory" to (appInfo.dataDir ?: UNKNOWN_VALUE),
            "sourceDirectory" to (appInfo.sourceDir ?: UNKNOWN_VALUE),
            "resourceDirectory" to (appInfo.publicSourceDir ?: appInfo.sourceDir ?: UNKNOWN_VALUE),
            "installerPackage" to (getInstallerPackageNameCompat(packageName) ?: "Unknown installer"),
            "isSystemApp" to systemApp,
            "iconBytes" to getApplicationIconBytes(appInfo),
        )
    }

    private fun getInstalledPackagesCompat(): List<PackageInfo> {
        val packageManager = applicationContext.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledPackages(
                PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledPackages(PackageManager.GET_META_DATA)
        }
    }

    private fun getPackageInfoCompat(packageName: String): PackageInfo {
        val packageManager = applicationContext.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, PackageManager.GET_META_DATA)
        }
    }

    private fun getInstallerPackageNameCompat(packageName: String): String? {
        val packageManager = applicationContext.packageManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            packageManager.getInstallSourceInfo(packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstallerPackageName(packageName)
        }
    }

    private fun getApplicationLabel(applicationInfo: ApplicationInfo?): String {
        if (applicationInfo == null) {
            return UNKNOWN_VALUE
        }
        return applicationContext.packageManager.getApplicationLabel(applicationInfo).toString()
    }

    private fun getApplicationIconBytes(applicationInfo: ApplicationInfo?): ByteArray? {
        if (applicationInfo == null) {
            return null
        }

        val drawable = try {
            applicationContext.packageManager.getApplicationIcon(applicationInfo)
        } catch (_: Exception) {
            null
        } ?: return null

        return drawableToPngBytes(drawable)
    }

    private fun isSystemApp(applicationInfo: ApplicationInfo?): Boolean {
        if (applicationInfo == null) {
            return false
        }
        return applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0 ||
            applicationInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return try {
            getPackageInfoCompat(packageName)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private fun getVersionCode(packageInfo: PackageInfo): Long {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            packageInfo.versionCode.toLong()
        }
    }

    private fun formatTimestamp(timestamp: Long): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
    }

    private fun drawableToPngBytes(drawable: Drawable): ByteArray? {
        return try {
            val bitmap = Bitmap.createBitmap(APP_ICON_SIZE, APP_ICON_SIZE, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)

            val outputStream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
            outputStream.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun startPairingNotificationFlow(): Map<String, Any> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return mapOf("success" to false, "message" to "Luong notification pair can Android 8 tro len.")
        }

        if (!canPostNotifications()) {
            requestPostNotificationsPermission()
            return mapOf("success" to false, "message" to "Hãy cấp quyền thông báo sau đó quay lại ứng dụng.")
        }

        applicationContext.startService(
            Intent(applicationContext, PairingNotificationService::class.java).apply {
                action = PairingNotificationService.ACTION_START
            },
        )

        val settingsOpened = openWirelessDebuggingSettings()
        return mapOf(
            "success" to true,
            "message" to if (settingsOpened) {
                "Notification pair da bat. Mo Pair device with pairing code, roi keo notification xuong va nhap ma 6 chu so."
            } else {
                "Notification pair da bat. Neu Settings khong tu mo, hay tu vao Developer options > Wireless debugging > Pair device with pairing code."
            },
        )
    }

    private fun canPostNotifications(): Boolean {
        val currentActivity = activity
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            currentActivity?.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestPostNotificationsPermission() {
        val currentActivity = activity ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            currentActivity.requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_POST_NOTIFICATIONS,
            )
        }
    }

    private fun openWirelessDebuggingSettings(): Boolean {
        val candidateIntents = listOf(
            Intent().apply {
                setClassName("com.android.settings", "com.android.settings.SubSettings")
                putExtra(
                    ":settings:show_fragment",
                    "com.android.settings.development.WirelessDebuggingFragment",
                )
            },
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            Intent(Settings.ACTION_SETTINGS),
        )

        return startFirstAvailableActivity(candidateIntents, "Unable to open settings intent")
    }

    private fun isDeveloperOptionsEnabled(): Boolean {
        return try {
            Settings.Global.getInt(
                applicationContext.contentResolver,
                Settings.Global.DEVELOPMENT_SETTINGS_ENABLED,
                0,
            ) == 1
        } catch (_: Exception) {
            false
        }
    }

    private fun isUsbDebuggingEnabled(): Boolean {
        return try {
            Settings.Global.getInt(applicationContext.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
        } catch (_: Exception) {
            false
        }
    }

    private fun openDeveloperOptionsSettings(): Boolean {
        return startFirstAvailableActivity(
            listOf(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), Intent(Settings.ACTION_SETTINGS)),
            "Unable to open developer options settings",
        )
    }

    private fun openDeviceInfoSettings(): Boolean {
        return startFirstAvailableActivity(
            listOf(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), Intent(Settings.ACTION_SETTINGS)),
            "Unable to open device info settings",
        )
    }

    private fun startFirstAvailableActivity(candidateIntents: List<Intent>, warning: String): Boolean {
        for (intent in candidateIntents) {
            try {
                val currentActivity = activity
                if (currentActivity != null) {
                    currentActivity.startActivity(intent)
                } else {
                    applicationContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                return true
            } catch (error: Exception) {
                Log.w(TAG, warning, error)
            }
        }
        return false
    }

    private fun <T> runAdbTask(
        result: Result,
        errorCode: String,
        errorLog: String,
        task: () -> T,
        mapResult: (T) -> Map<String, Any?>,
    ) {
        adbExecutor.execute {
            try {
                val payload = mapResult(task())
                postToMain { result.success(payload) }
            } catch (error: Exception) {
                Log.e(TAG, errorLog, error)
                postToMain {
                    result.error(errorCode, error.toFlutterErrorMessage(), error.toFlutterErrorDetails())
                }
            }
        }
    }

    private fun runPackageTask(
        result: Result,
        errorCode: String,
        errorLog: String,
        task: () -> Any?,
    ) {
        packageExecutor.execute {
            try {
                val payload = task()
                postToMain { result.success(payload) }
            } catch (error: Exception) {
                Log.e(TAG, errorLog, error)
                postToMain {
                    result.error(errorCode, error.toFlutterErrorMessage(), error.toFlutterErrorDetails())
                }
            }
        }
    }

    private fun postToMain(block: () -> Unit) {
        val currentActivity = activity
        if (currentActivity != null) {
            currentActivity.runOnUiThread(block)
        } else {
            mainHandler.post(block)
        }
    }

    private fun Throwable.toFlutterErrorMessage(): String {
        val normalizedMessage = message?.trim()
        if (!normalizedMessage.isNullOrEmpty()) {
            return normalizedMessage
        }

        val typeName = javaClass.simpleName.ifBlank { javaClass.name }
        return "Native layer gap $typeName trong Android native layer."
    }

    private fun Throwable.toFlutterErrorDetails(): Map<String, String?> {
        val rootCause = rootCause()
        return mapOf(
            "type" to rootCause.javaClass.name,
            "message" to rootCause.message,
            "cause" to rootCause.cause?.message,
        )
    }

    private fun Throwable.rootCause(): Throwable {
        var current: Throwable = this
        while (current.cause != null && current.cause !== current) {
            current = current.cause!!
        }
        return current
    }
}
