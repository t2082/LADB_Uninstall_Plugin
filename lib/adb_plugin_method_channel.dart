import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import 'adb_plugin_models.dart';
import 'adb_plugin_platform_interface.dart';

/// An implementation of [AdbPluginPlatform] that uses method channels.
class MethodChannelAdbPlugin extends AdbPluginPlatform {
  /// The method channel used to interact with the native platform.
  @visibleForTesting
  final methodChannel = const MethodChannel('adb_plugin');

  @override
  Future<String?> getPlatformVersion() async {
    final version = await methodChannel.invokeMethod<String>(
      'getPlatformVersion',
    );
    return version;
  }

  @override
  Future<AdbPluginConnectionConfig> getConfig() async {
    final rawMap = await methodChannel.invokeMapMethod<Object?, Object?>(
      'getAdbTcpConfig',
    );
    if (rawMap == null) {
      return const AdbPluginConnectionConfig(host: '127.0.0.1', port: 5555);
    }

    final map = Map<Object?, Object?>.from(rawMap);
    return AdbPluginConnectionConfig(
      host: '${map['host'] ?? '127.0.0.1'}',
      port: int.tryParse('${map['port'] ?? 5555}') ?? 5555,
    );
  }

  @override
  Future<void> saveConfig({required String host, required int port}) {
    return methodChannel.invokeMethod<void>('saveAdbTcpConfig', {
      'host': host,
      'port': port,
    });
  }

  @override
  Future<AdbPluginPrerequisiteStatus> getPrerequisiteStatus() async {
    final rawMap = await methodChannel.invokeMapMethod<Object?, Object?>(
      'getAdbPrerequisiteStatus',
    );
    if (rawMap == null) {
      return const AdbPluginPrerequisiteStatus(
        developerOptionsEnabled: false,
        usbDebuggingEnabled: false,
      );
    }

    final map = Map<Object?, Object?>.from(rawMap);
    return AdbPluginPrerequisiteStatus(
      developerOptionsEnabled: map['developerOptionsEnabled'] == true,
      usbDebuggingEnabled: map['usbDebuggingEnabled'] == true,
    );
  }

  @override
  Future<bool> openDeveloperOptionsSettings() async {
    return await methodChannel.invokeMethod<bool>(
          'openDeveloperOptionsSettings',
        ) ??
        false;
  }

  @override
  Future<bool> openDeviceInfoSettings() async {
    return await methodChannel.invokeMethod<bool>('openDeviceInfoSettings') ??
        false;
  }

  @override
  Future<AdbPluginActionResult> testConnection() {
    return _invokeActionResult('testAdbTcpConnection');
  }

  @override
  Future<AdbPluginActionResult> pairLocalDevice({
    int? pairingPort,
    required String pairingCode,
  }) {
    final arguments = <String, Object?>{'pairingCode': pairingCode};
    if (pairingPort != null && pairingPort > 0) {
      arguments['pairingPort'] = pairingPort;
    }
    return _invokeActionResult('pairLocalAdbDevice', arguments);
  }

  @override
  Future<AdbPluginActionResult> startPairingNotificationFlow() {
    return _invokeActionResult('startPairingNotificationFlow');
  }

  @override
  Future<AdbPluginActionResult> uninstallAppOverAdb(String packageName) {
    return _invokeActionResult('uninstallAppOverAdb', {
      'packageName': packageName,
    });
  }

  @override
  Future<AdbPluginActionResult> uninstallApp(String packageName) {
    return _invokeActionResult('uninstallApp', {'packageName': packageName});
  }

  @override
  Future<AdbPluginActionResult> restoreAppOverAdb(String packageName) {
    return _invokeActionResult('restoreAppOverAdb', {
      'packageName': packageName,
    });
  }

  @override
  Future<Map<Object?, Object?>?> getInstalledApps({
    required int offset,
    required int limit,
    String query = '',
  }) async {
    final rawMap = await methodChannel.invokeMapMethod<Object?, Object?>(
      'getInstalledApps',
      {'offset': offset, 'limit': limit, 'query': query},
    );
    return rawMap == null ? null : Map<Object?, Object?>.from(rawMap);
  }

  @override
  Future<Map<Object?, Object?>?> getAppDetails(String packageName) async {
    final rawMap = await methodChannel.invokeMapMethod<Object?, Object?>(
      'getAppDetails',
      {'packageName': packageName},
    );
    return rawMap == null ? null : Map<Object?, Object?>.from(rawMap);
  }

  Future<AdbPluginActionResult> _invokeActionResult(
    String method, [
    Map<String, Object?>? arguments,
  ]) async {
    final rawMap = await methodChannel.invokeMapMethod<Object?, Object?>(
      method,
      arguments,
    );
    if (rawMap == null) {
      return const AdbPluginActionResult(
        success: false,
        message: 'Khong nhan duoc ket qua tu native layer.',
      );
    }

    final map = Map<Object?, Object?>.from(rawMap);
    return AdbPluginActionResult(
      success: map['success'] == true,
      message: '${map['message'] ?? 'Khong co thong diep'}',
    );
  }
}
