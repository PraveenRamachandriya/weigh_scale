# `SSW526` Local-First BLE Weight & BMI Tracker

A local-first toolkit for reading weight, BMI, and full bioimpedance body composition from an **`SSW526`** Bluetooth Low Energy (BLE) smart scale — with zero vendor cloud servers.

Includes two clients sharing the same `SSW526` AC 27 BLE protocol logic:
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
- Open **SSW526 Scale** on your phone. A default profile is created automatically on first launch.
- Tap the **`+`** icon in the top-right bar to add additional household members (e.g., a female or male profile with their **Name**, **Height in cm**, **Age**, and **Gender**).
- Each profile has its own **isolated SQLite weight history**, tailored scale handshake parameters, BMI/BMR/body-composition formulas, and separate PDF reports.
- When 2 or more profiles exist, tap any **profile chip** at the top of the **Composition** tab to switch users immediately.

### 2. Pair & Weigh In with `SSW526`
1. Make sure Bluetooth is turned **ON**.
2. Tap **Scan** in the `SSW526 Scale` control card (grant **Nearby devices / Bluetooth** permissions when prompted on first run).
3. **Step barefoot onto the scale** (bare feet are required on the metal/ITO electrodes so the scale measures bioelectrical impedance; stepping on with socks/shoes still logs weight + BMI with Deurenberg estimates).
4. The app automatically discovers `SSW526`, pairs to it locally, subscribes to GATT `0xFFB2`, sends the active profile handshake (`D0 -> DF01 -> D0`) on `0xFFB1`, and displays your live weight.
5. Stay still for a few seconds after weight locks until the status shows **`Reading complete!`** — your reading is automatically saved to the local SQLite database.
6. **Switching scales:** Tap **Unpair** on the BLE card to forget the saved scale so the next scan discovers any nearby `SSW526`.

### 3. Explore Your Body Composition Dashboard
The **Composition** tab calculates and displays all metrics locally on-device in Rust:
- **Dynamic Health-Zone Colors:** Both the page background and hero profile banner smoothly adapt based on your **BMI** and **Visceral Fat Index**:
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
- **Raw BLE Packet Inspector:** Shows the latest raw hex frame received on `0xFFB2` for protocol debugging.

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

## BLE Protocol (`SSW526`)

- **Advertised Name:** `SSW526`
- **Service UUID:** `0xFFB0` (`0000ffb0-0000-1000-8000-00805f9b34fb`)
- **Manufacturer Data:** Company ID `0x27AC` (AC 27 protocol family, reversed MAC echo)
- **GATT Characteristics:**
  - `0xFFB1` — Write (`D0 -> DF01 -> D0` profile handshake & `D6` result ACK)
  - `0xFFB2` — Notify (`D5` live/locked weight, `D6` impedance result, `D0` balance, `D7` heart rate, `D8` stored record)
- **Fallback Protocols:** Sibling 8-byte `AC 02` frames and standard Bluetooth SIG Weight Measurement (`0x2A9D`).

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
- `--mac AA:BB:CC:DD:EE:FF` — match a specific scale MAC via its `0x27AC` advertisement payload
- `--ignore-paired` — ignore `~/.config/weigh-scale/device.json` and connect to any advertising `SSW526`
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
