import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:intl/intl.dart' as intl;

import 'adb_plugin_localizations_en.dart';
import 'adb_plugin_localizations_vi.dart';

// ignore_for_file: type=lint

/// Callers can lookup localized strings with an instance of AdbPluginLocalizations
/// returned by `AdbPluginLocalizations.of(context)`.
///
/// Applications need to include `AdbPluginLocalizations.delegate()` in their app's
/// `localizationDelegates` list, and the locales they support in the app's
/// `supportedLocales` list. For example:
///
/// ```dart
/// import 'generated/adb_plugin_localizations.dart';
///
/// return MaterialApp(
///   localizationsDelegates: AdbPluginLocalizations.localizationsDelegates,
///   supportedLocales: AdbPluginLocalizations.supportedLocales,
///   home: MyApplicationHome(),
/// );
/// ```
///
/// ## Update pubspec.yaml
///
/// Please make sure to update your pubspec.yaml to include the following
/// packages:
///
/// ```yaml
/// dependencies:
///   # Internationalization support.
///   flutter_localizations:
///     sdk: flutter
///   intl: any # Use the pinned version from flutter_localizations
///
///   # Rest of dependencies
/// ```
///
/// ## iOS Applications
///
/// iOS applications define key application metadata, including supported
/// locales, in an Info.plist file that is built into the application bundle.
/// To configure the locales supported by your app, you’ll need to edit this
/// file.
///
/// First, open your project’s ios/Runner.xcworkspace Xcode workspace file.
/// Then, in the Project Navigator, open the Info.plist file under the Runner
/// project’s Runner folder.
///
/// Next, select the Information Property List item, select Add Item from the
/// Editor menu, then select Localizations from the pop-up menu.
///
/// Select and expand the newly-created Localizations item then, for each
/// locale your application supports, add a new item and select the locale
/// you wish to add from the pop-up menu in the Value field. This list should
/// be consistent with the languages listed in the AdbPluginLocalizations.supportedLocales
/// property.
abstract class AdbPluginLocalizations {
  AdbPluginLocalizations(String locale)
    : localeName = intl.Intl.canonicalizedLocale(locale.toString());

  final String localeName;

  static AdbPluginLocalizations of(BuildContext context) {
    return Localizations.of<AdbPluginLocalizations>(
      context,
      AdbPluginLocalizations,
    )!;
  }

  static const LocalizationsDelegate<AdbPluginLocalizations> delegate =
      _AdbPluginLocalizationsDelegate();

  /// A list of this localizations delegate along with the default localizations
  /// delegates.
  ///
  /// Returns a list of localizations delegates containing this delegate along with
  /// GlobalMaterialLocalizations.delegate, GlobalCupertinoLocalizations.delegate,
  /// and GlobalWidgetsLocalizations.delegate.
  ///
  /// Additional delegates can be added by appending to this list in
  /// MaterialApp. This list does not have to be used at all if a custom list
  /// of delegates is preferred or required.
  static const List<LocalizationsDelegate<dynamic>> localizationsDelegates =
      <LocalizationsDelegate<dynamic>>[
        delegate,
        GlobalMaterialLocalizations.delegate,
        GlobalCupertinoLocalizations.delegate,
        GlobalWidgetsLocalizations.delegate,
      ];

  /// A list of this localizations delegate's supported locales.
  static const List<Locale> supportedLocales = <Locale>[
    Locale('en'),
    Locale('vi'),
  ];

  /// No description provided for @pluginExampleTitle.
  ///
  /// In en, this message translates to:
  /// **'ADB Plugin example'**
  String get pluginExampleTitle;

  /// No description provided for @pluginExampleLoading.
  ///
  /// In en, this message translates to:
  /// **'Loading platform version...'**
  String get pluginExampleLoading;

  /// No description provided for @pluginExampleRunningOn.
  ///
  /// In en, this message translates to:
  /// **'Running on: {platformVersion}'**
  String pluginExampleRunningOn(Object platformVersion);

  /// No description provided for @pluginExampleUnknownPlatformVersion.
  ///
  /// In en, this message translates to:
  /// **'Unknown platform version'**
  String get pluginExampleUnknownPlatformVersion;

  /// No description provided for @pluginExampleFailedToGetPlatformVersion.
  ///
  /// In en, this message translates to:
  /// **'Failed to get platform version.'**
  String get pluginExampleFailedToGetPlatformVersion;
}

class _AdbPluginLocalizationsDelegate
    extends LocalizationsDelegate<AdbPluginLocalizations> {
  const _AdbPluginLocalizationsDelegate();

  @override
  Future<AdbPluginLocalizations> load(Locale locale) {
    return SynchronousFuture<AdbPluginLocalizations>(
      lookupAdbPluginLocalizations(locale),
    );
  }

  @override
  bool isSupported(Locale locale) =>
      <String>['en', 'vi'].contains(locale.languageCode);

  @override
  bool shouldReload(_AdbPluginLocalizationsDelegate old) => false;
}

AdbPluginLocalizations lookupAdbPluginLocalizations(Locale locale) {
  // Lookup logic when only language code is specified.
  switch (locale.languageCode) {
    case 'en':
      return AdbPluginLocalizationsEn();
    case 'vi':
      return AdbPluginLocalizationsVi();
  }

  throw FlutterError(
    'AdbPluginLocalizations.delegate failed to load unsupported locale "$locale". This is likely '
    'an issue with the localizations generation tool. Please file an issue '
    'on GitHub with a reproducible sample app and the gen-l10n configuration '
    'that was used.',
  );
}
