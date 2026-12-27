# Beta Blocker - Android

An Android replica of Isla2D's Beta Blocker, a real-time screen content censoring application.

## Features

- **On-Device Face Detection**: Uses the Android Accessibility screenshot API and ML Kit to scan the visible display locally (Android 11+)
- **Multiple Censor Styles**:
  - Pixelate
  - Blur
  - Solid Box
- **Customizable Detection**: Persisted sensitivity, censor style, and solid-box color settings
- **Accessibility Integration**: Requires the user to enable the service; scanning is started and paused from the app

Screenshots are processed on-device and are not uploaded. Android restricts screenshot access: this feature requires Android 11 or newer and may not work on secure/protected screens. Custom profiles, rules, and uploaded censor images are not connected to the active detection pipeline yet.

## Architecture

### Components

1. **MainActivity** - Main UI for app controls and status
2. **SettingsActivity** - Configuration interface for censor preferences
3. **CensoringAccessibilityService** - Takes on-device screenshots, runs ML Kit detection, and draws censor boxes
4. **PreferencesManager** - DataStore-based preference management
5. **MLContentDetector** - Detects faces and supported objects in screenshots

### Project Structure

```
BetaBlocker-Android/
├── app/
│   ├── src/main/
│   │   ├── kotlin/com/isla2d/betablocker/
│   │   │   ├── ui/
│   │   │   │   ├── MainActivity.kt
│   │   │   │   └── SettingsActivity.kt
│   │   │   ├── service/
│   │   │   │   └── CensoringAccessibilityService.kt
│   │   │   ├── data/
│   │   │   │   └── PreferencesManager.kt
│   │   │   └── utils/
│   │   │       ├── CensorEffects.kt
│   │   │       └── ContentDetector.kt
│   │   ├── res/
│   │   │   ├── values/
│   │   │   │   ├── strings.xml
│   │   │   │   ├── colors.xml
│   │   │   │   └── themes.xml
│   │   │   └── xml/
│   │   │       ├── accessibility_config.xml
│   │   │       ├── data_extraction_rules.xml
│   │   │       └── backup_rules.xml
│   │   └── AndroidManifest.xml
│   ├── build.gradle.kts
│   └── proguard-rules.pro
├── build.gradle.kts
├── settings.gradle.kts
├── .gitignore
├── .github/
│   └── workflows/
│       └── build.yml
└── README.md
```

## Requirements

- Android SDK 24 (Android 7.0) or higher; screen detection requires Android 11+
- Android Studio Arctic Fox or later
- Kotlin 1.9.0+
- Gradle 8.1.0+

## Dependencies

- AndroidX Core
- AndroidX AppCompat
- Jetpack Compose
- Jetpack Lifecycle
- DataStore Preferences
- AccessibilityService
- WorkManager

## Setup

1. Clone the repository:
   ```bash
   git clone https://github.com/Alexander04-dot/BetaBlocker-Android.git
   ```

2. Open the project in Android Studio

3. Build the project:
   ```bash
   ./gradlew build
   ```

4. Run on emulator or device:
   ```bash
   ./gradlew installDebug
   ```

## Permissions Required

Enable the Beta Blocker Accessibility Service in Android settings. The service uses an accessibility overlay, so no separate "Display over other apps" permission is required.

## Usage

1. Launch the app
2. Tap **Grant accessibility access** and enable the Beta Blocker service in Android settings
3. Return to the app and tap **Start screen detection**; use **Pause screen detection** to stop
4. Configure the censor style and sensitivity in **Censor settings**

## Development Roadmap

- [ ] Connect custom profiles, rules, and uploaded censor images to live detection
- [ ] Screen recording with censorship applied
- [ ] Custom content filtering rules
- [ ] Performance optimization
- [ ] App whitelisting/blacklisting
- [ ] User gesture controls for quick toggle
- [ ] Cloud sync for settings

## License

MIT License

## Author

Alexander04-dot

## Disclaimer

This is an educational project inspired by Isla2D's Beta Blocker. Use responsibly and in compliance with your device's terms of service.
