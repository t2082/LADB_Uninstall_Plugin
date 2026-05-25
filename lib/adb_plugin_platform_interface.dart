import 'package:plugin_platform_interface/plugin_platform_interface.dart';

import 'adb_plugin_method_channel.dart';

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
}
