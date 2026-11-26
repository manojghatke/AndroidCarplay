# DriveDeck Connect

A two-phone Android dashboard/companion prototype for Android 11 (API 30) and newer.

## Phone roles
- **Dashboard phone:** starts a local TCP server on port 47832 and a paired Bluetooth Classic RFCOMM server. Keep DriveDeck open while using the dashboard.
- **Main phone:** retains its SIM and uses Android Notification Listener access to mirror supported notification title/text to the dashboard. Connect by entering the dashboard phone's Wi-Fi IP, or pair both phones in Android Bluetooth settings and enter the dashboard phone's Bluetooth MAC address as a fallback.

## Current functionality
- Two role modes in one APK (install the same APK on both phones).
- Local Wi-Fi TCP connection and paired Bluetooth Classic RFCOMM fallback.
- Notification title/body forwarding from apps that post Android notifications (including SMS and messaging apps when their notification previews are enabled).
- Dashboard clock, navigation launch, music app launch, phone dialer and voice shortcuts.
- Dashboard can request the main phone to open its dialer for a typed number.

## Setup
1. Install the same APK on both Android 11+ phones.
2. On the dashboard phone choose **Dashboard phone** and keep DriveDeck open. Connect both phones to the same Wi-Fi network; the dashboard shows its IP address.
3. On the main phone choose **Main phone companion**, enable DriveDeck notification access in Android Settings, then enter the dashboard IP and tap **Connect using Wi-Fi**.
4. If Wi-Fi is unavailable, pair the two phones in Android Bluetooth settings. Enter the dashboard phone's Bluetooth MAC address on the main phone and tap **Connect Bluetooth**.
5. Send a test notification to the main phone.

## Android limitations and privacy
- Notification access is a powerful user-granted permission. Notification content is sent over the local Wi-Fi or paired Bluetooth link; this starter does not use a cloud relay or analytics. The current prototype does not encrypt the application-level message stream, so use only on a trusted network and do not forward sensitive notification previews.
- Some apps hide notification previews, so their message text cannot be forwarded. This build mirrors notification text; it does not yet implement universal SMS/WhatsApp reply.
- Cellular call answer/reject requires a supported Bluetooth hands-free (HFP) implementation or a default-dialer/InCallService role. This build does **not** remotely answer or reject calls. A dial request opens the main phone's dialer for user confirmation.
- Android manufacturers may restrict background services/networking. Keep the app open during testing; battery optimization may need to be disabled manually.
- This is not a certified Android Auto receiver and does not project Android Auto onto a vehicle head unit. Use safely and obey hands-free laws.

## Build on Windows 11
1. Install Android Studio and JDK 17.
2. Clone: `git clone https://github.com/manojghatke/AndroidCarplay.git`
3. Open the project in Android Studio and allow Gradle sync.
4. Build > Build Bundle(s) / APK(s) > Build APK(s).
5. APK: `app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions also builds a debug APK on pushes to main.


Build revision: DriveDeck Connect two-phone transport prototype.
