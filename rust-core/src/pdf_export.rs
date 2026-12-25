//! Local PDF report generator containing full body composition, metabolic,
//! bioimpedance, goal, daily nutrition metrics, and historical reading log.

use std::fs::File;
use std::io::BufWriter;
use std::path::Path;

use printpdf::{BuiltinFont, Mm, PdfDocument};
use thiserror::Error;

use crate::ble_parser::{compute_body_metrics, BodyMetrics, Gender, MetricStatus, UserProfile, WeightRecord};
use crate::storage::{compute_summary_stats, get_profile, query_weight_records};

#[derive(Debug, Error, uniffi::Error)]
pub enum PdfExportError {
    #[error("No weight records available to export")]
    NoRecords,
    #[error("Storage error: {detail}")]
    Storage { detail: String },
    #[error("Failed to write PDF: {detail}")]
    Io { detail: String },
}

fn status_label(status: MetricStatus) -> &'static str {
    match status {
        MetricStatus::Low => "Low",
        MetricStatus::Standard => "Standard",
        MetricStatus::Excellent => "Excellent",
        MetricStatus::High => "High",
        MetricStatus::Obese => "Obese",
    }
}

fn gender_label(gender: Gender) -> &'static str {
    match gender {
        Gender::Male => "Male",
        Gender::Female => "Female",
    }
}

fn format_signed(v: f64) -> String {
    if v > 0.05 {
        format!("+{v:.1}")
    } else if v < -0.05 {
        format!("{v:.1}")
    } else {
        "0.0".to_string()
    }
}

/// Export full body composition & history for a profile directly from SQLite into a PDF.
#[uniffi::export]
pub fn export_profile_pdf(
    db_path: String,
    profile_id: i64,
    profile_name: String,
    output_path: String,
    from_iso: Option<String>,
    to_iso: Option<String>,
) -> Result<String, PdfExportError> {
    let records = query_weight_records(db_path.clone(), profile_id, from_iso, to_iso).map_err(|e| {
        PdfExportError::Storage {
            detail: e.to_string(),
        }
    })?;
    let profile = get_profile(db_path, profile_id).ok();
    generate_detailed_pdf(records, profile_name, profile, output_path)
}

/// Generate an A4 PDF report from a list of `WeightRecord`s (without profile metadata).
#[uniffi::export]
pub fn generate_pdf_report(
    records: Vec<WeightRecord>,
    title_label: String,
    output_path: String,
) -> Result<String, PdfExportError> {
    generate_detailed_pdf(records, title_label, None, output_path)
}

fn generate_detailed_pdf(
    records: Vec<WeightRecord>,
    title_label: String,
    profile: Option<UserProfile>,
    output_path: String,
) -> Result<String, PdfExportError> {
    if records.is_empty() {
        return Err(PdfExportError::NoRecords);
    }

    if let Some(parent) = Path::new(&output_path).parent() {
        if !parent.as_os_str().is_empty() {
            std::fs::create_dir_all(parent).map_err(|e| PdfExportError::Io {
                detail: e.to_string(),
            })?;
        }
    }

    let (doc, page1, layer1) = PdfDocument::new(
        format!("SSW526 Body Composition Report - {title_label}"),
        Mm(210.0),
        Mm(297.0),
        "Layer 1",
    );

    let font_regular = doc
        .add_builtin_font(BuiltinFont::Helvetica)
        .map_err(|e| PdfExportError::Io {
            detail: e.to_string(),
        })?;
    let font_bold = doc
        .add_builtin_font(BuiltinFont::HelveticaBold)
        .map_err(|e| PdfExportError::Io {
            detail: e.to_string(),
        })?;

    let mut current_layer = doc.get_page(page1).get_layer(layer1);
    let mut y = 282.0_f32;

    // Report Header
    current_layer.use_text(
        format!("SSW526 Body Composition & Metabolic Report - {title_label}"),
        14.5,
        Mm(12.0),
        Mm(y),
        &font_bold,
    );
    y -= 6.5;

    if let Some(ref p) = profile {
        let profile_line = format!(
            "Profile: {}   |   Age: {} yrs   |   Height: {:.1} cm   |   Gender: {}",
            p.name,
            p.age,
            p.height_cm,
            gender_label(p.gender)
        );
        current_layer.use_text(profile_line, 9.5, Mm(12.0), Mm(y), &font_regular);
        y -= 5.2;
    }

    if let Some(stats) = compute_summary_stats(records.clone()) {
        let sign = if stats.net_change_kg >= 0.0 { "+" } else { "" };
        let summary_line = format!(
            "Readings: {}  |  Start: {:.2} kg  |  Current: {:.2} kg  |  Min: {:.2} kg  |  Max: {:.2} kg  |  Avg: {:.2} kg  |  Net: {}{:.2} kg",
            stats.count,
            stats.start_kg,
            stats.current_kg,
            stats.min_kg,
            stats.max_kg,
            stats.avg_kg,
            sign,
            stats.net_change_kg
        );
        current_layer.use_text(summary_line, 8.5, Mm(12.0), Mm(y), &font_regular);
        y -= 8.0;
    }

    // Latest Full Body Composition Snapshot (when profile is known)
    if let (Some(ref p), Some(latest)) = (&profile, records.last()) {
        let m: BodyMetrics = compute_body_metrics(
            latest.weight_kg,
            p.height_cm,
            p.age,
            p.gender,
            latest.impedance_ohm,
            None,
        );
        let latest_ts: String = latest.timestamp.chars().take(19).collect();
        current_layer.use_text(
            format!("Latest Full Assessment ({latest_ts})"),
            11.0,
            Mm(12.0),
            Mm(y),
            &font_bold,
        );
        y -= 6.0;

        let imp_text = m
            .impedance_ohm
            .map(|z| format!("{z:.1} ohm"))
            .unwrap_or_else(|| "N/A (BMI est.)".to_string());
        let age_delta = if m.body_age_delta > 0 {
            format!("+{}y older", m.body_age_delta)
        } else if m.body_age_delta < 0 {
            format!("{}y younger", m.body_age_delta.abs())
        } else {
            "matches age".to_string()
        };

        let sections: Vec<(&str, Vec<String>)> = vec![
            (
                "Overview & Bioimpedance",
                vec![
                    format!(
                        "Weight: {:.2} kg ({:.2} lbs)   |   BMI: {:.2} ({})   |   Body Score: {}/100 ({})",
                        m.weight_kg, m.weight_lbs, m.bmi, m.obesity_class, m.body_score, m.body_score_label
                    ),
                    format!(
                        "Body Age: {} ({})   |   Impedance: {}   |   Source: {}",
                        m.body_age, age_delta, imp_text, m.source
                    ),
                ],
            ),
            (
                "Body Fat",
                vec![
                    format!(
                        "Body Fat: {:.2}% ({})   |   Fat Mass: {:.2} kg ({})   |   Subcutaneous Fat: {:.2}% ({})",
                        m.body_fat_pct,
                        status_label(m.body_fat_status),
                        m.fat_mass_kg,
                        status_label(m.fat_mass_status),
                        m.subcutaneous_fat_pct,
                        status_label(m.subcutaneous_fat_status),
                    ),
                    format!(
                        "Visceral Fat Index: {:.2} ({})   |   Obesity Level: {}",
                        m.visceral_fat,
                        status_label(m.visceral_fat_status),
                        m.obesity_level
                    ),
                ],
            ),
            (
                "Muscle & Bone",
                vec![
                    format!(
                        "Muscle Mass: {:.2} kg ({})   |   Muscle Rate: {:.2}%   |   Weight Without Fat (FFM): {:.2} kg",
                        m.muscle_mass_kg,
                        status_label(m.muscle_mass_status),
                        m.muscle_rate_pct,
                        m.weight_without_fat_kg
                    ),
                    format!(
                        "Skeletal Muscle: {:.2}% ({:.2} kg, {})   |   Bone Mass: {:.2} kg ({})",
                        m.skeletal_muscle_pct,
                        m.skeletal_muscle_mass_kg,
                        status_label(m.skeletal_muscle_status),
                        m.bone_mass_kg,
                        status_label(m.bone_mass_status)
                    ),
                ],
            ),
            (
                "Water & Protein",
                vec![format!(
                    "Body Water: {:.2}% ({})   |   Water Weight: {:.2} kg   |   Protein: {:.2}% ({:.2} kg, {})",
                    m.body_water_pct,
                    status_label(m.body_water_status),
                    m.water_weight_kg,
                    m.protein_pct,
                    m.protein_mass_kg,
                    status_label(m.protein_mass_status)
                )],
            ),
            (
                "Metabolism, Goals & Daily Nutrition",
                vec![
                    format!(
                        "BMR: {:.0} kcal/day ({})   |   Ideal Body Weight: {:.2} kg   |   Target Weight: {:.1} kg",
                        m.bmr_kcal,
                        status_label(m.bmr_status),
                        m.ideal_body_weight_kg,
                        m.recommended_target_weight_kg
                    ),
                    format!(
                        "Weight Control: {} kg   |   Fat Control: {} kg   |   Muscle Control: {} kg",
                        format_signed(m.weight_control_kg),
                        format_signed(m.fat_control_kg),
                        format_signed(m.muscle_control_kg)
                    ),
                    format!(
                        "Daily Nutrition (~{} kcal/day):  Protein {} g/day  |  Carbs {} g/day  |  Fats {} g/day",
                        m.daily_calories_kcal, m.protein_g_day, m.carbs_g_day, m.fats_g_day
                    ),
                ],
            ),
        ];

        for (heading, lines) in sections {
            current_layer.use_text(heading, 9.5, Mm(12.0), Mm(y), &font_bold);
            y -= 4.6;
            for line in lines {
                current_layer.use_text(line, 8.5, Mm(14.0), Mm(y), &font_regular);
                y -= 4.4;
            }
            y -= 2.2;
        }
        y -= 3.0;
    }

    // Historical Log Table (includes metabolic & bioimpedance columns)
    current_layer.use_text(
        "Historical Readings Log",
        10.5,
        Mm(12.0),
        Mm(y),
        &font_bold,
    );
    y -= 5.5;

    let draw_header = |layer: &printpdf::PdfLayerReference, y_pos: f32| {
        layer.use_text("Date", 8.0, Mm(12.0), Mm(y_pos), &font_bold);
        layer.use_text("Wt(kg)", 8.0, Mm(44.0), Mm(y_pos), &font_bold);
        layer.use_text("BMI", 8.0, Mm(60.0), Mm(y_pos), &font_bold);
        layer.use_text("Fat%", 8.0, Mm(73.0), Mm(y_pos), &font_bold);
        layer.use_text("Mus(kg)", 8.0, Mm(87.0), Mm(y_pos), &font_bold);
        layer.use_text("Bone", 8.0, Mm(104.0), Mm(y_pos), &font_bold);
        layer.use_text("H2O%", 8.0, Mm(118.0), Mm(y_pos), &font_bold);
        layer.use_text("Prot%", 8.0, Mm(133.0), Mm(y_pos), &font_bold);
        layer.use_text("BMR", 8.0, Mm(148.0), Mm(y_pos), &font_bold);
        layer.use_text("VFat", 8.0, Mm(164.0), Mm(y_pos), &font_bold);
        layer.use_text("Imp(ohm)", 8.0, Mm(178.0), Mm(y_pos), &font_bold);
    };

    draw_header(&current_layer, y);
    y -= 5.0;

    for rec in &records {
        if y < 18.0 {
            let (next_page, next_layer) = doc.add_page(Mm(210.0), Mm(297.0), "Layer 1");
            current_layer = doc.get_page(next_page).get_layer(next_layer);
            y = 282.0;
            draw_header(&current_layer, y);
            y -= 5.0;
        }

        let computed = profile.as_ref().map(|p| {
            compute_body_metrics(
                rec.weight_kg,
                p.height_cm,
                p.age,
                p.gender,
                rec.impedance_ohm,
                None,
            )
        });

        let ts_short: String = rec.timestamp.chars().take(16).collect::<String>().replace('T', " ");
        let bmi_str = rec
            .bmi
            .or_else(|| computed.as_ref().map(|m| m.bmi))
            .map(|v| format!("{v:.1}"))
            .unwrap_or_else(|| "-".into());
        let fat_str = rec
            .body_fat_pct
            .or_else(|| computed.as_ref().map(|m| m.body_fat_pct))
            .map(|v| format!("{v:.1}"))
            .unwrap_or_else(|| "-".into());
        let mus_str = computed
            .as_ref()
            .map(|m| format!("{:.1}", m.muscle_mass_kg))
            .or_else(|| rec.muscle_pct.map(|p| format!("{:.1}", rec.weight_kg * p / 100.0)))
            .unwrap_or_else(|| "-".into());
        let bone_str = rec
            .bone_mass_kg
            .or_else(|| computed.as_ref().map(|m| m.bone_mass_kg))
            .map(|v| format!("{v:.2}"))
            .unwrap_or_else(|| "-".into());
        let water_str = rec
            .body_water_pct
            .or_else(|| computed.as_ref().map(|m| m.body_water_pct))
            .map(|v| format!("{v:.1}"))
            .unwrap_or_else(|| "-".into());
        let prot_str = computed
            .as_ref()
            .map(|m| format!("{:.1}", m.protein_pct))
            .unwrap_or_else(|| "-".into());
        let bmr_str = computed
            .as_ref()
            .map(|m| format!("{:.0}", m.bmr_kcal))
            .unwrap_or_else(|| "-".into());
        let vfat_str = computed
            .as_ref()
            .map(|m| format!("{:.1}", m.visceral_fat))
            .unwrap_or_else(|| "-".into());
        let imp_str = rec
            .impedance_ohm
            .map(|v| format!("{v:.0}"))
            .unwrap_or_else(|| "-".into());

        current_layer.use_text(ts_short, 7.8, Mm(12.0), Mm(y), &font_regular);
        current_layer.use_text(format!("{:.2}", rec.weight_kg), 7.8, Mm(44.0), Mm(y), &font_regular);
        current_layer.use_text(bmi_str, 7.8, Mm(60.0), Mm(y), &font_regular);
        current_layer.use_text(fat_str, 7.8, Mm(73.0), Mm(y), &font_regular);
        current_layer.use_text(mus_str, 7.8, Mm(87.0), Mm(y), &font_regular);
        current_layer.use_text(bone_str, 7.8, Mm(104.0), Mm(y), &font_regular);
        current_layer.use_text(water_str, 7.8, Mm(118.0), Mm(y), &font_regular);
        current_layer.use_text(prot_str, 7.8, Mm(133.0), Mm(y), &font_regular);
        current_layer.use_text(bmr_str, 7.8, Mm(148.0), Mm(y), &font_regular);
        current_layer.use_text(vfat_str, 7.8, Mm(164.0), Mm(y), &font_regular);
        current_layer.use_text(imp_str, 7.8, Mm(178.0), Mm(y), &font_regular);
        y -= 4.6;
    }

    let file = File::create(&output_path).map_err(|e| PdfExportError::Io {
        detail: e.to_string(),
    })?;
    let mut writer = BufWriter::new(file);
    doc.save(&mut writer).map_err(|e| PdfExportError::Io {
        detail: e.to_string(),
    })?;

    Ok(output_path)
}
