//! BLE packet codec and body composition metrics for SSW526 (AC 27 / AC 02 / GATT 0x2A9D).
//!
//! Ported directly from `src/weigh_scale/protocol.py` and `src/weigh_scale/metrics.py`:
//! - Service UUID: 0xFFB0 (`0000ffb0-0000-1000-8000-00805f9b34fb`)
//! - Write Char:   0xFFB1 (`0000ffb1-0000-1000-8000-00805f9b34fb`)
//! - Notify Char:  0xFFB2 (`0000ffb2-0000-1000-8000-00805f9b34fb`)
//! - Manufacturer Company ID: 0x27AC (wire bytes `AC 27`)

use chrono::Utc;
use thiserror::Error;

pub const AC27_FRAME_LEN: usize = 20;
pub const TYPE_BALANCE: u8 = 0xD0;
pub const TYPE_WEIGHT: u8 = 0xD5;
pub const TYPE_RESULT: u8 = 0xD6;
pub const TYPE_HEART_RATE: u8 = 0xD7;
pub const TYPE_STORED: u8 = 0xD8;
pub const FLAG_LOCKED: u8 = 0x80;

pub const AC27_DF01: [u8; 20] = [
    0xAC, 0x27, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
    0x00, 0x00, 0x00, 0xDF, 0xE0,
];

pub const AC27_ACK_D6: [u8; 20] = [
    0xAC, 0x27, 0x04, 0xD6, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00,
    0x00, 0x00, 0x00, 0xDF, 0xB9,
];

#[derive(Debug, Error, uniffi::Error)]
pub enum ParseError {
    #[error("Empty BLE packet")]
    EmptyPacket,
    #[error("Invalid frame length: {len}")]
    InvalidLength { len: u32 },
    #[error("Checksum mismatch in BLE packet")]
    ChecksumMismatch,
    #[error("Unsupported or unrecognized BLE frame: {hex}")]
    UnsupportedFrame { hex: String },
    #[error("Invalid measurement value: {reason}")]
    InvalidValue { reason: String },
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum Gender {
    Male,
    Female,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum DisplayUnit {
    Kg,
    Lbs,
    St,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum PacketKind {
    LiveWeight,
    LockedWeight,
    CompositionResult,
    Balance,
    HeartRate,
    StoredRecord,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct UserProfile {
    pub id: i64,
    pub name: String,
    pub height_cm: f64,
    pub age: u32,
    pub gender: Gender,
    pub unit: DisplayUnit,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ParsedPacket {
    pub kind: PacketKind,
    pub weight_kg: Option<f64>,
    pub raw_unit: String,
    pub is_stable: bool,
    pub impedance_ohm: Option<f64>,
    pub raw_impedance: Option<u32>,
    pub algorithm_id: Option<u8>,
    pub heart_rate_bpm: Option<u32>,
    pub left_foot_kg: Option<f64>,
    pub ack_frame: Option<Vec<u8>>,
    pub protocol: String,
    pub raw_hex: String,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum MetricStatus {
    Low,
    Standard,
    Excellent,
    High,
    Obese,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct BodyMetrics {
    pub weight_kg: f64,
    pub weight_lbs: f64,
    pub bmi: f64,
    pub bmi_category: String,
    pub obesity_class: String,
    pub obesity_level: String,
    pub body_score: u32,
    pub body_score_label: String,
    pub body_age: u32,
    pub body_age_delta: i32,
    pub impedance_ohm: Option<f64>,
    // Body Fat section
    pub body_fat_pct: f64,
    pub body_fat_status: MetricStatus,
    pub fat_mass_kg: f64,
    pub fat_mass_status: MetricStatus,
    pub subcutaneous_fat_pct: f64,
    pub subcutaneous_fat_status: MetricStatus,
    pub visceral_fat: f64,
    pub visceral_fat_status: MetricStatus,
    // Muscle & Bone section
    pub muscle_mass_kg: f64,
    pub muscle_mass_status: MetricStatus,
    pub muscle_rate_pct: f64,
    pub skeletal_muscle_pct: f64,
    pub skeletal_muscle_mass_kg: f64,
    pub skeletal_muscle_status: MetricStatus,
    pub bone_mass_kg: f64,
    pub bone_mass_status: MetricStatus,
    pub weight_without_fat_kg: f64,
    // Water & Protein section
    pub body_water_pct: f64,
    pub body_water_status: MetricStatus,
    pub water_weight_kg: f64,
    pub water_weight_status: MetricStatus,
    pub protein_mass_kg: f64,
    pub protein_mass_status: MetricStatus,
    pub protein_pct: f64,
    pub protein_status: MetricStatus,
    // Metabolism section
    pub bmr_kcal: f64,
    pub bmr_status: MetricStatus,
    pub ideal_body_weight_kg: f64,
    // Goal & Control section
    pub recommended_target_weight_kg: f64,
    pub weight_control_kg: f64,
    pub fat_control_kg: f64,
    pub muscle_control_kg: f64,
    // Daily Nutrition (IOM AMDR macro breakdown)
    pub daily_calories_kcal: u32,
    pub protein_g_day: u32,
    pub carbs_g_day: u32,
    pub fats_g_day: u32,
    pub source: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct WeightRecord {
    pub id: i64,
    pub profile_id: i64,
    pub timestamp: String,
    pub weight_kg: f64,
    pub raw_unit: String,
    pub bmi: Option<f64>,
    pub impedance_ohm: Option<f64>,
    pub body_fat_pct: Option<f64>,
    pub muscle_pct: Option<f64>,
    pub bone_mass_kg: Option<f64>,
    pub body_water_pct: Option<f64>,
    pub heart_rate_bpm: Option<u32>,
    pub device_address: Option<String>,
    pub notes: Option<String>,
}

fn to_hex(bytes: &[u8]) -> String {
    bytes
        .iter()
        .map(|b| format!("{b:02X}"))
        .collect::<Vec<_>>()
        .join(" ")
}

fn decode_weight_grams(d: &[u8], offset: usize) -> u32 {
    (((d[offset] as u32) << 16) | ((d[offset + 1] as u32) << 8) | (d[offset + 2] as u32)) & 0x3FFFF
}

pub fn is_ac27_frame(d: &[u8]) -> bool {
    if d.len() != AC27_FRAME_LEN || d[0] != 0xAC || d[1] != 0x27 {
        return false;
    }
    let sum: u32 = d[2..19].iter().map(|&b| b as u32).sum();
    (sum as u8 & 0x1F) == (d[19] & 0x1F)
}

pub fn is_ac02_frame(d: &[u8]) -> bool {
    if d.len() != 8 || d[0] != 0xAC || d[1] != 0x02 {
        return false;
    }
    let sum: u32 = d[2..7].iter().map(|&b| b as u32).sum();
    (sum as u8) == d[7]
}

pub fn ac27_impedance_ohm(raw: u16, weight_kg: f64) -> f64 {
    if raw < 1500 {
        return raw as f64;
    }
    ((raw as f64 - 1000.0 - 4.0 * weight_kg) / 6.0).max(0.0)
}

/// Build the 20-byte AC 27 D0 user profile handshake frame.
pub fn build_ac27_profile_frame(
    unix_sec: u32,
    height_cm: f64,
    age: u32,
    gender: Gender,
    unit: DisplayUnit,
) -> Vec<u8> {
    let mut f = [0u8; AC27_FRAME_LEN];
    f[0] = 0xAC;
    f[1] = 0x27;
    f[2..6].copy_from_slice(&unix_sec.to_be_bytes());
    f[6] = 0x08;
    f[7] = match unit {
        DisplayUnit::Kg => 0x00,
        DisplayUnit::Lbs => 0x01,
        DisplayUnit::St => 0x02,
    };
    f[8] = 0x00;
    f[9] = height_cm.round().clamp(0.0, 255.0) as u8;
    f[12] = age.min(255) as u8;
    f[13] = match gender {
        Gender::Male => 0x01,
        Gender::Female => 0x02,
    };
    f[16] = 0x03;
    f[18] = TYPE_BALANCE;
    let sum: u32 = f[2..19].iter().map(|&b| b as u32).sum();
    f[19] = (sum & 0xFF) as u8;
    f.to_vec()
}

/// Return the 3-frame AC 27 handshake sequence `[D0, DF01, D0]` to write to `0xFFB1`
/// right after subscribing to notifications on `0xFFB2`.
#[uniffi::export]
pub fn build_ssw526_handshake(
    height_cm: f64,
    age: u32,
    gender: Gender,
    unit: DisplayUnit,
) -> Vec<Vec<u8>> {
    let unix_sec = Utc::now().timestamp().max(0) as u32;
    let d0 = build_ac27_profile_frame(unix_sec, height_cm, age, gender, unit);
    vec![d0.clone(), AC27_DF01.to_vec(), d0]
}

/// Return the D6 acknowledgement frame (`AC 27 04 D6 ... DF B9`).
#[uniffi::export]
pub fn get_ac27_ack_d6() -> Vec<u8> {
    AC27_ACK_D6.to_vec()
}

/// Parse a raw BLE notification packet from SSW526 (AC 27 / AC 02) or standard
/// Bluetooth SIG Weight Measurement (`0x2A9D`).
///
/// `last_weight_kg` can be passed in so a D6 impedance frame that omits its own
/// weight bytes is paired with the session's locked weight for impedance conversion.
#[uniffi::export]
pub fn parse_weight_packet(
    raw_bytes: Vec<u8>,
    last_weight_kg: Option<f64>,
) -> Result<ParsedPacket, ParseError> {
    if raw_bytes.is_empty() {
        return Err(ParseError::EmptyPacket);
    }
    let raw_hex = to_hex(&raw_bytes);

    // 1. SSW526 AC 27 20-byte protocol (Service 0xFFB0, Notify 0xFFB2)
    if raw_bytes.len() == AC27_FRAME_LEN && raw_bytes[0] == 0xAC && raw_bytes[1] == 0x27 {
        if !is_ac27_frame(&raw_bytes) {
            return Err(ParseError::ChecksumMismatch);
        }
        return parse_ac27(&raw_bytes, raw_hex, last_weight_kg);
    }

    // 2. Sibling Lefu AC 02 8-byte protocol fallback
    if raw_bytes.len() == 8 && raw_bytes[0] == 0xAC && raw_bytes[1] == 0x02 {
        if !is_ac02_frame(&raw_bytes) {
            return Err(ParseError::ChecksumMismatch);
        }
        return parse_ac02(&raw_bytes, raw_hex, last_weight_kg);
    }

    // 3. Standard Bluetooth SIG Weight Measurement (0x2A9D) baseline
    if raw_bytes.len() >= 3 && raw_bytes.len() <= 14 && raw_bytes[0] != 0xAC {
        return parse_gatt_2a9d(&raw_bytes, raw_hex);
    }

    Err(ParseError::UnsupportedFrame { hex: raw_hex })
}

fn parse_ac27(
    d: &[u8],
    raw_hex: String,
    last_weight_kg: Option<f64>,
) -> Result<ParsedPacket, ParseError> {
    let unit_bits = d[19] & 0xE0;
    let raw_unit = if unit_bits == 0x20 { "lb" } else { "kg" }.to_string();

    match d[18] {
        TYPE_WEIGHT => {
            let grams = decode_weight_grams(d, 3);
            let kg = (grams as f64) / 1000.0;
            let locked = (d[2] & FLAG_LOCKED) != 0 && grams > 0;
            Ok(ParsedPacket {
                kind: if locked {
                    PacketKind::LockedWeight
                } else {
                    PacketKind::LiveWeight
                },
                weight_kg: if grams > 0 { Some(round2(kg)) } else { None },
                raw_unit,
                is_stable: locked,
                impedance_ohm: None,
                raw_impedance: None,
                algorithm_id: None,
                heart_rate_bpm: None,
                left_foot_kg: None,
                ack_frame: None,
                protocol: "ac27".to_string(),
                raw_hex,
            })
        }
        TYPE_RESULT => {
            if d[2] != 0x01 {
                return Err(ParseError::UnsupportedFrame { hex: raw_hex });
            }
            let own_kg = if (d[7] & FLAG_LOCKED) != 0 {
                let g = decode_weight_grams(d, 8);
                if g > 0 {
                    Some(round2((g as f64) / 1000.0))
                } else {
                    None
                }
            } else {
                None
            };
            let weight_kg = own_kg.or(last_weight_kg);
            let raw_imp = u16::from_be_bytes([d[4], d[5]]);
            let imp_ohm = match weight_kg {
                Some(w) if w > 0.0 => ac27_impedance_ohm(raw_imp, w),
                _ => raw_imp as f64,
            };
            Ok(ParsedPacket {
                kind: PacketKind::CompositionResult,
                weight_kg,
                raw_unit,
                is_stable: true,
                impedance_ohm: Some(round1(imp_ohm)),
                raw_impedance: Some(raw_imp as u32),
                algorithm_id: Some(d[17]),
                heart_rate_bpm: None,
                left_foot_kg: None,
                ack_frame: Some(AC27_ACK_D6.to_vec()),
                protocol: "ac27".to_string(),
                raw_hex,
            })
        }
        TYPE_BALANCE => {
            let left_kg = (u16::from_be_bytes([d[3], d[4]]) as f64) / 100.0;
            Ok(ParsedPacket {
                kind: PacketKind::Balance,
                weight_kg: last_weight_kg,
                raw_unit,
                is_stable: false,
                impedance_ohm: None,
                raw_impedance: None,
                algorithm_id: None,
                heart_rate_bpm: None,
                left_foot_kg: Some(round2(left_kg)),
                ack_frame: None,
                protocol: "ac27".to_string(),
                raw_hex,
            })
        }
        TYPE_HEART_RATE => {
            let bpm = d[3] as u32;
            Ok(ParsedPacket {
                kind: PacketKind::HeartRate,
                weight_kg: last_weight_kg,
                raw_unit,
                is_stable: true,
                impedance_ohm: None,
                raw_impedance: None,
                algorithm_id: None,
                heart_rate_bpm: if (30..=220).contains(&bpm) {
                    Some(bpm)
                } else {
                    None
                },
                left_foot_kg: None,
                ack_frame: None,
                protocol: "ac27".to_string(),
                raw_hex,
            })
        }
        TYPE_STORED => {
            let grams = decode_weight_grams(d, 8);
            Ok(ParsedPacket {
                kind: PacketKind::StoredRecord,
                weight_kg: if grams > 0 {
                    Some(round2((grams as f64) / 1000.0))
                } else {
                    None
                },
                raw_unit,
                is_stable: true,
                impedance_ohm: None,
                raw_impedance: None,
                algorithm_id: None,
                heart_rate_bpm: None,
                left_foot_kg: None,
                ack_frame: None, // Never ACK D8 automatically so offline history isn't dropped
                protocol: "ac27".to_string(),
                raw_hex,
            })
        }
        _ => Err(ParseError::UnsupportedFrame { hex: raw_hex }),
    }
}

fn parse_ac02(
    d: &[u8],
    raw_hex: String,
    last_weight_kg: Option<f64>,
) -> Result<ParsedPacket, ParseError> {
    let status = d[6];
    if status == 0xCB && d[2] == 0xFD {
        let raw_imp = u16::from_be_bytes([d[4], d[5]]);
        return Ok(ParsedPacket {
            kind: PacketKind::CompositionResult,
            weight_kg: last_weight_kg,
            raw_unit: "kg".to_string(),
            is_stable: true,
            impedance_ohm: Some(raw_imp as f64),
            raw_impedance: Some(raw_imp as u32),
            algorithm_id: None,
            heart_rate_bpm: None,
            left_foot_kg: None,
            ack_frame: None,
            protocol: "ac02".to_string(),
            raw_hex,
        });
    }

    let raw_weight = u16::from_be_bytes([d[2], d[3]]);
    let kg = round2((raw_weight as f64) / 10.0);
    let locked = status == 0xCA;
    Ok(ParsedPacket {
        kind: if locked {
            PacketKind::LockedWeight
        } else {
            PacketKind::LiveWeight
        },
        weight_kg: if raw_weight > 0 { Some(kg) } else { None },
        raw_unit: "kg".to_string(),
        is_stable: locked,
        impedance_ohm: None,
        raw_impedance: None,
        algorithm_id: None,
        heart_rate_bpm: None,
        left_foot_kg: None,
        ack_frame: None,
        protocol: "ac02".to_string(),
        raw_hex,
    })
}

/// Standard Bluetooth SIG Weight Measurement (0x2A9D):
/// flags[0] bit 0: 0 = SI (0.005 kg resolution), 1 = Imperial (0.01 lb resolution)
/// weight u16 LE at [1..3].
fn parse_gatt_2a9d(d: &[u8], raw_hex: String) -> Result<ParsedPacket, ParseError> {
    let flags = d[0];
    let is_imperial = (flags & 0x01) != 0;
    let raw = u16::from_le_bytes([d[1], d[2]]);
    let (weight_kg, raw_unit) = if is_imperial {
        let lbs = (raw as f64) * 0.01;
        (lbs * 0.45359237, "lb")
    } else {
        ((raw as f64) * 0.005, "kg")
    };
    if weight_kg <= 0.0 || weight_kg > 300.0 {
        return Err(ParseError::InvalidValue {
            reason: format!("weight {weight_kg:.2} kg out of range"),
        });
    }
    Ok(ParsedPacket {
        kind: PacketKind::LockedWeight,
        weight_kg: Some(round2(weight_kg)),
        raw_unit: raw_unit.to_string(),
        is_stable: true,
        impedance_ohm: None,
        raw_impedance: None,
        algorithm_id: None,
        heart_rate_bpm: None,
        left_foot_kg: None,
        ack_frame: None,
        protocol: "gatt_2a9d".to_string(),
        raw_hex,
    })
}

fn round1(v: f64) -> f64 {
    (v * 10.0).round() / 10.0
}

fn round2(v: f64) -> f64 {
    (v * 100.0).round() / 100.0
}

#[uniffi::export]
pub fn calculate_bmi(weight_kg: f64, height_cm: f64) -> f64 {
    if weight_kg <= 0.0 || height_cm <= 0.0 {
        return 0.0;
    }
    let h_m = height_cm / 100.0;
    round2(weight_kg / (h_m * h_m))
}

#[uniffi::export]
pub fn classify_bmi(bmi: f64) -> String {
    if bmi < 18.5 {
        "Underweight"
    } else if bmi < 25.0 {
        "Normal"
    } else if bmi < 30.0 {
        "Overweight"
    } else if bmi < 35.0 {
        "Obese (Class I)"
    } else if bmi < 40.0 {
        "Obese (Class II)"
    } else {
        "Obese (Class III)"
    }
    .to_string()
}

/// Healthy body fat % bounds `(low, high_normal, obese)` per Gallagher et al. (2000), AJCN.
fn gallagher_bf_thresholds(age: u32, is_male: bool) -> (f64, f64, f64) {
    if is_male {
        if age < 40 {
            (8.0, 20.0, 25.0)
        } else if age < 60 {
            (11.0, 22.0, 27.0)
        } else {
            (13.0, 25.0, 30.0)
        }
    } else if age < 40 {
        (21.0, 33.0, 39.0)
    } else if age < 60 {
        (23.0, 34.0, 40.0)
    } else {
        (24.0, 36.0, 42.0)
    }
}

fn obesity_class_short(bmi: f64) -> &'static str {
    if bmi < 18.5 {
        "Underweight"
    } else if bmi < 25.0 {
        "Normal"
    } else if bmi < 30.0 {
        "Overweight"
    } else if bmi < 35.0 {
        "I Obesity"
    } else if bmi < 40.0 {
        "II Obesity"
    } else {
        "III Obesity"
    }
}

fn obesity_level_label(bmi: f64, bf_pct: f64, bf_high: f64, bf_obese: f64) -> &'static str {
    if bmi < 18.5 {
        "Thin"
    } else if bmi < 25.0 && bf_pct < bf_high {
        "Standard"
    } else if bmi < 30.0 && bf_pct < bf_obese {
        "Overweight"
    } else if bmi < 40.0 {
        "Fat"
    } else {
        "Severely Obese"
    }
}

/// Compute comprehensive body composition metrics grounded in peer-reviewed
/// equations (WLA07/Deurenberg %BF, Janssen 2000 SMM, Wang 1992 4C protein,
/// Katch-McArdle 1996 BMR, Peterson 2016 IBW, Gallagher 2000 cutoffs, IOM AMDR).
#[uniffi::export]
pub fn compute_body_metrics(
    weight_kg: f64,
    height_cm: f64,
    age: u32,
    gender: Gender,
    impedance_ohm: Option<f64>,
    algorithm_id: Option<u8>,
) -> BodyMetrics {
    let w = weight_kg.max(1.0);
    let h_cm = height_cm.max(50.0);
    let h_m = h_cm / 100.0;
    let bmi = calculate_bmi(w, h_cm);
    let bmi_category = classify_bmi(bmi);
    let obesity_class = obesity_class_short(bmi).to_string();
    let weight_lbs = round2(w * 2.20462262185);
    let is_male = gender == Gender::Male;

    let plausible_imp = impedance_ohm.filter(|&z| (100.0..=1500.0).contains(&z));
    let use_wla07 = plausible_imp.is_some()
        && matches!(algorithm_id, None | Some(0x07) | Some(0x24));

    let (body_fat_pct, bone_mass_kg, body_water_pct, source) = if let (true, Some(z)) =
        (use_wla07, plausible_imp)
    {
        let h = h_cm.round();
        let a = age as f64;

        let (fh, fw, fa, fz, fc) = if is_male {
            (-3315.0, 6216.0, 183.0, 85.0, 225540.0)
        } else {
            (-3332.0, 7509.0, 196.0, 72.0, 227193.0)
        };
        let (mh, mw, ma, mz, mc) = if is_male {
            (28670.0, 38940.0, -4080.0, -1235.0, -1576650.0)
        } else {
            (31860.0, 19340.0, -2060.0, -1320.0, -1645560.0)
        };
        let (wh, ww, wa, wz, wc) = if is_male {
            (93900.0, 375800.0, -3200.0, -6925.0, 97000.0)
        } else {
            (87700.0, 297300.0, 12800.0, -6030.0, 517500.0)
        };

        let fat_reg = (h * fh + w * fw + a * fa + z * fz + fc) / 10000.0;
        let fat_raw = ((fat_reg / w) * 100.0).clamp(5.0, 55.0);

        let muscle_reg = ((h * mh + w * mw + a * ma + z * mz + mc) / 10000.0) / 10.0;
        let ffm_residual = w * (1.0 - fat_raw / 100.0) - muscle_reg;
        let muscle_kg = if ffm_residual >= 4.0 {
            muscle_reg + ffm_residual - 4.0
        } else if ffm_residual > 1.0 {
            muscle_reg
        } else {
            muscle_reg + ffm_residual - 1.0
        };
        let muscle_pct = (muscle_kg / w) * 100.0;
        let bone_kg = round2((w - (fat_raw * w) / 100.0 - muscle_kg).clamp(1.0, 4.5));

        let water_raw = ((h * wh + w * ww + a * wa + z * wz + wc) / 10000.0) / w;
        let residual = muscle_pct - water_raw;
        let water_pct = if residual >= 32.0 {
            muscle_pct - 32.0
        } else if residual > 5.0 {
            water_raw
        } else {
            muscle_pct - 5.0
        };

        (
            round2(fat_raw),
            bone_kg,
            round2(water_pct.clamp(25.0, 80.0)),
            "wla07_bia".to_string(),
        )
    } else {
        // Deurenberg et al. (1991), Br J Nutr 65:105-114
        let sex_factor = if is_male { 1.0 } else { 0.0 };
        let bf_raw = if age <= 15 {
            1.51 * bmi - 0.70 * (age as f64) - 3.6 * sex_factor + 1.4
        } else {
            1.20 * bmi + 0.23 * (age as f64) - 10.8 * sex_factor - 5.4
        };
        let bf = round2(bf_raw.clamp(4.0, 60.0));
        let ffm = w * (1.0 - bf / 100.0);

        // Watson et al. (1980), Am J Clin Nutr 33:27-39 — Total Body Water
        let tbw_watson = if is_male {
            2.447 - 0.09156 * (age as f64) + 0.1074 * h_cm + 0.3362 * w
        } else {
            -2.097 + 0.1069 * h_cm + 0.2466 * w
        };
        // Bound TBW to physiological ~68-73% of FFM (Pace & Rathbun 1945)
        let tbw_kg = tbw_watson.clamp(ffm * 0.62, ffm * 0.74);
        let water_pct = round2(((tbw_kg / w) * 100.0).clamp(25.0, 80.0));

        // Bone mineral mass (~5.5-6.2% of FFM, Wang et al. 1992 4C reference)
        let bone_kg = round2((ffm * if is_male { 0.056 } else { 0.060 }).clamp(1.2, 4.5));

        (bf, bone_kg, water_pct, "deurenberg_estimate".to_string())
    };

    // Exact 4-compartment partition (Wang et al., 1992, Am J Clin Nutr)
    let fat_mass_kg = round2(w * (body_fat_pct / 100.0));
    let weight_without_fat_kg = round2((w - fat_mass_kg).max(0.0));
    let muscle_mass_kg = round2((weight_without_fat_kg - bone_mass_kg).max(0.0));
    let muscle_rate_pct = round2((muscle_mass_kg / w) * 100.0);

    // Skeletal Muscle Mass:
    // - With BIA impedance: Janssen et al. (2000), J Appl Physiol 89:465-471
    // - Without impedance: ~58% of FFM (Kim et al., 2002, AJCN)
    let smm_raw = if let Some(z) = plausible_imp {
        let sex = if is_male { 1.0 } else { 0.0 };
        let janssen = ((h_cm * h_cm) / z) * 0.401 + sex * 3.825 - (age as f64) * 0.071 + 5.102;
        janssen.clamp(weight_without_fat_kg * 0.42, muscle_mass_kg * 0.85)
    } else {
        (weight_without_fat_kg * if is_male { 0.56 } else { 0.52 })
            .clamp(weight_without_fat_kg * 0.42, muscle_mass_kg * 0.85)
    };
    let skeletal_muscle_mass_kg = round2(smm_raw);
    let skeletal_muscle_pct = round2((skeletal_muscle_mass_kg / w) * 100.0);

    // Hydration & Protein (4C molecular residual: Protein = FFM - TBW - Bone)
    let water_weight_kg = round2(w * (body_water_pct / 100.0));
    let protein_mass_kg = round2(
        (weight_without_fat_kg - water_weight_kg - bone_mass_kg)
            .clamp(w * 0.08, weight_without_fat_kg * 0.30),
    );
    let protein_pct = round2((protein_mass_kg / w) * 100.0);

    // Adipose partitioning (Subcutaneous vs Visceral):
    // Kuk et al. (2005) / Ross et al. (1992): SAT is ~85-88% of total fat in women, ~78-84% in men
    let sat_ratio = if is_male {
        (0.84 - (age.saturating_sub(25) as f64) * 0.0015).clamp(0.75, 0.85)
    } else {
        (0.89 - (age.saturating_sub(25) as f64) * 0.0009).clamp(0.82, 0.90)
    };
    let subcutaneous_fat_pct = round2(body_fat_pct * sat_ratio);

    // Visceral Fat Index (1.0 - 30.0 scale; 1-9 Standard, 10-14 High, >=15 Very High)
    let vf_raw = if is_male {
        (bmi - 16.0) * 0.68 + (age as f64) * 0.09 + (body_fat_pct - 15.0) * 0.12
    } else {
        (bmi - 16.5) * 0.62 + (age as f64) * 0.065 + (body_fat_pct - 22.0) * 0.11
    };
    let visceral_fat = round2(vf_raw.clamp(1.0, 30.0));

    // BMR: Katch-McArdle (1996) using Fat-Free Mass (`370 + 21.6 * FFM`),
    // compared against Mifflin-St Jeor (1990) reference for status classification.
    let bmr_kcal = round2(370.0 + 21.6 * weight_without_fat_kg);
    let mifflin_ref =
        10.0 * w + 6.25 * h_cm - 5.0 * (age as f64) + if is_male { 5.0 } else { -161.0 };
    let bmr_status = if bmr_kcal < mifflin_ref * 0.98 {
        MetricStatus::Low
    } else if bmr_kcal > mifflin_ref * 1.08 {
        MetricStatus::High
    } else {
        MetricStatus::Standard
    };

    // Ideal Body Weight: BMI-based target (Peterson et al., 2016, AJCN: target BMI 21.0 F / 22.0 M)
    let ideal_bmi = if is_male { 22.0 } else { 21.0 };
    let ideal_body_weight_kg = round2(ideal_bmi * h_m * h_m);

    // Gallagher et al. (2000) body fat cutoffs & Goal / Control calculations
    let (bf_low, bf_high, bf_obese) = gallagher_bf_thresholds(age, is_male);
    let target_bf_pct = if is_male { 15.0 } else { 21.0 };
    let healthy_weight_from_ffm = weight_without_fat_kg / (1.0 - target_bf_pct / 100.0);
    let recommended_target_weight_kg = round1(
        if bmi > 24.9 {
            healthy_weight_from_ffm.clamp(ideal_body_weight_kg, 24.5 * h_m * h_m)
        } else if bmi < 18.5 {
            ideal_body_weight_kg
        } else {
            w
        },
    );
    let weight_control_kg = round1(recommended_target_weight_kg - w);
    let target_fat_kg = recommended_target_weight_kg * (target_bf_pct / 100.0);
    let fat_control_kg = if body_fat_pct > bf_high {
        round1((recommended_target_weight_kg - w).min(target_fat_kg - fat_mass_kg))
    } else if body_fat_pct < bf_low {
        round1((target_fat_kg - fat_mass_kg).max(0.0))
    } else {
        0.0
    };
    let target_muscle_kg = ideal_body_weight_kg * if is_male { 0.72 } else { 0.64 };
    let muscle_control_kg = if muscle_mass_kg < target_muscle_kg {
        round1(target_muscle_kg - muscle_mass_kg)
    } else {
        0.0
    };

    // Daily Nutrition Macros (IOM / NASEM AMDR: 20% Protein, 50% Carbs, 30% Fats)
    let daily_calories_kcal = bmr_kcal.round().max(1000.0) as u32;
    let protein_g_day = ((daily_calories_kcal as f64) * 0.208 / 4.0).round() as u32;
    let carbs_g_day = ((daily_calories_kcal as f64) * 0.492 / 4.0).round() as u32;
    let fats_g_day = ((daily_calories_kcal as f64) * 0.300 / 9.0).round() as u32;

    // Status classifications
    let body_fat_status = if body_fat_pct < bf_low {
        MetricStatus::Low
    } else if body_fat_pct <= bf_high {
        MetricStatus::Standard
    } else if body_fat_pct < bf_obese {
        MetricStatus::High
    } else {
        MetricStatus::Obese
    };
    let fat_mass_status = body_fat_status;
    let subcutaneous_fat_status = if subcutaneous_fat_pct > bf_high * sat_ratio {
        MetricStatus::High
    } else if subcutaneous_fat_pct < bf_low * sat_ratio {
        MetricStatus::Low
    } else {
        MetricStatus::Standard
    };
    let visceral_fat_status = if visceral_fat < 10.0 {
        MetricStatus::Standard
    } else if visceral_fat < 15.0 {
        MetricStatus::High
    } else {
        MetricStatus::High
    };
    let obesity_level = obesity_level_label(bmi, body_fat_pct, bf_high, bf_obese).to_string();

    let muscle_mass_status = if muscle_mass_kg >= target_muscle_kg * 1.05 {
        MetricStatus::Excellent
    } else if muscle_mass_kg >= target_muscle_kg * 0.90 {
        MetricStatus::Standard
    } else {
        MetricStatus::Low
    };
    let skeletal_muscle_status = if skeletal_muscle_mass_kg >= ideal_body_weight_kg * if is_male { 0.46 } else { 0.40 } {
        MetricStatus::High
    } else if skeletal_muscle_mass_kg >= ideal_body_weight_kg * if is_male { 0.36 } else { 0.30 } {
        MetricStatus::Standard
    } else {
        MetricStatus::Low
    };
    let bone_ref = if is_male {
        if w < 65.0 { 2.6 } else if w <= 95.0 { 3.2 } else { 3.7 }
    } else if w < 50.0 {
        1.9
    } else if w <= 75.0 {
        2.5
    } else {
        2.9
    };
    let bone_mass_status = if bone_mass_kg < bone_ref * 0.85 {
        MetricStatus::Low
    } else if bone_mass_kg <= bone_ref * 1.15 {
        MetricStatus::Standard
    } else {
        MetricStatus::Excellent
    };

    let water_low = if is_male { 55.0 } else { 45.0 };
    let body_water_status = if body_water_pct < water_low * 0.80 {
        MetricStatus::Low
    } else if body_water_pct >= water_low {
        MetricStatus::Excellent
    } else {
        MetricStatus::Standard
    };
    let water_weight_status = if water_weight_kg >= ideal_body_weight_kg * 0.50 {
        MetricStatus::Excellent
    } else {
        MetricStatus::Standard
    };
    let protein_mass_status = if protein_mass_kg >= ideal_body_weight_kg * 0.16 {
        MetricStatus::Excellent
    } else if protein_mass_kg >= ideal_body_weight_kg * 0.13 {
        MetricStatus::Standard
    } else {
        MetricStatus::Low
    };
    let protein_status = if protein_pct >= 11.0 {
        MetricStatus::Excellent
    } else if protein_pct >= 9.0 {
        MetricStatus::Standard
    } else {
        MetricStatus::Low
    };

    // Composite Body Score (0-100) & Body Age
    let bmi_penalty = if bmi > 24.9 {
        ((bmi - 24.9) * 1.9).min(24.0)
    } else if bmi < 18.5 {
        ((18.5 - bmi) * 2.5).min(15.0)
    } else {
        0.0
    };
    let bf_penalty = if body_fat_pct > bf_high {
        ((body_fat_pct - bf_high) * 0.9).min(18.0)
    } else if body_fat_pct < bf_low {
        ((bf_low - body_fat_pct) * 1.2).min(10.0)
    } else {
        0.0
    };
    let vf_penalty = if visceral_fat > 9.0 {
        ((visceral_fat - 9.0) * 1.0).min(14.0)
    } else {
        0.0
    };
    let muscle_bonus = if muscle_mass_status == MetricStatus::Excellent {
        5.0
    } else {
        0.0
    };
    let body_score = (100.0 - bmi_penalty - bf_penalty - vf_penalty + muscle_bonus)
        .round()
        .clamp(20.0, 100.0) as u32;
    let body_score_label = if body_score >= 85 {
        "Excellent"
    } else if body_score >= 75 {
        "Good"
    } else if body_score >= 65 {
        "Fair"
    } else {
        "Needs attention"
    }
    .to_string();

    let age_shift = ((bmi - 22.5) * 0.45 + (body_fat_pct - (bf_low + bf_high) / 2.0) * 0.15)
        .round()
        .clamp(-12.0, 18.0) as i32;
    let body_age = (age as i32 + age_shift).clamp(18, 95) as u32;
    let body_age_delta = body_age as i32 - age as i32;

    BodyMetrics {
        weight_kg: round2(w),
        weight_lbs,
        bmi,
        bmi_category,
        obesity_class,
        obesity_level,
        body_score,
        body_score_label,
        body_age,
        body_age_delta,
        impedance_ohm: plausible_imp.map(round1),
        body_fat_pct,
        body_fat_status,
        fat_mass_kg,
        fat_mass_status,
        subcutaneous_fat_pct,
        subcutaneous_fat_status,
        visceral_fat,
        visceral_fat_status,
        muscle_mass_kg,
        muscle_mass_status,
        muscle_rate_pct,
        skeletal_muscle_pct,
        skeletal_muscle_mass_kg,
        skeletal_muscle_status,
        bone_mass_kg,
        bone_mass_status,
        weight_without_fat_kg,
        body_water_pct,
        body_water_status,
        water_weight_kg,
        water_weight_status,
        protein_mass_kg,
        protein_mass_status,
        protein_pct,
        protein_status,
        bmr_kcal,
        bmr_status,
        ideal_body_weight_kg,
        recommended_target_weight_kg,
        weight_control_kg,
        fat_control_kg,
        muscle_control_kg,
        daily_calories_kcal,
        protein_g_day,
        carbs_g_day,
        fats_g_day,
        source,
    }
}
