██╗  ██╗██╗     ██╗ ██████╗██╗  ██╗
██║ ██╔╝██║     ██║██╔════╝██║ ██╔╝
█████╔╝ ██║     ██║██║     █████╔╝
██╔═██╗ ██║     ██║██║     ██╔═██╗
██║  ██╗███████╗██║╚██████╗██║  ██╗
╚═╝  ╚═╝╚══════╝╚═╝ ╚═════╝╚═╝  ╚═╝

**A free, ad-free Android TV remote that puts your television controls right in your pocket.**

Klick transforms your Android phone into a universal smart TV remote. Discover compatible televisions over your local Wi-Fi network, connect directly, navigate your TV, control media playback, launch apps, and type using your phone's keyboard.

No subscriptions. No advertisements. No unnecessary accounts. Just your phone and your TV.

---

## ✨ Why Klick?

Most TV remote apps are filled with advertisements, subscriptions, and unnecessary features.

Klick takes a different approach.

- **Completely Free** — No subscriptions, premium unlocks, or hidden costs.
- **Zero Advertisements** — A clean experience without interruptions.
- **Local Connectivity** — Communicates with compatible TVs over your local network.
- **No Account Required** — No registration or sign-in.
- **Privacy Focused** — No cloud-based remote-control infrastructure.
- **Designed for Android** — A modern interface built around simplicity and usability.

---

## 🚀 Features

### 📡 Smart TV Discovery
Automatically discover compatible televisions connected to your local Wi-Fi network.

### 🎮 Multiple Remote Modes

| Mode | Description |
|---|---|
| D-pad | Navigate menus and control your TV |
| Touchpad | Navigate using touch gestures |
| Media | Control playback and media functions |
| Apps | Access supported TV applications |

### ⌨️ Phone Keyboard
Type directly on your television using your phone's keyboard. No more navigating individual letters with your TV remote.

### 📺 Multi-Platform Support
Designed with native communication protocols for multiple smart TV platforms.

### 🎨 Modern Interface
- Dark charcoal interface
- Teal accent system
- Glass-inspired UI components
- Haptic feedback
- Smooth animations
- Reduced-motion support

---

## 📺 Supported Smart TV Platforms

| TV Platform | Discovery | Pairing | Control |
|---|---|---|---|
| Android TV / Google TV | TLS + DIAL | 6-character pairing code | Native remote protocol |
| Samsung Tizen | WebSocket | TV authorization prompt | Remote commands + app launch |
| LG webOS | SSAP | TV pairing prompt | Remote, pointer + text input |
| Roku | ECP | Not required | Keypress + text input |

**Compatibility note:** Actual functionality can vary depending on TV model, firmware, and network configuration. Runtime pairing and control have not been verified across every supported device.

---

## 🔧 Tech Stack

| Technology | Purpose |
|---|---|
| Kotlin | Primary programming language |
| Jetpack Compose | Modern declarative UI |
| Material Design | UI components |
| Room Database | Local data persistence |
| Hilt | Dependency injection |
| Coroutines | Asynchronous operations |
| Gradle Kotlin DSL | Build configuration |
| Android Networking APIs | Local network communication |

---

## 🏗️ Project Architecture

```text
app/src/main/java/com/unimoteclone/
│
├── data/
│   ├── dao/
│   ├── entity/
│   ├── database/
│   ├── network/
│   └── repository/
│
├── di/
│
├── domain/
│   ├── model/
│   └── repository/
│
└── presentation/
    ├── component/
    ├── navigation/
    ├── screen/
    │   ├── discovery/
    │   ├── onboarding/
    │   ├── pairing/
    │   └── remote/
    │
    └── theme/
```

---

## 📋 Requirements

- Android Studio Koala (2024.1.1) or newer
- JDK 17
- Android SDK 34
- An Android device
- A compatible Smart TV
- Both devices connected to the same local Wi-Fi network

---

## ⚙️ Getting Started

### 1. Clone the repository

```bash
git clone https://github.com/itsaidenfx/Klick.git
```

### 2. Open the project

Open the cloned project in Android Studio.

### 3. Sync Gradle

Allow Android Studio to download the required dependencies and synchronize the project.

### 4. Build the application

**Windows:**

```powershell
.\gradlew.bat :app:assembleDebug
```

**macOS / Linux:**

```bash
./gradlew :app:assembleDebug
```

### 5. Install

The generated debug APK will be available at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install using Android Debug Bridge:

```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

---

## 🔐 Permissions & Privacy

Klick requires certain Android permissions to communicate with televisions on your local network.

| Permission | Purpose |
|---|---|
| Nearby Wi-Fi devices | Local device discovery |
| Location (older Android versions) | Required for certain Wi-Fi discovery APIs |
| Network access | Communicating with compatible televisions |
| Multicast | Local network device discovery |
| Vibration | Haptic feedback |

Klick is designed around local network communication rather than cloud-based remote control.

The application does not require user registration or an account.

---

## 🛣️ Project Vision

Klick aims to make controlling a Smart TV from an Android phone simple, accessible, and frustration-free.

The long-term vision is to create a reliable, lightweight, and genuinely free TV remote experience without the unnecessary complexity found in many existing remote-control applications.

---

## 🤝 Contributing

Contributions, bug reports, feature suggestions, and improvements are welcome.

If you find a problem or have an idea that could improve Klick, feel free to open an issue or submit a pull request.

---

## 📄 License

This project includes a LICENSE file. Please refer to it for the applicable licensing terms.

---

## ⚠️ Disclaimer

Klick is an independent, unofficial application and is not affiliated with, endorsed by, or sponsored by Google, Android, Samsung, LG, or Roku.

All trademarks and product names belong to their respective owners.

---

**Klick — Your TV. Your Phone. One Connection.**

Made with ❤️ for a better TV experience.
