# Darkman Android chip flasher

**Author — Darkman** · Android 8.0+ ARM64 · USB OTG · English

Flash, inspect and back up ESP and Beken boards from an Android phone. This experimental build supports CH340, CP210x and Espressif USB Serial/JTAG. Test on a spare low-voltage board before working on an installed device.

This application is developed as needed with the help of AI tools. It has not been fully tested. [Feedback and bug reports](https://github.com/DarkmanPL/Darkman-Android-chip-flasher/issues) and contributions are welcome. Never attach raw firmware dumps or credentials.

The optional drivers build on [BK7231GUIFlashTool by openshwprojects](https://github.com/openshwprojects/BK7231GUIFlashTool/releases/tag/v396). Its desktop tool also informed the flashing workflow and Tuya pin naming. See the [source credits](app/src/main/assets/SOURCES.txt) and **Guide → Open source licenses** for component details.

## Install

Download the versioned APK from [Releases](https://github.com/DarkmanPL/Darkman-Android-chip-flasher/releases). Verify its SHA-256 against the matching release checksum before installation. Builds use a local test certificate. Export backups before uninstalling or switching signing keys.

**Package change** — Android installs `pl.darkman.flasher` alongside the old app. Export old backups before uninstalling. Private files, restore metadata and settings do not migrate automatically.

## Files and logs

Each backup has a row of actions for Restore/Upload, Rename, Export, Share and Delete. Restore checks the original metadata for automatic profiles. Manual SPI uploads check the digest and capacity. Other manual dumps require a platform-specific image. Share opens the Android chooser with temporary read access to a copy. Anyone receiving the file may retain it. Delete removes only the private original. The Logs tab can export or share a text snapshot.

## Guide and pinouts

Select a module in **Pinouts → Module pinouts**. Tap the image to enlarge it, then pinch to zoom or drag to pan. The app includes 55 offline diagrams. The preview and full-screen view use the same content bounds. Chip, flash placement, SRAM and PSRAM below each diagram describe typical hardware. These figures are independent of live device detection. Some board names cover several memory configurations. Match the exact board, orientation and revision before wiring. Header names describe connections and do not guarantee that each GPIO is available to applications.

- 49 board SVGs from [LibreTiny](https://docs.libretiny.eu/boards/), including [WB3S](https://docs.libretiny.eu/boards/wb3s/) and [CB3S](https://docs.libretiny.eu/boards/cb3s/). MIT notice in app/src/main/assets/LIBRETINY-LICENSE.txt.
- ESP header diagrams based on [Ai-Thinker](https://docs.ai-thinker.com/_media/esp8266/esp8266_series_modules_user_manual_en.pdf), [ESP32-C3 Super Mini](https://www.th3dstudio.com/wp-content/uploads/2024/05/ESP32-C3-SuperMini-datasheet.pdf), [ESP32-C3-DevKitM-1](https://docs.espressif.com/projects/esp-dev-kits/en/latest/esp32c3/esp32-c3-devkitm-1/user_guide.html) and [ESP32-S3-DevKitC-1 v1.1](https://docs.espressif.com/projects/esp-dev-kits/en/latest/esp32s3/esp32-s3-devkitc-1/user_guide_v1.1.html).

### Memory references

The baseline for module data is the [LibreTiny board catalogue](https://docs.libretiny.eu/boards/). Some profiles report the RAM available to a platform instead of the total physical memory. Check the exact module and suffix. See [Tuya T1-3S](https://developer.tuya.com/en/docs/iot/T1-3S-Module-Datasheet?id=Keesax53r0r2d), [Tuya T1-U-HL](https://developer.tuya.com/en/docs/iot/T1-U-HL-Module-Datasheet?id=Kdfp5j893qwxg), [Realtek RTL8720CM](https://www.realtek.com/Product/Index?cate_id=194&id=3937), [RTL8710BN](https://www.realtek.com/Product/Index?id=625) and the Espressif references above. “In package” means the flash sits inside the chip package. “External SPI” indicates a separate chip on the board or module.

## Extended profiles (experimental)

The public APK includes the original ESP and automatic Beken drivers. The other 33 entries in **Flash** require a separate protocol pack. The [upstream source](https://github.com/openshwprojects/BK7231GUIFlashTool/tree/e73f0d02ec8c507c05b66a4525dda022b3bdaf9f) has no clear redistribution licence for the complete package, so its drivers and loaders are excluded from the release. Review upstream terms before use.

The **Guide** links to the [driver source archive](https://codeload.github.com/openshwprojects/BK7231GUIFlashTool/zip/e73f0d02ec8c507c05b66a4525dda022b3bdaf9f). The ZIP itself cannot be imported. A personal build with embedded drivers also offers **Save included driver pack**.

1. On Windows with PowerShell 7.3+ and .NET SDK 8.0.416 run `./engine/pack.ps1` from the tagged checkout. It downloads the pinned source, checks its hash, builds the drivers, runs desktop tests and checks the resulting assembly digest.
2. Transfer `dist/Darkman-drivers.dmpack` to Android and use **Files → Import protocol pack**. Alternatively build a personal APK with `./build.ps1 -LocalPack` after generating the pack.
3. Run **Files → Check installed drivers**. This checks driver loading only. Android USB transfers and the ARM64 runtime still need hardware testing.
4. Select the exact profile manually. Follow the board's download procedure before each operation. Read twice and compare exported backups before erasing or writing. Use only a matching platform image at the correct offset. Extended profiles do not inherit automatic backup, chip matching or restore guarantees from the built-in drivers. Erase may destroy boot and calibration data.

| Interface | Profiles |
| --- | --- |
| Beken UART | BK7231M, BK7231N (T2, T34, BL2028N), BK7231T, BK7231U, BK7236 (T3), BK7238 (T1), BK7239N, BK7252, BK7252N (T4), BK7258 (T5) |
| CH341A SPI | Generic SPI and Beken SPI (D2 for CEN). Requires SPI mode 1a86:5512. CH340 UART cannot perform SPI transfers. |
| Bouffalo Lab | BL602, BL616/BL618, BL702 |
| ESWIN, Transa, GigaDevice, Lightning Semi, RDA | ECR6600, TR6260, GD32VW553, LN882H, LN8825, RDA5981 |
| Realtek | RTL8196C, RTL8710B, RTL8720DN, RTL87X0C, RTL8721DA, RTL8720E |
| WinnerMicro | W600 (write and erase only), W800/W803 |
| XRadio | XR806, XR809, XR872 (XF16) |
| ALi | M3801 classic (4 MiB read, .maincode.bin write, no standalone erase) |

## Offline firmware

Open **Flash → Manage offline firmware**. Each project and target defaults to its newest compatible release in the bundled catalogue. Tap the version to select a previous build. Selecting a version also ticks the target. Select all targets to download one chosen version for each. The list is a verified snapshot and does not poll upstream servers at launch. **Download to app** keeps verified images in private storage. **Save to app + choose folder** also writes user-visible copies through the Android folder picker. Select an existing saved item again to export it without downloading it again. Under **Saved on this phone**, use **Delete** next to one version to remove that download. This does not delete exported files or device backups. Earlier ESPHome cache entries with matching hashes remain usable.

The catalogue lists available versions of [ESPHome Web](https://github.com/esphome/firmware), [Tasmota](https://github.com/arendst/Tasmota) and [OpenBeken](https://github.com/openshwprojects/OpenBK7231T_App) before download.

Images come from the original projects. The app checks pinned SHA-256 digests on download and before installation. Reopen **Flash** to choose a saved version or a local BIN/UF2. The chip is checked again before writing.

## First connection with built-in drivers

1. Disconnect mains completely. Never connect UART to an energised mains product. Use a stable isolated 3.3 V supply and 3.3 V UART logic. Cross RX and TX and connect ground. Avoid powering a module from two sources.
2. Select the family in **Flash**. Automatic ESP download mode uses [DTR/RTS](https://docs.espressif.com/projects/esptool/en/latest/esp32c3/advanced-topics/boot-mode-selection.html) on supported bridges or the native Espressif USB Serial/JTAG sequence. Boards without boot wiring need manual mode. For UART0 hold BOOT through reset and release BOOT. If USB disconnects during reset, reconnect, disable automatic mode and retry with manual BOOT. For Beken use UART1 and briefly ground CEN during connection. Alternatively briefly cycle module power while waiting for the bootloader. Keep the USB adapter connected and avoid backfeeding through UART. Never power-cycle during a transfer.
3. Select 115200 baud (default), 230400, 460800 or 921600. Automatic profiles start at 115200 and switch for transfers. Manual drivers may require a fixed rate. Use 115200 if a higher rate fails. Choose **Identify chip & memory** first. Then run **Back up flash** twice and export the results from **Files**. Compare the exported digests. Stop on mismatched reads. Keep backups private.
4. Choose **Install selected firmware**. Keep USB connected, power stable and the app in the foreground. A 4 MiB read at 115200 baud takes at least six minutes. Writes and verification take additional time.
5. For ESPHome reset into normal boot, join the ESPHome Web access point and select a 2.4 GHz network. Try http://192.168.4.1/ if the [setup portal](https://esphome.io/components/captive_portal/) does not appear. Use a trusted network. In Home Assistant check **Settings → Devices & services** or add ESPHome by IP. Adopt the device in ESPHome Device Builder. Configure API encryption, authenticated OTA and the actual GPIO layout before deployment.

## Privacy and diagnostics

Open **Logs** during downloads or UART operations to see progress, checked responses and verification results. Entries appear oldest first. Scroll up to pause automatic scrolling and tap ↓ to resume at the newest entry. The latest 300 events stay in memory for this session. Logs omit raw payloads and target MACs. No analytics. Network access is used for firmware downloads. Guide links open in your browser. The app does not upload backups.

New backup names include chip, coverage, target MAC when readable and local date/time. Names use YYYY-MM-DD_HH-mm-ss. Use **Files → Rename** to change a stored backup name. Exported copies keep their previous names. Repeated reads within one minute get a numeric suffix. Older digest-named backups remain readable. Exported names identify the target and contents may include credentials. Never post them in issues.

## Built-in driver compatibility and limitations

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
## Pin inspector

Use **Files → Inspect pins** on a saved backup or **Pinouts → Open backup or JSON**. The inspector reads checksummed OpenBeken CFG data and searches original Tuya dumps for readable pin records, including nested, escaped and UTF-16LE settings. It labels supported functions and channel numbers. Multiple records may reflect earlier configurations. Check assignments and active levels against the PCB. Encrypted records require a readable configuration export. This does not implement every desktop extractor format.

## Build and verification

Run `./engine/prepare.ps1 -Jdk $env:JAVA_HOME` to prepare the ARM64 bridge and .NET runtime before opening the project in Android Studio with JDK 17+, Android platform 35 and Build Tools 35.0.0. The Gradle project uses AGP 8.9.2 and Gradle 8.11.1. Run `gradlew.bat :app:assembleDebug` on Windows.

For the standalone Windows build set JAVA_HOME and ANDROID_HOME in PowerShell 7. Run `./test.ps1` to validate all catalogue images and exercise parsers, reset sequences and simulated UART exchanges. Run `./build.ps1` to compile with javac, aapt2 and D8, align and test-sign the APK and verify the package. Local tool directories under .build are selected when available. Hardware validation of automatic reset and writing is pending.

## Releases

After reviewing the build and source, commit the source and push a matching vYYYY-MM-DD.N tag, incrementing N for each release on the same date. Run `./publish.ps1 -Repository owner/repository` from that clean checkout with an authenticated GitHub CLI. Only the public APK and checksum are attached to the release. Keep the signing key private. Use a permanent release key before stable distribution.

## Driver sources and authors

| Component | Origin and credit |
| --- | --- |
| Android USB UART transport, including CH34x, CP210x and CDC ACM | [Mik3y and usb-serial-for-android contributors](https://github.com/mik3y/usb-serial-for-android/graphs/contributors) |
| ESP flash stubs | [Espressif Systems and esp-flasher-stub contributors](https://github.com/espressif/esp-flasher-stub), with protocol reference from [esptool](https://github.com/espressif/esptool) |
| All extended UART profiles, Beken SPI and generic CH341A SPI profiles | [BK7231GUIFlashTool](https://github.com/openshwprojects/BK7231GUIFlashTool), by openshwprojects, divadiow, NonPIayerCharacter and [other contributors](https://github.com/openshwprojects/BK7231GUIFlashTool/graphs/contributors). See the [original flash drivers](https://github.com/openshwprojects/BK7231GUIFlashTool/tree/e73f0d02ec8c507c05b66a4525dda022b3bdaf9f/BK7231Flasher/Flashers) and [loader files](https://github.com/openshwprojects/BK7231GUIFlashTool/tree/e73f0d02ec8c507c05b66a4525dda022b3bdaf9f/BK7231Flasher/Floaders). Loader binaries retain their respective authorship. |
| Android interface, USB integration, JNI bridge and catalogue | Darkman, with AI-assisted development |

The [driver project file](engine/Engine.csproj) lists the selected sources, resources and exclusions. These credits describe provenance and do not imply endorsement or a new licence.

## Components and references

- [BK7231GUIFlashTool](https://github.com/openshwprojects/BK7231GUIFlashTool) supplies protocol sources and loaders for the optional local pack. The referenced upstream release and the pinned build revision are distinct. See `engine/pack.ps1` for the exact revision.
- [.NET runtime](https://github.com/dotnet/runtime) provides the managed driver runtime. Its license and third-party notices ship in the APK. [Zig](https://ziglang.org/) compiles the JNI bridge.
- [resvg-js](https://github.com/thx/resvg-js) renders the bundled PNGs during development. Run `node tools/render-pinouts.cjs` with that package installed after changing SVG sources, then run `java tests/CheckPinouts.java --bounds` to update the display bounds. The app uses the checked-in catalogue and images offline.

- [usb-serial-for-android](https://github.com/mik3y/usb-serial-for-android/tree/18be5076eac9609e05fc6f8eb8364c4c97a34695), MIT. Vendored Java sources with AndroidX IntDef and debug build flag references removed. Licence in app/src/main/assets/USB-LICENSE.txt.
- [Espressif flasher stub](https://github.com/espressif/esp-flasher-stub), MIT option. Six JSON RAM loaders from esptool. Licence in app/src/main/assets/STUB-LICENSE.txt.
- [LibreTiny Beken reference](https://docs.libretiny.eu/docs/platform/beken-72xx/), [esptool](https://github.com/espressif/esptool), [bk7231tools](https://github.com/tuya-cloudcutter/bk7231tools), [BK7231GUIFlashTool](https://github.com/openshwprojects/BK7231GUIFlashTool) and [Tasmota flashing guide](https://tasmota.github.io/docs/Getting-Started/).
- Gradle wrapper distributed under the Apache License 2.0. Third-party components retain their respective licences.
