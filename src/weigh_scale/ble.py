"""macOS-compatible BLE scanner and GATT client for SSW526 (bleak)."""

from __future__ import annotations

import asyncio
from collections.abc import Callable
from dataclasses import dataclass
import time

from bleak import BleakClient, BleakScanner
from bleak.backends.characteristic import BleakGATTCharacteristic
from bleak.backends.device import BLEDevice
from bleak.backends.scanner import AdvertisementData

from weigh_scale.metrics import UserProfile, WeighInResult, build_weigh_in_result
from weigh_scale.storage import PairedDevice
from weigh_scale.protocol import (
    AC02_COMPANY_ID,
    AC27_COMPANY_ID,
    DEFAULT_DEVICE_NAME,
    INDICATE_CHAR_UUID,
    NOTIFY_CHAR_UUID,
    SERVICE_UUID,
    WRITE_CHAR_UUID,
    EventKind,
    ScaleEvent,
    ScaleSessionDecoder,
    build_handshake_frames,
    mac_matches_mfg_payload,
)


@dataclass(frozen=True)
class DiscoveredDevice:
    """Summary of a discovered BLE peripheral."""

    device: BLEDevice
    name: str
    address: str
    rssi: int | None
    service_uuids: tuple[str, ...]
    manufacturer_data: dict[int, bytes]
    matched_reason: str | None


def match_scale_advertisement(
    device: BLEDevice,
    adv: AdvertisementData,
    *,
    target_name: str | None = DEFAULT_DEVICE_NAME,
    target_mac: str | None = None,
    target_address: str | None = None,
    paired: PairedDevice | None = None,
) -> str | None:
    """Return a human-readable match reason if the advertisement belongs to the scale."""
    name = adv.local_name or device.name or ""
    uuids = {u.lower() for u in (adv.service_uuids or [])}
    mfg = adv.manufacturer_data or {}

    if target_address:
        if device.address.lower() == target_address.lower():
            return f"address={device.address}"
        return None

    if target_mac:
        if device.address.lower() == target_mac.lower():
            return f"mac={target_mac}"
        for cid in (AC27_COMPANY_ID, AC02_COMPANY_ID):
            payload = mfg.get(cid)
            if payload and mac_matches_mfg_payload(target_mac, payload):
                return f"mfg 0x{cid:04X} MAC echo"
        # If user explicitly passed --mac, do not match unrelated scales
        return None

    if paired is not None:
        if device.address.lower() == paired.address.lower():
            return f"paired ({paired.name})"
        if paired.mfg_company_id is not None and paired.mfg_payload_hex:
            payload = mfg.get(paired.mfg_company_id)
            expected = bytes.fromhex(paired.mfg_payload_hex)
            if payload and len(payload) >= 5 and payload[: min(6, len(expected))] == expected[: min(6, len(expected))]:
                return f"paired mfg 0x{paired.mfg_company_id:04X}"
        return None

    if target_name and target_name.lower() in name.lower():
        return f"name={name!r}"

    if AC27_COMPANY_ID in mfg and SERVICE_UUID in uuids:
        return "mfg 0x27AC + service 0xFFB0"

    if AC27_COMPANY_ID in mfg:
        return "mfg 0x27AC"

    if SERVICE_UUID in uuids and ("ssw" in name.lower() or "scale" in name.lower() or not name):
        return "service 0xFFB0"

    return None


def discovered_to_paired(discovered: DiscoveredDevice) -> PairedDevice:
    """Build a PairedDevice record from a discovered scale advertisement."""
    mfg_cid: int | None = None
    mfg_hex: str | None = None
    for cid in (AC27_COMPANY_ID, AC02_COMPANY_ID):
        if cid in discovered.manufacturer_data:
            mfg_cid = cid
            mfg_hex = discovered.manufacturer_data[cid][:6].hex().upper()
            break
    return PairedDevice(
        name=discovered.name,
        address=discovered.address,
        mfg_company_id=mfg_cid,
        mfg_payload_hex=mfg_hex,
        service_uuids=discovered.service_uuids,
    )


async def verify_scale_connection(discovered: DiscoveredDevice) -> tuple[bool, bool]:
    """Briefly connect to confirm service 0xFFB0 write/notify characteristics exist."""
    async with BleakClient(discovered.device, timeout=15.0) as client:
        write_char, notify_chars = _select_characteristics(client)
        return write_char is not None, len(notify_chars) > 0


async def scan_ble_devices(
    *,
    timeout: float = 10.0,
    target_name: str | None = DEFAULT_DEVICE_NAME,
    target_mac: str | None = None,
    target_address: str | None = None,
    paired: PairedDevice | None = None,
) -> list[DiscoveredDevice]:
    """Scan for nearby BLE devices and flag any matching weigh scales."""
    found: dict[str, DiscoveredDevice] = {}

    def on_detect(device: BLEDevice, adv: AdvertisementData) -> None:
        name = adv.local_name or device.name or "(unnamed)"
        reason = match_scale_advertisement(
            device,
            adv,
            target_name=target_name,
            target_mac=target_mac,
            target_address=target_address,
            paired=paired,
        )
        found[device.address] = DiscoveredDevice(
            device=device,
            name=name,
            address=device.address,
            rssi=adv.rssi,
            service_uuids=tuple(sorted(u.lower() for u in (adv.service_uuids or []))),
            manufacturer_data=dict(adv.manufacturer_data or {}),
            matched_reason=reason,
        )

    scanner = BleakScanner(detection_callback=on_detect)
    await scanner.start()
    try:
        await asyncio.sleep(timeout)
    finally:
        await scanner.stop()

    return sorted(
        found.values(),
        key=lambda d: (d.matched_reason is None, -(d.rssi if d.rssi is not None else -999)),
    )


async def find_scale(
    *,
    timeout: float = 30.0,
    target_name: str | None = DEFAULT_DEVICE_NAME,
    target_mac: str | None = None,
    target_address: str | None = None,
    paired: PairedDevice | None = None,
) -> DiscoveredDevice | None:
    """Scan continuously until the target weigh scale advertises or timeout expires."""
    hit: asyncio.Future[DiscoveredDevice] = asyncio.get_running_loop().create_future()

    def on_detect(device: BLEDevice, adv: AdvertisementData) -> None:
        if hit.done():
            return
        reason = match_scale_advertisement(
            device,
            adv,
            target_name=target_name,
            target_mac=target_mac,
            target_address=target_address,
            paired=paired,
        )
        if reason is not None:
            name = adv.local_name or device.name or DEFAULT_DEVICE_NAME
            hit.set_result(
                DiscoveredDevice(
                    device=device,
                    name=name,
                    address=device.address,
                    rssi=adv.rssi,
                    service_uuids=tuple(sorted(u.lower() for u in (adv.service_uuids or []))),
                    manufacturer_data=dict(adv.manufacturer_data or {}),
                    matched_reason=reason,
                )
            )

    scanner = BleakScanner(detection_callback=on_detect)
    await scanner.start()
    try:
        return await asyncio.wait_for(hit, timeout=timeout)
    except TimeoutError:
        return None
    finally:
        await scanner.stop()


def _select_characteristics(
    client: BleakClient,
) -> tuple[BleakGATTCharacteristic | None, list[BleakGATTCharacteristic]]:
    """Locate 0xFFB1 write char and 0xFFB2 (plus optional 0xFFB3) notify chars."""
    write_char: BleakGATTCharacteristic | None = None
    notify_chars: list[BleakGATTCharacteristic] = []

    service = client.services.get_service(SERVICE_UUID)
    if service is None:
        return None, []

    for char in service.characteristics:
        uuid = char.uuid.lower()
        props = set(char.properties)
        if uuid == WRITE_CHAR_UUID and ("write" in props or "write-without-response" in props):
            write_char = char
        elif uuid in (NOTIFY_CHAR_UUID, INDICATE_CHAR_UUID) and (
            "notify" in props or "indicate" in props
        ):
            notify_chars.append(char)

    if write_char is None:
        for char in service.characteristics:
            if "write" in char.properties or "write-without-response" in char.properties:
                write_char = char
                break

    if not notify_chars:
        for char in service.characteristics:
            if "notify" in char.properties or "indicate" in char.properties:
                notify_chars.append(char)

    return write_char, notify_chars


async def _write_char_safe(
    client: BleakClient,
    char: BleakGATTCharacteristic,
    payload: bytes,
) -> None:
    prefer_response = "write" in char.properties
    try:
        await client.write_gatt_char(char, payload, response=prefer_response)
    except Exception:
        if prefer_response and "write-without-response" in char.properties:
            await client.write_gatt_char(char, payload, response=False)
        else:
            raise


async def inspect_scale_gatt(
    discovered: DiscoveredDevice,
    *,
    listen_seconds: float = 20.0,
    profile: UserProfile | None = None,
    send_handshake: bool = False,
    on_log: Callable[[str], None] | None = None,
) -> None:
    """Connect to the scale, dump all GATT services/characteristics, and log raw frames."""
    log = on_log or print
    decoder = ScaleSessionDecoder()

    async with BleakClient(discovered.device, timeout=15.0) as client:
        log(f"Connected to {discovered.name} ({discovered.address})")
        for svc in client.services:
            log(f"Service {svc.uuid} ({svc.description})")
            for char in svc.characteristics:
                props = ", ".join(char.properties)
                log(f"  Char {char.uuid} [{props}] ({char.description})")

        write_char, notify_chars = _select_characteristics(client)
        if not notify_chars:
            log("No notify/indicate characteristics found under service 0xFFB0.")
            return

        def on_notify(sender: BleakGATTCharacteristic, data: bytearray) -> None:
            raw = bytes(data)
            ev = decoder.feed(raw)
            log(
                f"NOTIFY {sender.uuid[-8:-4].upper() if len(sender.uuid) >= 8 else sender.uuid} | "
                f"{ev.raw_hex} | {ev.kind.value} | {ev.note}"
            )

        for char in notify_chars:
            await client.start_notify(char, on_notify)
            log(f"Subscribed to {char.uuid}")

        if send_handshake and write_char is not None and profile is not None:
            for idx, frame in enumerate(build_handshake_frames(profile), start=1):
                await _write_char_safe(client, write_char, frame)
                log(f"WROTE handshake #{idx} -> {write_char.uuid}: {frame.hex(' ').upper()}")

        log(f"Listening for notifications for {listen_seconds:.0f}s... Step on the scale now.")
        await asyncio.sleep(listen_seconds)


async def read_weigh_in(
    discovered: DiscoveredDevice,
    profile: UserProfile,
    *,
    read_timeout: float = 45.0,
    composition_hold_s: float = 6.0,
    composition_extended_hold_s: float = 22.0,
    send_handshake: bool = True,
    on_status: Callable[[str], None] | None = None,
    on_event: Callable[[ScaleEvent], None] | None = None,
) -> WeighInResult:
    """Connect to the scale, perform handshake, stream readings, and return WeighInResult."""
    status = on_status or (lambda _msg: None)
    decoder = ScaleSessionDecoder()
    loop = asyncio.get_running_loop()

    done_event = asyncio.Event()
    disconnected_event = asyncio.Event()
    stable_since: float | None = None
    ack_tasks: list[asyncio.Task[None]] = []

    def on_disconnect(_client: BleakClient) -> None:
        disconnected_event.set()
        done_event.set()

    async with BleakClient(
        discovered.device,
        timeout=15.0,
        disconnected_callback=on_disconnect,
    ) as client:
        status(f"Connected to {discovered.name} ({discovered.address})")
        write_char, notify_chars = _select_characteristics(client)
        if not notify_chars:
            raise RuntimeError(
                f"Service {SERVICE_UUID} (0xFFB0) or notify characteristic 0xFFB2 not found on "
                f"{discovered.name}. Run `weigh-scale inspect` to view GATT services."
            )

        async def send_ack(frame: bytes) -> None:
            if write_char is None or not client.is_connected:
                return
            try:
                await _write_char_safe(client, write_char, frame)
            except Exception as exc:
                status(f"Warning: failed to ACK D6 frame ({exc})")

        def on_notify(_sender: BleakGATTCharacteristic, data: bytearray) -> None:
            nonlocal stable_since
            ev = decoder.feed(bytes(data))
            if on_event is not None:
                on_event(ev)

            if ev.ack_frame is not None:
                ack_tasks.append(loop.create_task(send_ack(ev.ack_frame)))

            if decoder.has_stable_weight and stable_since is None:
                stable_since = time.monotonic()

            if ev.kind == EventKind.RESULT and decoder.best_weight_kg > 0:
                done_event.set()

        # Subscribe FIRST (matches FitDays / openScale order: CCCD before D0 profile write)
        for char in notify_chars:
            await client.start_notify(char, on_notify)

        if send_handshake and write_char is not None:
            for frame in build_handshake_frames(profile):
                try:
                    await _write_char_safe(client, write_char, frame)
                except Exception as exc:
                    status(
                        f"Profile write refused ({exc}); continuing without profile handshake "
                        "(scale will still report weight via plateau detection)."
                    )
                    break
            else:
                status("Profile handshake sent (D0 -> DF01 -> D0). Step on scale barefoot...")
        else:
            status("Subscribed to 0xFFB2. Step on the scale...")

        deadline = time.monotonic() + read_timeout
        while not done_event.is_set():
            now = time.monotonic()
            if now >= deadline:
                break
            if stable_since is not None:
                hold = (
                    composition_extended_hold_s
                    if decoder.is_composition_pending
                    else composition_hold_s
                )
                if (now - stable_since) >= hold:
                    break
            try:
                await asyncio.wait_for(done_event.wait(), timeout=0.25)
            except TimeoutError:
                continue

        if ack_tasks:
            await asyncio.gather(*ack_tasks, return_exceptions=True)

        if client.is_connected:
            for char in notify_chars:
                try:
                    await client.stop_notify(char)
                except Exception:
                    pass

    weight_kg = decoder.best_weight_kg
    if weight_kg <= 0:
        raise TimeoutError(
            "No weight reading received before timeout. "
            "Step on the scale to wake it, wait for the Bluetooth icon, then stand still."
        )

    return build_weigh_in_result(
        weight_kg=weight_kg,
        profile=profile,
        device_name=discovered.name,
        impedance_ohm=decoder.impedance_ohm,
        heart_rate_bpm=decoder.heart_rate_bpm,
        algorithm_id=decoder.algorithm_id,
        protocol=decoder.protocol,
    )
