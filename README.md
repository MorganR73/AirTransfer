<p align="center">
  <img src="assets/logo.png" alt="AirTransfer logo" width="120" />
</p>

<h1 align="center">AirTransfer</h1>

<p align="center">
  Move screenshots, files and links between nearby Android devices with a simple hand gesture.
</p>

<p align="center">
  <b>🛜❌ File transfers do not use your mobile data.</b><br />
  Everything is sent directly from one device to the other, so no data plan and no internet connection are needed to transfer.
</p>

---

## ✨ Features

- 🤏 **Gesture-based transfer**: grab on one phone, drop on another
- 📤 **Share to AirTransfer**: send links and any file type from other apps, including multiple files at once
- 🖼 **Screenshot transfer**: grab with nothing attached to send what is on your screen
- 📡 **Offline, device to device**: powered by Google Nearby Connections, no AirTransfer server and no mobile data used for transfers
- 🔗 **Smart links**: TikTok, YouTube and Instagram links open automatically; other links ask first
- ✅ **Confirmation for large files**: the receiver is asked before accepting more than 100 MB
- ✖️ **Cancel** a transfer while it is running
- 🎬 **Transfer animations** and an in-app preview for received files
- 🕘 **Transfers and Files**, with total transferred and best speed (Mb/s)
- ⚡ **Quick Settings tile** to turn the service on and off
- 🔒 **WiFi Lock** (optional), plus a wake lock during transfers
- 🌐 **English (default) and Indonesian**
- 🌗 **Light and dark mode**
- 📁 **Custom storage location** (default: `Download/AirTransfer`)

## 🖥 Platform Support

| Transfer | Status |
| --- | --- |
| Android ↔ Android (7.0 and later) | ✅ Available |
| Windows | 🔜 Planned |
| Linux | 🔜 Planned |
| iOS | 🔜 Planned |

Google Play services is required. A transfer goes to **one receiver at a time**, and speed depends on both devices and their surroundings.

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
    <td align="center"><img src="docs/screenshots/files-light.png" alt="Files (light)" width="260" /></td>
    <td align="center"><img src="docs/screenshots/files-dark.png" alt="Files (dark)" width="260" /></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/transfers-light.png" alt="Transfers (light)" width="260" /></td>
    <td align="center"><img src="docs/screenshots/transfers-dark.png" alt="Transfers (dark)" width="260" /></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/settings-light.png" alt="Settings (light)" width="260" /></td>
    <td align="center"><img src="docs/screenshots/settings-dark.png" alt="Settings (dark)" width="260" /></td>
  </tr>
</table>

## 🚀 Getting Started

### Install

1. Go to the [Releases](../../releases) page.
2. Download the latest APK from the **Assets** section.
3. Allow installation from unknown sources if prompted, then install.
4. Open AirTransfer on **both** devices and grant the permissions it asks for (camera, nearby devices / location, overlay, and others it needs).
5. Keep Bluetooth and Wi-Fi turned on.

### Usage

1. Turn AirTransfer **On** on both phones, then tap the bubble to start the camera.
2. To send a file or link, choose **Share → AirTransfer** in any app. To send your screen, skip this step.
3. On the **sender**, show an open hand to the camera, then make a grab (fist).
4. On the **receiver**, make a grab, then open your hand.
5. The transfer starts. Received items appear in **Transfers**.

## ⚠️ Project Status

**Current version: 1.2.7**

The core Android to Android experience is in place. Feedback is welcome, especially from older Android devices.

## 🛠 Build from Source

```bash
git clone https://github.com/MorganR73/AirTransfer.git
cd AirTransfer
npm install

# Download the MediaPipe hand landmarker model
mkdir -p android/app/src/main/assets
curl -fL -o android/app/src/main/assets/hand_landmarker.task \
  https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task

npx react-native run-android
```

Use physical Android devices, since nearby transfer and camera gestures can't be tested reliably on emulators. Testing a transfer needs two of them.

## 🤝 Contributing

Contributions are welcome! Please read the [Contributing Guide](CONTRIBUTING.md) before opening a pull request.

## 💬 Feedback

Found a bug or have a suggestion? Open an [issue](../../issues), or use **Criticism and suggestions** in the app's Settings.

## 📜 License

The source code is licensed under the [MIT License](LICENSE).

The **AirTransfer name and logo are not covered by the MIT License**. See [TRADEMARK.md](TRADEMARK.md) for details.
