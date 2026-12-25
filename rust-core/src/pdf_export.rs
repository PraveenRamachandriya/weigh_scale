//! Local-first clinical-style A4 PDF Body Composition Report generator.
//!
//! Layout modeled after a two-column body composition result sheet:
//! - Top-left: "BODY WEIGH" report header + subject info (no organization/address details)
//! - Top-right: Embedded plain-white Body Weigh logo
//! - Left column: 4-Compartment Body Composition table, Muscle/Fat bars, Obesity bars,
//!   Abdominal & Hydration bars
//! - Right column: Comprehensive Evaluation, Control Guide, Obesity Assessment checkboxes,
//!   Daily Nutrition Guide + macro bar, Bioelectrical Impedance summary
//! - Bottom: Historical Readings Log table (auto-paginating to Page 2+)
//! - Footer (every page): Technical & Legal Non-Clinical Disclaimer box

use std::fs::File;
use std::io::BufWriter;
use std::path::Path;

use chrono::{DateTime, FixedOffset, Local, Utc};
use printpdf::path::{PaintMode, WindingOrder};
use printpdf::{
    BuiltinFont, Color, ColorBits, ColorSpace, Image, ImageTransform, ImageXObject,
    IndirectFontRef, Line, Mm, PdfDocument, PdfLayerReference, Point, Polygon, Px, Rgb,
};
use thiserror::Error;

use crate::ble_parser::{
    compute_body_metrics, BodyMetrics, Gender, MetricStatus, UserProfile, WeightRecord,
};
use crate::storage::{compute_summary_stats, get_profile, query_weight_records};

const LOGO_RGB: &[u8] = include_bytes!("../assets/logo_rgb.bin");
const LOGO_WIDTH_PX: usize = 360;
const LOGO_HEIGHT_PX: usize = 404;

pub const TECHNICAL_LEGAL_DISCLAIMER_TITLE: &str =
    "TECHNICAL & LEGAL DISCLAIMER - FOR PERSONAL INFORMATIONAL REFERENCE ONLY (NON-CLINICAL)";
pub const TECHNICAL_LEGAL_DISCLAIMER_LINES: &[&str] = &[
    "This report is generated solely from Bluetooth Low Energy (BLE) data transmitted by your consumer weigh scale and processed locally on-device using mathematical",
    "estimation models. Body Weigh is NOT a certified medical device (not FDA-cleared or CE/MDR medical-device certified). Values are for personal wellness tracking only,",
    "do not constitute medical advice, clinical diagnosis, or treatment, and are not equivalent to DEXA, MRI, or laboratory testing. Consult a qualified healthcare",
    "professional before making medical or dietary decisions. Provided \"AS IS\" without warranty of any kind under the GNU GPL v3.0 license.",
];

#[derive(Debug, Error, uniffi::Error)]
pub enum PdfExportError {
    #[error("No weight records available to export")]
    NoRecords,
    #[error("Storage error: {detail}")]
    Storage { detail: String },
    #[error("Failed to write PDF: {detail}")]
    Io { detail: String },
}

type RgbTuple = (u8, u8, u8);

fn rgb(r: u8, g: u8, b: u8) -> RgbTuple {
    (r, g, b)
}

fn to_color(c: RgbTuple) -> Color {
    Color::Rgb(Rgb::new(
        (c.0 as f32) / 255.0,
        (c.1 as f32) / 255.0,
        (c.2 as f32) / 255.0,
        None,
    ))
}

fn fill_rect(layer: &PdfLayerReference, x: f32, y: f32, w: f32, h: f32, fill: RgbTuple) {
    layer.set_fill_color(to_color(fill));
    layer.add_polygon(Polygon {
        rings: vec![vec![
            (Point::new(Mm(x), Mm(y)), false),
            (Point::new(Mm(x + w), Mm(y)), false),
            (Point::new(Mm(x + w), Mm(y + h)), false),
            (Point::new(Mm(x), Mm(y + h)), false),
        ]],
        mode: PaintMode::Fill,
        winding_order: WindingOrder::NonZero,
    });
}

fn stroke_rect(
    layer: &PdfLayerReference,
    x: f32,
    y: f32,
    w: f32,
    h: f32,
    outline: RgbTuple,
    thickness: f32,
) {
    layer.set_outline_color(to_color(outline));
    layer.set_outline_thickness(thickness);
    layer.add_polygon(Polygon {
        rings: vec![vec![
            (Point::new(Mm(x), Mm(y)), false),
            (Point::new(Mm(x + w), Mm(y)), false),
            (Point::new(Mm(x + w), Mm(y + h)), false),
            (Point::new(Mm(x), Mm(y + h)), false),
        ]],
        mode: PaintMode::Stroke,
        winding_order: WindingOrder::NonZero,
    });
}

fn draw_line(
    layer: &PdfLayerReference,
    x1: f32,
    y1: f32,
    x2: f32,
    y2: f32,
    color: RgbTuple,
    thickness: f32,
) {
    layer.set_outline_color(to_color(color));
    layer.set_outline_thickness(thickness);
    layer.add_line(Line {
        points: vec![
            (Point::new(Mm(x1), Mm(y1)), false),
            (Point::new(Mm(x2), Mm(y2)), false),
        ],
        is_closed: false,
    });
}

fn draw_text(
    layer: &PdfLayerReference,
    text: &str,
    size: f32,
    x: f32,
    y: f32,
    font: &IndirectFontRef,
    color: RgbTuple,
) {
    layer.set_fill_color(to_color(color));
    layer.use_text(text, size, Mm(x), Mm(y), font);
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

fn draw_logo_top_right(layer: &PdfLayerReference) {
    let image = Image::from(ImageXObject {
        width: Px(LOGO_WIDTH_PX),
        height: Px(LOGO_HEIGHT_PX),
        color_space: ColorSpace::Rgb,
        bits_per_component: ColorBits::Bit8,
        interpolate: true,
        image_data: LOGO_RGB.to_vec(),
        image_filter: None,
        smask: None,
        clipping_bbox: None,
    });
    // At 300 DPI, 360x404 px = 30.48 x 34.21 mm; scale 0.78 -> ~23.8 x 26.7 mm in top-right corner
    image.add_to_layer(
        layer.clone(),
        ImageTransform {
            translate_x: Some(Mm(174.0)),
            translate_y: Some(Mm(263.5)),
            rotate: None,
            scale_x: Some(0.78),
            scale_y: Some(0.78),
            dpi: Some(300.0),
        },
    );
}

fn resolve_timezone(tz_offset_minutes: Option<i32>) -> FixedOffset {
    let offset_secs = tz_offset_minutes
        .map(|mins| mins.saturating_mul(60))
        .unwrap_or_else(|| Local::now().offset().local_minus_utc());
    FixedOffset::east_opt(offset_secs)
        .unwrap_or_else(|| FixedOffset::east_opt(0).expect("UTC offset is always valid"))
}

fn format_tz_label(offset: FixedOffset) -> String {
    let total_mins = offset.local_minus_utc() / 60;
    if total_mins == 0 {
        return "UTC".to_string();
    }
    let sign = if total_mins >= 0 { '+' } else { '-' };
    let abs_mins = total_mins.abs();
    format!("UTC{}{:02}:{:02}", sign, abs_mins / 60, abs_mins % 60)
}

fn format_tz_short(offset: FixedOffset) -> String {
    let total_mins = offset.local_minus_utc() / 60;
    if total_mins == 0 {
        return "UTC".to_string();
    }
    let sign = if total_mins >= 0 { '+' } else { '-' };
    let abs_mins = total_mins.abs();
    format!("{}{:02}:{:02}", sign, abs_mins / 60, abs_mins % 60)
}

fn format_timestamp_local(raw_ts: &str, offset: FixedOffset, include_seconds: bool) -> String {
    if let Ok(dt) = DateTime::parse_from_rfc3339(raw_ts) {
        let local_dt = dt.with_timezone(&offset);
        return if include_seconds {
            local_dt.format("%Y-%m-%d %H:%M:%S").to_string()
        } else {
            local_dt.format("%Y-%m-%d %H:%M").to_string()
        };
    }
    let take_len = if include_seconds { 19 } else { 16 };
    raw_ts.chars().take(take_len).collect::<String>().replace('T', " ")
}

fn draw_disclaimer_footer(
    layer: &PdfLayerReference,
    font_bold: &IndirectFontRef,
    font_regular: &IndirectFontRef,
    exported_at_label: &str,
    page_num: usize,
) {
    let box_x = 12.0;
    let box_y = 7.5;
    let box_w = 186.0;
    let box_h = 17.5;
    fill_rect(layer, box_x, box_y, box_w, box_h, rgb(247, 248, 250));
    stroke_rect(layer, box_x, box_y, box_w, box_h, rgb(198, 206, 218), 0.5);

    draw_text(
        layer,
        TECHNICAL_LEGAL_DISCLAIMER_TITLE,
        6.5,
        box_x + 2.5,
        box_y + box_h - 3.6,
        font_bold,
        rgb(15, 39, 43),
    );
    let mut ty = box_y + box_h - 6.8;
    for line in TECHNICAL_LEGAL_DISCLAIMER_LINES {
        draw_text(layer, line, 5.8, box_x + 2.5, ty, font_regular, rgb(75, 85, 99));
        ty -= 2.9;
    }

    draw_text(
        layer,
        &format!("Body Weigh Report  |  Exported: {exported_at_label}"),
        6.2,
        box_x,
        3.6,
        font_regular,
        rgb(100, 112, 124),
    );
    draw_text(
        layer,
        &format!("Page {page_num}"),
        6.2,
        186.5,
        3.6,
        font_bold,
        rgb(100, 112, 124),
    );
}

#[allow(clippy::too_many_arguments)]
fn draw_page_header(
    layer: &PdfLayerReference,
    font_bold: &IndirectFontRef,
    font_regular: &IndirectFontRef,
    title_label: &str,
    profile: Option<&UserProfile>,
    latest_ts: &str,
    exported_ts: &str,
) {
    let brand_dark = rgb(15, 39, 43);
    let accent_blue = rgb(15, 76, 129);
    let muted = rgb(90, 104, 114);

    draw_logo_top_right(layer);

    draw_text(layer, "BODY WEIGH", 18.0, 12.0, 282.5, font_bold, accent_blue);
    draw_text(
        layer,
        "Body Composition & Metabolic Analysis Report",
        9.5,
        12.0,
        276.8,
        font_regular,
        muted,
    );

    // Accent divider line stopping cleanly before the top-right logo
    draw_line(layer, 12.0, 274.2, 170.0, 274.2, accent_blue, 1.2);

    // Subject info strip (no organization or address fields)
    let name_str = profile.map(|p| p.name.as_str()).unwrap_or(title_label);
    let height_str = profile
        .map(|p| format!("{:.1} cm", p.height_cm))
        .unwrap_or_else(|| "-".to_string());
    let age_str = profile
        .map(|p| format!("{} yrs", p.age))
        .unwrap_or_else(|| "-".to_string());
    let gender_str = profile.map(|p| gender_label(p.gender)).unwrap_or("-");

    draw_text(layer, "Name:", 8.0, 12.0, 269.2, font_bold, brand_dark);
    draw_text(layer, name_str, 8.0, 24.0, 269.2, font_regular, brand_dark);

    draw_text(layer, "Exported:", 8.0, 104.0, 269.2, font_bold, brand_dark);
    draw_text(layer, exported_ts, 7.6, 128.0, 269.2, font_regular, brand_dark);

    draw_text(layer, "Height:", 8.0, 12.0, 264.2, font_bold, brand_dark);
    draw_text(layer, &height_str, 8.0, 24.0, 264.2, font_regular, brand_dark);

    draw_text(layer, "Age:", 8.0, 45.0, 264.2, font_bold, brand_dark);
    draw_text(layer, &age_str, 8.0, 53.0, 264.2, font_regular, brand_dark);

    draw_text(layer, "Gender:", 8.0, 71.0, 264.2, font_bold, brand_dark);
    draw_text(layer, gender_str, 8.0, 84.0, 264.2, font_regular, brand_dark);

    draw_text(layer, "Test Date/Time:", 8.0, 104.0, 264.2, font_bold, brand_dark);
    draw_text(layer, latest_ts, 7.6, 128.0, 264.2, font_regular, brand_dark);

    draw_line(layer, 12.0, 261.2, 198.0, 261.2, rgb(180, 192, 204), 0.7);
}

#[allow(clippy::too_many_arguments)]
fn draw_bar_row(
    layer: &PdfLayerReference,
    font_bold: &IndirectFontRef,
    font_regular: &IndirectFontRef,
    x: f32,
    y_bottom: f32,
    w: f32,
    h: f32,
    label: &str,
    sublabel: &str,
    value_text: &str,
    ratio: f32,
    bar_color: RgbTuple,
    normal_start: f32,
    normal_end: f32,
) {
    let label_w = 27.0;
    let chart_x = x + label_w;
    let chart_w = w - label_w - 14.0;

    // Row border & left shaded label cell
    fill_rect(layer, x, y_bottom, label_w, h, rgb(235, 238, 243));
    stroke_rect(layer, x, y_bottom, w, h, rgb(195, 202, 212), 0.4);
    draw_line(layer, chart_x, y_bottom, chart_x, y_bottom + h, rgb(195, 202, 212), 0.4);

    // Subtle Normal-zone band guide lines
    let nx1 = chart_x + chart_w * normal_start;
    let nx2 = chart_x + chart_w * normal_end;
    draw_line(layer, nx1, y_bottom, nx1, y_bottom + h, rgb(215, 222, 232), 0.35);
    draw_line(layer, nx2, y_bottom, nx2, y_bottom + h, rgb(215, 222, 232), 0.35);

    draw_text(layer, label, 7.6, x + 1.8, y_bottom + h - 4.0, font_bold, rgb(20, 32, 42));
    if !sublabel.is_empty() {
        draw_text(layer, sublabel, 5.8, x + 1.8, y_bottom + 2.0, font_regular, rgb(95, 106, 118));
    }

    // Horizontal value bar
    let clamped = ratio.clamp(0.04, 1.0);
    let bar_w = chart_w * clamped;
    let bar_h = 3.2;
    let bar_y = y_bottom + (h - bar_h) / 2.0;
    fill_rect(layer, chart_x + 0.5, bar_y, bar_w, bar_h, bar_color);

    // Numeric value placed just after bar end
    draw_text(
        layer,
        value_text,
        7.5,
        chart_x + bar_w + 1.8,
        bar_y + 0.4,
        font_bold,
        rgb(15, 23, 42),
    );
}

fn draw_zone_header(
    layer: &PdfLayerReference,
    font_bold: &IndirectFontRef,
    x: f32,
    y_bottom: f32,
    w: f32,
    zones: &[(&str, f32)],
) {
    let label_w = 27.0;
    let chart_x = x + label_w;
    let chart_w = w - label_w;
    let h = 4.8;

    fill_rect(layer, chart_x, y_bottom, chart_w, h, rgb(172, 182, 194));
    stroke_rect(layer, chart_x, y_bottom, chart_w, h, rgb(160, 170, 182), 0.4);

    let mut cursor = chart_x;
    for (idx, (title, frac)) in zones.iter().enumerate() {
        let seg_w = chart_w * (*frac);
        if idx > 0 {
            draw_line(layer, cursor, y_bottom, cursor, y_bottom + h, rgb(255, 255, 255), 0.6);
        }
        draw_text(
            layer,
            title,
            6.8,
            cursor + (seg_w * 0.25).max(1.5),
            y_bottom + 1.4,
            font_bold,
            rgb(255, 255, 255),
        );
        cursor += seg_w;
    }
}

fn draw_checkbox(
    layer: &PdfLayerReference,
    font_bold: &IndirectFontRef,
    font_regular: &IndirectFontRef,
    x: f32,
    y: f32,
    checked: bool,
    label: &str,
) {
    let size = 2.7;
    stroke_rect(layer, x, y, size, size, rgb(45, 55, 72), 0.5);
    if checked {
        fill_rect(layer, x + 0.5, y + 0.5, size - 1.0, size - 1.0, rgb(15, 76, 129));
    }
    draw_text(
        layer,
        label,
        6.8,
        x + size + 1.2,
        y + 0.4,
        if checked { font_bold } else { font_regular },
        if checked { rgb(15, 39, 43) } else { rgb(95, 105, 118) },
    );
}

/// Export full Body Weigh report directly from SQLite into a formatted A4 PDF.
///
/// Pass `tz_offset_minutes` (device's local UTC offset in minutes, e.g. `+330` for IST)
/// so all report timestamps render in local time; pass `None` to use the host's local offset.
#[uniffi::export]
pub fn export_profile_pdf(
    db_path: String,
    profile_id: i64,
    profile_name: String,
    output_path: String,
    from_iso: Option<String>,
    to_iso: Option<String>,
    tz_offset_minutes: Option<i32>,
) -> Result<String, PdfExportError> {
    let records = query_weight_records(db_path.clone(), profile_id, from_iso, to_iso).map_err(|e| {
        PdfExportError::Storage {
            detail: e.to_string(),
        }
    })?;
    let profile = get_profile(db_path, profile_id).ok();
    generate_detailed_pdf(records, profile_name, profile, output_path, tz_offset_minutes)
}

/// Generate an A4 PDF report from a list of `WeightRecord`s.
#[uniffi::export]
pub fn generate_pdf_report(
    records: Vec<WeightRecord>,
    title_label: String,
    output_path: String,
) -> Result<String, PdfExportError> {
    generate_detailed_pdf(records, title_label, None, output_path, None)
}

fn generate_detailed_pdf(
    records: Vec<WeightRecord>,
    title_label: String,
    profile: Option<UserProfile>,
    output_path: String,
    tz_offset_minutes: Option<i32>,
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
        format!("Body Weigh Report - {title_label}"),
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

    let tz_offset = resolve_timezone(tz_offset_minutes);
    let tz_short = format_tz_short(tz_offset);
    let tz_label = format_tz_label(tz_offset);

    let now_local = Utc::now().with_timezone(&tz_offset);
    let exported_ts_header = format!("{} ({})", now_local.format("%Y-%m-%d %H:%M:%S"), tz_short);
    let exported_ts_footer = format!("{} ({})", now_local.format("%Y-%m-%d %H:%M:%S"), tz_label);

    let latest = records.last().ok_or(PdfExportError::NoRecords)?;
    let latest_ts = format!(
        "{} ({})",
        format_timestamp_local(&latest.timestamp, tz_offset, true),
        tz_short
    );

    let fallback_profile = UserProfile {
        id: 0,
        name: title_label.clone(),
        height_cm: 170.0,
        age: 30,
        gender: Gender::Male,
        unit: crate::ble_parser::DisplayUnit::Kg,
    };
    let effective_profile = profile.as_ref().unwrap_or(&fallback_profile);
    let m: BodyMetrics = compute_body_metrics(
        latest.weight_kg,
        effective_profile.height_cm,
        effective_profile.age,
        effective_profile.gender,
        latest.impedance_ohm,
        None,
    );

    let mut page_num: usize = 1;
    let layer = doc.get_page(page1).get_layer(layer1);
    draw_page_header(
        &layer,
        &font_bold,
        &font_regular,
        &title_label,
        profile.as_ref(),
        &latest_ts,
        &exported_ts_header,
    );

    let dark = rgb(20, 32, 42);
    let muted = rgb(90, 102, 114);
    let border = rgb(190, 198, 210);
    let accent_blue = rgb(15, 76, 129);
    let bar_ok = rgb(16, 138, 108);
    let bar_warn = rgb(217, 119, 6);
    let bar_high = rgb(204, 41, 64);
    let bar_neutral = rgb(52, 73, 94);

    // =========================================================================
    // LEFT COLUMN (x = 12..126 mm, width = 114 mm)
    // =========================================================================
    let lx = 12.0;
    let lw = 114.0;

    // 1. Body Composition Analysis (4-Compartment Nested Box Table)
    let mut ly = 255.0;
    draw_text(&layer, "Body Composition Analysis", 9.5, lx, ly, &font_bold, dark);
    ly -= 2.0;

    let col_x = [lx, lx + 21.0, lx + 40.0, lx + 58.0, lx + 77.0, lx + 96.0, lx + lw];
    let hdr_h = 5.2;
    let row_h = 8.4;
    let tbl_top = ly;
    let tbl_body_top = tbl_top - hdr_h;

    // Header strip
    fill_rect(&layer, col_x[1], tbl_body_top, lw - 21.0, hdr_h, rgb(172, 182, 194));
    let headers = ["Values", "Body Water", "Soft Lean", "Fat-Free", "Weight"];
    for (i, htxt) in headers.iter().enumerate() {
        stroke_rect(
            &layer,
            col_x[i + 1],
            tbl_body_top,
            col_x[i + 2] - col_x[i + 1],
            hdr_h,
            rgb(255, 255, 255),
            0.5,
        );
        draw_text(
            &layer,
            htxt,
            6.5,
            col_x[i + 1] + 1.5,
            tbl_body_top + 1.6,
            &font_bold,
            rgb(255, 255, 255),
        );
    }

    // Left 4 component rows
    let water_lo = m.ideal_body_weight_kg * 0.50;
    let water_hi = m.ideal_body_weight_kg * 0.62;
    let prot_lo = m.ideal_body_weight_kg * 0.14;
    let prot_hi = m.ideal_body_weight_kg * 0.18;
    let bone_lo = m.ideal_body_weight_kg * 0.045;
    let bone_hi = m.ideal_body_weight_kg * 0.062;
    let fat_lo = m.ideal_body_weight_kg * 0.15;
    let fat_hi = m.ideal_body_weight_kg * 0.28;

    let comp_rows = [
        ("Body Water (L)", format!("{:.1}", m.water_weight_kg), format!("({:.1}~{:.1})", water_lo, water_hi)),
        ("Protein (kg)", format!("{:.1}", m.protein_mass_kg), format!("({:.1}~{:.1})", prot_lo, prot_hi)),
        ("Bone Mineral", format!("{:.2}", m.bone_mass_kg), format!("({:.1}~{:.1})", bone_lo, bone_hi)),
        ("Body Fat (kg)", format!("{:.1}", m.fat_mass_kg), format!("({:.1}~{:.1})", fat_lo, fat_hi)),
    ];

    for (i, (label, val, rng)) in comp_rows.iter().enumerate() {
        let ry = tbl_body_top - ((i + 1) as f32) * row_h;
        fill_rect(&layer, col_x[0], ry, col_x[1] - col_x[0], row_h, rgb(235, 238, 243));
        stroke_rect(&layer, col_x[0], ry, col_x[1] - col_x[0], row_h, border, 0.4);
        stroke_rect(&layer, col_x[1], ry, col_x[2] - col_x[1], row_h, border, 0.4);
        draw_text(&layer, label, 6.6, col_x[0] + 1.3, ry + 4.4, &font_bold, dark);
        draw_text(&layer, val, 7.8, col_x[1] + 5.2, ry + 4.6, &font_bold, dark);
        draw_text(&layer, rng, 5.7, col_x[1] + 2.2, ry + 1.4, &font_regular, muted);
    }

    // Nested summary boxes mirroring template:
    // Col 2: Body Water (row 0)
    let r0_y = tbl_body_top - row_h;
    stroke_rect(&layer, col_x[2], r0_y, col_x[3] - col_x[2], row_h, border, 0.4);
    draw_text(&layer, &format!("{:.1} L", m.water_weight_kg), 7.6, col_x[2] + 3.0, r0_y + 3.5, &font_bold, dark);

    // Col 3: Soft Lean Mass / Muscle Mass (spans rows 0..1)
    let r1_y = tbl_body_top - 2.0 * row_h;
    stroke_rect(&layer, col_x[3], r1_y, col_x[4] - col_x[3], 2.0 * row_h, border, 0.4);
    draw_text(&layer, &format!("{:.1} kg", m.muscle_mass_kg), 7.8, col_x[3] + 2.6, r1_y + row_h + 0.5, &font_bold, dark);
    draw_text(&layer, &format!("{:.1}%", m.muscle_rate_pct), 6.2, col_x[3] + 4.2, r1_y + row_h - 3.0, &font_regular, muted);

    // Col 4: Fat-Free Mass (spans rows 0..2)
    let r2_y = tbl_body_top - 3.0 * row_h;
    stroke_rect(&layer, col_x[4], r2_y, col_x[5] - col_x[4], 3.0 * row_h, border, 0.4);
    draw_text(&layer, &format!("{:.1} kg", m.weight_without_fat_kg), 7.8, col_x[4] + 2.6, r2_y + 1.5 * row_h, &font_bold, dark);
    draw_text(&layer, "FFM", 6.2, col_x[4] + 5.8, r2_y + 1.5 * row_h - 3.4, &font_regular, muted);

    // Col 5: Total Weight (spans rows 0..3)
    let r3_y = tbl_body_top - 4.0 * row_h;
    stroke_rect(&layer, col_x[5], r3_y, col_x[6] - col_x[5], 4.0 * row_h, border, 0.4);
    draw_text(&layer, &format!("{:.2}", m.weight_kg), 8.2, col_x[5] + 3.2, r3_y + 2.0 * row_h + 0.4, &font_bold, accent_blue);
    draw_text(&layer, "kg", 6.5, col_x[5] + 6.4, r3_y + 2.0 * row_h - 3.2, &font_regular, muted);

    // 2. Muscle / Fat Analysis (Horizontal Under / Normal / Over Scale Bars)
    ly = r3_y - 7.0;
    draw_text(&layer, "Muscle / Fat Analysis", 9.5, lx, ly, &font_bold, dark);
    draw_text(&layer, "[kg]", 7.5, lx + lw - 7.0, ly, &font_regular, muted);
    ly -= 6.5;
    draw_zone_header(&layer, &font_bold, lx, ly, lw, &[("Under", 0.26), ("Normal", 0.24), ("Over", 0.50)]);

    let bar_h = 8.4;
    let wt_pct_ibw = (m.weight_kg / m.ideal_body_weight_kg.max(1.0)) as f32;
    let wt_ratio = ((wt_pct_ibw - 0.50) / 1.50).clamp(0.05, 1.0);
    let wt_color = if m.bmi >= 30.0 { bar_high } else if m.bmi >= 25.0 { bar_warn } else { bar_ok };
    ly -= bar_h;
    draw_bar_row(&layer, &font_bold, &font_regular, lx, ly, lw, bar_h, "Weight", "Total Mass", &format!("{:.2}", m.weight_kg), wt_ratio, wt_color, 0.26, 0.50);

    let smm_ref = (m.ideal_body_weight_kg * if effective_profile.gender == Gender::Male { 0.42 } else { 0.36 }) as f32;
    let smm_ratio = (((m.skeletal_muscle_mass_kg as f32 / smm_ref.max(1.0)) - 0.65) / 1.15).clamp(0.05, 1.0);
    ly -= bar_h;
    draw_bar_row(&layer, &font_bold, &font_regular, lx, ly, lw, bar_h, "SMM", "Skeletal Muscle", &format!("{:.2}", m.skeletal_muscle_mass_kg), smm_ratio, bar_neutral, 0.26, 0.50);

    let fat_ref = (m.ideal_body_weight_kg * if effective_profile.gender == Gender::Male { 0.16 } else { 0.23 }) as f32;
    let fat_ratio = (((m.fat_mass_kg as f32 / fat_ref.max(1.0)) - 0.40) / 2.60).clamp(0.05, 1.0);
    let fat_color = match m.body_fat_status {
        MetricStatus::Obese | MetricStatus::High => bar_high,
        MetricStatus::Low => bar_warn,
        _ => bar_ok,
    };
    ly -= bar_h;
    draw_bar_row(&layer, &font_bold, &font_regular, lx, ly, lw, bar_h, "Fat Mass", "Adipose Mass", &format!("{:.2}", m.fat_mass_kg), fat_ratio, fat_color, 0.26, 0.50);

    // 3. Obesity Analysis
    ly -= 7.0;
    draw_text(&layer, "Obesity Analysis", 9.5, lx, ly, &font_bold, dark);
    ly -= 6.5;
    draw_zone_header(&layer, &font_bold, lx, ly, lw, &[("Under", 0.22), ("Normal", 0.24), ("Over", 0.54)]);

    let bmi_ratio = (((m.bmi as f32) - 10.0) / 40.0).clamp(0.05, 1.0);
    let bmi_color = if m.bmi >= 30.0 { bar_high } else if m.bmi >= 25.0 { bar_warn } else { bar_ok };
    ly -= bar_h;
    draw_bar_row(&layer, &font_bold, &font_regular, lx, ly, lw, bar_h, "BMI (kg/m2)", "Body Mass Index", &format!("{:.2}", m.bmi), bmi_ratio, bmi_color, 0.22, 0.46);

    let pbf_ratio = (((m.body_fat_pct as f32) - 5.0) / 50.0).clamp(0.05, 1.0);
    ly -= bar_h;
    draw_bar_row(&layer, &font_bold, &font_regular, lx, ly, lw, bar_h, "PBF (%)", "Percent Body Fat", &format!("{:.1}%", m.body_fat_pct), pbf_ratio, fat_color, 0.22, 0.46);

    // 4. Abdominal Fat & Hydration Analysis
    ly -= 7.0;
    draw_text(&layer, "Abdominal Fat & Hydration Analysis", 9.5, lx, ly, &font_bold, dark);
    ly -= 6.5;
    draw_zone_header(&layer, &font_bold, lx, ly, lw, &[("Standard", 0.34), ("High", 0.26), ("Very High", 0.40)]);

    let vf_ratio = ((m.visceral_fat as f32) / 30.0).clamp(0.04, 1.0);
    let vf_color = if m.visceral_fat >= 15.0 { bar_high } else if m.visceral_fat >= 10.0 { bar_warn } else { bar_ok };
    ly -= bar_h;
    draw_bar_row(&layer, &font_bold, &font_regular, lx, ly, lw, bar_h, "VFL", "Visceral Fat Index", &format!("{:.1}", m.visceral_fat), vf_ratio, vf_color, 0.0, 0.34);

    let sub_ratio = ((m.subcutaneous_fat_pct as f32) / 50.0).clamp(0.05, 1.0);
    ly -= bar_h;
    draw_bar_row(&layer, &font_bold, &font_regular, lx, ly, lw, bar_h, "Subcut. Fat", "Subcutaneous %", &format!("{:.1}%", m.subcutaneous_fat_pct), sub_ratio, bar_neutral, 0.0, 0.45);

    let water_ratio = (((m.body_water_pct as f32) - 25.0) / 50.0).clamp(0.05, 1.0);
    ly -= bar_h;
    draw_bar_row(&layer, &font_bold, &font_regular, lx, ly, lw, bar_h, "Body Water", &format!("{:.1} kg TBW", m.water_weight_kg), &format!("{:.1}%", m.body_water_pct), water_ratio, accent_blue, 0.35, 0.70);

    // =========================================================================
    // RIGHT COLUMN (x = 131..198 mm, width = 67 mm)
    // =========================================================================
    let rx = 131.0;
    let rw = 67.0;
    let mut ry = 255.0;

    // 1. Comprehensive Evaluation
    draw_text(&layer, "Comprehensive Evaluation", 9.5, rx, ry, &font_bold, dark);
    ry -= 5.2;

    let age_delta_str = if m.body_age_delta > 0 {
        format!("{} yrs (+{}y)", m.body_age, m.body_age_delta)
    } else if m.body_age_delta < 0 {
        format!("{} yrs ({}y)", m.body_age, m.body_age_delta)
    } else {
        format!("{} yrs", m.body_age)
    };

    let eval_rows = [
        ("Body Score", format!("{} / 100", m.body_score)),
        ("Score Rating", m.body_score_label.clone()),
        ("Biological Age", age_delta_str),
        ("BMR (Katch-McArdle)", format!("{:.0} kcal", m.bmr_kcal)),
        ("Ideal Body Weight", format!("{:.1} kg", m.ideal_body_weight_kg)),
        ("Muscle Rate", format!("{:.1} %", m.muscle_rate_pct)),
        ("Skeletal Muscle", format!("{:.1} %", m.skeletal_muscle_pct)),
        ("Protein Rate", format!("{:.1} %", m.protein_pct)),
    ];
    for (k, v) in eval_rows {
        draw_text(&layer, k, 7.6, rx, ry, &font_regular, muted);
        draw_text(&layer, &v, 7.8, rx + 39.0, ry, &font_bold, dark);
        ry -= 4.5;
    }

    draw_line(&layer, rx, ry + 1.5, rx + rw, ry + 1.5, border, 0.4);
    ry -= 4.0;

    // 2. Control Guide (Your Goal)
    draw_text(&layer, "Control Guide", 9.5, rx, ry, &font_bold, dark);
    ry -= 5.2;
    let control_rows = [
        ("Target Weight", format!("{:.1} kg", m.recommended_target_weight_kg)),
        ("Weight Control", format!("{} kg", format_signed(m.weight_control_kg))),
        ("Fat Control", format!("{} kg", format_signed(m.fat_control_kg))),
        ("Muscle Control", format!("{} kg", format_signed(m.muscle_control_kg))),
    ];
    for (k, v) in control_rows {
        draw_text(&layer, k, 7.6, rx, ry, &font_regular, muted);
        draw_text(&layer, &v, 7.8, rx + 39.0, ry, &font_bold, accent_blue);
        ry -= 4.5;
    }

    draw_line(&layer, rx, ry + 1.5, rx + rw, ry + 1.5, border, 0.4);
    ry -= 4.0;

    // 3. Obesity Assessment (Checkboxes mirroring template)
    draw_text(&layer, "Obesity Assessment", 9.5, rx, ry, &font_bold, dark);
    ry -= 5.4;

    draw_text(&layer, "BMI", 7.5, rx, ry + 0.4, &font_bold, dark);
    draw_checkbox(&layer, &font_bold, &font_regular, rx + 10.0, ry, m.bmi < 18.5, "Under");
    draw_checkbox(&layer, &font_bold, &font_regular, rx + 26.5, ry, (18.5..25.0).contains(&m.bmi), "Normal");
    draw_checkbox(&layer, &font_bold, &font_regular, rx + 44.5, ry, (25.0..30.0).contains(&m.bmi), "Over");
    ry -= 4.5;
    draw_checkbox(&layer, &font_bold, &font_regular, rx + 10.0, ry, m.bmi >= 30.0, &format!("Obese ({})", m.obesity_class));
    ry -= 5.4;

    draw_text(&layer, "PBF", 7.5, rx, ry + 0.4, &font_bold, dark);
    draw_checkbox(&layer, &font_bold, &font_regular, rx + 10.0, ry, m.body_fat_status == MetricStatus::Low, "Low");
    draw_checkbox(&layer, &font_bold, &font_regular, rx + 24.0, ry, m.body_fat_status == MetricStatus::Standard, "Normal");
    draw_checkbox(&layer, &font_bold, &font_regular, rx + 41.5, ry, m.body_fat_status == MetricStatus::High, "High");
    draw_checkbox(&layer, &font_bold, &font_regular, rx + 54.5, ry, m.body_fat_status == MetricStatus::Obese, "Obese");
    ry -= 5.0;

    draw_text(&layer, "Obesity Level:", 7.4, rx, ry, &font_regular, muted);
    draw_text(&layer, &m.obesity_level, 7.6, rx + 26.0, ry, &font_bold, dark);
    ry -= 4.5;

    draw_line(&layer, rx, ry + 1.5, rx + rw, ry + 1.5, border, 0.4);
    ry -= 4.0;

    // 4. Daily Nutrition Guide (IOM AMDR)
    draw_text(&layer, "Daily Nutrition (IOM AMDR)", 9.5, rx, ry, &font_bold, dark);
    ry -= 4.8;
    draw_text(
        &layer,
        &format!("Baseline: ~{} kcal/day", m.daily_calories_kcal),
        7.5,
        rx,
        ry,
        &font_regular,
        muted,
    );
    ry -= 4.2;

    // Proportional 3-color macro bar
    let p_cal = (m.protein_g_day * 4).max(1) as f32;
    let c_cal = (m.carbs_g_day * 4).max(1) as f32;
    let f_cal = (m.fats_g_day * 9).max(1) as f32;
    let tot_cal = p_cal + c_cal + f_cal;
    let pw = rw * (p_cal / tot_cal);
    let cw = rw * (c_cal / tot_cal);
    let fw = rw * (f_cal / tot_cal);
    fill_rect(&layer, rx, ry, pw, 2.8, rgb(109, 93, 246));
    fill_rect(&layer, rx + pw, ry, cw, 2.8, rgb(245, 158, 11));
    fill_rect(&layer, rx + pw + cw, ry, fw, 2.8, rgb(244, 63, 142));
    ry -= 4.5;

    draw_text(&layer, &format!("Protein: {} g", m.protein_g_day), 7.2, rx, ry, &font_bold, rgb(109, 93, 246));
    draw_text(&layer, &format!("Carbs: {} g", m.carbs_g_day), 7.2, rx + 23.0, ry, &font_bold, rgb(200, 120, 0));
    draw_text(&layer, &format!("Fats: {} g", m.fats_g_day), 7.2, rx + 47.0, ry, &font_bold, rgb(210, 40, 110));
    ry -= 5.0;

    draw_line(&layer, rx, ry + 1.5, rx + rw, ry + 1.5, border, 0.4);
    ry -= 4.0;

    // 5. Bioelectrical Impedance (Raw BLE Telemetry)
    draw_text(&layer, "Bioelectrical Impedance", 9.5, rx, ry, &font_bold, dark);
    ry -= 4.8;
    let imp_val = m
        .impedance_ohm
        .map(|z| format!("{z:.1} ohm"))
        .unwrap_or_else(|| "N/A (BMI est.)".to_string());
    draw_text(&layer, "Impedance (R)", 7.5, rx, ry, &font_regular, muted);
    draw_text(&layer, &imp_val, 7.6, rx + 35.0, ry, &font_bold, dark);
    ry -= 4.4;
    draw_text(&layer, "Model Source", 7.5, rx, ry, &font_regular, muted);
    draw_text(&layer, &m.source, 7.6, rx + 35.0, ry, &font_bold, dark);
    if let Some(hr) = latest.heart_rate_bpm {
        ry -= 4.4;
        draw_text(&layer, "Heart Rate", 7.5, rx, ry, &font_regular, muted);
        draw_text(&layer, &format!("{hr} bpm"), 7.6, rx + 35.0, ry, &font_bold, dark);
    }

    // =========================================================================
    // BOTTOM HISTORICAL READINGS TABLE (starts below columns, overflows to Page 2+)
    // =========================================================================
    let mut ty = ly.min(ry) - 7.5;
    let mut current_layer = layer;

    if let Some(stats) = compute_summary_stats(records.clone()) {
        let sign = if stats.net_change_kg >= 0.0 { "+" } else { "" };
        draw_text(&current_layer, "History Log", 9.5, 12.0, ty, &font_bold, dark);
        draw_text(
            &current_layer,
            &format!(
                "Entries: {}  |  Min: {:.1} kg  |  Max: {:.1} kg  |  Avg: {:.1} kg  |  Net: {}{:.1} kg",
                stats.count, stats.min_kg, stats.max_kg, stats.avg_kg, sign, stats.net_change_kg
            ),
            7.2,
            38.0,
            ty,
            &font_regular,
            muted,
        );
        ty -= 5.2;
    }

    let draw_history_header = |l: &PdfLayerReference, y_pos: f32| {
        fill_rect(l, 12.0, y_pos - 1.2, 186.0, 4.8, rgb(172, 182, 194));
        let white = rgb(255, 255, 255);
        draw_text(l, "Date & Time", 7.0, 13.5, y_pos, &font_bold, white);
        draw_text(l, "Wt(kg)", 7.0, 42.0, y_pos, &font_bold, white);
        draw_text(l, "BMI", 7.0, 56.5, y_pos, &font_bold, white);
        draw_text(l, "Fat%", 7.0, 68.5, y_pos, &font_bold, white);
        draw_text(l, "Mus(kg)", 7.0, 80.5, y_pos, &font_bold, white);
        draw_text(l, "SMM", 7.0, 96.0, y_pos, &font_bold, white);
        draw_text(l, "Bone", 7.0, 109.0, y_pos, &font_bold, white);
        draw_text(l, "H2O%", 7.0, 122.0, y_pos, &font_bold, white);
        draw_text(l, "Prot%", 7.0, 135.5, y_pos, &font_bold, white);
        draw_text(l, "BMR", 7.0, 149.0, y_pos, &font_bold, white);
        draw_text(l, "VFat", 7.0, 164.0, y_pos, &font_bold, white);
        draw_text(l, "Imp(ohm)", 7.0, 177.0, y_pos, &font_bold, white);
    };

    if ty < 34.0 {
        draw_disclaimer_footer(&current_layer, &font_bold, &font_regular, &exported_ts_footer, page_num);
        page_num += 1;
        let (next_page, next_layer) = doc.add_page(Mm(210.0), Mm(297.0), "Layer 1");
        current_layer = doc.get_page(next_page).get_layer(next_layer);
        draw_page_header(
            &current_layer,
            &font_bold,
            &font_regular,
            &title_label,
            profile.as_ref(),
            &latest_ts,
            &exported_ts_header,
        );
        ty = 254.0;
        draw_text(&current_layer, "History Log (Continued)", 9.5, 12.0, ty, &font_bold, dark);
        ty -= 5.5;
    }

    draw_history_header(&current_layer, ty);
    ty -= 5.0;

    for (idx, rec) in records.iter().rev().enumerate() {
        if ty < 28.0 {
            draw_disclaimer_footer(&current_layer, &font_bold, &font_regular, &exported_ts_footer, page_num);
            page_num += 1;
            let (next_page, next_layer) = doc.add_page(Mm(210.0), Mm(297.0), "Layer 1");
            current_layer = doc.get_page(next_page).get_layer(next_layer);
            draw_page_header(
                &current_layer,
                &font_bold,
                &font_regular,
                &title_label,
                profile.as_ref(),
                &latest_ts,
                &exported_ts_header,
            );
            ty = 254.0;
            draw_text(&current_layer, "History Log (Continued)", 9.5, 12.0, ty, &font_bold, dark);
            ty -= 5.5;
            draw_history_header(&current_layer, ty);
            ty -= 5.0;
        }

        if idx % 2 == 1 {
            fill_rect(&current_layer, 12.0, ty - 1.2, 186.0, 4.3, rgb(245, 247, 250));
        }

        let cm = compute_body_metrics(
            rec.weight_kg,
            effective_profile.height_cm,
            effective_profile.age,
            effective_profile.gender,
            rec.impedance_ohm,
            None,
        );
        let ts_short = format_timestamp_local(&rec.timestamp, tz_offset, false);
        let imp_str = rec
            .impedance_ohm
            .map(|v| format!("{v:.0}"))
            .unwrap_or_else(|| "-".into());

        draw_text(&current_layer, &ts_short, 6.8, 13.5, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.2}", rec.weight_kg), 6.8, 42.0, ty, &font_bold, dark);
        draw_text(&current_layer, &format!("{:.1}", rec.bmi.unwrap_or(cm.bmi)), 6.8, 56.5, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.1}", rec.body_fat_pct.unwrap_or(cm.body_fat_pct)), 6.8, 68.5, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.1}", cm.muscle_mass_kg), 6.8, 80.5, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.1}", cm.skeletal_muscle_mass_kg), 6.8, 96.0, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.2}", rec.bone_mass_kg.unwrap_or(cm.bone_mass_kg)), 6.8, 109.0, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.1}", rec.body_water_pct.unwrap_or(cm.body_water_pct)), 6.8, 122.0, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.1}", cm.protein_pct), 6.8, 135.5, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.0}", cm.bmr_kcal), 6.8, 149.0, ty, &font_regular, dark);
        draw_text(&current_layer, &format!("{:.1}", cm.visceral_fat), 6.8, 164.0, ty, &font_regular, dark);
        draw_text(&current_layer, &imp_str, 6.8, 177.0, ty, &font_regular, dark);
        ty -= 4.4;
    }

    draw_disclaimer_footer(&current_layer, &font_bold, &font_regular, &exported_ts_footer, page_num);

    let file = File::create(&output_path).map_err(|e| PdfExportError::Io {
        detail: e.to_string(),
    })?;
    let mut writer = BufWriter::new(file);
    doc.save(&mut writer).map_err(|e| PdfExportError::Io {
        detail: e.to_string(),
    })?;

    Ok(output_path)
}
