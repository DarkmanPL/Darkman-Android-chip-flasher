# Darkman Flash

**Author — Darkman** · Android 8.0+ · USB OTG · 0.2.0-alpha · English

Flash, inspect and back up ESP and Beken boards from an Android phone. This experimental build supports CH340, CP210x and Espressif USB Serial/JTAG. Test on a spare low-voltage board before working on an installed device.

## Install

Download the versioned APK from **Releases**. Verify its SHA-256 against the matching release checksum before installation. Alpha builds use a local test certificate. Export backups before uninstalling or switching signing keys.

## Offline firmware

Open **Flash → Manage offline firmware**. Select individual images or the entire catalogue. **Download to app** keeps verified images in private storage. **Save to app + choose folder** also writes user-visible copies through the Android folder picker. Select an existing saved item again to export it without downloading it again. Earlier ESPHome cache entries with matching hashes remain usable.

| Project | Version | Images |
| --- | --- | --- |
| [ESPHome Web](https://github.com/esphome/firmware/tree/26.9.2/esphome-web) | 26.9.2 | All nine targets |
| [Tasmota](https://github.com/arendst/Tasmota/releases/tag/v16.1.0) | 16.1.0 | ESP8266 and five ESP32 targets |
| [OpenBeken](https://github.com/openshwprojects/OpenBK7231T_App/releases/tag/1.18.329) | 1.18.329 | BK7231N, BK7231T and BK7238 |

Images come from the original projects. The app checks pinned SHA-256 digests on download and before installation. Reopen **Flash** to choose a saved version or a local BIN/UF2. The chip is checked again before writing.

## First connection

1. Disconnect mains completely. Never connect UART to an energised mains product. Use a stable isolated 3.3 V supply and 3.3 V UART logic. Cross RX and TX and connect ground. Avoid powering a module from two sources.
2. Select the family in **Flash**. Automatic ESP download mode uses [DTR/RTS](https://docs.espressif.com/projects/esptool/en/latest/esp32c3/advanced-topics/boot-mode-selection.html) on supported bridges or the native Espressif USB Serial/JTAG sequence. Boards without boot wiring need manual mode. For UART0 hold BOOT through reset and release BOOT. If USB disconnects during reset, reconnect, disable automatic mode and retry with manual BOOT. For Beken use UART1 and briefly ground CEN during connection.
3. Choose **Identify chip & memory** first. Then run **Back up flash** twice and export the results from **Files**. Compare the exported digests. Stop on mismatched reads. Keep backups private.
4. Choose **Install selected firmware**. Keep USB connected, power stable and the app in the foreground. A 4 MiB read at 115200 baud takes at least six minutes. Writes and verification take additional time.
5. For ESPHome reset into normal boot, join the ESPHome Web access point and select a 2.4 GHz network. Try http://192.168.4.1/ if the [setup portal](https://esphome.io/components/captive_portal/) does not appear. Use a trusted network. In Home Assistant check **Settings → Devices & services** or add ESPHome by IP. Adopt the device in ESPHome Device Builder. Configure API encryption, authenticated OTA and the actual GPIO layout before deployment.

## Privacy and diagnostics

Open **Logs** during downloads or UART operations to see progress, checked responses and verification results. The latest 300 events stay in memory for this session. Logs omit raw payloads and target MACs. No analytics. Network access is used for firmware downloads. The app does not upload backups.

New backup names include chip, coverage, target MAC when readable and local date/time. The display uses HH:mm and the filename uses HH-mm. Repeated reads within one minute get a numeric suffix. Older digest-named backups remain readable. Exported names identify the target and contents may include credentials. Never post them in issues.

## Compatibility and limitations

| Family | Input | Backup and erase |
| --- | --- | --- |
| ESP8266 | UART BIN, including standard Tasmota. ESPHome profile esp01_1m | Full flash |
| ESP32, S2, S3, C3, C6 | Merged factory BIN at 0, table at 0x8000, app at 0x10000 | Full flash |
| BK7231N, BK7238 | Standard Tuya layout, matching OpenBK UA or QIO BIN, or supported LibreTiny UF2 | Full read, application erase/restore only |
| BK7231T | Same Tuya layout with a recognised bootloader | Read from 0x11000, application erase/restore only |

- Beken application range is [0x11000, 0x132000). Factory calibration, bootloader and other regions are preserved. QIO files contribute only the application range. UF2 import expects the generic Tuya board, app partition and matching RBL trailer.
- Use only trusted UART binaries for your exact board. Do not use OTA images, secure boot or encrypted flash devices. ESP8266 validation covers the initial boot image. Verification compares written bytes. It does not prove that the application boots.
- A backup is saved automatically before destructive actions. Restore from the app library only to the same module. New ESP backups with readable MACs are checked against the target. Beken, legacy and unavailable-MAC cases require manual identity checks. External exports are for safekeeping and inspection. Uninstalling clears private copies.
- JEDEC flash identification reports up to 16 MiB. BK7231T uses its bootloader profile. 1 MiB equals 1024 KiB. SRAM figures are nominal. Embedded PSRAM detection covers known S2 and S3 eFuse values. External PSRAM and free heap require runtime diagnostics.
- Pin inspection supports signed CRC-8 OpenBeken CFG v1–4 and readable Tuya-style assignments. Verify results against the board, including active levels. Encrypted Tuya settings, complete schema conversion and SPI recovery are outside this alpha.

## Build and verification

Open the project in Android Studio with JDK 17+, Android platform 35 and Build Tools 35.0.0. The Gradle project uses AGP 8.9.2 and Gradle 8.11.1. Run `gradlew.bat :app:assembleDebug` on Windows.

For the standalone Windows build set JAVA_HOME and ANDROID_HOME in PowerShell 7. Run `./test.ps1` to validate all 18 fixtures and exercise parsers, reset sequences and simulated UART exchanges. Run `./build.ps1` to compile with javac, aapt2 and D8, align and test-sign the APK and verify the package. Local tool directories under .build are selected when available. Hardware validation of automatic reset and writing is pending.

## Releases

After reviewing the build and source, commit the source and push a matching v-prefixed tag. Run `./publish.ps1 -Repository owner/repository` from that clean checkout with an authenticated GitHub CLI. Only the versioned APK and checksum are attached to the prerelease. Keep the signing key private. Use a permanent release key before stable distribution.

## Components and references

- [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android/tree/18be5076eac9609e05fc6f8eb8364c4c97a34695), MIT. Vendored Java sources with AndroidX IntDef and debug build flag references removed. Licence in app/src/main/assets/USB-LICENSE.txt.
- [Espressif flasher stub v2.2.0](https://github.com/espressif/esp-flasher-stub/releases/tag/v2.2.0), MIT option. Six JSON RAM loaders from esptool. Licence in app/src/main/assets/STUB-LICENSE.txt.
- [LibreTiny Beken reference](https://docs.libretiny.eu/docs/platform/beken-72xx/), [esptool](https://github.com/espressif/esptool), [bk7231tools](https://github.com/tuya-cloudcutter/bk7231tools), [BK7231GUIFlashTool](https://github.com/openshwprojects/BK7231GUIFlashTool) and [Tasmota flashing guide](https://tasmota.github.io/docs/Getting-Started/).
- Gradle wrapper distributed under the Apache License 2.0. Third-party components retain their respective licences.
