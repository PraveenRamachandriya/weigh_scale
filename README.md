# `SSW526` macOS BLE Weight & BMI Reader

Python CLI (built with `uv` + `bleak`) to connect a MacBook via macOS CoreBluetooth to an **`SSW526`** smart body composition scale and capture **weight**, **BMI**, and **bioimpedance body composition** (body fat %, muscle %, bone mass, body water %, BMR).

## Protocol Support

The `SSW526` advertises:
- **Name:** `SSW526`
- **Service UUID:** `0xFFB0` (`0000ffb0-0000-1000-8000-00805f9b34fb`)
- **Manufacturer Data:** Company ID `0x27AC` (AC 27 protocol family, reversed MAC echo)
- **GATT Characteristics:** `0xFFB1` (Write handshake & D6 ACK), `0xFFB2` (Notify weight/result frames)

On macOS, CoreBluetooth hides raw hardware MAC addresses behind randomized UUIDs. This tool matches the scale automatically by name (`SSW526`), service UUID (`0xFFB0`), `0x27AC` manufacturer header, and optional `--mac` matching against the reversed MAC bytes inside the `0x27AC` advertisement payload.

## Setup

```bash
uv sync
```

> **macOS Bluetooth Permission:** On first run, macOS may prompt to allow Bluetooth access for your terminal app (Terminal, iTerm2, VS Code, etc.). You can also enable it under **System Settings → Privacy & Security → Bluetooth**.

## Usage

### 1. Pair your scale once (stored locally outside the repo)

Step on the scale to wake it, then run:
```bash
uv run weigh-scale pair
```
This verifies the `0xFFB0` GATT service and saves your scale's local CoreBluetooth ID and `0x27AC` identifier in `~/.config/weigh-scale/device.json` (never committed to git). To view or clear it:
```bash
uv run weigh-scale pair --show
uv run weigh-scale pair --unpair
```

### 2. Save user profiles (supports multiple users with separate CSV files)

Default user:
```bash
uv run weigh-scale profile --height 175 --age 30 --gender male --unit kg --csv readings.csv
```

Additional named user (automatically gets its own profile and separate CSV):
```bash
uv run weigh-scale profile --user <name> --height 162 --age 28 --gender female --csv readings_<name>.csv
```

List all saved profiles:
```bash
uv run weigh-scale profile --list
```

### 3. Weigh in and get Weight + BMI + Body Composition

Step on the scale (barefoot if you want body fat / water / muscle / bone via impedance) and run:

```bash
uv run weigh-scale weigh
# or for a named user (automatically saves to their configured CSV):
uv run weigh-scale weigh --user <name>
```

Or override flags directly without saving a profile:

```bash
uv run weigh-scale weigh --height 175 --age 30 --gender male --csv readings.csv
```

Useful flags:
- `--csv [path]` — append weigh-in to a CSV file (default: `readings.csv`)
- `--jsonl <path>` — append weigh-in as JSON Lines
- `--json` — print machine-readable JSON to stdout
- `--continuous` — keep listening for back-to-back weigh-ins
- `--mac AA:BB:CC:DD:EE:FF` — match a specific scale MAC via its `0x27AC` advertisement payload
- `--ignore-paired` — ignore `~/.config/weigh-scale/device.json` and connect to any advertising `SSW526` scale
- `--debug` — print every raw BLE hex notification frame

### 4. Scan nearby BLE devices

```bash
uv run weigh-scale scan --all
```

### 5. Inspect GATT services & raw hex frames (for troubleshooting)

```bash
uv run weigh-scale inspect --handshake --height 175 --age 30 --gender male
```

## Development & Tests

```bash
uv run pytest
```
