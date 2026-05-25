import 'package:flutter_test/flutter_test.dart';
import 'package:ladb_uninstall_plugin/adb_plugin.dart';
import 'package:ladb_uninstall_plugin/adb_plugin_method_channel.dart';
import 'package:ladb_uninstall_plugin/adb_plugin_platform_interface.dart';
import 'package:plugin_platform_interface/plugin_platform_interface.dart';

class MockAdbPluginPlatform
    with MockPlatformInterfaceMixin
    implements AdbPluginPlatform {
  @override
  Future<String?> getPlatformVersion() => Future.value('42');

  @override
  dynamic noSuchMethod(Invocation invocation) => super.noSuchMethod(invocation);
}

void main() {
  final AdbPluginPlatform initialPlatform = AdbPluginPlatform.instance;

  test('$MethodChannelAdbPlugin is the default instance', () {
    expect(initialPlatform, isInstanceOf<MethodChannelAdbPlugin>());
  });

  test('getPlatformVersion', () async {
    AdbPlugin adbPlugin = AdbPlugin();
    MockAdbPluginPlatform fakePlatform = MockAdbPluginPlatform();
    AdbPluginPlatform.instance = fakePlatform;

    expect(await adbPlugin.getPlatformVersion(), '42');
  });
}
