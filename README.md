# Naukri Auto Updater (Android)

This project provides two automation options to refresh your Naukri profile:

- A WebView-based injector that loads the Naukri profile page and injects `content.js` from the app's `assets` folder.
- A basic `AccessibilityService` that can interact with the native Naukri app when enabled by the user.

Security & privacy notes:
- The app does not send any data externally. There are no network endpoints configured other than loading the Naukri website in the WebView.
- Automation only runs after you explicitly give consent in the app UI.
- Accessibility automation will only act on packages that contain the string "naukri" in the package name and only after you enable the service in system settings.

How to build:
1. Open this folder in Android Studio: `android_app`.
2. Let Gradle sync and install required SDK components.
3. Build and install on your device or emulator.

How to use:
1. Launch the app and check the consent checkbox.
2. Tap "Open Naukri in WebView and Inject Script" to open the in-app WebView and inject the automation script.
3. Or, enable the accessibility service: tap "Open Accessibility Settings" and enable `NaukriAccessibilityService`.

Limitations:
- The AccessibilityService is intentionally minimal and may need tuning for the Naukri app's actual view structure.
- The WebView approach operates inside the app and cannot control the official Naukri app.
