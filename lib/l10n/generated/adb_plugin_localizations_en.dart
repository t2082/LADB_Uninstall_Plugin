// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'adb_plugin_localizations.dart';

// ignore_for_file: type=lint

/// The translations for English (`en`).
class AdbPluginLocalizationsEn extends AdbPluginLocalizations {
  AdbPluginLocalizationsEn([String locale = 'en']) : super(locale);

  @override
  String get pluginExampleTitle => 'ADB Plugin example';

  @override
  String get pluginExampleLoading => 'Loading platform version...';

  @override
  String pluginExampleRunningOn(Object platformVersion) {
    return 'Running on: $platformVersion';
  }

  @override
  String get pluginExampleUnknownPlatformVersion => 'Unknown platform version';

  @override
  String get pluginExampleFailedToGetPlatformVersion =>
      'Failed to get platform version.';
}
