import 'adb_plugin_models.dart';
import 'adb_plugin_platform_interface.dart';
export 'adb_plugin_models.dart';
export 'l10n/l10n.dart';

class AdbPlugin {
  Future<String?> getPlatformVersion() {
    return AdbPluginPlatform.instance.getPlatformVersion();
  }

  Future<AdbPluginConnectionConfig> getConfig() {
    return AdbPluginPlatform.instance.getConfig();
  }

  Future<void> saveConfig({required String host, required int port}) {
    return AdbPluginPlatform.instance.saveConfig(host: host, port: port);
  }

  Future<AdbPluginPrerequisiteStatus> getPrerequisiteStatus() {
    return AdbPluginPlatform.instance.getPrerequisiteStatus();
  }

  Future<bool> openDeveloperOptionsSettings() {
    return AdbPluginPlatform.instance.openDeveloperOptionsSettings();
  }

  Future<bool> openDeviceInfoSettings() {
    return AdbPluginPlatform.instance.openDeviceInfoSettings();
  }

  Future<AdbPluginActionResult> testConnection() {
    return AdbPluginPlatform.instance.testConnection();
  }

  Future<AdbPluginActionResult> pairLocalDevice({
    int? pairingPort,
    required String pairingCode,
  }) {
    return AdbPluginPlatform.instance.pairLocalDevice(
      pairingPort: pairingPort,
      pairingCode: pairingCode,
    );
  }

  Future<AdbPluginActionResult> startPairingNotificationFlow() {
    return AdbPluginPlatform.instance.startPairingNotificationFlow();
  }

  Future<AdbPluginActionResult> uninstallAppOverAdb(String packageName) {
    return AdbPluginPlatform.instance.uninstallAppOverAdb(packageName);
  }

  Future<AdbPluginActionResult> uninstallApp(String packageName) {
    return AdbPluginPlatform.instance.uninstallApp(packageName);
  }

  Future<AdbPluginActionResult> restoreAppOverAdb(String packageName) {
    return AdbPluginPlatform.instance.restoreAppOverAdb(packageName);
  }

  Future<Map<Object?, Object?>?> getInstalledApps({
    required int offset,
    required int limit,
    String query = '',
  }) {
    return AdbPluginPlatform.instance.getInstalledApps(
      offset: offset,
      limit: limit,
      query: query,
    );
  }

  Future<Map<Object?, Object?>?> getAppDetails(String packageName) {
    return AdbPluginPlatform.instance.getAppDetails(packageName);
  }
}
