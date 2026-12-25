"""Local profile configuration (single & named multi-user) and CSV / JSONL storage."""

from __future__ import annotations

from dataclasses import asdict, dataclass
from datetime import datetime, timezone
import csv
import json
from pathlib import Path
import re

from weigh_scale.metrics import DisplayUnit, Gender, UserProfile, WeighInResult

CONFIG_DIR = Path.home() / ".config" / "weigh-scale"
DEFAULT_PROFILE_PATH = CONFIG_DIR / "profile.json"
DEFAULT_DEVICE_PATH = CONFIG_DIR / "device.json"
PROFILES_DIR = CONFIG_DIR / "profiles"
DEFAULT_CSV_PATH = Path("readings.csv")


@dataclass(frozen=True)
class PairedDevice:
    """Locally paired BLE scale stored outside the repository."""

    name: str
    address: str
    mfg_company_id: int | None = None
    mfg_payload_hex: str | None = None
    service_uuids: tuple[str, ...] = ()
    paired_at: str = ""

CSV_COLUMNS = [
    "timestamp",
    "device_name",
    "weight_kg",
    "weight_lbs",
    "bmi",
    "bmi_category",
    "impedance_ohm",
    "heart_rate_bpm",
    "body_fat_pct",
    "muscle_pct",
    "muscle_mass_kg",
    "bone_mass_kg",
    "body_water_pct",
    "bmr_kcal",
    "composition_source",
    "algorithm_id",
    "protocol",
]


def sanitize_profile_name(name: str) -> str:
    slug = re.sub(r"[^a-zA-Z0-9_-]+", "_", name.strip()).strip("_").lower()
    if not slug:
        raise ValueError(f"Invalid profile name: {name!r}")
    return slug


def profile_path_for_user(
    user: str | None = None,
    *,
    profile_file: Path | None = None,
    profiles_dir: Path = PROFILES_DIR,
    default_path: Path = DEFAULT_PROFILE_PATH,
) -> Path:
    if profile_file is not None:
        return profile_file
    if user:
        return profiles_dir / f"{sanitize_profile_name(user)}.json"
    return default_path


def default_csv_for_user(user: str | None = None) -> Path:
    if user:
        return Path(f"readings_{sanitize_profile_name(user)}.csv")
    return DEFAULT_CSV_PATH


def save_profile(profile: UserProfile, path: Path = DEFAULT_PROFILE_PATH) -> Path:
    path.parent.mkdir(parents=True, exist_ok=True)
    payload: dict[str, object] = {
        "height_cm": profile.height_cm,
        "age": profile.age,
        "gender": profile.gender,
        "unit": profile.unit,
    }
    if profile.name:
        payload["name"] = profile.name
    if profile.csv_path:
        payload["csv_path"] = profile.csv_path
    path.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
    return path


def load_profile(path: Path = DEFAULT_PROFILE_PATH) -> UserProfile | None:
    if not path.exists():
        return None
    data = json.loads(path.read_text(encoding="utf-8"))
    gender: Gender = data.get("gender", "male")
    unit: DisplayUnit = data.get("unit", "kg")
    return UserProfile(
        height_cm=float(data["height_cm"]),
        age=int(data.get("age", 30)),
        gender=gender,
        unit=unit,
        name=data.get("name"),
        csv_path=data.get("csv_path"),
    )


def list_saved_profiles(
    *,
    profiles_dir: Path = PROFILES_DIR,
    default_path: Path = DEFAULT_PROFILE_PATH,
) -> list[tuple[str, Path, UserProfile]]:
    """Return all saved profiles as (label, path, UserProfile)."""
    results: list[tuple[str, Path, UserProfile]] = []
    default_prof = load_profile(default_path)
    if default_prof is not None:
        results.append((default_prof.name or "default", default_path, default_prof))
    if profiles_dir.exists():
        for path in sorted(profiles_dir.glob("*.json")):
            prof = load_profile(path)
            if prof is not None:
                results.append((prof.name or path.stem, path, prof))
    return results


def append_reading_csv(result: WeighInResult, path: Path = DEFAULT_CSV_PATH) -> Path:
    path.parent.mkdir(parents=True, exist_ok=True)
    write_header = not path.exists() or path.stat().st_size == 0
    row = result.to_dict()
    with path.open("a", newline="", encoding="utf-8") as fh:
        writer = csv.DictWriter(fh, fieldnames=CSV_COLUMNS)
        if write_header:
            writer.writeheader()
        writer.writerow({col: row.get(col) for col in CSV_COLUMNS})
    return path


def append_reading_jsonl(result: WeighInResult, path: Path) -> Path:
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open("a", encoding="utf-8") as fh:
        fh.write(json.dumps(result.to_dict()) + "\n")
    return path


def save_paired_device(
    device: PairedDevice,
    path: Path = DEFAULT_DEVICE_PATH,
) -> Path:
    path.parent.mkdir(parents=True, exist_ok=True)
    payload = asdict(device)
    payload["service_uuids"] = list(device.service_uuids)
    if not payload["paired_at"]:
        payload["paired_at"] = datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")
    path.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")
    return path


def load_paired_device(path: Path = DEFAULT_DEVICE_PATH) -> PairedDevice | None:
    if not path.exists():
        return None
    data = json.loads(path.read_text(encoding="utf-8"))
    return PairedDevice(
        name=str(data["name"]),
        address=str(data["address"]),
        mfg_company_id=data.get("mfg_company_id"),
        mfg_payload_hex=data.get("mfg_payload_hex"),
        service_uuids=tuple(data.get("service_uuids") or ()),
        paired_at=str(data.get("paired_at") or ""),
    )


def remove_paired_device(path: Path = DEFAULT_DEVICE_PATH) -> bool:
    if path.exists():
        path.unlink()
        return True
    return False
