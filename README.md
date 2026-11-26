# DriveDeck

A standalone, driver-friendly Android dashboard launcher for phones running Android 11 (API 30) and newer. This is not Android Auto or Apple CarPlay and does not project onto a vehicle head unit.

## Features
- Large clock and date dashboard
- One-tap Google Maps navigation launch
- Music app launch
- Phone dialer, contacts and voice search shortcuts
- Voice command shortcut (Android speech recognizer)
- Dark, high-contrast dashboard with large touch targets
- No API keys or paid services required

## Build on Windows 11
1. Install Android Studio (current stable) and its recommended Android SDK components.
2. Clone this repository: `git clone https://github.com/manojghatke/AndroidCarplay.git`
3. In Android Studio choose **Open**, then select the cloned project folder.
4. Allow Gradle sync to finish.
5. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
6. Find the APK at `app/build/outputs/apk/debug/app-debug.apk`.

You can also run the `Android CI` GitHub Actions workflow; it builds a debug APK and uploads it as an artifact.

## Requirements
- Android Studio with JDK 17
- Android SDK platform 35 (Gradle can download it when SDK licenses are accepted)
- Minimum supported phone version: Android 11 / API 30

## Permissions and privacy
The app uses no account, analytics, or location collection. Maps, music, dialer, contacts, and voice features hand off to Android apps using system intents. Contact lookup and phone calls are not performed automatically; the phone/contacts apps handle their own permissions and confirmation. Weather is not fetched in this starter build.

## Notes
DriveDeck is a phone dashboard, not an Android Auto receiver, and cannot replace Google's certified Android Auto system. Use it safely: configure destinations before driving and obey local hands-free laws.
