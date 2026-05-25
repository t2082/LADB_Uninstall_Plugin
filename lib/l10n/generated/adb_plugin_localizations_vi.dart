// ignore: unused_import
import 'package:intl/intl.dart' as intl;
import 'adb_plugin_localizations.dart';

// ignore_for_file: type=lint

/// The translations for Vietnamese (`vi`).
class AdbPluginLocalizationsVi extends AdbPluginLocalizations {
  AdbPluginLocalizationsVi([String locale = 'vi']) : super(locale);

  @override
  String get pluginExampleTitle => 'Ví dụ ADB Plugin';

  @override
  String get pluginExampleLoading => 'Đang tải phiên bản nền tảng...';

  @override
  String pluginExampleRunningOn(Object platformVersion) {
    return 'Đang chạy trên: $platformVersion';
  }

  @override
  String get pluginExampleUnknownPlatformVersion =>
      'Không rõ phiên bản nền tảng';

  @override
  String get pluginExampleFailedToGetPlatformVersion =>
      'Không thể lấy phiên bản nền tảng.';
}
