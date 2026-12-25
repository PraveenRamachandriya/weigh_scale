"""Command-line interface for connecting a MacBook to the SSW526 scale."""

from __future__ import annotations

import argparse
import asyncio
import json
from pathlib import Path
import sys

from rich.console import Console
from rich.panel import Panel
from rich.table import Table

from weigh_scale.ble import (
    discovered_to_paired,
    find_scale,
    inspect_scale_gatt,
    read_weigh_in,
    scan_ble_devices,
    verify_scale_connection,
)
from weigh_scale.metrics import UserProfile, WeighInResult
from weigh_scale.protocol import DEFAULT_DEVICE_NAME, EventKind, ScaleEvent
from weigh_scale.storage import (
    DEFAULT_CSV_PATH,
    DEFAULT_DEVICE_PATH,
    DEFAULT_PROFILE_PATH,
    PairedDevice,
    append_reading_csv,
    append_reading_jsonl,
    default_csv_for_user,
    list_saved_profiles,
    load_paired_device,
    load_profile,
    profile_path_for_user,
    remove_paired_device,
    save_paired_device,
    save_profile,
)

console = Console()


def _get_profile_path(args: argparse.Namespace) -> Path:
    explicit_file = Path(args.profile_file) if args.profile_file else None
    return profile_path_for_user(args.user, profile_file=explicit_file)


def _resolve_profile(args: argparse.Namespace) -> UserProfile:
    path = _get_profile_path(args)
    saved = load_profile(path)
    height_cm = args.height if args.height is not None else (saved.height_cm if saved else None)
    if height_cm is None:
        user_flag = f" --user {args.user}" if args.user else ""
        raise SystemExit(
            f"No height found for profile ({path}).\n"
            f"Pass --height <cm> or save a profile first:\n"
            f"  uv run weigh-scale profile{user_flag} --height 165 --age 28 --gender female"
        )
    age = args.age if args.age is not None else (saved.age if saved else 30)
    gender = args.gender if args.gender is not None else (saved.gender if saved else "male")
    unit = args.unit if args.unit is not None else (saved.unit if saved else "kg")
    name = args.user or (saved.name if saved else None)
    csv_path = saved.csv_path if saved else None
    return UserProfile(
        height_cm=height_cm,
        age=age,
        gender=gender,
        unit=unit,
        name=name,
        csv_path=csv_path,
    )


def _render_result(result: WeighInResult) -> None:
    table = Table(show_header=False, box=None, padding=(0, 2))
    table.add_column("Metric", style="bold cyan")
    table.add_column("Value", style="bold white")

    table.add_row("Weight", f"{result.weight_kg:.2f} kg  ({result.weight_lbs:.2f} lbs)")
    table.add_row("BMI", f"{result.bmi:.2f}  ({result.bmi_category})")

    if result.impedance_ohm is not None:
        table.add_row("Impedance", f"{result.impedance_ohm:.1f} Ω")
    if result.body_fat_pct is not None:
        suffix = "" if result.composition_source == "wla07_bia" else " (BMI estimate)"
        table.add_row("Body Fat", f"{result.body_fat_pct:.1f}%{suffix}")
    if result.muscle_pct is not None and result.muscle_mass_kg is not None:
        table.add_row("Muscle", f"{result.muscle_pct:.1f}%  ({result.muscle_mass_kg:.2f} kg)")
    if result.bone_mass_kg is not None:
        table.add_row("Bone Mass", f"{result.bone_mass_kg:.1f} kg")
    if result.body_water_pct is not None:
        table.add_row("Body Water", f"{result.body_water_pct:.1f}%")
    if result.bmr_kcal is not None:
        table.add_row("BMR", f"{result.bmr_kcal} kcal/day")
    if result.heart_rate_bpm is not None:
        table.add_row("Heart Rate", f"{result.heart_rate_bpm} bpm")

    table.add_row("Device", f"{result.device_name} [{result.protocol}]")
    table.add_row("Timestamp", result.timestamp)

    console.print(Panel(table, title="[bold green]Weigh-In Complete[/bold green]", expand=False))


async def _cmd_scan(args: argparse.Namespace) -> int:
    console.print(
        f"[cyan]Scanning for BLE devices for {args.timeout:.0f}s... "
        "Step on your scale to wake it.[/cyan]"
    )
    devices = await scan_ble_devices(
        timeout=args.timeout,
        target_name=args.name,
        target_mac=args.mac,
        target_address=args.address,
    )
    if not args.all:
        matched = [d for d in devices if d.matched_reason is not None]
        if matched:
            devices = matched
        else:
            console.print(
                "[yellow]No SSW526 / 0x27AC / 0xFFB0 scale matched. "
                "Showing all discovered devices instead:[/yellow]"
            )

    table = Table(title="Discovered BLE Devices")
    table.add_column("Match", style="green")
    table.add_column("Name", style="bold")
    table.add_column("RSSI", justify="right")
    table.add_column("CoreBluetooth UUID / Addr")
    table.add_column("Services")
    table.add_column("Manufacturer Data")

    for d in devices:
        mfg_str = ", ".join(f"0x{k:04X}:{v.hex().upper()}" for k, v in d.manufacturer_data.items())
        svc_str = ", ".join(u[4:8].upper() if u.endswith("00805f9b34fb") else u for u in d.service_uuids)
        table.add_row(
            d.matched_reason or "",
            d.name,
            str(d.rssi) if d.rssi is not None else "-",
            d.address,
            svc_str or "-",
            mfg_str or "-",
        )

    console.print(table)
    return 0


def _resolve_paired_device(args: argparse.Namespace) -> PairedDevice | None:
    if getattr(args, "ignore_paired", False) or args.mac or args.address:
        return None
    return load_paired_device(Path(args.device_file))


async def _cmd_pair(args: argparse.Namespace) -> int:
    device_path = Path(args.device_file)

    if args.unpair:
        if remove_paired_device(device_path):
            console.print(f"[green]Unpaired scale (removed {device_path}).[/green]")
        else:
            console.print(f"[yellow]No paired scale found at {device_path}.[/yellow]")
        return 0

    if args.show:
        paired = load_paired_device(device_path)
        if paired is None:
            console.print(f"[yellow]No scale paired yet ({device_path}).[/yellow]")
            console.print("Step on the scale and run: uv run weigh-scale pair")
            return 0
        console.print(f"[green]Paired scale ({device_path}):[/green] {paired}")
        return 0

    console.print(
        f"[cyan]Scanning for {args.name} scale to pair (timeout {args.timeout:.0f}s)... "
        "Step on the scale to wake it.[/cyan]"
    )
    devices = await scan_ble_devices(
        timeout=args.timeout,
        target_name=args.name,
        target_mac=args.mac,
        target_address=args.address,
    )
    candidates = [d for d in devices if d.matched_reason is not None]
    if not candidates:
        console.print(
            "[red]No matching scale found.[/red] "
            "Step on the scale so its display/Bluetooth icon turns on, or run `uv run weigh-scale scan --all`."
        )
        return 1

    if len(candidates) == 1:
        chosen = candidates[0]
    else:
        table = Table(title="Select Scale to Pair")
        table.add_column("#", style="bold cyan", justify="right")
        table.add_column("Name", style="bold")
        table.add_column("RSSI", justify="right")
        table.add_column("Match", style="green")
        table.add_column("CoreBluetooth UUID")
        for idx, d in enumerate(candidates, start=1):
            table.add_row(str(idx), d.name, str(d.rssi or "-"), d.matched_reason or "", d.address)
        console.print(table)
        raw_choice = input(f"Enter number [1-{len(candidates)}] (default 1): ").strip() or "1"
        idx = int(raw_choice)
        if not (1 <= idx <= len(candidates)):
            raise SystemExit(f"Invalid selection: {raw_choice}")
        chosen = candidates[idx - 1]

    console.print(
        f"[green]Found {chosen.name}[/green] ({chosen.address}) [dim]({chosen.matched_reason})[/dim]"
    )

    if not args.no_verify:
        console.print("[dim]Verifying GATT service 0xFFB0 connection...[/dim]")
        has_write, has_notify = await verify_scale_connection(chosen)
        if not has_notify:
            console.print(
                "[yellow]Warning:[/yellow] Service 0xFFB0 notify characteristic was not found "
                "during verification, but saving device anyway."
            )
        else:
            console.print(
                f"[green]Verified GATT service 0xFFB0[/green] "
                f"(write={'yes' if has_write else 'no'}, notify=yes)."
            )

    paired = discovered_to_paired(chosen)
    saved_path = save_paired_device(paired, device_path)
    console.print(f"[bold green]Paired {paired.name}[/bold green] -> saved to [dim]{saved_path}[/dim]")
    return 0


async def _cmd_inspect(args: argparse.Namespace) -> int:
    profile = None
    if args.handshake:
        profile = _resolve_profile(args)
    paired = _resolve_paired_device(args)

    target_desc = f"paired scale {paired.name}" if paired else args.name
    console.print(
        f"[cyan]Scanning for {target_desc} (timeout {args.scan_timeout:.0f}s)... "
        "Step on the scale to wake it.[/cyan]"
    )
    discovered = await find_scale(
        timeout=args.scan_timeout,
        target_name=args.name,
        target_mac=args.mac,
        target_address=args.address,
        paired=paired,
    )
    if discovered is None:
        console.print("[red]Scale not found. Make sure it is awake and Bluetooth is enabled.[/red]")
        return 1

    console.print(
        f"[green]Found {discovered.name}[/green] ({discovered.address}) "
        f"[dim]({discovered.matched_reason})[/dim]"
    )
    await inspect_scale_gatt(
        discovered,
        listen_seconds=args.listen,
        profile=profile,
        send_handshake=args.handshake,
        on_log=console.print,
    )
    return 0


async def _cmd_weigh(args: argparse.Namespace) -> int:
    profile = _resolve_profile(args)
    csv_target: str | None
    if args.no_csv:
        csv_target = None
    elif args.csv is not None:
        csv_target = args.csv
    else:
        csv_target = profile.csv_path

    if not args.json_output:
        label = f"{profile.name} — " if profile.name else ""
        csv_note = f", CSV: {csv_target}" if csv_target else ""
        console.print(
            f"[cyan]Profile:[/cyan] {label}{profile.height_cm:.1f} cm, age {profile.age}, "
            f"{profile.gender}, display unit {profile.unit}{csv_note}"
        )

    paired = _resolve_paired_device(args)
    target_desc = f"paired scale {paired.name}" if paired else args.name

    while True:
        if not args.json_output:
            console.print(
                f"[cyan]Scanning for {target_desc} (timeout {args.scan_timeout:.0f}s)... "
                "Step on the scale to wake it.[/cyan]"
            )
        discovered = await find_scale(
            timeout=args.scan_timeout,
            target_name=args.name,
            target_mac=args.mac,
            target_address=args.address,
            paired=paired,
        )
        if discovered is None:
            console.print(
                "[red]Timed out waiting for scale.[/red] "
                "Tap/step on the scale to wake its Bluetooth icon, then retry."
            )
            return 1

        if not args.json_output:
            console.print(
                f"[green]Found {discovered.name}[/green] ({discovered.address}, "
                f"RSSI {discovered.rssi} dBm) [dim]({discovered.matched_reason})[/dim]"
            )

        def on_status(msg: str) -> None:
            if not args.json_output:
                console.print(f"[dim]{msg}[/dim]")

        def on_event(ev: ScaleEvent) -> None:
            if args.json_output:
                return
            if args.debug:
                console.print(f"[dim]RX {ev.raw_hex} -> {ev.kind.value}: {ev.note}[/dim]")
            elif ev.kind == EventKind.LIVE_WEIGHT and ev.weight_kg:
                console.print(f"  Live weight: [yellow]{ev.weight_kg:.2f} kg[/yellow]", end="\r")
            elif ev.kind == EventKind.LOCKED_WEIGHT and ev.weight_kg:
                console.print(
                    f"  [bold green]Locked weight: {ev.weight_kg:.2f} kg[/bold green] "
                    "[dim](stay barefoot briefly for impedance/body composition...)[/dim]"
                )
            elif ev.kind == EventKind.BALANCE and ev.left_foot_kg is not None:
                console.print(f"  [dim]{ev.note}[/dim]")
            elif ev.kind == EventKind.RESULT and ev.impedance_ohm is not None:
                console.print(
                    f"  [cyan]Impedance received: {ev.impedance_ohm:.1f} Ω[/cyan]"
                )
            elif ev.kind == EventKind.UNKNOWN:
                console.print(f"  [yellow]Raw frame: {ev.raw_hex} ({ev.note})[/yellow]")

        result = await read_weigh_in(
            discovered,
            profile,
            read_timeout=args.read_timeout,
            send_handshake=not args.no_handshake,
            on_status=on_status,
            on_event=on_event,
        )

        if args.json_output:
            print(json.dumps(result.to_dict(), indent=2))
        else:
            console.print()
            _render_result(result)

        if csv_target:
            csv_path = append_reading_csv(result, Path(csv_target))
            if not args.json_output:
                console.print(f"[dim]Saved reading to {csv_path}[/dim]")

        if args.jsonl:
            jsonl_path = append_reading_jsonl(result, Path(args.jsonl))
            if not args.json_output:
                console.print(f"[dim]Appended JSONL reading to {jsonl_path}[/dim]")

        if not args.continuous:
            return 0

        if not args.json_output:
            console.print("[dim]Waiting 5s before listening for next weigh-in...[/dim]")
        await asyncio.sleep(5.0)


def _cmd_profile(args: argparse.Namespace) -> int:
    if args.list_profiles:
        profiles = list_saved_profiles()
        if not profiles:
            console.print("[yellow]No saved profiles yet.[/yellow]")
            return 0
        table = Table(title="Saved User Profiles")
        table.add_column("User", style="bold cyan")
        table.add_column("Height (cm)", justify="right")
        table.add_column("Age", justify="right")
        table.add_column("Gender")
        table.add_column("Unit")
        table.add_column("Default CSV")
        table.add_column("Profile File", style="dim")
        for label, path, prof in profiles:
            table.add_row(
                label,
                f"{prof.height_cm:.1f}",
                str(prof.age),
                prof.gender,
                prof.unit,
                prof.csv_path or "-",
                str(path),
            )
        console.print(table)
        return 0

    path = _get_profile_path(args)
    creating_or_updating = any(
        x is not None for x in (args.height, args.age, args.gender, args.unit, args.csv)
    )
    if not creating_or_updating:
        saved = load_profile(path)
        if saved is None:
            console.print(f"[yellow]No profile saved at {path}.[/yellow]")
            console.print(
                "Example: uv run weigh-scale profile --user alice --height 165 --age 28 "
                "--gender female --csv readings_alice.csv"
            )
            return 0
        console.print(f"[green]Saved profile ({path}):[/green] {saved}")
        return 0

    existing = load_profile(path)
    height = args.height if args.height is not None else (existing.height_cm if existing else None)
    if height is None:
        raise SystemExit("Please pass --height <cm> when creating a profile for the first time.")

    csv_path = args.csv
    if csv_path is None:
        if existing and existing.csv_path:
            csv_path = existing.csv_path
        elif args.user:
            csv_path = str(default_csv_for_user(args.user))

    profile = UserProfile(
        height_cm=height,
        age=args.age if args.age is not None else (existing.age if existing else 30),
        gender=args.gender if args.gender is not None else (existing.gender if existing else "male"),
        unit=args.unit if args.unit is not None else (existing.unit if existing else "kg"),
        name=args.user or (existing.name if existing else None),
        csv_path=csv_path,
    )
    saved_path = save_profile(profile, path)
    console.print(f"[green]Saved profile to {saved_path}:[/green] {profile}")
    return 0


def _add_target_args(parser: argparse.ArgumentParser) -> None:
    parser.add_argument(
        "--name",
        default=DEFAULT_DEVICE_NAME,
        help=f"BLE advertised device name substring (default: {DEFAULT_DEVICE_NAME})",
    )
    parser.add_argument(
        "--mac",
        default=None,
        help="Optional scale MAC address (e.g. AA:BB:CC:DD:EE:FF) matched via 0x27AC payload on macOS",
    )
    parser.add_argument(
        "--address",
        default=None,
        help="Optional macOS CoreBluetooth device UUID from `weigh-scale scan`",
    )
    parser.add_argument(
        "--device-file",
        default=str(DEFAULT_DEVICE_PATH),
        help=f"Path to locally paired scale JSON (default: {DEFAULT_DEVICE_PATH})",
    )
    parser.add_argument(
        "--ignore-paired",
        action="store_true",
        help="Ignore the saved paired scale and match any advertising SSW526 scale",
    )


def _add_profile_args(parser: argparse.ArgumentParser) -> None:
    parser.add_argument(
        "--user",
        "-u",
        default=None,
        help="Named user profile (e.g. --user alice; stored in ~/.config/weigh-scale/profiles/<user>.json)",
    )
    parser.add_argument("--height", type=float, default=None, help="Height in cm (required for BMI)")
    parser.add_argument("--age", type=int, default=None, help="Age in years (default: 30)")
    parser.add_argument(
        "--gender",
        choices=["male", "female"],
        default=None,
        help="Gender for scale BIA handshake (default: male)",
    )
    parser.add_argument(
        "--unit",
        choices=["kg", "lbs", "st"],
        default=None,
        help="Scale display unit echoed in handshake (default: kg)",
    )
    parser.add_argument(
        "--profile-file",
        default=None,
        help=f"Explicit path to a profile JSON file (default: {DEFAULT_PROFILE_PATH})",
    )


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="weigh-scale",
        description="Connect a MacBook to an SSW526 BLE scale for weight & BMI.",
    )
    sub = parser.add_subparsers(dest="command")

    p_weigh = sub.add_parser("weigh", help="Connect to scale and read weight, BMI & body composition")
    _add_target_args(p_weigh)
    _add_profile_args(p_weigh)
    p_weigh.add_argument("--scan-timeout", type=float, default=30.0, help="Seconds to scan (default: 30)")
    p_weigh.add_argument("--read-timeout", type=float, default=45.0, help="Seconds to wait for reading (default: 45)")
    p_weigh.add_argument("--no-handshake", action="store_true", help="Skip writing D0/DF01 profile handshake")
    p_weigh.add_argument("--continuous", action="store_true", help="Keep listening for multiple weigh-ins")
    p_weigh.add_argument(
        "--csv",
        nargs="?",
        const=str(DEFAULT_CSV_PATH),
        default=None,
        help=f"Append reading to CSV file (overrides profile default CSV; bare flag uses {DEFAULT_CSV_PATH})",
    )
    p_weigh.add_argument(
        "--no-csv",
        action="store_true",
        help="Do not write to CSV even if the profile has a default CSV configured",
    )
    p_weigh.add_argument("--jsonl", default=None, help="Append reading to a JSON Lines file")
    p_weigh.add_argument("--json", dest="json_output", action="store_true", help="Output result as JSON")
    p_weigh.add_argument("--debug", action="store_true", help="Print every raw hex BLE notification frame")

    p_scan = sub.add_parser("scan", help="Scan nearby BLE devices and highlight SSW526 scales")
    _add_target_args(p_scan)
    p_scan.add_argument("--timeout", type=float, default=10.0, help="Scan duration in seconds (default: 10)")
    p_scan.add_argument("--all", action="store_true", help="Show all BLE peripherals, not just matching scales")

    p_pair = sub.add_parser("pair", help="Discover, verify, and save your SSW526 scale locally")
    _add_target_args(p_pair)
    p_pair.add_argument("--timeout", type=float, default=15.0, help="Scan duration in seconds (default: 15)")
    p_pair.add_argument("--show", action="store_true", help="Show the currently paired scale")
    p_pair.add_argument("--unpair", action="store_true", help="Remove the locally paired scale")
    p_pair.add_argument("--no-verify", action="store_true", help="Skip brief GATT verification connect")

    p_inspect = sub.add_parser("inspect", help="Dump GATT services/characteristics and raw hex packets")
    _add_target_args(p_inspect)
    _add_profile_args(p_inspect)
    p_inspect.add_argument("--scan-timeout", type=float, default=20.0, help="Seconds to scan (default: 20)")
    p_inspect.add_argument("--listen", type=float, default=20.0, help="Seconds to log notifications (default: 20)")
    p_inspect.add_argument(
        "--handshake",
        action="store_true",
        help="Also send the AC 27 D0/DF01 handshake during inspection",
    )

    p_profile = sub.add_parser("profile", help="Save, view, or list user profiles (height, age, gender, CSV)")
    _add_profile_args(p_profile)
    p_profile.add_argument(
        "--csv",
        default=None,
        help="Default CSV file to automatically save weigh-ins for this profile",
    )
    p_profile.add_argument(
        "--list",
        dest="list_profiles",
        action="store_true",
        help="List all saved user profiles",
    )

    return parser


def main(argv: list[str] | None = None) -> None:
    parser = build_parser()
    raw_args = list(sys.argv[1:] if argv is None else argv)
    if not raw_args or raw_args[0].startswith("-"):
        # Allow `weigh-scale --height 175` as shorthand for `weigh-scale weigh --height 175`
        if not raw_args or raw_args[0] not in ("-h", "--help"):
            raw_args = ["weigh", *raw_args]

    args = parser.parse_args(raw_args)

    try:
        if args.command == "profile":
            rc = _cmd_profile(args)
        elif args.command == "pair":
            rc = asyncio.run(_cmd_pair(args))
        elif args.command == "scan":
            rc = asyncio.run(_cmd_scan(args))
        elif args.command == "inspect":
            rc = asyncio.run(_cmd_inspect(args))
        else:
            rc = asyncio.run(_cmd_weigh(args))
    except KeyboardInterrupt:
        console.print("\n[yellow]Interrupted.[/yellow]")
        raise SystemExit(130) from None
    except Exception as exc:
        msg = str(exc)
        if "bluetooth" in msg.lower() and ("unauthorized" in msg.lower() or "powered off" in msg.lower()):
            console.print(
                f"[red]macOS Bluetooth error:[/red] {msg}\n"
                "Check System Settings -> Privacy & Security -> Bluetooth and allow your terminal app."
            )
            raise SystemExit(1) from None
        console.print(f"[red]Error:[/red] {msg}")
        raise SystemExit(1) from None

    raise SystemExit(rc)
