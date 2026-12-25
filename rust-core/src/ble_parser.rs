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

#[derive(Debug, Clone, uniffi::Record)]
pub struct BodyMetrics {
    pub weight_kg: f64,
    pub weight_lbs: f64,
    pub bmi: f64,
    pub bmi_category: String,
    pub impedance_ohm: Option<f64>,
    pub body_fat_pct: Option<f64>,
    pub muscle_pct: Option<f64>,
    pub muscle_mass_kg: Option<f64>,
    pub bone_mass_kg: Option<f64>,
    pub body_water_pct: Option<f64>,
    pub bmr_kcal: i32,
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

fn vendor_round1(value: f64) -> f64 {
    let abs = value.abs();
    let tenth = (abs % 1.0) * 10.0;
    let rounded_tenth = if (tenth % 1.0) > 0.5 {
        tenth.ceil()
    } else {
        tenth.floor()
    };
    let sign = if value < 0.0 { -1.0 } else { 1.0 };
    sign * (abs.trunc() + rounded_tenth / 10.0)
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

/// Compute BMI, WHO category, BMR, and WLA07 body composition (when plausible
/// impedance is available) or Deurenberg body fat fallback.
#[uniffi::export]
pub fn compute_body_metrics(
    weight_kg: f64,
    height_cm: f64,
    age: u32,
    gender: Gender,
    impedance_ohm: Option<f64>,
    algorithm_id: Option<u8>,
) -> BodyMetrics {
    let bmi = calculate_bmi(weight_kg, height_cm);
    let bmi_category = classify_bmi(bmi);
    let weight_lbs = round2(weight_kg * 2.20462262185);
    let is_male = gender == Gender::Male;
    let bmr_offset = if is_male { 5.0 } else { -161.0 };
    let bmr_kcal = (10.0 * weight_kg + 6.25 * height_cm - 5.0 * (age as f64) + bmr_offset).round()
        as i32;

    let plausible_imp = impedance_ohm.filter(|&z| (100.0..=1500.0).contains(&z));
    let use_wla07 = plausible_imp.is_some()
        && matches!(algorithm_id, None | Some(0x07) | Some(0x24));

    if let (true, Some(z)) = (use_wla07, plausible_imp) {
        let h = height_cm.round();
        let w = weight_kg;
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
        let fat_raw = ((fat_reg / w) * 100.0).clamp(5.0, 45.0);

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
        let bone_kg = vendor_round1((w - (fat_raw * w) / 100.0 - muscle_kg).clamp(1.0, 4.0));

        let water_raw = ((h * wh + w * ww + a * wa + z * wz + wc) / 10000.0) / w;
        let residual = muscle_pct - water_raw;
        let water_pct = if residual >= 32.0 {
            muscle_pct - 32.0
        } else if residual > 5.0 {
            water_raw
        } else {
            muscle_pct - 5.0
        };

        return BodyMetrics {
            weight_kg: round2(w),
            weight_lbs,
            bmi,
            bmi_category,
            impedance_ohm: Some(round1(z)),
            body_fat_pct: Some(vendor_round1(fat_raw)),
            muscle_pct: Some(vendor_round1(muscle_pct)),
            muscle_mass_kg: Some(round2(muscle_kg)),
            bone_mass_kg: Some(bone_kg),
            body_water_pct: Some(vendor_round1(water_pct.clamp(20.0, 85.0))),
            bmr_kcal,
            source: "wla07_bia".to_string(),
        };
    }

    // Fallback Deurenberg (1991) body fat estimate
    let sex_factor = if is_male { 1.0 } else { 0.0 };
    let bf_raw = if age <= 15 {
        1.51 * bmi - 0.70 * (age as f64) - 3.6 * sex_factor + 1.4
    } else {
        1.20 * bmi + 0.23 * (age as f64) - 10.8 * sex_factor - 5.4
    };

    BodyMetrics {
        weight_kg: round2(weight_kg),
        weight_lbs,
        bmi,
        bmi_category,
        impedance_ohm: plausible_imp.map(round1),
        body_fat_pct: Some(round1(bf_raw.clamp(3.0, 60.0))),
        muscle_pct: None,
        muscle_mass_kg: None,
        bone_mass_kg: None,
        body_water_pct: None,
        bmr_kcal,
        source: "deurenberg_estimate".to_string(),
    }
}
