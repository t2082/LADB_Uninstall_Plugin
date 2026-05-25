import 'package:flutter/widgets.dart';

import 'generated/adb_plugin_localizations.dart';

export 'generated/adb_plugin_localizations.dart';

extension BuildContextAdbPluginL10n on BuildContext {
  AdbPluginLocalizations get adbPluginL10n => AdbPluginLocalizations.of(this);
}
