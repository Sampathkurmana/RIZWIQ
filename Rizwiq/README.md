# XShield Firebase Splitting Overview

To bypass Firebase Spark tier limitations (such as concurrent connection caps, read/write quotas, and real-time synchronization throughput restrictions), the XShield ecosystem has been refactored to distribute its features across **four independent Firebase projects**. 

This document serves as the guide for the mapping between the configuration files, Firebase projects, functional modules, and the respective developer emails used to register them.

---

## 📋 Firebase Project Mapping Table

| Configuration File | Secondary App Name | Firebase Project ID | Purpose / Implemented Functions | Developer Email |
| :--- | :--- | :--- | :--- | :--- |
| **`google-services.json`**<br>(also `google-services1.json`) | *Default* (Core App) | `xsheild-3973c` | • Core pairing codes and authentication<br>• Realtime location logs & GPS tracking<br>• Presence telemetry and heartbeat statuses<br>• Primary device document registrations | *(Please insert Email here)* |
| **`google-services2.json`** | `webrtc_app` | `thinkindex-official` | • WebRTC signaling (offers, answers, ICE candidates)<br>• Real-time touch gesture injection control commands | *(Please insert Email here)* |
| **`google-services3.json`** | `sync_app` | `xshield3` | • Sync database (`live_sms_logs`, `live_call_logs`) <br>• Firestore sync data (SMS history, Call logs list, Contacts, Apps installed list, Notification logs)<br>• Call blocking configurations and blocker rules | *(Please insert Email here)* |
| **`google-services4.json`** | `media_app` | `xshield4-a6b04` | • Base64 screenshots and status records<br>• Voice/Audio recordings<br>• File explorer directory indexes, file previews, and download streams<br>• Captured photos logs | *(Please insert Email here)* |

---

## 🛠️ Folder Configuration

Each project's configuration files are placed in the root of the respective modules:
- Parent App module: [app/](file:///c:/Users/Sampath%20Kurmana/AndroidStudioProjects/xshield%202.0/Xshield/app)
- Child Agent module: [childagent/](file:///c:/Users/Sampath%20Kurmana/AndroidStudioProjects/xshield%202.0/Xshield/childagent)

At build time, the Gradle copy task (`copyFirebaseConfigs`) automatically places these config files into the `assets` folder of each application. 

The `FirebaseConfigManager` class dynamically reads these JSON assets, registers the multiple custom `FirebaseApp` instances on startup, and automatically signs in anonymously to each project to ensure seamless authorization.

---

## 🛡️ Robust Fallback Mechanism

If any secondary configuration file (such as `google-services2.json`) is missing from the assets folder at runtime, **the application will automatically and gracefully fall back to the default Firebase project (`google-services.json`)** for that particular feature. This ensures the app is fully functional even if you only have a partial Firebase setup initialized!
