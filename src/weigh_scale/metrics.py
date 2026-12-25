"""User profile, BMI calculation, and WLA07 body composition metrics."""

from __future__ import annotations

from dataclasses import asdict, dataclass
from datetime import datetime, timezone
import math
from typing import Literal

Gender = Literal["male", "female"]
DisplayUnit = Literal["kg", "lbs", "st"]

# WLA07 regression table ported from openScale / ble-scale-sync for AC 27 scales
# reporting composition algorithm 0x07 or 0x24 in the D6 result frame.
_WLA07_ROWS: dict[str, tuple[dict[str, float], dict[str, float]]] = {
    "fat": (
        # female
        {"height": -3332, "weight": 7509, "age": 196, "impedance": 72, "constant": 227193},
        # male
        {"height": -3315, "weight": 6216, "age": 183, "impedance": 85, "constant": 225540},
    ),
    "muscle": (
        {"height": 31860, "weight": 19340, "age": -2060, "impedance": -1320, "constant": -1645560},
        {"height": 28670, "weight": 38940, "age": -4080, "impedance": -1235, "constant": -1576650},
    ),
    "water": (
        {"height": 87700, "weight": 297300, "age": 12800, "impedance": -6030, "constant": 517500},
        {"height": 93900, "weight": 375800, "age": -3200, "impedance": -6925, "constant": 97000},
    ),
}

WLA07_ALGORITHMS = frozenset({0x07, 0x24})
MIN_PLAUSIBLE_IMPEDANCE_OHM = 100.0
MAX_PLAUSIBLE_IMPEDANCE_OHM = 1500.0


@dataclass(frozen=True)
class UserProfile:
    """Anthropometric profile needed for BMI, scale handshake, and body composition."""

    height_cm: float
    age: int = 30
    gender: Gender = "male"
    unit: DisplayUnit = "kg"
    name: str | None = None
    csv_path: str | None = None

    def __post_init__(self) -> None:
        if not (50.0 <= self.height_cm <= 250.0):
            raise ValueError(f"height_cm must be between 50 and 250, got {self.height_cm}")
        if not (5 <= self.age <= 120):
            raise ValueError(f"age must be between 5 and 120, got {self.age}")
        if self.gender not in ("male", "female"):
            raise ValueError(f"gender must be 'male' or 'female', got {self.gender!r}")
        if self.unit not in ("kg", "lbs", "st"):
            raise ValueError(f"unit must be 'kg', 'lbs', or 'st', got {self.unit!r}")

    @property
    def whole_cm(self) -> int:
        return min(0xFF, max(0, round(self.height_cm)))


@dataclass(frozen=True)
class BodyComposition:
    """Computed body composition metrics."""

    body_fat_pct: float | None = None
    muscle_pct: float | None = None
    muscle_mass_kg: float | None = None
    bone_mass_kg: float | None = None
    body_water_pct: float | None = None
    bmr_kcal: int | None = None
    source: str = "bmi_only"


@dataclass(frozen=True)
class WeighInResult:
    """Final parsed weigh-in with weight, BMI, and optional body composition."""

    timestamp: str
    device_name: str
    weight_kg: float
    weight_lbs: float
    bmi: float
    bmi_category: str
    impedance_ohm: float | None = None
    heart_rate_bpm: int | None = None
    body_fat_pct: float | None = None
    muscle_pct: float | None = None
    muscle_mass_kg: float | None = None
    bone_mass_kg: float | None = None
    body_water_pct: float | None = None
    bmr_kcal: int | None = None
    composition_source: str = "bmi_only"
    algorithm_id: int | None = None
    protocol: str = "ac27"

    def to_dict(self) -> dict[str, object]:
        return asdict(self)


def calculate_bmi(weight_kg: float, height_cm: float) -> float:
    """Calculate Body Mass Index (kg / m^2) rounded to 2 decimal places."""
    if weight_kg <= 0:
        raise ValueError(f"weight_kg must be positive, got {weight_kg}")
    if height_cm <= 0:
        raise ValueError(f"height_cm must be positive, got {height_cm}")
    height_m = height_cm / 100.0
    return round(weight_kg / (height_m * height_m), 2)


def classify_bmi(bmi: float) -> str:
    """Return standard WHO BMI category."""
    if bmi < 18.5:
        return "Underweight"
    if bmi < 25.0:
        return "Normal"
    if bmi < 30.0:
        return "Overweight"
    if bmi < 35.0:
        return "Obese (Class I)"
    if bmi < 40.0:
        return "Obese (Class II)"
    return "Obese (Class III)"


def kg_to_lbs(weight_kg: float) -> float:
    return round(weight_kg * 2.20462262185, 2)


def is_plausible_impedance(impedance_ohm: float | None) -> bool:
    return (
        impedance_ohm is not None
        and MIN_PLAUSIBLE_IMPEDANCE_OHM <= impedance_ohm <= MAX_PLAUSIBLE_IMPEDANCE_OHM
    )


def _clamp(value: float, lo: float, hi: float) -> float:
    return min(max(value, lo), hi)


def _vendor_round1(value: float) -> float:
    """Vendor rounding to 1 decimal: round up only when next digit remainder > 0.5."""
    frac = abs(value) % 1.0
    tenth = frac * 10.0
    rounded_tenth = math.ceil(tenth) if (tenth % 1.0) > 0.5 else math.floor(tenth)
    sign = -1.0 if value < 0 else 1.0
    return sign * (math.trunc(abs(value)) + rounded_tenth / 10.0)


def compute_wla07(
    weight_kg: float,
    height_cm: float,
    impedance_ohm: float,
    age: int,
    is_male: bool,
) -> BodyComposition:
    """Compute body fat %, muscle %, bone mass kg, and water % via WLA07."""
    h = int(round(height_cm))
    w = weight_kg
    z = impedance_ohm
    idx = 1 if is_male else 0

    def regress(key: str) -> float:
        c = _WLA07_ROWS[key][idx]
        return (
            h * c["height"]
            + w * c["weight"]
            + age * c["age"]
            + z * c["impedance"]
            + c["constant"]
        ) / 10000.0

    fat_raw = _clamp((regress("fat") / w) * 100.0, 5.0, 45.0)

    muscle_reg = regress("muscle") / 10.0
    ffm_residual = w * (1.0 - fat_raw / 100.0) - muscle_reg
    if ffm_residual >= 4.0:
        muscle_kg = muscle_reg + ffm_residual - 4.0
    elif ffm_residual > 1.0:
        muscle_kg = muscle_reg
    else:
        muscle_kg = muscle_reg + ffm_residual - 1.0
    muscle_pct = (muscle_kg / w) * 100.0

    bone_kg = _vendor_round1(_clamp(w - (fat_raw * w) / 100.0 - muscle_kg, 1.0, 4.0))

    water_raw = regress("water") / w
    residual = muscle_pct - water_raw
    if residual >= 32.0:
        water_pct = muscle_pct - 32.0
    elif residual > 5.0:
        water_pct = water_raw
    else:
        water_pct = muscle_pct - 5.0

    bmr = estimate_bmr_mifflin(weight_kg, height_cm, age, is_male)
    return BodyComposition(
        body_fat_pct=_vendor_round1(fat_raw),
        muscle_pct=_vendor_round1(muscle_pct),
        muscle_mass_kg=round(muscle_kg, 2),
        bone_mass_kg=bone_kg,
        body_water_pct=_vendor_round1(_clamp(water_pct, 20.0, 85.0)),
        bmr_kcal=bmr,
        source="wla07_bia",
    )


def estimate_body_fat_deurenberg(bmi: float, age: int, is_male: bool) -> float:
    """Fallback body fat % estimate from BMI, age, and sex (Deurenberg 1991)."""
    sex_factor = 1.0 if is_male else 0.0
    if age <= 15:
        bf = 1.51 * bmi - 0.70 * age - 3.6 * sex_factor + 1.4
    else:
        bf = 1.20 * bmi + 0.23 * age - 10.8 * sex_factor - 5.4
    return round(_clamp(bf, 3.0, 60.0), 1)


def estimate_bmr_mifflin(weight_kg: float, height_cm: float, age: int, is_male: bool) -> int:
    """Mifflin-St Jeor resting metabolic rate (kcal/day)."""
    offset = 5.0 if is_male else -161.0
    return round(10.0 * weight_kg + 6.25 * height_cm - 5.0 * age + offset)


def build_weigh_in_result(
    weight_kg: float,
    profile: UserProfile,
    *,
    device_name: str = "SSW526",
    impedance_ohm: float | None = None,
    heart_rate_bpm: int | None = None,
    algorithm_id: int | None = None,
    protocol: str = "ac27",
    timestamp: str | None = None,
) -> WeighInResult:
    """Build a complete WeighInResult with BMI and body composition."""
    ts = timestamp or datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")
    bmi = calculate_bmi(weight_kg, profile.height_cm)
    category = classify_bmi(bmi)
    is_male = profile.gender == "male"

    if is_plausible_impedance(impedance_ohm) and (
        algorithm_id in WLA07_ALGORITHMS or algorithm_id is None
    ):
        assert impedance_ohm is not None
        comp = compute_wla07(
            weight_kg=weight_kg,
            height_cm=profile.whole_cm,
            impedance_ohm=impedance_ohm,
            age=profile.age,
            is_male=is_male,
        )
    else:
        bf_est = estimate_body_fat_deurenberg(bmi, profile.age, is_male)
        bmr = estimate_bmr_mifflin(weight_kg, profile.height_cm, profile.age, is_male)
        comp = BodyComposition(
            body_fat_pct=bf_est,
            bmr_kcal=bmr,
            source="deurenberg_estimate",
        )

    return WeighInResult(
        timestamp=ts,
        device_name=device_name,
        weight_kg=round(weight_kg, 2),
        weight_lbs=kg_to_lbs(weight_kg),
        bmi=bmi,
        bmi_category=category,
        impedance_ohm=round(impedance_ohm, 1) if is_plausible_impedance(impedance_ohm) else None,
        heart_rate_bpm=heart_rate_bpm,
        body_fat_pct=comp.body_fat_pct,
        muscle_pct=comp.muscle_pct,
        muscle_mass_kg=comp.muscle_mass_kg,
        bone_mass_kg=comp.bone_mass_kg,
        body_water_pct=comp.body_water_pct,
        bmr_kcal=comp.bmr_kcal,
        composition_source=comp.source,
        algorithm_id=algorithm_id,
        protocol=protocol,
    )
