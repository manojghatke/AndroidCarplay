# DriveDeck Connect

DriveDeck Connect is an Android 11+ two-phone dashboard/companion prototype. Install the same APK on both phones: one phone acts as the landscape dashboard, while the SIM-equipped phone supplies notification previews and media-session controls.

## Current features

- **Two roles in one APK:** Dashboard phone and Main phone companion.
- **Wi-Fi and Bluetooth transport:** local TCP on port 47832 or paired Bluetooth Classic RFCOMM.
- **Notification mirroring:** forwards supported Android notification titles and preview text from the main phone. When DriveDeck is selected as the Main phone's Android default dialer, Telecom call state is relayed and the dashboard can Answer, Reject and End calls.
- **Dashboard shortcuts:** Maps/navigation, music app, dialer and voice recognition.
- **Remote music controls:** previous, play/pause and next using active Android media sessions exposed by the music app.
- **Landscape dashboard:** dashboard role requests sensor-landscape orientation; companion role uses portrait.
- **Automatic reconnect:** the Main phone retries the selected Wi-Fi or Bluetooth link after a dropped connection while DriveDeck remains running.
- **Dial request:** dashboard can ask the main phone to open its dialer with a number; the user confirms the call on the main phone.

## Setup

1. Install the same debug APK on both Android 11+ phones.
2. On the phone used as the dashboard, open DriveDeck Connect and leave the role as **Dashboard**. Keep both phones on the same Wi-Fi network. The dashboard displays its local IP address.
3. On the SIM-equipped phone, select **Main phone**, enable DriveDeck notification access in Android Settings, enter the dashboard IP and tap **Connect using Wi-Fi**.
4. For Bluetooth, first pair both phones in Android Bluetooth settings. On the main phone enter the dashboard phone's Bluetooth MAC address and tap **Connect Bluetooth**.
5. Optional: on the Main phone, tap **Set DriveDeck as default dialer** and approve Android's system prompt to enable remote Answer/Reject/End call controls. You can decline this and continue using all other features.\n6. Start music on the main phone. Use the dashboard's previous/play-pause/next controls. The music app must expose an active Android media session.
7. Send a test SMS or messaging notification to the main phone to verify notification mirroring.

## Important Android limitations

- **Call control:** cellular Answer, Reject and End commands are available only after the user explicitly selects DriveDeck as the default dialer on the SIM-equipped Main phone. The user can restore their previous dialer in Android Settings. This does not itself route call audio to the dashboard phone or implement Bluetooth HFP; use the car's normal Bluetooth hands-free pairing for audio.
- **SMS / WhatsApp replies:** notification previews can be mirrored when the source app allows previews. A quick-reply field appears for notifications exposing Android RemoteInput; actual sending depends on the app.
- Media transport commands work only with apps that publish active media sessions and allow the notification-listener service to control them.
- Notification access is powerful. Notification content travels over the local Wi-Fi or paired Bluetooth link. The application-level message stream is Base64 framed, **not encrypted**. Use a trusted private network and avoid forwarding sensitive previews.
- This is not a certified Android Auto receiver and does not project Android Auto onto a vehicle head unit. Use safely and obey local hands-free laws.

## Build on Windows 11

1. Install Android Studio with Android SDK Platform 35 and JDK 17.
2. Clone this repository:
   `git clone https://github.com/manojghatke/AndroidCarplay.git`
3. Open the cloned folder in Android Studio. The Android application module is `app`.
4. Allow Gradle sync, then choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds the debug APK on pushes to `main`, pull requests and manual workflow dispatch. Download the `DriveDeck-debug-apk` artifact from the workflow run.

## Project status

This is an actively developed prototype. The project now has a standard Gradle Android application module and CI workflow. Builds and device behavior still need verification on physical Android 11+ phones; no claim is made that every phone manufacturer or messaging app behaves identically.
