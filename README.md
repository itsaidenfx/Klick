# Klick MAIN — Android TV Remote

Klick MAIN is the original Klick TV remote app: a free, ad-free Android remote that controls TVs on your local Wi-Fi network. No accounts, no cloud, no subscriptions.

> **Note:** SABER cybersecurity toolkit integration removed for open source release. This is the plain TV remote app only.

## Features

- **Local network only** — discovers TVs on your Wi-Fi; no cloud services or sign-in
- **Phones as a keyboard** — tap the keyboard button in the remote header to type on the TV from your phone
- **Four remote modes** — D-pad, touchpad, media, and apps, swipeable with a floating tab dock
- **Real TV protocols** — native support for Android TV / Google TV, Samsung, LG webOS, and Roku TVs
- **Phone-sized design** — dark charcoal theme with a teal accent, glass surfaces, haptic keys, and reduced-motion support

## Supported TVs

| Platform | Discovery | Pairing | Control |
|----------|-----------|---------|---------|
| Android TV / Google TV | TLS 6467 + DIAL 8008 probe | 6-character code shown on the TV | TLS 6466 (protobuf remote protocol) |
| Samsung (Tizen) | WebSocket 8001/8002 probe | Allow prompt on the TV (token saved) | WebSocket remote + app launch |
| LG (webOS) | SSAP port 3000 probe | Pairing prompt on the TV (client key saved) | SSAP remote, pointer socket, IME text |
| Roku | ECP port 8060 probe | None | ECP keypress and literal text |

Text input requires a search box or text field to be open and focused on the TV. Runtime pairing, key presses, and text input have not been verified against every TV model.

## Project structure

```
app/src/main/java/com/unimoteclone/
├── data/
│   ├── dao/ entity/ database/   # Room storage for saved TVs and settings
│   ├── network/                 # Discovery, pairing, and per-TV protocols
│   └── repository/              # Repository implementations
├── di/                          # Hilt modules
├── domain/
│   ├── model/                   # Remote commands, TV models, settings
│   └── repository/              # Repository interfaces
└── presentation/
    ├── component/               # Shared UI: glass surfaces, D-pad, tab dock, cards
    ├── navigation/              # Onboarding → discovery → pairing → remote
    ├── screen/                  # Onboarding, discovery, pairing, remote + phone keyboard
    └── theme/                   # Color scheme, typography, motion tokens
```

## Requirements

- Android Studio Koala (2024.1.1) or newer
- JDK 17
- Android SDK 34
- A phone on the same Wi-Fi network as the TV

## Building

Open `Klick_MAIN` in Android Studio and let Gradle sync, or build from the command line:

```bash
# Windows
gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it with `adb install` or run it from Android Studio.

## Permissions

- **Nearby Wi-Fi devices** (Android 13+) or **Location** (Android 12 and below) — needed to find TVs on the local network
- **Network / Wi-Fi / multicast** — SSDP discovery and local connections to the TV
- **Vibrate** — haptic feedback on remote keys

`res/xml/network_security_config.xml` permits cleartext HTTP on the local network, which Roku ECP and DIAL discovery require.

## Open-source notes

- `local.properties` in this folder points at the local Android SDK and is machine-specific; exclude it from any public repository.
- No license file is bundled yet — add one before publishing.

---

Klick MAIN is an unofficial remote and is not affiliated with Google, Samsung, LG, or Roku. Protocol details may change without notice.
