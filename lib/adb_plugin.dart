
import 'adb_plugin_platform_interface.dart';
export 'l10n/l10n.dart';

class AdbPlugin {
  Future<String?> getPlatformVersion() {
    return AdbPluginPlatform.instance.getPlatformVersion();
  }
}
