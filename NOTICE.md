# Third-Party Licenses, Attributions & Design Notices

**Body Weigh**  
Copyright (C) 2026 Praveen Ramachandriya

This project is distributed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)**. See [LICENSE](LICENSE) for the full license text.

---

## 1. Why `GPL-3.0-or-later` Applies

The AC 27 BLE protocol framing and the **WLA07** bioelectrical impedance body composition regression constants used in `rust-core/src/ble_parser.rs` and `src/weigh_scale/metrics.py` are adapted from upstream GPL-3.0 open-source projects (`openScale` and `ble-scale-sync`). Releasing **Body Weigh** under `GPL-3.0-or-later` maintains full license compliance with those projects as well as with all MIT, Apache-2.0, MPL-2.0, and Public Domain libraries listed below.

---

## 2. Upstream Open-Source Protocol & Algorithm Attributions

| Project | Repository | License | Usage in Body Weigh |
| :--- | :--- | :--- | :--- |
| **openScale** | https://github.com/oliexdev/openScale | `GPL-3.0-or-later` | AC 27 (`0x27AC` / `0xFFB0`) BLE handshake notes and WLA07 BIA regression coefficients |
| **ble-scale-sync** | https://github.com/KristianP26/ble-scale-sync | `GPL-3.0` | AC 27 / AC 02 protocol framing, plateau logic, and raw impedance conversion gate (`>= 1500`) |

---

## 3. Rust Core Dependencies (`rust-core/`)

| Crate | Version | License | Purpose |
| :--- | :--- | :--- | :--- |
| `uniffi` | `0.28` | `MPL-2.0` | Cross-language Kotlin bindings for Rust core |
| `rusqlite` | `0.32` | `MIT` | Embedded SQLite Rust wrapper |
| `SQLite` (bundled via `libsqlite3-sys`) | bundled | `Public Domain` | Local-first on-device database |
| `printpdf` | `0.7` | `MIT` | Pure-Rust A4 PDF report generation |
| `chrono` | `0.4` | `MIT OR Apache-2.0` | ISO-8601 date and timestamp handling |
| `serde` | `1` | `MIT OR Apache-2.0` | Data serialization |
| `thiserror` | `2` | `MIT OR Apache-2.0` | Structured error types |
| `tempfile` *(dev-only)* | `3` | `MIT OR Apache-2.0` | Isolated temporary directories for unit tests |
| `cargo-ndk` *(build tool)* | `4.x` | `MIT OR Apache-2.0` | Cross-compiling Rust `.so` libraries for Android ABIs |

---

## 4. Android / Kotlin Dependencies (`android-app/`)

| Library | License | Purpose |
| :--- | :--- | :--- |
| **AndroidX Jetpack Compose, Material 3, Activity, Lifecycle, Navigation** | `Apache-2.0` | Native Android UI, edge-to-edge layout, modal sheets, and theming |
| **Kotlin Standard Library & `kotlinx-coroutines-android`** | `Apache-2.0` | Language runtime and asynchronous BLE / database coroutines |
| **Java Native Access (`net.java.dev.jna:jna`)** | `Apache-2.0 OR LGPL-2.1` | Native shared library bridge required by UniFFI Kotlin bindings |
| **Vico (`com.patrykandpatrick.vico:compose-m3`, `core`)** | `Apache-2.0` | Interactive weight trend charts |
| **OkHttp (`com.squareup.okhttp3:okhttp`)** | `Apache-2.0` | Direct HTTPS multipart upload for optional Google Drive backup |
| **Google Play Services Auth (`play-services-auth`)** | Google Android SDK / Play Services Terms | Optional user-initiated Google OAuth (`drive.file` scope) in `DriveSyncManager.kt` *(Note: This dependency is proprietary Google Play Services; for strictly 100% FOSS distributions such as F-Droid, `DriveSyncManager.kt` and the `play-services-auth` dependency can be removed without affecting any offline feature.)* |

---

## 5. macOS Python CLI Dependencies (`src/weigh_scale/`)

| Package | License | Purpose |
| :--- | :--- | :--- |
| `bleak` | `MIT` | Cross-platform / macOS CoreBluetooth BLE client |
| `rich` | `MIT` | Terminal tables, panels, and formatted output |
| `pytest` / `pytest-asyncio` *(dev-only)* | `MIT` / `Apache-2.0` | Unit test suite |

---

## 6. UI Layout, PDF Report Design & Visual Assets

- **UI Architecture & Ergonomics:** The Jetpack Compose interface applies general usability, typography, grouped-surface, contrast, touch-target, and accessibility practices guided by the MIT-licensed [`wondelai/skills/ios-hig-design`](https://github.com/wondelai/skills) design guide and public Human Interface Guidelines principles. All screens, layouts, and components are original Jetpack Compose / Material 3 code using standard Android Material Icons and system typography (no proprietary Apple assets, binaries, or SF Pro font files are included).
- **PDF Report Layout:** The two-column A4 report in `rust-core/src/pdf_export.rs` is an original pure-Rust vector drawing implementation using `printpdf` built-in Helvetica fonts. It includes zero third-party trademarks, clinic names, addresses, or proprietary template files.
- **Project Logo & App Icons:** The **Body Weigh** logo (`assets/body-weigh-logo.png`, `assets/body-weigh-app-icon.png`, `rust-core/assets/logo_rgb.bin`, and Android launcher mipmaps) is original artwork for this project.
- **Scientific Literature:** Published clinical and exercise-physiology equations used for BMI, Deurenberg %BF, Gallagher cutoffs, 4-compartment partitioning, Janssen skeletal muscle, Watson TBW, Katch-McArdle & Mifflin-St Jeor BMR, Peterson IBW, and IOM AMDR macros are documented with academic citations in [docs/body-composition-literature.md](docs/body-composition-literature.md).

---

## 7. Non-Clinical Legal Disclaimer

All metrics, body composition breakdowns, and exported PDF/CSV reports produced by **Body Weigh** are generated solely from Bluetooth Low Energy (BLE) data transmitted by consumer weigh-scale hardware for **personal informational reference only**. **Body Weigh** is not a certified medical device and is provided **"AS IS"**, without warranty of any kind, under the GNU GPL v3.0.
