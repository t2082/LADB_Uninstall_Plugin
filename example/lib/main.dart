import 'package:flutter/material.dart';
import 'dart:async';

import 'package:flutter/services.dart';
import 'package:adb_plugin/adb_plugin.dart';

void main() {
  runApp(const MyApp());
}

class MyApp extends StatefulWidget {
  const MyApp({super.key});

  @override
  State<MyApp> createState() => _MyAppState();
}

class _MyAppState extends State<MyApp> {
  String? _platformVersion;
  bool _loadFailed = false;
  final _adbPlugin = AdbPlugin();

  @override
  void initState() {
    super.initState();
    initPlatformState();
  }

  // Platform messages are asynchronous, so we initialize in an async method.
  Future<void> initPlatformState() async {
    String? platformVersion;
    var loadFailed = false;
    // Platform messages may fail, so we use a try/catch PlatformException.
    // We also handle the message potentially returning null.
    try {
      platformVersion = await _adbPlugin.getPlatformVersion();
    } on PlatformException {
      loadFailed = true;
    }

    // If the widget was removed from the tree while the asynchronous platform
    // message was in flight, we want to discard the reply rather than calling
    // setState to update our non-existent appearance.
    if (!mounted) {
      return;
    }

    setState(() {
      _platformVersion = platformVersion;
      _loadFailed = loadFailed;
    });
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      onGenerateTitle: (context) => context.adbPluginL10n.pluginExampleTitle,
      localizationsDelegates: AdbPluginLocalizations.localizationsDelegates,
      supportedLocales: AdbPluginLocalizations.supportedLocales,
      home: Scaffold(
        appBar: AppBar(
          title: Text(context.adbPluginL10n.pluginExampleTitle),
        ),
        body: Center(
          child: Text(_buildPlatformLabel(context)),
        ),
      ),
    );
  }

  String _buildPlatformLabel(BuildContext context) {
    final l10n = context.adbPluginL10n;
    if (_loadFailed) {
      return l10n.pluginExampleFailedToGetPlatformVersion;
    }

    if (_platformVersion == null) {
      return l10n.pluginExampleLoading;
    }

    final platformVersion =
        _platformVersion!.isEmpty
            ? l10n.pluginExampleUnknownPlatformVersion
            : _platformVersion!;
    return l10n.pluginExampleRunningOn(platformVersion);
  }
}
