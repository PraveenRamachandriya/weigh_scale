//! Local PDF report generator (summary stats + tabular log of weight & BMI readings).

use std::fs::File;
use std::io::BufWriter;
use std::path::Path;

use printpdf::{BuiltinFont, Mm, PdfDocument};
use thiserror::Error;

use crate::ble_parser::WeightRecord;
use crate::storage::{compute_summary_stats, query_weight_records};

#[derive(Debug, Error, uniffi::Error)]
pub enum PdfExportError {
    #[error("No weight records available to export")]
    NoRecords,
    #[error("Storage error: {detail}")]
    Storage { detail: String },
    #[error("Failed to write PDF: {detail}")]
    Io { detail: String },
}

/// Export weight history for a profile directly from SQLite into a formatted PDF file.
#[uniffi::export]
pub fn export_profile_pdf(
    db_path: String,
    profile_id: i64,
    profile_name: String,
    output_path: String,
    from_iso: Option<String>,
    to_iso: Option<String>,
) -> Result<String, PdfExportError> {
    let records = query_weight_records(db_path, profile_id, from_iso, to_iso)
        .map_err(|e| PdfExportError::Storage {
            detail: e.to_string(),
        })?;
    generate_pdf_report(records, profile_name, output_path)
}

/// Generate a single- or multi-page A4 PDF report from a list of `WeightRecord`s.
#[uniffi::export]
pub fn generate_pdf_report(
    records: Vec<WeightRecord>,
    title_label: String,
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
        format!("SSW526 Weight & BMI Report - {title_label}"),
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
    let mut y = 280.0_f32;

    current_layer.use_text(
        format!("SSW526 Weight & BMI Report — {title_label}"),
        16.0,
        Mm(15.0),
        Mm(y),
        &font_bold,
    );
    y -= 9.0;

    if let Some(stats) = compute_summary_stats(records.clone()) {
        let sign = if stats.net_change_kg >= 0.0 { "+" } else { "" };
        let summary_line_1 = format!(
            "Readings: {}   |   Start: {:.2} kg   |   Current: {:.2} kg   |   Net Change: {}{:.2} kg",
            stats.count, stats.start_kg, stats.current_kg, sign, stats.net_change_kg
        );
        let summary_line_2 = format!(
            "Min: {:.2} kg   |   Max: {:.2} kg   |   Average: {:.2} kg",
            stats.min_kg, stats.max_kg, stats.avg_kg
        );
        current_layer.use_text(summary_line_1, 10.0, Mm(15.0), Mm(y), &font_regular);
        y -= 5.5;
        current_layer.use_text(summary_line_2, 10.0, Mm(15.0), Mm(y), &font_regular);
        y -= 10.0;
    }

    let draw_header = |layer: &printpdf::PdfLayerReference, y_pos: f32| {
        layer.use_text("Date / Timestamp", 9.5, Mm(15.0), Mm(y_pos), &font_bold);
        layer.use_text("Weight (kg)", 9.5, Mm(68.0), Mm(y_pos), &font_bold);
        layer.use_text("BMI", 9.5, Mm(96.0), Mm(y_pos), &font_bold);
        layer.use_text("Body Fat %", 9.5, Mm(116.0), Mm(y_pos), &font_bold);
        layer.use_text("Water %", 9.5, Mm(142.0), Mm(y_pos), &font_bold);
        layer.use_text("Impedance", 9.5, Mm(165.0), Mm(y_pos), &font_bold);
    };

    draw_header(&current_layer, y);
    y -= 6.0;

    for rec in &records {
        if y < 20.0 {
            let (next_page, next_layer) = doc.add_page(Mm(210.0), Mm(297.0), "Layer 1");
            current_layer = doc.get_page(next_page).get_layer(next_layer);
            y = 280.0;
            draw_header(&current_layer, y);
            y -= 6.0;
        }

        let ts_short: String = rec.timestamp.chars().take(19).collect();
        let bmi_str = rec
            .bmi
            .map(|v| format!("{v:.2}"))
            .unwrap_or_else(|| "-".to_string());
        let fat_str = rec
            .body_fat_pct
            .map(|v| format!("{v:.1}%"))
            .unwrap_or_else(|| "-".to_string());
        let water_str = rec
            .body_water_pct
            .map(|v| format!("{v:.1}%"))
            .unwrap_or_else(|| "-".to_string());
        let imp_str = rec
            .impedance_ohm
            .map(|v| format!("{v:.0} ohm"))
            .unwrap_or_else(|| "-".to_string());

        current_layer.use_text(ts_short, 9.0, Mm(15.0), Mm(y), &font_regular);
        current_layer.use_text(format!("{:.2}", rec.weight_kg), 9.0, Mm(68.0), Mm(y), &font_regular);
        current_layer.use_text(bmi_str, 9.0, Mm(96.0), Mm(y), &font_regular);
        current_layer.use_text(fat_str, 9.0, Mm(116.0), Mm(y), &font_regular);
        current_layer.use_text(water_str, 9.0, Mm(142.0), Mm(y), &font_regular);
        current_layer.use_text(imp_str, 9.0, Mm(165.0), Mm(y), &font_regular);
        y -= 5.2;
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
