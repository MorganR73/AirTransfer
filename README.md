<p align="center">
  <img src="assets/logo.png" alt="AirTransfer logo" width="120" />
</p>

<h1 align="center">AirTransfer</h1>

<p align="center">
  Move files, documents and links between nearby Android devices, with a simple gesture.
</p>

---

## ✨ Features

- 🤏 **Gesture-based transfer**: share with a simple grab-and-release gesture
- 📡 **Bluetooth Low Energy** for finding nearby devices
- 📶 **Wi-Fi Direct** for fast file transfer
- 🕘 **History**: see everything received on your phone
- 🌐 **Change language**
- 🌗 **Dark / light mode**
- 📁 **Change storage location**: choose where received files are saved (default: `Download/AirTransfer`)

## 🖥 Platform Support

| Transfer | Status |
| --- | --- |
| Android ↔ Android | ✅ Available |
| Windows | 🔜 Planned |
| Linux | 🔜 Planned |
| iOS | 🔜 Planned |

For now, AirTransfer only supports transfers from **Android to Android**. The goal is to become more flexible and work across other platforms (Windows, Linux, and iOS) in the future.

## 📱 Screenshots

<table align="center">
  <tr>
    <th align="center">Light</th>
    <th align="center">Dark</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/home-light.png" alt="Home (light)" width="260" /></td>
    <td align="center"><img src="docs/screenshots/home-dark.png" alt="Home (dark)" width="260" /></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/history-light.png" alt="History (light)" width="260" /></td>
    <td align="center"><img src="docs/screenshots/history-dark.png" alt="History (dark)" width="260" /></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/settings-light.png" alt="Settings (light)" width="260" /></td>
    <td align="center"><img src="docs/screenshots/settings-dark.png" alt="Settings (dark)" width="260" /></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/settings-about-light.png" alt="Settings, About (light)" width="260" /></td>
    <td align="center"><img src="docs/screenshots/settings-about-dark.png" alt="Settings, About (dark)" width="260" /></td>
  </tr>
</table>

## 🚀 Getting Started

### Install

1. Go to the [Releases](../../releases) page.
2. Download the latest APK from the **Assets** section.
3. Allow installation from unknown sources if prompted, then install.
4. Open AirTransfer on **both** Android devices and grant the permissions it asks for (such as camera and nearby devices / location, which are needed for gesture detection and device discovery).

### Usage

1. Open AirTransfer and turn it **On** on the Home screen, so the phone can send and receive.
2. On the **sender**, show an open hand to the camera, then make a grab gesture.
3. On the **receiver**, make a grab gesture, then open your hand.
4. The transfer starts automatically. Received files, documents and links show up in **History**, and you choose what to open.

> Transfers need two physical Android devices.

## ⚠️ Project Status

**Current version: 1.0.1-beta**

This release already includes the core features of AirTransfer from Android to Android.
The **UI design is subject to change**, and the **service bubble** is still in its early stages (Mid-Fidelity).

## 🛠 Build from Source

```bash
git clone https://github.com/MorganR73/AirTransfer.git
cd AirTransfer
npm install
npx react-native run-android
```

Run it on a physical Android device, since Bluetooth LE, Wi-Fi Direct, and camera-based gestures can't be tested reliably on emulators.

## 🤝 Contributing

Contributions are welcome! Please read the [Contributing Guide](CONTRIBUTING.md) before opening a pull request.

## 💬 Feedback

Found a bug or have a suggestion? Open an [issue](../../issues), or use **Criticism and suggestions** in the app's Settings.

## 📜 License

The source code is licensed under the [MIT License](LICENSE).

The **AirTransfer name and logo are not covered by the MIT License**. See [TRADEMARK.md](TRADEMARK.md) for details.
