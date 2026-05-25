package com.akuro.ladb_uninstall_plugin

import android.content.Context
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import java.io.IOException
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class AdbTcpClient(private val context: Context) {
    companion object {
        private const val TAG = "AdbTcpClient"
        private const val PREFS_NAME = "adb_tcp_config"
        private const val FLUTTER_SHARED_PREFS = "FlutterSharedPreferences"
        private const val FLUTTER_LOCALE_KEY = "flutter.app_locale_code"
        private const val KEY_HOST = "host"
        private const val KEY_PORT = "port"
        private const val DEFAULT_HOST = "127.0.0.1"
        private const val DEFAULT_PORT = 5555
        private const val DEFAULT_PAIR_HOST = "localhost"
        private const val PAIR_TIMEOUT_MS = 15000L
        private const val COMMAND_TIMEOUT_MS = 15000L
        private const val DISCOVERY_TIMEOUT_MS = 8000L
        private const val PAIRING_DISCOVERY_TIMEOUT_MS = 15000L
        private const val PAIRING_DISCOVERY_ATTEMPTS = 3
        private const val CONNECT_DISCOVERY_ATTEMPTS = 2
        private const val DISCOVERY_RETRY_DELAY_MS = 750L
        private const val EXACT_HOST_SCORE = 400
        private const val LOCAL_ADB_PAIRING_SERVICE_TYPE = "_adb-tls-pairing._tcp"
        private const val LOCAL_ADB_SERVICE_TYPE = "_adb-tls-connect._tcp"
    }

    data class Config(
        val host: String,
        val port: Int,
    ) {
        val endpoint: String
            get() = "$host:$port"
    }

    data class PairingResult(
        val success: Boolean,
        val message: String,
    )

    private data class CommandResult(
        val exitCode: Int,
        val output: String,
        val timedOut: Boolean,
    )

    private data class PortCandidate(
        val port: Int,
        val serviceName: String,
        val hostAddress: String?,
        val score: Int,
    )

    fun getConfig(): Config {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return Config(
            host = prefs.getString(KEY_HOST, DEFAULT_HOST) ?: DEFAULT_HOST,
            port = prefs.getInt(KEY_PORT, DEFAULT_PORT),
        )
    }

    fun saveConfig(host: String, port: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HOST, host)
            .putInt(KEY_PORT, port)
            .apply()
    }

    fun testConnection(): Pair<Boolean, String> {
        return try {
            val config = getConfig()
            val connection = connectToConfiguredEndpoint(config)
            if (!connection.first) {
                return connection
            }

            val output = runShellCommand(config, listOf("echo", "local_adb_connected"))
            val success = output.contains("local_adb_connected")
            Pair(
                success,
                if (success) {
                    localizedString(R.string.adb_tcp_connection_success)
                } else {
                    localizedString(R.string.adb_tcp_connection_failed)
                },
            )
        } catch (error: Exception) {
            Pair(false, error.toReadableMessage())
        }
    }

    fun pairDevice(pairingPort: Int, pairingCode: String): PairingResult {
        if (pairingPort <= 0) {
            return PairingResult(
                success = false,
                message = localizedString(R.string.adb_tcp_invalid_pairing_port),
            )
        }

        val normalizedCode = normalizePairingCode(pairingCode)
        if (normalizedCode == null) {
            return PairingResult(
                success = false,
                message = localizedString(R.string.adb_tcp_invalid_pairing_code),
            )
        }

        return pairDeviceWithPort(pairingPort, normalizedCode)
    }

    fun pairDevice(pairingCode: String): PairingResult {
        val normalizedCode = normalizePairingCode(pairingCode)
        if (normalizedCode == null) {
            return PairingResult(
                success = false,
                message = localizedString(R.string.adb_tcp_invalid_pairing_code),
            )
        }

        val pairingPorts = discoverLocalPairingPorts()
        if (pairingPorts.isEmpty()) {
            return PairingResult(
                success = false,
                message = localizedString(R.string.adb_tcp_pairing_endpoint_not_found),
            )
        }

        var lastFailure: PairingResult? = null
        pairingPorts.forEachIndexed { index, pairingPort ->
            Log.d(
                TAG,
                "Trying pairing endpoint ${index + 1}/${pairingPorts.size}: $DEFAULT_PAIR_HOST:$pairingPort",
            )
            val pairingResult = pairDeviceWithPort(pairingPort, normalizedCode)
            if (pairingResult.success) {
                return pairingResult
            }
            lastFailure = pairingResult
        }

        val fallbackMessage =
            lastFailure?.message
                ?: localizedString(R.string.adb_tcp_pairing_failed_retry)
        return if (pairingPorts.size == 1) {
            PairingResult(success = false, message = fallbackMessage)
        } else {
            PairingResult(
                success = false,
                message = localizedString(
                    R.string.adb_tcp_pairing_all_endpoints_failed,
                    pairingPorts.size,
                    pairingPorts.joinToString(", "),
                    fallbackMessage,
                ),
            )
        }
    }

    private fun pairDeviceWithPort(pairingPort: Int, normalizedCode: String): PairingResult {
        return try {
            runAdb(listOf("kill-server"), timeoutMs = 3000L)

            val pairResult = runAdb(
                listOf("pair", "$DEFAULT_PAIR_HOST:$pairingPort"),
                stdin = "$normalizedCode\n",
                timeoutMs = PAIR_TIMEOUT_MS,
                stdinDelayMs = 3000L,
            )

            if (pairResult.timedOut) {
                return PairingResult(
                    success = false,
                    message = localizedString(R.string.adb_tcp_pairing_timeout),
                )
            }

            val normalizedOutput = pairResult.output.trim()
            val paired =
                pairResult.exitCode == 0 ||
                    normalizedOutput.contains("Successfully paired", ignoreCase = true)

            runAdb(listOf("kill-server"), timeoutMs = 3000L)

            if (!paired) {
                return PairingResult(
                    success = false,
                    message = normalizedOutput.ifEmpty {
                        localizedString(R.string.adb_tcp_pairing_failed_retry)
                    },
                )
            }

            val discoveredPort = discoverLocalConnectPort()
            return if (discoveredPort != null) {
                saveConfig(DEFAULT_HOST, discoveredPort)
                PairingResult(
                    success = true,
                    message = localizedString(
                        R.string.adb_tcp_pairing_success_with_port,
                        DEFAULT_HOST,
                        discoveredPort,
                    ),
                )
            } else {
                PairingResult(
                    success = true,
                    message = localizedString(R.string.adb_tcp_pairing_success_without_port),
                )
            }
        } catch (error: Exception) {
            PairingResult(false, error.toReadableMessage())
        }
    }

    fun uninstallAppForUser0(packageName: String): Pair<Boolean, String> {
        return try {
            val config = getConfig()
            val connection = connectToConfiguredEndpoint(config)
            if (!connection.first) {
                return connection
            }

            val output = runShellCommand(
                config = config,
                listOf("pm", "uninstall", "--user", "0", packageName),
                timeoutMs = 45000L,
            ).trim()
            val success = output.contains("Success")
            Pair(
                success,
                if (output.isBlank()) {
                    if (success) {
                        localizedString(R.string.adb_tcp_uninstall_success)
                    } else {
                        localizedString(R.string.adb_tcp_no_adb_shell_output)
                    }
                } else {
                    output
                },
            )
        } catch (error: Exception) {
            Pair(false, error.toReadableMessage())
        }
    }

    fun restoreApp(packageName: String): Pair<Boolean, String> {
        return try {
            val config = getConfig()
            val connection = connectToConfiguredEndpoint(config)
            if (!connection.first) {
                return connection
            }

            val output = runShellCommand(
                config = config,
                listOf("cmd", "package", "install-existing", packageName),
                timeoutMs = 45000L,
            ).trim()
            val normalizedOutput = output.lowercase()
            val success =
                normalizedOutput.contains("installed for user") ||
                    normalizedOutput.contains("success")
            Pair(
                success,
                if (output.isBlank()) {
                    if (success) {
                        localizedString(R.string.adb_tcp_restore_success)
                    } else {
                        localizedString(R.string.adb_tcp_no_adb_shell_output)
                    }
                } else {
                    output
                },
            )
        } catch (error: Exception) {
            Pair(false, error.toReadableMessage())
        }
    }

    fun discoverLocalPairingPort(): Int? {
        return discoverLocalPairingPorts().firstOrNull()
    }

    private fun discoverLocalPairingPorts(): List<Int> {
        return discoverLocalPorts(
            serviceType = LOCAL_ADB_PAIRING_SERVICE_TYPE,
            timeoutMs = PAIRING_DISCOVERY_TIMEOUT_MS,
            attempts = PAIRING_DISCOVERY_ATTEMPTS,
        )
    }

    private fun runShellCommand(
        config: Config,
        command: List<String>,
        timeoutMs: Long = COMMAND_TIMEOUT_MS,
    ): String {
        val result = runAdb(listOf("-s", config.endpoint, "shell") + command, timeoutMs = timeoutMs)
        if (result.timedOut) {
            throw IOException(
                localizedString(
                    R.string.adb_tcp_shell_timeout,
                    config.endpoint,
                    command.joinToString(" "),
                ),
            )
        }

        if (result.exitCode != 0 && result.output.isBlank()) {
            throw IOException(
                localizedString(
                    R.string.adb_tcp_shell_failed,
                    config.endpoint,
                    command.joinToString(" "),
                ),
            )
        }

        return result.output
    }

    private fun connectToConfiguredEndpoint(config: Config): Pair<Boolean, String> {
        if (config.port <= 0) {
            return Pair(
                false,
                localizedString(R.string.adb_tcp_missing_wireless_debugging_port),
            )
        }

        runAdb(listOf("start-server"), timeoutMs = 15000L)
        val connectResult = runAdb(
            listOf("connect", "${config.host}:${config.port}"),
            timeoutMs = 15000L,
        )

        if (connectResult.timedOut) {
            return Pair(
                false,
                localizedString(R.string.adb_tcp_connect_timeout, config.endpoint),
            )
        }

        val normalizedOutput = connectResult.output.trim()
        val success =
            connectResult.exitCode == 0 ||
                normalizedOutput.contains("connected to", ignoreCase = true) ||
                normalizedOutput.contains("already connected to", ignoreCase = true)

        if (success) {
            return Pair(
                true,
                normalizedOutput.ifEmpty {
                    localizedString(R.string.adb_tcp_connected_to_endpoint, config.endpoint)
                },
            )
        }

        return Pair(
            false,
            normalizedOutput.ifEmpty {
                localizedString(R.string.adb_tcp_cannot_connect_to_endpoint, config.endpoint)
            },
        )
    }

    private fun runAdb(
        args: List<String>,
        stdin: String? = null,
        timeoutMs: Long,
        stdinDelayMs: Long = 0L,
    ): CommandResult {
        val command = mutableListOf(adbExecutablePath())
        command.addAll(args)

        Log.d(TAG, "Run adb: ${command.joinToString(" ")}")

        val process = ProcessBuilder(command)
            .directory(context.filesDir)
            .redirectErrorStream(true)
            .apply {
                environment()["HOME"] = context.filesDir.path
                environment()["TMPDIR"] = context.cacheDir.path
            }
            .start()

        if (stdin != null) {
            if (stdinDelayMs > 0) {
                Thread.sleep(stdinDelayMs)
            }
            process.outputStream.bufferedWriter().use { writer ->
                writer.write(stdin)
                writer.flush()
            }
        } else {
            process.outputStream.close()
        }

        val completed = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        if (!completed) {
            process.destroyForcibly()
        }

        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        val exitCode = if (completed) process.exitValue() else -1
        return CommandResult(exitCode = exitCode, output = output, timedOut = !completed)
    }

    private fun adbExecutablePath(): String {
        return "${context.applicationInfo.nativeLibraryDir}/libadb.so"
    }

    private fun discoverLocalConnectPort(): Int? {
        return discoverLocalPorts(
            serviceType = LOCAL_ADB_SERVICE_TYPE,
            timeoutMs = DISCOVERY_TIMEOUT_MS,
            attempts = CONNECT_DISCOVERY_ATTEMPTS,
        ).firstOrNull()
    }

    private fun discoverLocalPorts(
        serviceType: String,
        timeoutMs: Long,
        attempts: Int,
    ): List<Int> {
        repeat(attempts) { attemptIndex ->
            val ports = discoverLocalPortsOnce(serviceType = serviceType, timeoutMs = timeoutMs)
            if (ports.isNotEmpty()) {
                return ports
            }

            if (attemptIndex < attempts - 1) {
                Thread.sleep(DISCOVERY_RETRY_DELAY_MS)
            }
        }

        return emptyList()
    }

    private fun discoverLocalPortsOnce(
        serviceType: String,
        timeoutMs: Long,
    ): List<Int> {
        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
            ?: return emptyList()
        val localIpv4Address = getLocalIpv4Address()
        val resultLock = Any()
        val resolvedLock = Any()
        val latch = CountDownLatch(1)
        val resolvedServices = mutableSetOf<String>()
        val candidates = mutableMapOf<Int, PortCandidate>()

        val resolveListenerFactory = { service: NsdServiceInfo ->
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "Resolve failed for ${serviceInfo.serviceName}: $errorCode")
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val candidate = buildPortCandidate(serviceInfo, localIpv4Address)
                    if (candidate != null) {
                        Log.d(
                            TAG,
                            "Resolved $serviceType candidate ${candidate.serviceName} ${candidate.hostAddress ?: "unknown"}:${candidate.port} score=${candidate.score}",
                        )
                        synchronized(resultLock) {
                            val currentBest = candidates[candidate.port]
                            if (currentBest == null || candidate.score > currentBest.score) {
                                candidates[candidate.port] = candidate
                            }
                        }

                        if (candidate.score >= EXACT_HOST_SCORE) {
                            latch.countDown()
                        }
                    }
                }
            }
        }

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                Log.d(TAG, "Started mDNS scan for $regType")
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val serviceKey = "${serviceInfo.serviceName}:${serviceInfo.serviceType}"
                synchronized(resolvedLock) {
                    if (!resolvedServices.add(serviceKey)) {
                        return
                    }
                }
                try {
                    nsdManager.resolveService(serviceInfo, resolveListenerFactory(serviceInfo))
                } catch (error: Exception) {
                    Log.w(TAG, "Resolve threw for ${serviceInfo.serviceName}", error)
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit

            override fun onDiscoveryStopped(serviceType: String) {
                latch.countDown()
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "mDNS discovery start failed: $errorCode")
                latch.countDown()
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                Log.w(TAG, "mDNS discovery stop failed: $errorCode")
                latch.countDown()
            }
        }

        return try {
            nsdManager.discoverServices(
                serviceType,
                NsdManager.PROTOCOL_DNS_SD,
                discoveryListener,
            )
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
            synchronized(resultLock) {
                candidates.values
                    .sortedWith(
                        compareByDescending<PortCandidate> { it.score }
                            .thenBy { it.serviceName }
                            .thenBy { it.port },
                    )
                    .also { rankedCandidates ->
                        Log.d(
                            TAG,
                            "Discovery result for $serviceType: ${
                                rankedCandidates.joinToString { "${it.hostAddress ?: "unknown"}:${it.port}[${it.score}]" }
                            }",
                        )
                    }
                    .map { it.port }
            }
        } catch (error: Exception) {
            Log.w(TAG, "Unable to discover local adb port for $serviceType", error)
            emptyList()
        } finally {
            try {
                nsdManager.stopServiceDiscovery(discoveryListener)
            } catch (_: Exception) {
            }
        }
    }

    private fun buildPortCandidate(
        serviceInfo: NsdServiceInfo,
        localIpv4Address: String?,
    ): PortCandidate? {
        if (serviceInfo.port <= 0) {
            return null
        }

        val hostAddress = serviceInfo.host?.hostAddress
        val score = when {
            localIpv4Address != null && hostAddress == localIpv4Address -> EXACT_HOST_SCORE
            hostAddress == DEFAULT_HOST || hostAddress == "127.0.0.1" -> 300
            localIpv4Address != null &&
                hostAddress != null &&
                isSameIpv4Subnet(hostAddress, localIpv4Address) -> 200
            hostAddress != null && isPrivateIpv4Address(hostAddress) -> 120
            hostAddress.isNullOrBlank() -> 80
            else -> 40
        }

        return PortCandidate(
            port = serviceInfo.port,
            serviceName = serviceInfo.serviceName,
            hostAddress = hostAddress,
            score = score,
        )
    }

    private fun isSameIpv4Subnet(
        hostAddress: String,
        localIpv4Address: String,
    ): Boolean {
        val hostParts = hostAddress.split('.')
        val localParts = localIpv4Address.split('.')
        if (hostParts.size != 4 || localParts.size != 4) {
            return false
        }

        return hostParts[0] == localParts[0] &&
            hostParts[1] == localParts[1] &&
            hostParts[2] == localParts[2]
    }

    private fun isPrivateIpv4Address(hostAddress: String): Boolean {
        val parts = hostAddress.split('.')
        if (parts.size != 4) {
            return false
        }

        val first = parts[0].toIntOrNull() ?: return false
        val second = parts[1].toIntOrNull() ?: return false
        return when {
            first == 10 -> true
            first == 172 && second in 16..31 -> true
            first == 192 && second == 168 -> true
            else -> false
        }
    }

    private fun getLocalIpv4Address(): String? {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return null
        val activeNetwork = connectivityManager.activeNetwork ?: return null
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return null

        if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            return null
        }

        val linkProperties = connectivityManager.getLinkProperties(activeNetwork) ?: return null
        return linkProperties.linkAddresses
            .firstOrNull { linkAddress ->
                val address = linkAddress.address.hostAddress
                address != null && !address.contains(":")
            }
            ?.address
            ?.hostAddress
    }

    private fun normalizePairingCode(pairingCode: String): String? {
        val normalizedCode = pairingCode.trim()
        return if (normalizedCode.length == 6 && normalizedCode.all { it.isDigit() }) {
            normalizedCode
        } else {
            null
        }
    }

    private fun Exception.toReadableMessage(): String {
        val normalizedMessage = message?.trim()
        if (!normalizedMessage.isNullOrEmpty()) {
            return normalizedMessage
        }

        return localizedString(R.string.adb_tcp_generic_failure)
    }

    private fun localizedString(resId: Int, vararg formatArgs: Any): String {
        return localizedContext().getString(resId, *formatArgs)
    }

    private fun localizedContext(): Context {
        val localeCode = context
            .getSharedPreferences(FLUTTER_SHARED_PREFS, Context.MODE_PRIVATE)
            .getString(FLUTTER_LOCALE_KEY, null)
            ?.takeIf { it == "en" || it == "vi" }
            ?: return context

        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(Locale.forLanguageTag(localeCode))
        return context.createConfigurationContext(configuration)
    }
}
