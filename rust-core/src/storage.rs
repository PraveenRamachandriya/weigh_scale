//! Local-first SQLite storage for multi-user profiles and weight logs.

use rusqlite::{params, Connection};
use thiserror::Error;

use crate::ble_parser::{DisplayUnit, Gender, UserProfile, WeightRecord};

#[derive(Debug, Error, uniffi::Error)]
pub enum StorageError {
    #[error("SQLite error: {detail}")]
    Database { detail: String },
    #[error("Record not found: {id}")]
    NotFound { id: i64 },
}

impl From<rusqlite::Error> for StorageError {
    fn from(err: rusqlite::Error) -> Self {
        StorageError::Database {
            detail: err.to_string(),
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct SummaryStats {
    pub count: u32,
    pub start_kg: f64,
    pub current_kg: f64,
    pub min_kg: f64,
    pub max_kg: f64,
    pub avg_kg: f64,
    pub net_change_kg: f64,
}

fn gender_to_str(g: Gender) -> &'static str {
    match g {
        Gender::Male => "male",
        Gender::Female => "female",
    }
}

fn str_to_gender(s: &str) -> Gender {
    if s.eq_ignore_ascii_case("female") {
        Gender::Female
    } else {
        Gender::Male
    }
}

fn unit_to_str(u: DisplayUnit) -> &'static str {
    match u {
        DisplayUnit::Kg => "kg",
        DisplayUnit::Lbs => "lbs",
        DisplayUnit::St => "st",
    }
}

fn str_to_unit(s: &str) -> DisplayUnit {
    match s.to_ascii_lowercase().as_str() {
        "lbs" | "lb" => DisplayUnit::Lbs,
        "st" => DisplayUnit::St,
        _ => DisplayUnit::Kg,
    }
}

fn open_connection(db_path: &str) -> Result<Connection, StorageError> {
    let conn = Connection::open(db_path)?;
    conn.execute_batch(
        "
        PRAGMA foreign_keys = ON;

        CREATE TABLE IF NOT EXISTS user_profiles (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            name TEXT NOT NULL UNIQUE,
            height_cm REAL NOT NULL,
            age INTEGER NOT NULL,
            gender TEXT NOT NULL,
            unit TEXT NOT NULL DEFAULT 'kg'
        );

        CREATE TABLE IF NOT EXISTS weight_logs (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            profile_id INTEGER NOT NULL DEFAULT 1,
            timestamp TEXT NOT NULL,
            weight_kg REAL NOT NULL,
            raw_unit TEXT NOT NULL DEFAULT 'kg',
            bmi REAL,
            impedance_ohm REAL,
            body_fat_pct REAL,
            muscle_pct REAL,
            bone_mass_kg REAL,
            body_water_pct REAL,
            heart_rate_bpm INTEGER,
            device_address TEXT,
            notes TEXT,
            FOREIGN KEY (profile_id) REFERENCES user_profiles(id) ON DELETE CASCADE
        );

        CREATE INDEX IF NOT EXISTS idx_weight_logs_profile_ts
            ON weight_logs(profile_id, timestamp DESC);
        ",
    )?;
    Ok(conn)
}

#[uniffi::export]
pub fn init_database(db_path: String) -> Result<(), StorageError> {
    let _conn = open_connection(&db_path)?;
    Ok(())
}

#[uniffi::export]
pub fn upsert_profile(
    db_path: String,
    name: String,
    height_cm: f64,
    age: u32,
    gender: Gender,
    unit: DisplayUnit,
) -> Result<UserProfile, StorageError> {
    let conn = open_connection(&db_path)?;
    conn.execute(
        "
        INSERT INTO user_profiles (name, height_cm, age, gender, unit)
        VALUES (?1, ?2, ?3, ?4, ?5)
        ON CONFLICT(name) DO UPDATE SET
            height_cm = excluded.height_cm,
            age = excluded.age,
            gender = excluded.gender,
            unit = excluded.unit
        ",
        params![
            name.trim(),
            height_cm,
            age as i64,
            gender_to_str(gender),
            unit_to_str(unit)
        ],
    )?;

    let mut stmt = conn.prepare(
        "SELECT id, name, height_cm, age, gender, unit FROM user_profiles WHERE name = ?1",
    )?;
    let profile = stmt.query_row(params![name.trim()], |row| {
        Ok(UserProfile {
            id: row.get(0)?,
            name: row.get(1)?,
            height_cm: row.get(2)?,
            age: row.get::<_, i64>(3)? as u32,
            gender: str_to_gender(&row.get::<_, String>(4)?),
            unit: str_to_unit(&row.get::<_, String>(5)?),
        })
    })?;
    Ok(profile)
}

#[uniffi::export]
pub fn list_profiles(db_path: String) -> Result<Vec<UserProfile>, StorageError> {
    let conn = open_connection(&db_path)?;
    let mut stmt =
        conn.prepare("SELECT id, name, height_cm, age, gender, unit FROM user_profiles ORDER BY id ASC")?;
    let rows = stmt.query_map([], |row| {
        Ok(UserProfile {
            id: row.get(0)?,
            name: row.get(1)?,
            height_cm: row.get(2)?,
            age: row.get::<_, i64>(3)? as u32,
            gender: str_to_gender(&row.get::<_, String>(4)?),
            unit: str_to_unit(&row.get::<_, String>(5)?),
        })
    })?;
    let mut out = Vec::new();
    for item in rows {
        out.push(item?);
    }
    Ok(out)
}

#[uniffi::export]
pub fn get_profile(db_path: String, profile_id: i64) -> Result<UserProfile, StorageError> {
    let conn = open_connection(&db_path)?;
    let mut stmt = conn.prepare(
        "SELECT id, name, height_cm, age, gender, unit FROM user_profiles WHERE id = ?1",
    )?;
    let profile = stmt
        .query_row(params![profile_id], |row| {
            Ok(UserProfile {
                id: row.get(0)?,
                name: row.get(1)?,
                height_cm: row.get(2)?,
                age: row.get::<_, i64>(3)? as u32,
                gender: str_to_gender(&row.get::<_, String>(4)?),
                unit: str_to_unit(&row.get::<_, String>(5)?),
            })
        })
        .map_err(|e| match e {
            rusqlite::Error::QueryReturnedNoRows => StorageError::NotFound { id: profile_id },
            other => StorageError::from(other),
        })?;
    Ok(profile)
}

#[uniffi::export]
pub fn insert_weight_record(
    db_path: String,
    record: WeightRecord,
) -> Result<i64, StorageError> {
    let conn = open_connection(&db_path)?;
    conn.execute(
        "
        INSERT INTO weight_logs (
            profile_id, timestamp, weight_kg, raw_unit, bmi,
            impedance_ohm, body_fat_pct, muscle_pct, bone_mass_kg,
            body_water_pct, heart_rate_bpm, device_address, notes
        )
        VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)
        ",
        params![
            record.profile_id,
            record.timestamp,
            record.weight_kg,
            record.raw_unit,
            record.bmi,
            record.impedance_ohm,
            record.body_fat_pct,
            record.muscle_pct,
            record.bone_mass_kg,
            record.body_water_pct,
            record.heart_rate_bpm.map(|v| v as i64),
            record.device_address,
            record.notes
        ],
    )?;
    Ok(conn.last_insert_rowid())
}

#[uniffi::export]
pub fn query_weight_records(
    db_path: String,
    profile_id: i64,
    from_iso: Option<String>,
    to_iso: Option<String>,
) -> Result<Vec<WeightRecord>, StorageError> {
    let conn = open_connection(&db_path)?;
    let mut stmt = conn.prepare(
        "
        SELECT id, profile_id, timestamp, weight_kg, raw_unit, bmi,
               impedance_ohm, body_fat_pct, muscle_pct, bone_mass_kg,
               body_water_pct, heart_rate_bpm, device_address, notes
        FROM weight_logs
        WHERE profile_id = ?1
          AND (?2 IS NULL OR timestamp >= ?2)
          AND (?3 IS NULL OR timestamp <= ?3)
        ORDER BY timestamp ASC
        ",
    )?;
    let rows = stmt.query_map(params![profile_id, from_iso, to_iso], |row| {
        Ok(WeightRecord {
            id: row.get(0)?,
            profile_id: row.get(1)?,
            timestamp: row.get(2)?,
            weight_kg: row.get(3)?,
            raw_unit: row.get(4)?,
            bmi: row.get(5)?,
            impedance_ohm: row.get(6)?,
            body_fat_pct: row.get(7)?,
            muscle_pct: row.get(8)?,
            bone_mass_kg: row.get(9)?,
            body_water_pct: row.get(10)?,
            heart_rate_bpm: row.get::<_, Option<i64>>(11)?.map(|v| v as u32),
            device_address: row.get(12)?,
            notes: row.get(13)?,
        })
    })?;
    let mut out = Vec::new();
    for r in rows {
        out.push(r?);
    }
    Ok(out)
}

#[uniffi::export]
pub fn delete_weight_record(db_path: String, record_id: i64) -> Result<(), StorageError> {
    let conn = open_connection(&db_path)?;
    let affected = conn.execute("DELETE FROM weight_logs WHERE id = ?1", params![record_id])?;
    if affected == 0 {
        return Err(StorageError::NotFound { id: record_id });
    }
    Ok(())
}

#[uniffi::export]
pub fn compute_summary_stats(records: Vec<WeightRecord>) -> Option<SummaryStats> {
    if records.is_empty() {
        return None;
    }
    let count = records.len() as u32;
    let start_kg = records.first()?.weight_kg;
    let current_kg = records.last()?.weight_kg;
    let mut min_kg = f64::MAX;
    let mut max_kg = f64::MIN;
    let mut sum = 0.0;
    for r in &records {
        min_kg = min_kg.min(r.weight_kg);
        max_kg = max_kg.max(r.weight_kg);
        sum += r.weight_kg;
    }
    let avg_kg = ((sum / (count as f64)) * 100.0).round() / 100.0;
    let net_change_kg = ((current_kg - start_kg) * 100.0).round() / 100.0;
    Some(SummaryStats {
        count,
        start_kg,
        current_kg,
        min_kg,
        max_kg,
        avg_kg,
        net_change_kg,
    })
}
