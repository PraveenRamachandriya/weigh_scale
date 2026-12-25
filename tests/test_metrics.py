"""Unit tests for BMI, WLA07 body composition, and storage helpers."""

from __future__ import annotations

import csv
import json
from pathlib import Path

import pytest

from weigh_scale.metrics import (
    UserProfile,
    build_weigh_in_result,
    calculate_bmi,
    classify_bmi,
    compute_wla07,
)
from weigh_scale.storage import (
    append_reading_csv,
    append_reading_jsonl,
    default_csv_for_user,
    list_saved_profiles,
    load_profile,
    profile_path_for_user,
    save_profile,
)


def test_bmi_and_categories() -> None:
    assert calculate_bmi(70.0, 175.0) == pytest.approx(22.86, abs=0.01)
    assert classify_bmi(17.5) == "Underweight"
    assert classify_bmi(22.86) == "Normal"
    assert classify_bmi(27.0) == "Overweight"
    assert classify_bmi(32.0) == "Obese (Class I)"
    assert classify_bmi(37.0) == "Obese (Class II)"
    assert classify_bmi(42.0) == "Obese (Class III)"


def test_wla07_body_composition_plausible() -> None:
    comp = compute_wla07(
        weight_kg=87.62,
        height_cm=178.0,
        impedance_ohm=434.92,
        age=35,
        is_male=True,
    )
    assert comp.source == "wla07_bia"
    assert comp.body_fat_pct is not None and 15.0 <= comp.body_fat_pct <= 35.0
    assert comp.body_water_pct is not None and 40.0 <= comp.body_water_pct <= 70.0
    assert comp.bone_mass_kg is not None and 2.0 <= comp.bone_mass_kg <= 4.0
    assert comp.muscle_pct is not None and 50.0 <= comp.muscle_pct <= 85.0


def test_build_result_with_and_without_impedance() -> None:
    profile = UserProfile(height_cm=175.0, age=30, gender="male")

    res_bia = build_weigh_in_result(
        72.5,
        profile,
        impedance_ohm=480.0,
        algorithm_id=0x07,
        timestamp="2026-12-25T09:45:00+05:30",
    )
    assert res_bia.bmi == pytest.approx(23.67, abs=0.01)
    assert res_bia.bmi_category == "Normal"
    assert res_bia.composition_source == "wla07_bia"
    assert res_bia.body_water_pct is not None

    res_weight_only = build_weigh_in_result(
        72.5,
        profile,
        impedance_ohm=None,
        timestamp="2026-12-25T09:45:00+05:30",
    )
    assert res_weight_only.bmi == pytest.approx(23.67, abs=0.01)
    assert res_weight_only.composition_source == "deurenberg_estimate"
    assert res_weight_only.body_water_pct is None


def test_profile_and_reading_storage(tmp_path: Path) -> None:
    prof_path = tmp_path / "profile.json"
    profile = UserProfile(height_cm=176.0, age=31, gender="male", unit="kg")
    save_profile(profile, prof_path)
    assert load_profile(prof_path) == profile

    result = build_weigh_in_result(
        74.2,
        profile,
        impedance_ohm=460.0,
        algorithm_id=0x07,
        timestamp="2026-12-25T09:45:00+05:30",
    )

    csv_path = tmp_path / "readings.csv"
    append_reading_csv(result, csv_path)
    append_reading_csv(result, csv_path)
    with csv_path.open(encoding="utf-8") as fh:
        rows = list(csv.DictReader(fh))
    assert len(rows) == 2
    assert float(rows[0]["weight_kg"]) == pytest.approx(74.2)
    assert float(rows[0]["bmi"]) == pytest.approx(23.95, abs=0.01)

    jsonl_path = tmp_path / "readings.jsonl"
    append_reading_jsonl(result, jsonl_path)
    lines = jsonl_path.read_text(encoding="utf-8").splitlines()
    assert len(lines) == 1
    assert json.loads(lines[0])["weight_kg"] == pytest.approx(74.2)


def test_named_multi_user_profiles_and_separate_csv(tmp_path: Path) -> None:
    profiles_dir = tmp_path / "profiles"
    default_path = tmp_path / "profile.json"

    p_default = UserProfile(height_cm=175.0, age=30, gender="male", csv_path="readings_praveen.csv")
    save_profile(p_default, default_path)

    p_female_path = profile_path_for_user("Priya", profiles_dir=profiles_dir, default_path=default_path)
    assert p_female_path == profiles_dir / "priya.json"
    assert default_csv_for_user("Priya") == Path("readings_priya.csv")

    p_female = UserProfile(
        height_cm=162.0,
        age=28,
        gender="female",
        unit="kg",
        name="Priya",
        csv_path=str(tmp_path / "readings_priya.csv"),
    )
    save_profile(p_female, p_female_path)

    loaded = load_profile(p_female_path)
    assert loaded == p_female
    assert loaded is not None and loaded.gender == "female"
    assert loaded.csv_path == str(tmp_path / "readings_priya.csv")

    listed = list_saved_profiles(profiles_dir=profiles_dir, default_path=default_path)
    labels = [label for label, _, _ in listed]
    assert labels == ["default", "Priya"]
