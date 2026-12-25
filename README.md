<p align="center">
  <img src="assets/body-weigh-logo.png" alt="Body Weigh — Your Hardware, Your Data, Your Analytics" width="220" />
</p>

# Body Weigh — Local-First BLE Weight & BMI Tracker

**Your Hardware · Your Data · Your Analytics**

A local-first toolkit for reading weight, BMI, and full bioimpedance body composition from Bluetooth Low Energy (BLE) smart weigh scales — with zero vendor cloud servers.

> **Hardware Compatibility:** Tested and verified with **`SSW526`** and compatible BLE weigh scales (AC 27 / `0xFFB0` scales, sibling 8-byte `AC 02` scales, and standard Bluetooth SIG Weight Measurement `0x2A9D` scales). See [Adapting for Other BLE Weigh Scales](#adapting-for-other-ble-weigh-scales) below to configure a different scale's BLE name, address, UUIDs, or packet layout.

Includes two clients sharing the same BLE protocol and body composition engine:
1. **Android App (`rust-core/` + `android-app/`)** — Native Kotlin (Jetpack Compose + Vico charts) frontend backed by a **Rust** core (BLE packet decoding, clinical body composition math, local SQLite storage, and A4 PDF report generation via Mozilla **UniFFI**).
2. **macOS Python CLI (`src/weigh_scale/`)** — `uv` + `bleak` CoreBluetooth CLI for MacBook with local device pairing, multi-user profiles, and per-user CSV/JSONL logging.

---

## Repository Layout

```text
weigh_scale/
├── rust-core/                          # Rust core (BLE codec, BMI/WLA07/Janssen/4C, SQLite, PDF, UniFFI)
├── android-app/                        # Android Gradle app (Kotlin, Jetpack Compose, Vico, BLE, Drive sync)
├── build_rust.sh                       # Cross-compiles rust-core (.so) via cargo-ndk & generates Kotlin bindings
├── docs/body-composition-literature.md # Equations & peer-reviewed scientific references
├── src/weigh_scale/                    # macOS Python BLE CLI (bleak + rich)
└── tests/                              # Python unit tests (pytest)
```

---

## Android App — Installation Guide

### Requirements on Your Phone
- **Android 8.0 (API 26) or newer** with Bluetooth Low Energy (BLE) support (`arm64-v8a` phone or `x86_64` emulator).
- Bluetooth turned **ON** (on Android 8–11, Location services must also be enabled for BLE scanning; on Android 12+, scanning uses `neverForLocation` and does not require Location).

### Option A: Install via USB (`adb`) — Recommended
1. On your Android phone, enable **Developer Options**:
   - Open **Settings → About phone** and tap **Build number** 7 times.
2. Enable **USB debugging**:
   - Open **Settings → System → Developer options → USB debugging**.
3. Connect your phone to your Mac via USB and tap **Allow** on the USB debugging prompt.
4. Verify your phone is detected and install the APK:
   ```bash
   adb devices
   adb install -r android-app/app/build/outputs/apk/debug/app-debug.apk
   ```

### Option B: Direct APK Sideload (Without USB)
1. Copy `android-app/app/build/outputs/apk/debug/app-debug.apk` to your Android phone (e.g., via LocalSend, USB file transfer, or Drive).
2. Open the `.apk` file in your phone's **Files** app.
3. If prompted, allow **Install unknown apps** for your file manager and tap **Install**.

> **If you need to build the APK from source first**, see [Building the Android App from Source](#building-the-android-app-from-source) below.

---

## Android App — How to Use Every Feature

### 1. Create & Switch User Profiles
- Open **Body Weigh** on your phone. A default profile is created automatically on first launch.
- Tap the **`+`** icon in the top-right bar to add additional household members (e.g., a female or male profile with their **Name**, **Height in cm**, **Age**, and **Gender**).
- Each profile has its own **isolated SQLite weight history**, tailored scale handshake parameters, BMI/BMR/body-composition formulas, and separate PDF reports.
- When 2 or more profiles exist, tap any **profile chip** at the top of the **Composition** tab to switch users immediately.

### 2. Pair & Weigh In with Your BLE Scale
1. Make sure Bluetooth is turned **ON**.
2. Tap **Scan** in the BLE scale control card (grant **Nearby devices / Bluetooth** permissions when prompted on first run).
3. **Step barefoot onto the scale** (bare feet are required on the metal/ITO electrodes so the scale measures bioelectrical impedance; stepping on with socks/shoes still logs weight + BMI with Deurenberg estimates).
4. The app automatically discovers your scale, pairs to it locally, subscribes to notifications, sends the active profile handshake, and streams live weight.
5. Stay still for a few seconds after weight locks until the status shows **`Reading complete!`** — your reading is automatically saved to the local SQLite database.
6. **Switching scales:** Tap **Unpair** on the BLE card to forget the saved scale so the next scan discovers any compatible scale nearby.

### 3. Explore Your Body Composition Dashboard
The **Composition** tab calculates and displays all metrics locally on-device in Rust:
- **Switchable Light & Dark Theme:** Tap the **Sun / Moon** icon in the top bar at any time to switch between Light and Dark themes (saved automatically across restarts).
- **Dynamic Health-Zone Colors:** Both the page background (in Light and Dark modes) and hero profile banner smoothly adapt based on your **BMI** and **Visceral Fat Index**:
  - **Healthy Zone** (`BMI 18.5–24.9` and `Visceral Fat < 10`) — Emerald-Teal banner + soft mint background
  - **Underweight** (`BMI < 18.5` and `Visceral Fat < 10`) — Sky-Blue banner + soft ice-blue background
  - **Elevated** (`BMI 25.0–29.9` or `Visceral Fat 10.0–14.9`) — Amber-Orange banner + soft warm amber background
  - **High Risk** (`BMI ≥ 30.0` or `Visceral Fat ≥ 15.0`) — Crimson-Rose banner + soft blush background
- **Overview Card:** Weight (kg), **Body Score** (`0–100`), **BMI**, **Obesity Class**, and **Body Age** (with years older/younger delta).
- **Body Fat:** Body Fat %, Fat Mass (kg), Subcutaneous Fat %, Visceral Fat Index, and Obesity Level.
- **Muscle & Bone:** Muscle Mass (kg), Muscle Rate %, Skeletal Muscle %, Skeletal Muscle Mass (kg), Bone Mass (kg), and Weight Without Fat / Fat-Free Mass (kg).
- **Water & Protein:** Body Water %, Water Weight (kg), Protein Mass (kg), and Protein %.
- **Metabolism:** Basal Metabolic Rate (**BMR**, kcal/day) and **Ideal Body Weight** (kg).
- **Your Goal:** **Recommended Target Weight** (kg), **Weight Control**, **Fat Control**, and **Muscle Control** (`to lose` / `to gain` / `on target`).
- **Daily Nutrition:** Proportional 3-color macro bar and daily **Protein**, **Carbs**, and **Fats** targets (`g/day`).
- **How do we measure?:** Tap the bottom info card to read the scientific equations and peer-reviewed references in-app (full citations are also in [docs/body-composition-literature.md](docs/body-composition-literature.md)).

### 4. View Trends, Manage History & Inspect Raw BLE Packets
Switch to the **Trends & History** bottom tab:
- **Interactive Weight Trend Chart (Vico):** Filter your weight history by **`7D`**, **`30D`**, **`1Y`**, or **`All`** (requires at least 2 logged readings).
- **Summary Statistics:** Displays total **Entries**, **Min**, **Max**, **Avg**, and **Net Change** for the selected timeframe.
- **Delete Erroneous Entries:** Tap the red **trash icon** on any historical reading to remove it from SQLite.
- **Raw BLE Packet Inspector:** Shows the latest raw hex frame received from the scale for protocol debugging.

### 5. Export & Share Full PDF Report
- Tap the **Share icon** in the top bar (or **Export PDF** in **Trends & History**).
- Rust (`printpdf`) generates an offline A4 PDF containing:
  - Profile summary and trend statistics
  - Complete latest assessment (weight, BMI, Body Score, Body Age, impedance, fat/subcutaneous/visceral fat, muscle mass, skeletal muscle, bone mass, water, protein, BMR, ideal/target weight, weight/fat/muscle control, and daily nutrition macros)
  - Multi-page historical log table (`Date`, `Wt`, `BMI`, `Fat%`, `Mus`, `Bone`, `H2O%`, `Prot%`, `BMR`, `VFat`, `Imp`)
- Android's native **ShareSheet** opens automatically so you can save to Downloads, email, or message the PDF.

### 6. Backup to Google Drive (Optional)
- In **Trends & History**, tap **Drive Backup** to sign in with Google (`drive.file` scope — the app can only access files it uploads itself) and upload your local SQLite database (`weight_scale.db`).
- *Developer setup note:* For Google Sign-In to work on self-built APKs, create an Android OAuth 2.0 Client ID for package `com.example.weightscale` (with your debug/release SHA-1 fingerprint) in Google Cloud Console and enable the **Google Drive API**. All other app features work 100% offline without any Google Cloud setup.

---

## Adapting for Other BLE Weigh Scales

Out of the box, the app targets **`SSW526`** and compatible AC 27 / `0xFFB0` scales:
- **Advertised Name:** `SSW526`
- **Service UUID:** `0xFFB0` (`0000ffb0-0000-1000-8000-00805f9b34fb`)
- **Write Characteristic:** `0xFFB1` (`0000ffb1-0000-1000-8000-00805f9b34fb`)
- **Notify Characteristic:** `0xFFB2` (`0000ffb2-0000-1000-8000-00805f9b34fb`)
- **Manufacturer Company ID:** `0x27AC` (with built-in fallbacks for sibling `AC 02` and standard Bluetooth SIG Weight Scale `0x181D` / `0x2A9D`)

### Step 1: Discover Your Scale's BLE Name, Address & UUIDs
- **On macOS:** Step on your scale and run:
  ```bash
  uv run weigh-scale scan --all
  ```
  Note the device **Name**, **CoreBluetooth UUID / Address**, **Services**, and **Manufacturer Data**. Then dump its GATT table and live hex frames:
  ```bash
  uv run weigh-scale inspect --name "<YourScaleName>"
  # or by macOS CoreBluetooth UUID:
  uv run weigh-scale inspect --address "<UUID>"
  ```
- **On Android:** Use **nRF Connect for Mobile** (or the in-app **Raw BLE Packet** card in **Trends & History**) to inspect your scale's MAC address, Service UUID, Notify/Write Characteristic UUIDs, and live hex bytes while stepping on the scale.

### Step 2: Configure Target BLE Address / UUIDs in the Android App
Edit `android-app/app/src/main/java/com/example/weightscale/ble/BleManager.kt`:

```kotlin
companion object {
    // 1. Change to your scale's advertised BLE name (or leave blank to match by Service UUID)
    const val TARGET_NAME = "SSW526"

    // 2. Change manufacturer company ID (e.g. 0x27AC for AC 27, 0x02AC for AC 02)
    const val AC27_COMPANY_ID = 0x27AC

    // 3. Update GATT Service & Characteristic UUIDs for your scale
    //    (For standard Bluetooth SIG scales, use 0x181D service + 0x2A9D notify)
    val SERVICE_UUID: UUID = UUID.fromString("0000ffb0-0000-1000-8000-00805f9b34fb")
    val WRITE_CHAR_UUID: UUID = UUID.fromString("0000ffb1-0000-1000-8000-00805f9b34fb")
    val NOTIFY_CHAR_UUID: UUID = UUID.fromString("0000ffb2-0000-1000-8000-00805f9b34fb")
}
```

- **To lock onto a specific BLE MAC address directly in code** (optional — normally the app pairs automatically on first scan), update `matchesTarget(result: ScanResult)` in `BleManager.kt`:
  ```kotlin
  // Example: match a specific hardware MAC address on Android
  if (result.device.address.equals("AA:BB:CC:DD:EE:FF", ignoreCase = true)) return true
  ```
- **If your scale uses a different binary packet format**, inspect the raw hex bytes in **Trends & History → RAW BLE PACKET** and add/update the byte-offset decoding inside `parse_weight_packet(...)` in `rust-core/src/ble_parser.rs`.
- Rebuild and reinstall:
  ```bash
  ./build_rust.sh && (cd android-app && ./gradlew assembleDebug)
  adb install -r android-app/app/build/outputs/apk/debug/app-debug.apk
  ```

### Step 3: Override BLE Address / Name in the macOS Python CLI (No Code Edit Needed)
You can target any compatible scale directly with CLI flags:
```bash
# Match by advertised BLE name
uv run weigh-scale pair --name "<YourScaleName>"

# Match by MAC address (matched via 0x27AC/0x02AC manufacturer payload echo on macOS)
uv run weigh-scale weigh --mac AA:BB:CC:DD:EE:FF

# Match by macOS CoreBluetooth UUID (from `weigh-scale scan --all`)
uv run weigh-scale weigh --address 11111111-2222-3333-4444-555555555555

# Temporarily bypass your saved paired device
uv run weigh-scale weigh --ignore-paired --name "<YourScaleName>"
```
To change the default UUIDs or add a custom packet decoder for Python, edit `SERVICE_UUID`, `WRITE_CHAR_UUID`, `NOTIFY_CHAR_UUID`, and `ScaleSessionDecoder` in `src/weigh_scale/protocol.py`.

---

## Building the Android App from Source

### Prerequisites
- **Rust** (`rustup` + stable toolchain) with Android targets and `cargo-ndk`:
  ```bash
  rustup target add aarch64-linux-android x86_64-linux-android
  cargo install cargo-ndk
  ```
- **JDK 17** (`JAVA_HOME` pointing to JDK 17)
- **Android SDK 35** (`platform-tools`, `platforms;android-35`, `build-tools;35.0.0`) and **Android NDK r27+** (`ANDROID_HOME` and `ANDROID_NDK_HOME` exported)

### Build Steps
```bash
# 1. Run Rust unit tests (BLE codec, BMI/WLA07/Janssen/4C math, SQLite CRUD, PDF export)
(cd rust-core && cargo test)

# 2. Cross-compile Rust .so libraries (arm64-v8a, x86_64) & generate UniFFI Kotlin bindings
./build_rust.sh

# 3. Compile the Android debug APK
(cd android-app && ./gradlew assembleDebug)
```
Output APK: `android-app/app/build/outputs/apk/debug/app-debug.apk`

---

## macOS Python CLI

### Setup
```bash
uv sync
```

> **macOS Bluetooth Permission:** On first run, allow Bluetooth access for your terminal app under **System Settings → Privacy & Security → Bluetooth**.

### 1. Pair your scale once (stored locally outside the repo)
```bash
uv run weigh-scale pair
# View or clear paired device:
uv run weigh-scale pair --show
uv run weigh-scale pair --unpair
```

### 2. Save user profiles (with separate CSV files per user)
```bash
# Default user
uv run weigh-scale profile --height 175 --age 30 --gender male --unit kg --csv readings.csv

# Named user (e.g. female user with a separate CSV)
uv run weigh-scale profile --user <name> --height 162 --age 28 --gender female --csv readings_<name>.csv

# List all saved profiles
uv run weigh-scale profile --list
```

### 3. Weigh in and get Weight + BMI + Body Composition
```bash
uv run weigh-scale weigh
# or for a named user (automatically appends to their configured CSV):
uv run weigh-scale weigh --user <name>
```

Useful flags:
- `--csv [path]` — append reading to a CSV file (overrides profile default CSV)
- `--no-csv` — skip writing to CSV
- `--jsonl <path>` — append reading as JSON Lines
- `--json` — print machine-readable JSON to stdout
- `--continuous` — keep listening for back-to-back weigh-ins
- `--name <name>` — match a custom advertised BLE device name
- `--mac AA:BB:CC:DD:EE:FF` — match a specific scale MAC via its advertisement payload
- `--address <UUID>` — match a specific macOS CoreBluetooth UUID
- `--ignore-paired` — ignore `~/.config/weigh-scale/device.json` and connect to any compatible scale
- `--debug` — print every raw BLE hex notification frame

### 4. Scan & Inspect (troubleshooting)
```bash
uv run weigh-scale scan --all
uv run weigh-scale inspect --handshake --height 175 --age 30 --gender male
```

---

## Running All Tests

```bash
# Rust core tests
(cd rust-core && cargo test)

# Python CLI tests
uv run pytest
```

---

## Technical & Legal Disclaimer (Non-Clinical / Personal Reference Only)

> **IMPORTANT NOTICE:** **Body Weigh** (including the Android application, macOS Python CLI, Rust calculation library, and any exported PDF, CSV, or JSON reports) generates outputs **solely from raw Bluetooth Low Energy (BLE) data transmitted by consumer weigh-scale hardware** and processes those values locally using mathematical estimation models.
>
> - **Personal Reference Only:** All metrics, scores, body composition partitions, metabolic estimates, nutrition targets, and exported reports are provided strictly for **personal informational reference and wellness trend tracking**.
> - **Not a Medical Device:** Body Weigh is **NOT** a certified medical device (neither FDA-cleared nor CE/MDR medical-device certified) and is **NOT intended for clinical use, medical diagnosis, disease screening, prognosis, monitoring, or treatment**.
> - **Measurement Limitations:** Consumer bioelectrical impedance analysis (BIA) is affected by hydration, meals, exercise, posture, skin temperature, and hardware tolerances, and is not equivalent to clinical DEXA, MRI, CT, or laboratory diagnostics.
> - **No Medical Advice / No Warranty:** Do not make medical, clinical, or therapeutic decisions based on outputs from this software; always consult a qualified healthcare professional. This software is provided **"AS IS"**, without warranty of any kind, express or implied, under the terms of the [GNU General Public License v3.0](LICENSE).

---

## License & Third-Party Notices

This project is licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** — see [LICENSE](LICENSE) for the full license text and [NOTICE.md](NOTICE.md) for a complete breakdown of all third-party libraries (Rust, Android/Kotlin, Python), upstream GPL-3.0 protocol attributions (`openScale`, `ble-scale-sync`), UI/PDF layout notices, and Google Play Services notes.

- **Upstream GPL-3.0 Attributions:** AC 27 BLE framing and WLA07 BIA regression constants adapted from [openScale](https://github.com/oliexdev/openScale) and [ble-scale-sync](https://github.com/KristianP26/ble-scale-sync).
- **Core Libraries:** `uniffi` (MPL-2.0), `rusqlite` (MIT) + SQLite (Public Domain), `printpdf` (MIT), `chrono`/`serde`/`thiserror` (MIT/Apache-2.0), Jetpack Compose / Material 3 / Vico / OkHttp (Apache-2.0), `jna` (Apache-2.0/LGPL-2.1), `bleak` & `rich` (MIT), and optional `play-services-auth` (Google Play Services Terms, isolated in `DriveSyncManager.kt`).
- **UI & Report Design:** Original Jetpack Compose UI following Human Interface Guidelines usability/accessibility principles (`wondelai/skills/ios-hig-design`, MIT) and original pure-Rust vector PDF report layout with Body Weigh artwork.
- **Scientific References:** Peer-reviewed body composition, metabolic, and nutrition equations documented in [docs/body-composition-literature.md](docs/body-composition-literature.md).
