class AdbPluginConnectionConfig {
  const AdbPluginConnectionConfig({required this.host, required this.port});

  final String host;
  final int port;

  String get endpoint => '$host:$port';
}

class AdbPluginPrerequisiteStatus {
  const AdbPluginPrerequisiteStatus({
    required this.developerOptionsEnabled,
    required this.usbDebuggingEnabled,
  });

  final bool developerOptionsEnabled;
  final bool usbDebuggingEnabled;

  bool get isReady => developerOptionsEnabled && usbDebuggingEnabled;
}

class AdbPluginActionResult {
  const AdbPluginActionResult({required this.success, required this.message});

  final bool success;
  final String message;
}
