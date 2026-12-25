# Local-First Android BLE Weight Tracker (Rust Core + Kotlin UI) — Complete Blueprint

This document combines the **IDE & Tooling Guide**, **Coding Agent Setup Prompt**, and **Software Requirements Document (SRD)** for migrating a Python BLE weight scale pipeline into a native, local-first Android application powered by **Rust** and **Kotlin (Jetpack Compose)**.

---

## Table of Contents
1. [Architecture & Tooling Overview](#1-architecture--tooling-overview)
2. [Recommended VS Code Extensions](#2-recommended-vs-code-extensions)
3. [Autonomous Coding Agent Setup Prompt](#3-autonomous-coding-agent-setup-prompt)
4. [Software Requirements Document (SRD)](#4-software-requirements-document-srd)

---

## 1. Architecture & Tooling Overview

### Recommended Stack: Rust Core + Kotlin Jetpack Compose UI
* **Core Logic (`rust-core`):** Handles binary BLE packet decoding, local SQLite persistence, and PDF report generation. Compiled to native Android shared libraries (`.so`) using `cargo-ndk` and exposed to Kotlin via Mozilla **UniFFI**.
* **Android Shell (`android-app`):** Handles Android 12+ runtime Bluetooth permissions, GATT connection lifecycle, Jetpack Compose UI rendering, interactive charts (**Vico**), native file sharing, and Google Drive OAuth backups.

### IDE Workflow
* **VS Code:** Primary editor for building and testing `rust-core` (`cargo test`), running autonomous coding agents, and inspecting local SQLite databases.
* **Android Studio:** Secondary IDE used for compiling the Gradle project, testing on Android emulators/physical devices, and managing Android SDK/Compose previews.

---

## 2. Recommended VS Code Extensions

### Autonomous Coding & AI Agents
* **Cline (`saoudrizwan.claude-dev`):** Open-source autonomous coding agent with Model Context Protocol (MCP) support, terminal command execution, and multi-file editing.
* **Roo Code (`RooVeterinaryInc.roo-cline`):** Fork of Cline offering specialized modes (Architect, Code, Debug) for planning and implementing features.
* **Continue (`Continue.continue`):** Connects local LLMs (Ollama / LM Studio) or custom API providers for inline autocomplete and chat.

### Rust & Database Tooling
* **rust-analyzer (`rust-lang.rust-analyzer`):** Real-time Rust type hints, diagnostics, and code navigation.
* **CodeLLDB (`vadimcn.vscode-lldb`):** Native debugger for running and stepping through Rust unit tests locally.
* **Even Better TOML (`tamasfe.even-better-toml`):** Syntax highlighting and validation for `Cargo.toml`.
* **SQLite Viewer (`qwtel.sqlite-viewer`):** Inspects `.db` files directly inside VS Code during local storage testing.

---

## 3. Autonomous Coding Agent Setup Prompt

Copy and paste the prompt below directly into your IDE coding agent (Cline, Roo Code, or Antigravity) to scaffold the workspace:

```markdown
# Role & Goal
You are an expert Rust and Android Systems Engineer. Your task is to scaffold a hybrid Android application where the core business logic (BLE packet decoding, local SQLite storage, and PDF report generation) is written in **Rust**, and the native UI, Android BLE hardware bridge, and Google Drive sync are written in **Kotlin (Jetpack Compose)**.

# Workspace Architecture
Create a monorepo with the following structure:
```text
weight-scale-app/
├── rust-core/               # Rust library crate (compiled via cargo-ndk & uniffi)
│   ├── Cargo.toml
│   ├── build.rs
│   └── src/
│       ├── lib.rs           # UniFFI exports
│       ├── ble_parser.rs    # Raw byte array -> WeightReading struct decoder
│       ├── storage.rs       # SQLite database CRUD operations
│       └── pdf_export.rs    # PDF report generator
└── android-app/             # Native Android Studio / Gradle project (Kotlin + Compose)
    ├── app/
    │   ├── build.gradle.kts
    │   └── src/main/
    │       ├── jniLibs/     # Compiled .so binaries placed here by cargo-ndk
    │       └── java/com/example/weightscale/
    │           ├── MainActivity.kt
    │           ├── ble/BleManager.kt
    │           ├── drive/DriveSyncManager.kt
    │           └── ui/      # Compose screens & Vico weight graph
```

# Step-by-Step Execution Plan

## Step 1: Verify Environment & Tooling
Run terminal checks to verify that `rustc`, `cargo`, `cargo-ndk`, and Android targets (`aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`) are installed. If `cargo-ndk` or the targets are missing, install them via `rustup target add` and `cargo install cargo-ndk`.

## Step 2: Scaffold `rust-core`
1. Initialize a new Rust library crate inside `rust-core/`.
2. Configure `Cargo.toml` with `crate-type = ["cdylib", "staticlib"]` and add dependencies:
   - `uniffi` (with `cli` feature) for generating Kotlin bindings.
   - `rusqlite` (with `bundled` feature) for zero-dependency Android SQLite.
   - `printpdf` or `genpdf` for local PDF report generation.
   - `chrono` and `serde` for timestamps and serialization.
3. Implement `ble_parser.rs` with a function `parse_weight_packet(raw_bytes: Vec<u8>) -> Result<WeightRecord, ParseError>` (include support for standard GATT Weight Measurement `0x2A9D` as a baseline, with clear comments where custom byte offsets can be swapped in from the existing Python script).
4. Implement `storage.rs` to initialize a local SQLite database, insert `WeightRecord` entries (timestamp, weight_kg, impedance/unit, device_mac), and query historical readings by date range.
5. Implement `pdf_export.rs` to generate a formatted PDF summary table and stats (min, max, average, trend) saved to a specified file path.
6. Set up UniFFI proc-macros or `.udl` file so all core structs and functions are exposed cleanly to Kotlin.

## Step 3: Scaffold `android-app`
1. Create a standard Kotlin + Jetpack Compose Android project structure (Min SDK 26, Target SDK 35).
2. Configure `build.gradle.kts` to include:
   - JNA (`net.java.dev.jna:jna:5.14.0@aar`) required by UniFFI.
   - Jetpack Compose Material 3 & Navigation.
   - `com.patrykandpatrick.vico:compose-m3` for visualizing weight trends.
   - Google Play Services Auth / Credential Manager & Google Drive REST API client dependencies.
3. Implement `BleManager.kt` to handle Android 12+ runtime permissions (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`), scan for BLE scales, subscribe to weight notifications, and pass raw `ByteArray` payloads directly into the Rust `parse_weight_packet` function.
4. Create the UI screens:
   - **Dashboard Screen:** Live scale connection status, latest weight readout, and interactive Vico line chart.
   - **History & Export Screen:** Scrollable list of readings, "Export PDF" button (triggers Rust PDF generator + Android ShareSheet), and "Backup to Google Drive" button.

## Step 4: Build & Binding Automation
1. Create a build script `build_rust.sh` (and `.ps1` if on Windows) that:
   - Compiles `rust-core` for Android ABIs using `cargo ndk -t arm64-v8a -t x86_64 -o ./android-app/app/src/main/jniLibs build --release`.
   - Runs `uniffi-bindgen` to generate the `.kt` interface files into `android-app/app/src/main/java/`.
2. Execute the build script and verify that `rust-core` compiles cleanly without errors.

# Constraints & Rules
- Do not use cloud databases; all storage must be local-first via Rust SQLite.
- Keep all business logic, math, and file generation inside `rust-core`. Kotlin should strictly handle UI rendering, OS permissions, hardware GATT callbacks, and OAuth tokens.
- Pause and ask me for my existing Python BLE parsing snippet once Step 2 is scaffolded so you can port the exact byte-decoding logic.
```

---

## 4. Software Requirements Document (SRD)

### 4.1 Project Overview
* **Project Name:** Local-First BLE Weight Tracker
* **Objective:** Migrate an existing Python-based Bluetooth Low Energy (BLE) weight scale reader into a standalone, offline-first native Android application built on a **Rust** core and **Kotlin (Jetpack Compose)** frontend.
* **Core Value Proposition:** High-performance, memory-safe local data processing with zero reliance on third-party vendor cloud servers, ensuring complete user ownership of health metrics.

### 4.2 System Architecture
* **Core Engine (`rust-core`):** Compiled as a native shared library (`.so`) using `cargo-ndk` and bridged to the Android runtime via Mozilla **UniFFI**.
* **Android Shell (`android-app`):** Native Kotlin application managing hardware lifecycle, runtime permissions, Compose UI rendering, and Google OAuth authentication.

### 4.3 Functional Requirements

| ID | Feature | Requirement Details | Layer |
| :--- | :--- | :--- | :--- |
| **FR-01** | **BLE Device Discovery & Pairing** | App must scan for nearby BLE peripherals, filter by scale device name or service UUID, and establish a persistent GATT connection. | Kotlin (`BleManager`) |
| **FR-02** | **Packet Decoding** | Raw byte arrays received from GATT characteristic notifications must be passed to Rust to extract weight value, measurement unit (`kg`/`lb`), and stability flags. | Rust (`ble_parser`) |
| **FR-03** | **Local Persistence** | Every stabilized weight reading must be saved locally in an embedded SQLite database with an ISO-8601 timestamp. Users must be able to delete erroneous entries. | Rust (`storage`) |
| **FR-04** | **Data Visualization** | App must render an interactive time-series line graph showing weight trends over selectable timeframes (7 Days, 30 Days, 1 Year, All Time). | Kotlin (`Vico` Charts) |
| **FR-05** | **PDF Report Generation** | App must generate a clean single-page or multi-page PDF containing summary metrics (start, current, min, max, net change) and a tabular log of readings. | Rust (`pdf_export`) |
| **FR-06** | **Local File Sharing** | Generated PDFs must be accessible via the native Android Share Intent (save to Downloads, email, or messaging). | Kotlin (`FileProvider`) |
| **FR-07** | **Google Drive Sync** | Users must be able to sign in via Google OAuth (`drive.file` scope) to upload either the raw SQLite database backup or exported PDF reports to a dedicated app folder on Google Drive. | Kotlin (`Drive REST API`) |

### 4.4 Non-Functional Requirements
* **NFR-01 (Offline-First):** 100% of core features (scanning, logging, graphing, PDF export) must function without an active internet connection.
* **NFR-02 (Memory Safety & Performance):** All binary parsing and file I/O must execute in Rust without memory leaks; UI must maintain 60fps during chart scrolling.
* **NFR-03 (Android Compatibility):** Minimum target **Android 8.0 (API Level 26)**; full compliance with **Android 12+ (API 31+)** granular Bluetooth permissions (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`) with `neverForLocation` flag where applicable.
* **NFR-04 (Data Privacy):** Zero analytics, telemetry, or third-party tracking SDKs. Google Drive access is strictly scoped to files created by the app itself (`drive.file`).

### 4.5 Local Database Schema (SQLite in Rust)

```sql
CREATE TABLE IF NOT EXISTS weight_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    timestamp TEXT NOT NULL,          -- ISO-8601 UTC string
    weight_kg REAL NOT NULL,          -- Normalized weight in kilograms
    raw_unit TEXT NOT NULL,           -- Original unit reported by scale ('kg' | 'lb')
    device_address TEXT,              -- MAC address or UUID of the scale
    notes TEXT                        -- Optional user tag
);
```

### 4.6 Milestones & Acceptance Criteria
1. **Milestone 1 (Rust Core):** Unit tests pass in `cargo test` using sample hex/byte payloads captured from the existing Python script; SQLite CRUD and PDF generation verified on desktop.
2. **Milestone 2 (Android Bridge):** `cargo-ndk` builds `.so` binaries and UniFFI generates Kotlin bindings cleanly; Android app connects to the physical scale and logs a reading.
3. **Milestone 3 (UI & Export):** Vico chart accurately plots stored SQLite records; exported PDF opens cleanly in a PDF viewer.
4. **Milestone 4 (Cloud Backup):** OAuth sign-in succeeds and uploads the backup file to Google Drive.

---
*Footnote: This is for informational purposes only. For medical advice or diagnosis, consult a professional. AI responses may include mistakes.*
