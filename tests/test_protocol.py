"""Unit tests for AC 27 and AC 02 BLE scale protocol codec."""

from __future__ import annotations

import struct

import pytest

from weigh_scale.metrics import UserProfile
from weigh_scale.protocol import (
    AC27_ACK_D6,
    AC27_DF01,
    EventKind,
    ScaleSessionDecoder,
    ac27_impedance_ohm,
    build_ac27_profile,
    build_handshake_frames,
    is_ac02_frame,
    is_ac27_frame,
    mac_matches_mfg_payload,
)


def _make_ac27_frame(body_2_to_18: bytes, top_bits: int = 0) -> bytes:
    assert len(body_2_to_18) == 17
    cksum = (sum(body_2_to_18) & 0x1F) | (top_bits & 0xE0)
    return bytes([0xAC, 0x27]) + body_2_to_18 + bytes([cksum])


def _make_d5_frame(grams: int, *, locked: bool = False, top_bits: int = 0) -> bytes:
    body = bytearray(17)  # indices 0..16 correspond to frame [2..18]
    body[0] = 0x80 if locked else 0x00
    body[1] = (grams >> 16) & 0x03
    body[2] = (grams >> 8) & 0xFF
    body[3] = grams & 0xFF
    body[16] = 0xD5
    return _make_ac27_frame(bytes(body), top_bits=top_bits)


def _make_d6_frame(
    raw_imp: int,
    *,
    algorithm: int = 0x07,
    own_grams: int | None = None,
) -> bytes:
    body = bytearray(17)
    body[0] = 0x01  # frame[2] == 0x01
    struct.pack_into(">H", body, 2, raw_imp)  # frame[4..5]
    if own_grams is not None:
        body[5] = 0x80  # frame[7]
        body[6] = (own_grams >> 16) & 0x03
        body[7] = (own_grams >> 8) & 0xFF
        body[8] = own_grams & 0xFF
    body[15] = algorithm  # frame[17]
    body[16] = 0xD6  # frame[18]
    return _make_ac27_frame(bytes(body))


def test_build_ac27_profile_and_handshake() -> None:
    profile = UserProfile(height_cm=175.4, age=32, gender="male", unit="kg")
    frames = build_handshake_frames(profile, unix_sec=1_700_000_000)
    assert len(frames) == 3
    d0, df01, d0_repeat = frames
    assert d0 == d0_repeat
    assert df01 == AC27_DF01
    assert len(d0) == 20
    assert d0[0:2] == b"\xac\x27"
    assert struct.unpack_from(">I", d0, 2)[0] == 1_700_000_000
    assert d0[6] == 0x08
    assert d0[7] == 0x00  # kg
    assert d0[9] == 175
    assert d0[12] == 32
    assert d0[13] == 0x01  # male
    assert d0[16] == 0x03
    assert d0[18] == 0xD0
    assert d0[19] == (sum(d0[2:19]) & 0xFF)
    assert is_ac27_frame(d0)
    assert is_ac27_frame(AC27_DF01)
    assert is_ac27_frame(AC27_ACK_D6)


def test_ac27_checksum_ignores_top_unit_bits() -> None:
    frame_lb = _make_d5_frame(72_450, locked=True, top_bits=0x20)
    assert is_ac27_frame(frame_lb)
    bad = bytearray(frame_lb)
    bad[19] ^= 0x01
    assert not is_ac27_frame(bytes(bad))


def test_ac27_impedance_conversion() -> None:
    assert ac27_impedance_ohm(469, 75.0) == 469.0
    assert ac27_impedance_ohm(3960, 87.62) == pytest.approx(434.92, abs=0.05)
    assert ac27_impedance_ohm(1500, 130.0) == 0.0


def test_session_locked_d5_then_d6_result() -> None:
    decoder = ScaleSessionDecoder()

    ev_live = decoder.feed(_make_d5_frame(71_200, locked=False))
    assert ev_live.kind == EventKind.LIVE_WEIGHT
    assert ev_live.weight_kg == pytest.approx(71.2)
    assert not decoder.has_stable_weight

    ev_lock = decoder.feed(_make_d5_frame(72_550, locked=True))
    assert ev_lock.kind == EventKind.LOCKED_WEIGHT
    assert ev_lock.weight_kg == pytest.approx(72.55)
    assert decoder.has_stable_weight
    assert decoder.is_composition_pending

    ev_res = decoder.feed(_make_d6_frame(490, algorithm=0x07))
    assert ev_res.kind == EventKind.RESULT
    assert ev_res.weight_kg == pytest.approx(72.55)
    assert ev_res.impedance_ohm == pytest.approx(490.0)
    assert ev_res.algorithm_id == 0x07
    assert ev_res.ack_frame == AC27_ACK_D6
    assert not decoder.is_composition_pending


def test_session_plateau_detection_without_lock_flag() -> None:
    t = [0.0]
    decoder = ScaleSessionDecoder(clock=lambda: t[0])

    for i in range(4):
        t[0] = i * 0.3
        ev = decoder.feed(_make_d5_frame(68_400, locked=False))
        assert ev.kind == EventKind.LIVE_WEIGHT

    t[0] = 1.2
    ev = decoder.feed(_make_d5_frame(68_400, locked=False))
    assert ev.kind == EventKind.LOCKED_WEIGHT
    assert ev.weight_kg == pytest.approx(68.4)
    assert decoder.has_stable_weight


def test_stored_record_not_acked() -> None:
    decoder = ScaleSessionDecoder()
    body = bytearray(17)
    struct.pack_into(">I", body, 1, 1_700_000_000)
    grams = 70_000
    body[6] = (grams >> 16) & 0x03
    body[7] = (grams >> 8) & 0xFF
    body[8] = grams & 0xFF
    body[16] = 0xD8
    ev = decoder.feed(_make_ac27_frame(bytes(body)))
    assert ev.kind == EventKind.STORED_RECORD
    assert ev.ack_frame is None
    assert ev.weight_kg == pytest.approx(70.0)


def test_ac02_fallback_frames() -> None:
    decoder = ScaleSessionDecoder()
    # Stable 103.0 kg: ac 02 04 06 00 00 ca d4
    f_weight = bytes.fromhex("ac0204060000cad4")
    assert is_ac02_frame(f_weight)
    ev_w = decoder.feed(f_weight)
    assert ev_w.kind == EventKind.LOCKED_WEIGHT
    assert ev_w.weight_kg == pytest.approx(103.0)

    # Impedance 521 ohm: ac 02 fd 01 02 09 cb d4
    f_imp = bytes.fromhex("ac02fd010209cbd4")
    assert is_ac02_frame(f_imp)
    ev_i = decoder.feed(f_imp)
    assert ev_i.kind == EventKind.RESULT
    assert ev_i.impedance_ohm == pytest.approx(521.0)
    assert ev_i.weight_kg == pytest.approx(103.0)


def test_mac_matches_drtrust_ssw526_mfg_payload() -> None:
    # Exact device from drtrust-ssw526-ble-android-guide.md:
    # MAC 98:F6:7A:01:FF:1D, mfg 0x27AC payload 1D FF 01 7A F6
    assert mac_matches_mfg_payload("98:F6:7A:01:FF:1D", bytes.fromhex("1DFF017AF6"))
    assert mac_matches_mfg_payload("98:F6:7A:01:FF:1D", bytes.fromhex("1DFF017AF698"))
    assert not mac_matches_mfg_payload("98:F6:7A:01:FF:1E", bytes.fromhex("1DFF017AF6"))


def test_build_profile_female_lbs() -> None:
    f = build_ac27_profile(100, 165.0, 28, "female", "lbs")
    assert f[7] == 0x01
    assert f[9] == 165
    assert f[12] == 28
    assert f[13] == 0x02
