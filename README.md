# `SSW526` Local-First BLE Weight & BMI Tracker

A local-first toolkit for reading weight, BMI, and bioimpedance body composition from an **`SSW526`** Bluetooth Low Energy (BLE) smart scale — with zero vendor cloud servers.

Includes two clients sharing the same `SSW526` AC 27 BLE protocol logic:
1. **Android App (`rust-core/` + `android-app/`)** — Native Kotlin (Jetpack Compose + Vico charts) frontend backed by a **Rust** core (BLE decoding, local SQLite storage, and PDF report generation via Mozilla **UniFFI**).
2. **macOS Python CLI (`src/weigh_scale/`)** — `uv` + `bleak` CoreBluetooth CLI for MacBook with device pairing, multi-user profiles, and per-user CSV/JSONL logging.

---

## Repository Layout

```text
weigh_scale/
├── rust-core/          # Rust library crate (BLE codec, BMI/WLA07, SQLite, PDF export, UniFFI)
├── android-app/        # Native Android Gradle project (Kotlin, Jetpack Compose, Vico, BLE, Drive sync)
├── build_rust.sh       # Cross-compiles rust-core (.so) via cargo-ndk & generates UniFFI Kotlin bindings
├── src/weigh_scale/    # macOS Python BLE CLI (bleak + rich)
└── tests/              # Python unit tests (pytest)
```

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

## Android App (Rust Core + Kotlin Compose)

### Features
- **Offline-First Local Storage:** Embedded SQLite (`rusqlite` bundled in Rust) with multi-user profiles (e.g., separate male/female profiles with independent histories).
- **BLE Discovery & Pairing:** Android 12+ (`BLUETOOTH_SCAN` with `neverForLocation`, `BLUETOOTH_CONNECT`) + legacy Android 8–11 support, remembering your paired scale locally.
- **Weight, BMI & Body Composition:** Real-time weight readout, BMI & WHO category, WLA07 body fat %, muscle %, bone mass, body water %, and BMR (with Deurenberg fallback when stepping on with socks/shoes).
- **Interactive Charts:** Material 3 **Vico** weight trend line chart with `7D`, `30D`, `1Y`, and `All` timeframe filters.
- **Local PDF Export:** Pure-Rust A4 PDF report (`printpdf`) with summary stats and tabular log, shared via Android `FileProvider` ShareSheet.
- **Optional Google Drive Backup:** User-initiated OAuth (`drive.file` scope only) to upload your local SQLite database backup.

### Prerequisites
- **Rust** (`rustup` + stable toolchain) with Android targets:
  ```bash
  rustup target add aarch64-linux-android x86_64-linux-android
  cargo install cargo-ndk
  ```
- **JDK 17** (`JAVA_HOME` pointing to JDK 17)
- **Android SDK 35** (`platform-tools`, `platforms;android-35`, `build-tools;35.0.0`) and **Android NDK r27+** (`ANDROID_HOME` and `ANDROID_NDK_HOME` exported)

### Build & Install on Android

1. **Run Rust core unit tests:**
   ```bash
   cd rust-core && cargo test
   ```
2. **Cross-compile Rust `.so` libraries (`arm64-v8a`, `x86_64`) and generate UniFFI Kotlin bindings:**
   ```bash
   ./build_rust.sh
   ```
3. **Assemble the Android debug APK:**
   ```bash
   cd android-app && ./gradlew assembleDebug
   ```
   Output APK: `android-app/app/build/outputs/apk/debug/app-debug.apk`
4. **Install on a USB-connected Android device (USB Debugging enabled):**
   ```bash
   adb install -r android-app/app/build/outputs/apk/debug/app-debug.apk
   ```

> **Google Drive Backup Setup:** To use the optional Google Drive backup button on your own build, register an Android OAuth 2.0 client ID for package `com.example.weightscale` (with your debug/release SHA-1 signing fingerprint) in Google Cloud Console and enable the **Google Drive API**. All core features (BLE scanning, logging, charting, PDF export) work 100% offline without Google Cloud setup.

---

## macOS Python CLI

### Setup
```bash
uv sync
```

> **macOS Bluetooth Permission:** On first run, allow Bluetooth access for your terminal app under **System Settings → Privacy & Security → Bluetooth**.

### 1. Pair your scale once (stored locally outside the repo)
Step on the scale to wake it, then run:
```bash
uv run weigh-scale pair
```
Saves your scale's local CoreBluetooth ID and `0x27AC` identifier in `~/.config/weigh-scale/device.json`. View or clear it with:
```bash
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
Step on the scale barefoot and run:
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
# Rust core tests (BLE parser, BMI/WLA07, SQLite CRUD, PDF generation)
(cd rust-core && cargo test)

# Python CLI tests
uv run pytest
```
