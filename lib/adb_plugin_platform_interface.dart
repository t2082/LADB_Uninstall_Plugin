import 'package:plugin_platform_interface/plugin_platform_interface.dart';

import 'adb_plugin_method_channel.dart';
import 'adb_plugin_models.dart';

abstract class AdbPluginPlatform extends PlatformInterface {
  /// Constructs a AdbPluginPlatform.
  AdbPluginPlatform() : super(token: _token);

  static final Object _token = Object();

  static AdbPluginPlatform _instance = MethodChannelAdbPlugin();

  /// The default instance of [AdbPluginPlatform] to use.
  ///
  /// Defaults to [MethodChannelAdbPlugin].
  static AdbPluginPlatform get instance => _instance;

  /// Platform-specific implementations should set this with their own
  /// platform-specific class that extends [AdbPluginPlatform] when
  /// they register themselves.
  static set instance(AdbPluginPlatform instance) {
    PlatformInterface.verifyToken(instance, _token);
    _instance = instance;
  }

  Future<String?> getPlatformVersion() {
    throw UnimplementedError('platformVersion() has not been implemented.');
  }

  Future<AdbPluginConnectionConfig> getConfig() {
    throw UnimplementedError('getConfig() has not been implemented.');
  }

  Future<void> saveConfig({required String host, required int port}) {
    throw UnimplementedError('saveConfig() has not been implemented.');
  }

  Future<AdbPluginPrerequisiteStatus> getPrerequisiteStatus() {
    throw UnimplementedError(
      'getPrerequisiteStatus() has not been implemented.',
    );
  }

  Future<bool> openDeveloperOptionsSettings() {
    throw UnimplementedError(
      'openDeveloperOptionsSettings() has not been implemented.',
    );
  }

  Future<bool> openDeviceInfoSettings() {
    throw UnimplementedError(
      'openDeviceInfoSettings() has not been implemented.',
    );
  }

  Future<AdbPluginActionResult> testConnection() {
    throw UnimplementedError('testConnection() has not been implemented.');
  }

  Future<AdbPluginActionResult> pairLocalDevice({
    int? pairingPort,
    required String pairingCode,
  }) {
    throw UnimplementedError('pairLocalDevice() has not been implemented.');
  }

  Future<AdbPluginActionResult> startPairingNotificationFlow() {
    throw UnimplementedError(
      'startPairingNotificationFlow() has not been implemented.',
    );
  }

  Future<AdbPluginActionResult> uninstallAppOverAdb(String packageName) {
    throw UnimplementedError('uninstallAppOverAdb() has not been implemented.');
  }

  Future<AdbPluginActionResult> uninstallApp(String packageName) {
    throw UnimplementedError('uninstallApp() has not been implemented.');
  }

  Future<AdbPluginActionResult> restoreAppOverAdb(String packageName) {
    throw UnimplementedError('restoreAppOverAdb() has not been implemented.');
  }

  Future<Map<Object?, Object?>?> getInstalledApps({
    required int offset,
    required int limit,
    String query = '',
  }) {
    throw UnimplementedError('getInstalledApps() has not been implemented.');
  }

  Future<Map<Object?, Object?>?> getAppDetails(String packageName) {
    throw UnimplementedError('getAppDetails() has not been implemented.');
  }
}
