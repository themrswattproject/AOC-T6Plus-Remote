# AOC T6Plus Remote

Experimental Android BLE HID remote-control project for testing whether a POCO X6 Pro can act as a Bluetooth Low Energy HID peripheral for the AOC T6Plus projector.

## Known observations from the original remote
- Advertised name: `BT-IR Remote`
- BLE HID service: `0x1812`
- Vendor services observed: `0xAE40` and `0xAE30`
- GATT connection and service discovery succeeded in nRF Connect.

These observations do not yet prove that the projector accepts a phone as a BLE HID peripheral. Pairing, HID report descriptors, advertising behavior, and key mappings require on-device testing.

## Build
Open this project in Android Studio, or use the **Build APK** GitHub Actions workflow. The workflow publishes a debug APK as an artifact.
