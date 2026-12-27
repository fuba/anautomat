## Live Monitor

Watch a text stream of automation events on another device. Open **Live Monitor** in Settings or the floating menu before starting a Goal. Choose Wi-Fi, Bluetooth LE or both.

- Scan the Wi-Fi QR on the same trusted LAN, or open the [Bluetooth pairing page](https://fuba.github.io/anautomat/live/) in a Web Bluetooth browser.
- Filter events, pause scrolling and follow decision latency. Input contents, screenshots and free-form logs stay out of the stream.
- Sharing is off by default. Opening the sharing screen pauses active automation. Closing it keeps the session available across runs. Stop sharing to invalidate links. Local traffic can be observed, so use trusted networks and devices.

Wi-Fi streaming and BLE advertising were tested on an emulator. Physical BLE notification delivery remains unverified. See the [setup and privacy guide](https://github.com/fuba/anautomat/blob/v1.7.0-beta.11/docs/live.md).

Enable **Include beta updates** in **Settings → Updates** or install **anautomat.apk** below over your existing release.
