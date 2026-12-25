"""BLE GATT protocol codec for Dr Trust Legend 526 (SSW526 / AC 27 family).

Protocol summary (Dr Trust SSW526 / Active Era BS-06 / FitDays AC 27 family):
- Advertised Service UUID: 0xFFB0 (0000ffb0-0000-1000-8000-00805f9b34fb)
- Advertised Manufacturer Company ID: 0x27AC (wire bytes AC 27)
- GATT Write Characteristic: 0xFFB1 (Write With Response)
- GATT Notify Characteristic: 0xFFB2 (Notify; subscribe before writing handshake)

Handshake (sent on 0xFFB1 after subscribing to 0xFFB2):
  1. D0 profile frame (20 bytes: AC 27 <unix u32 BE> 08 <unit> 00 <height_cm>
                       00 00 <age> <sex> 00 00 03 00 D0 <sum([2..18]) & 0xFF>)
  2. DF 01 frame (AC 27 01 00..00 DF E0)
  3. D0 profile frame again

Incoming 20-byte frames on 0xFFB2:
  - Header [0..1] == 0xAC 0x27
  - Checksum: (sum([2..18]) & 0x1F) == (d[19] & 0x1F)
  - Type at [18]:
      0xD5: Weight frame — 18-bit BE grams at [3..5], bit 0x80 at [2] = locked
      0xD6: Composition result — [2]==0x01, raw impedance u16 BE at [4..5],
            optional locked weight at [8..10] when [7] & 0x80, algorithm at [17]
            (must be ACKed with AC 27 04 D6 00..00 DF B9)
      0xD0: Balance phase (left foot u16 BE at [3..4] / 100 kg)
      0xD7: Heart rate ([3] bpm)
      0xD8: Stored offline record (logged, not ACKed)

Fallback support is also included for 8-byte Lefu AC 02 frames (`AC 02 ...`)
in case a hardware revision uses the sibling 0xFFB0 AC 02 protocol.
"""

from __future__ import annotations

from dataclasses import dataclass
from enum import Enum
import struct
import time

from weigh_scale.metrics import DisplayUnit, Gender, UserProfile

DEFAULT_DEVICE_NAME = "SSW526"
AC27_COMPANY_ID = 0x27AC
AC02_COMPANY_ID = 0x02AC

SERVICE_UUID = "0000ffb0-0000-1000-8000-00805f9b34fb"
WRITE_CHAR_UUID = "0000ffb1-0000-1000-8000-00805f9b34fb"
NOTIFY_CHAR_UUID = "0000ffb2-0000-1000-8000-00805f9b34fb"
INDICATE_CHAR_UUID = "0000ffb3-0000-1000-8000-00805f9b34fb"

FRAME_LEN = 20
TYPE_BALANCE = 0xD0
TYPE_WEIGHT = 0xD5
TYPE_RESULT = 0xD6
TYPE_HEART_RATE = 0xD7
TYPE_STORED = 0xD8
FLAG_LOCKED = 0x80

PLATEAU_MIN_FRAMES = 5
PLATEAU_MIN_SECONDS = 1.0

_DISPLAY_UNIT_BYTE: dict[DisplayUnit, int] = {
    "kg": 0x00,
    "lbs": 0x01,
    "st": 0x02,
}

AC27_DF01 = bytes.fromhex("ac2701" + "00" * 15 + "dfe0")
AC27_ACK_D6 = bytes.fromhex("ac2704d6" + "00" * 14 + "dfb9")


class EventKind(str, Enum):
    LIVE_WEIGHT = "live_weight"
    LOCKED_WEIGHT = "locked_weight"
    RESULT = "result"
    BALANCE = "balance"
    HEART_RATE = "heart_rate"
    STORED_RECORD = "stored_record"
    UNKNOWN = "unknown"


@dataclass(frozen=True)
class ScaleEvent:
    """Decoded event emitted from an incoming BLE notification frame."""

    kind: EventKind
    raw_hex: str
    weight_kg: float | None = None
    impedance_ohm: float | None = None
    raw_impedance: int | None = None
    algorithm_id: int | None = None
    left_foot_kg: float | None = None
    heart_rate_bpm: int | None = None
    ack_frame: bytes | None = None
    protocol: str = "ac27"
    note: str = ""


def _with_phone_checksum(frame: bytearray) -> bytes:
    frame[19] = sum(frame[2:19]) & 0xFF
    return bytes(frame)


def build_ac27_profile(
    unix_sec: int,
    height_cm: float,
    age: int,
    gender: Gender,
    unit: DisplayUnit = "kg",
) -> bytes:
    """Build the 20-byte AC 27 D0 user profile handshake frame."""
    f = bytearray(FRAME_LEN)
    f[0] = 0xAC
    f[1] = 0x27
    struct.pack_into(">I", f, 2, unix_sec & 0xFFFFFFFF)
    f[6] = 0x08
    f[7] = _DISPLAY_UNIT_BYTE[unit]
    f[8] = 0x00
    f[9] = min(0xFF, max(0, round(height_cm)))
    f[12] = min(0xFF, max(0, int(age)))
    f[13] = 0x01 if gender == "male" else 0x02
    f[16] = 0x03
    f[18] = TYPE_BALANCE
    return _with_phone_checksum(f)


def build_handshake_frames(profile: UserProfile, unix_sec: int | None = None) -> list[bytes]:
    """Return the three AC 27 handshake frames: [D0, DF01, D0]."""
    ts = int(time.time()) if unix_sec is None else unix_sec
    d0 = build_ac27_profile(
        unix_sec=ts,
        height_cm=profile.height_cm,
        age=profile.age,
        gender=profile.gender,
        unit=profile.unit,
    )
    return [d0, AC27_DF01, d0]


def is_ac27_frame(data: bytes) -> bool:
    """Validate an incoming 20-byte AC 27 frame (low 5 bits checksum)."""
    if len(data) != FRAME_LEN or data[0] != 0xAC or data[1] != 0x27:
        return False
    return (sum(data[2:19]) & 0x1F) == (data[19] & 0x1F)


def decode_weight_grams(data: bytes, offset: int) -> int:
    """Extract 18-bit big-endian weight in grams at data[offset..offset+2]."""
    return ((data[offset] << 16) | (data[offset + 1] << 8) | data[offset + 2]) & 0x3FFFF


def ac27_impedance_ohm(raw: int, weight_kg: float) -> float:
    """Convert raw D6 [4..5] impedance reading to ohms."""
    if raw < 1500:
        return float(raw)
    return max(0.0, (raw - 1000.0 - 4.0 * weight_kg) / 6.0)


def is_ac02_frame(data: bytes) -> bool:
    """Validate an incoming 8-byte Lefu AC 02 frame."""
    if len(data) != 8 or data[0] != 0xAC or data[1] != 0x02:
        return False
    return (sum(data[2:7]) & 0xFF) == data[7]


def mac_matches_mfg_payload(mac: str, payload: bytes) -> bool:
    """Check whether a colon-separated MAC matches reversed bytes in mfg data.

    macOS CoreBluetooth hides raw BLE MAC addresses, but AC 27 / AC 02 scales
    embed their own MAC reversed in the 0x27AC / 0x02AC manufacturer payload.
    Note: Some advertisements include 5 or 6 reversed MAC bytes (e.g. Dr Trust
    SSW526 `98:F6:7A:01:FF:1D` advertises `1D FF 01 7A F6`).
    """
    clean = mac.replace(":", "").replace("-", "").strip()
    if len(clean) != 12:
        return False
    try:
        mac_bytes = bytes.fromhex(clean)
    except ValueError:
        return False
    reversed_mac = mac_bytes[::-1]
    if len(payload) < 5:
        return False
    compare_len = min(6, len(payload))
    return payload[:compare_len] == reversed_mac[:compare_len]


class ScaleSessionDecoder:
    """Stateful decoder for a single weigh-in session (AC 27 + AC 02 fallback)."""

    def __init__(self, *, clock=time.monotonic) -> None:
        self._clock = clock
        self.reset()

    def reset(self) -> None:
        self.locked_kg: float = 0.0
        self.plateau_kg: float = 0.0
        self.latest_kg: float = 0.0
        self.impedance_ohm: float | None = None
        self.algorithm_id: int | None = None
        self.heart_rate_bpm: int | None = None
        self.balance_seen: bool = False
        self.result_seen: bool = False
        self.heart_seen: bool = False
        self.protocol: str = "ac27"
        self._run_grams: int = -1
        self._run_count: int = 0
        self._run_first_at: float = 0.0

    @property
    def best_weight_kg(self) -> float:
        return self.locked_kg or self.plateau_kg or self.latest_kg

    @property
    def has_stable_weight(self) -> bool:
        return self.locked_kg > 0.0 or self.plateau_kg > 0.0

    @property
    def is_composition_pending(self) -> bool:
        return (
            self.has_stable_weight
            and not self.result_seen
            and not self.heart_seen
            and (self.balance_seen or self.locked_kg > 0.0)
        )

    def feed(self, data: bytes) -> ScaleEvent:
        raw_hex = data.hex(" ").upper()

        if is_ac27_frame(data):
            self.protocol = "ac27"
            return self._parse_ac27(data, raw_hex)

        if is_ac02_frame(data):
            self.protocol = "ac02"
            return self._parse_ac02(data, raw_hex)

        return ScaleEvent(
            kind=EventKind.UNKNOWN,
            raw_hex=raw_hex,
            protocol="unknown",
            note=f"Unrecognized {len(data)}-byte frame",
        )

    def _parse_ac27(self, d: bytes, raw_hex: str) -> ScaleEvent:
        frame_type = d[18]

        if frame_type == TYPE_WEIGHT:
            return self._parse_ac27_weight(d, raw_hex)

        if frame_type == TYPE_RESULT:
            return self._parse_ac27_result(d, raw_hex)

        if frame_type == TYPE_BALANCE:
            self.balance_seen = True
            left_kg = struct.unpack_from(">H", d, 3)[0] / 100.0
            final_note = "final" if d[2] == 0x01 else "live"
            return ScaleEvent(
                kind=EventKind.BALANCE,
                raw_hex=raw_hex,
                left_foot_kg=left_kg,
                note=f"Balance phase ({final_note}, left foot {left_kg:.2f} kg)",
            )

        if frame_type == TYPE_HEART_RATE:
            self.heart_seen = True
            bpm = d[3]
            if 30 <= bpm <= 220:
                self.heart_rate_bpm = bpm
            return ScaleEvent(
                kind=EventKind.HEART_RATE,
                raw_hex=raw_hex,
                heart_rate_bpm=self.heart_rate_bpm,
                note=f"Heart rate {bpm} bpm",
            )

        if frame_type == TYPE_STORED:
            kg = decode_weight_grams(d, 8) / 1000.0
            scale_ts = struct.unpack_from(">I", d, 3)[0]
            return ScaleEvent(
                kind=EventKind.STORED_RECORD,
                raw_hex=raw_hex,
                weight_kg=kg if kg > 0 else None,
                note=f"Stored offline record ({kg:.2f} kg, ts={scale_ts}); not ACKed",
            )

        return ScaleEvent(
            kind=EventKind.UNKNOWN,
            raw_hex=raw_hex,
            note=f"Ignored AC 27 frame type 0x{frame_type:02X}",
        )

    def _parse_ac27_weight(self, d: bytes, raw_hex: str) -> ScaleEvent:
        grams = decode_weight_grams(d, 3)
        if grams <= 0:
            self._run_grams = -1
            self._run_count = 0
            self._run_first_at = 0.0
            return ScaleEvent(
                kind=EventKind.LIVE_WEIGHT,
                raw_hex=raw_hex,
                weight_kg=0.0,
                note="Zero weight",
            )

        kg = grams / 1000.0
        self.latest_kg = kg

        if d[2] & FLAG_LOCKED:
            self.locked_kg = kg
            return ScaleEvent(
                kind=EventKind.LOCKED_WEIGHT,
                raw_hex=raw_hex,
                weight_kg=kg,
                note="Weight locked (D5 flag 0x80)",
            )

        now = self._clock()
        if grams == self._run_grams:
            self._run_count += 1
        else:
            self._run_grams = grams
            self._run_count = 1
            self._run_first_at = now

        if (
            self.locked_kg == 0.0
            and self._run_count >= PLATEAU_MIN_FRAMES
            and (now - self._run_first_at) >= PLATEAU_MIN_SECONDS
        ):
            if kg > self.plateau_kg:
                self.plateau_kg = kg
            return ScaleEvent(
                kind=EventKind.LOCKED_WEIGHT,
                raw_hex=raw_hex,
                weight_kg=self.plateau_kg,
                note=f"Weight plateaued for {self._run_count} frames",
            )

        return ScaleEvent(
            kind=EventKind.LIVE_WEIGHT,
            raw_hex=raw_hex,
            weight_kg=kg,
            note="Measuring...",
        )

    def _parse_ac27_result(self, d: bytes, raw_hex: str) -> ScaleEvent:
        if d[2] != 0x01:
            return ScaleEvent(
                kind=EventKind.UNKNOWN,
                raw_hex=raw_hex,
                note=f"D6 frame with count={d[2]} ignored",
            )

        self.result_seen = True
        own_kg = decode_weight_grams(d, 8) / 1000.0 if (d[7] & FLAG_LOCKED) else 0.0
        kg = own_kg or self.locked_kg or self.plateau_kg or self.latest_kg
        if own_kg > 0:
            self.locked_kg = own_kg

        raw_imp = struct.unpack_from(">H", d, 4)[0]
        imp_ohm = ac27_impedance_ohm(raw_imp, kg) if kg > 0 else float(raw_imp)
        self.impedance_ohm = imp_ohm
        self.algorithm_id = d[17]

        return ScaleEvent(
            kind=EventKind.RESULT,
            raw_hex=raw_hex,
            weight_kg=kg if kg > 0 else None,
            impedance_ohm=imp_ohm,
            raw_impedance=raw_imp,
            algorithm_id=d[17],
            ack_frame=AC27_ACK_D6,
            note=f"D6 result (alg=0x{d[17]:02X}, raw_imp={raw_imp} -> {imp_ohm:.1f} Ω)",
        )

    def _parse_ac02(self, d: bytes, raw_hex: str) -> ScaleEvent:
        status = d[6]
        if status == 0xCB and d[2] == 0xFD:
            # AC 02 impedance frame: ac 02 fd 01 <imp u16 BE> cb <cksum>
            raw_imp = struct.unpack_from(">H", d, 4)[0]
            self.result_seen = True
            self.impedance_ohm = float(raw_imp)
            return ScaleEvent(
                kind=EventKind.RESULT,
                raw_hex=raw_hex,
                weight_kg=self.best_weight_kg or None,
                impedance_ohm=float(raw_imp),
                raw_impedance=raw_imp,
                protocol="ac02",
                note=f"AC 02 impedance {raw_imp} Ω",
            )

        raw_weight = struct.unpack_from(">H", d, 2)[0]
        kg = raw_weight / 10.0
        self.latest_kg = kg
        if status == 0xCA:
            self.locked_kg = kg
            return ScaleEvent(
                kind=EventKind.LOCKED_WEIGHT,
                raw_hex=raw_hex,
                weight_kg=kg,
                protocol="ac02",
                note="AC 02 weight locked (0xCA)",
            )
        return ScaleEvent(
            kind=EventKind.LIVE_WEIGHT,
            raw_hex=raw_hex,
            weight_kg=kg,
            protocol="ac02",
            note=f"AC 02 live weight (status=0x{status:02X})",
        )
