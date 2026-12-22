# Darkman Flash

**Author — Darkman** · Android 8.0+ · USB host · 0.1.0-alpha · English

Experimental Android UART programmer for personal devices. No hardware run has been completed. Test on a spare low-voltage development board first. Keep an independent recovery tool available.

## First connection

1. Use **Guide → Download all nine starters** on Wi-Fi for offline work. Starter images come from the [ESPHome Web 26.9.2 manifest](https://firmware.esphome.io/esphome-web/manifest.json). The app checks pinned SHA-256 values before use.
2. Disconnect the device completely from mains. Never attach UART to an energised mains product. Use an isolated, regulated supply suitable for the module, 3.3 V UART logic, a common ground and crossed TX/RX. Avoid powering a module from two sources. Use a USB-C OTG data adapter and one CH340 or CP210x bridge.
3. Choose the family on **Flash**. ESP uses UART0. Hold BOOT through reset and release BOOT. Beken uses UART1. Start the operation, grant USB access and pulse CEN to ground while waiting. Repeat the boot sequence for each command.
4. Choose **Identify chip & memory** first. Then run **Back up flash** twice and export the results from **Backups**. Identical images share a single file named using SHA-256. Stop on mismatched reads. Backup files may contain personal data. Do not post them publicly.
5. On a spare, compatible board choose **Install ESPHome starter** or select a local image. Keep the application visible, the screen on, power stable and USB connected. At 115200 baud a 4 MiB read takes at least six minutes. Writes and verification take additional time. There is no background service.
6. Reset into normal boot, join the ESPHome Web access point and select a 2.4 GHz network. Try http://192.168.4.1/ if the [setup portal](https://esphome.io/components/captive_portal/) does not open. Use an isolated trusted network for provisioning. In Home Assistant check **Settings → Devices & services**. Allow local discovery or add ESPHome by IP. Adopt the device in ESPHome Device Builder. Configure API encryption, authenticated OTA and the actual GPIO layout before deployment. Test one OTA update before reinstalling hardware. Generic firmware does not configure relays or sensors.

## Supported paths and boundaries

| Family | Input | Backup and erase |
| --- | --- | --- |
| ESP8266 | UART BIN, including standard Tasmota. ESPHome profile esp01_1m | Full flash |
| ESP32, S2, S3, C3, C6 | Merged factory BIN at 0, table at 0x8000, app at 0x10000 | Full flash |
| BK7231N, BK7238 | Standard Tuya layout, matching OpenBK _UA_ or _QIO_ BIN, or supported LibreTiny UF2 | Full read, application erase/restore only |
| BK7231T | Same Tuya layout with a recognised bootloader | Read from 0x11000, application erase/restore only |

- Beken application range is [0x11000, 0x132000). Factory calibration, bootloader and other regions are preserved. QIO files contribute only the application range. UF2 import expects the generic Tuya board, app partition and matching RBL trailer. Other layouts are rejected. An incompatible bootloader can prevent startup. No flash protection changes are attempted.
- Local filenames and headers cannot establish hardware compatibility. Only use trusted binaries for the exact board. Do not use OTA images, secure boot or encrypted flash devices. ESP8266 validation covers the initial boot image. Verification compares written bytes. It does not prove that the application boots.
- A backup is saved automatically before destructive actions. Restore from the app's local library only to the same physical module. There is no unique-device binding. External exports are for safekeeping and inspection. The app does not import arbitrary backups for restoration. Uninstalling clears private copies.
- JEDEC flash size is read where available, up to 16 MiB. BK7231T uses its bootloader profile. SRAM figures are nominal. Embedded PSRAM detection covers known S2 and S3 eFuse values. External PSRAM and free heap require runtime diagnostics.
- Pin inspection supports signed CRC-8 OpenBeken CFG v1–4 and readable Tuya-style assignments. Role numbers without names are shown numerically. Verify results against the board, including active levels. Encrypted Tuya settings, general Tuya schema conversion, full BK7231GUIFlashTool feature parity, SPI recovery and other chip families are outside this alpha.
- No analytics. Network access is used for ESPHome starter downloads. Firmware, Wi-Fi details and backups are not uploaded by the app.

## Build and verification

Open the project in Android Studio with JDK 17+, Android platform 35 and Build Tools 35.0.0. The Gradle project uses AGP 8.9.2 with Gradle 8.11.1. Run `gradlew.bat :app:assembleDebug` on Windows. The included APK was built with the standalone PowerShell path, not Gradle.

Set JAVA_HOME and ANDROID_HOME for PowerShell 7. Run `./test.ps1` to fetch the nine fixtures, verify hashes and exercise parsers and simulated UART exchanges. Run `./build.ps1` to compile with javac, aapt2 and D8, align and test-sign the APK, then verify the package. Local tool directories under .build are selected when available. Do not publish the temporary test key. Use a permanent private release signing key for public releases. The source archive excludes build caches, signing keys and firmware downloads.

## Components and references

- [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android/tree/18be5076eac9609e05fc6f8eb8364c4c97a34695), MIT. Vendored Java sources with AndroidX IntDef and debug build flag references removed. Licence in app/src/main/assets/USB-LICENSE.txt.
- [Espressif flasher stub v2.2.0](https://github.com/espressif/esp-flasher-stub/releases/tag/v2.2.0), MIT option. Six JSON RAM loaders from esptool. Licence in app/src/main/assets/STUB-LICENSE.txt.
- [ESPHome project](https://github.com/esphome/firmware/tree/26.9.2/esphome-web), [LibreTiny Beken reference](https://docs.libretiny.eu/docs/platform/beken-72xx/), [esptool](https://github.com/espressif/esptool), [bk7231tools](https://github.com/tuya-cloudcutter/bk7231tools), [BK7231GUIFlashTool](https://github.com/openshwprojects/BK7231GUIFlashTool) and [Tasmota flashing guide](https://tasmota.github.io/docs/Getting-Started/).
- Gradle wrapper distributed under the Apache License 2.0. Third-party components retain their respective licences. No public licensing decision is made for the original application code.
