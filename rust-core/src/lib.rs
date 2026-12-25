//! UniFFI root crate for SSW526 local-first Android weight & BMI tracker.

pub mod ble_parser;
pub mod pdf_export;
pub mod storage;

uniffi::setup_scaffolding!();

#[cfg(test)]
mod tests {
    use tempfile::tempdir;

    use crate::ble_parser::{
        ac27_impedance_ohm, build_ac27_profile_frame, build_ssw526_handshake, calculate_bmi,
        classify_bmi, compute_body_metrics, parse_weight_packet, DisplayUnit, Gender, PacketKind,
        WeightRecord, AC27_ACK_D6,
    };
    use crate::pdf_export::export_profile_pdf;
    use crate::storage::{
        compute_summary_stats, delete_weight_record, init_database, insert_weight_record,
        list_profiles, query_weight_records, upsert_profile,
    };

    fn make_ac27_frame(body: &[u8; 17], top_bits: u8) -> Vec<u8> {
        let sum: u32 = body.iter().map(|&b| b as u32).sum();
        let cksum = ((sum as u8) & 0x1F) | (top_bits & 0xE0);
        let mut out = Vec::with_capacity(20);
        out.push(0xAC);
        out.push(0x27);
        out.extend_from_slice(body);
        out.push(cksum);
        out
    }

    fn make_d5(grams: u32, locked: bool, top_bits: u8) -> Vec<u8> {
        let mut body = [0u8; 17];
        body[0] = if locked { 0x80 } else { 0x00 };
        body[1] = ((grams >> 16) & 0x03) as u8;
        body[2] = ((grams >> 8) & 0xFF) as u8;
        body[3] = (grams & 0xFF) as u8;
        body[16] = 0xD5;
        make_ac27_frame(&body, top_bits)
    }

    fn make_d6(raw_imp: u16, alg: u8) -> Vec<u8> {
        let mut body = [0u8; 17];
        body[0] = 0x01;
        body[2..4].copy_from_slice(&raw_imp.to_be_bytes());
        body[15] = alg;
        body[16] = 0xD6;
        make_ac27_frame(&body, 0)
    }

    #[test]
    fn test_ssw526_handshake_and_ac27_frames() {
        let frames = build_ssw526_handshake(175.0, 30, Gender::Male, DisplayUnit::Kg);
        assert_eq!(frames.len(), 3);
        assert_eq!(frames[0], frames[2]);
        assert_eq!(frames[0].len(), 20);

        let d0 = build_ac27_profile_frame(1_700_000_000, 162.0, 28, Gender::Female, DisplayUnit::Kg);
        assert_eq!(d0[9], 162);
        assert_eq!(d0[12], 28);
        assert_eq!(d0[13], 0x02);

        let live = parse_weight_packet(make_d5(71_200, false, 0), None).unwrap();
        assert_eq!(live.kind, PacketKind::LiveWeight);
        assert!(!live.is_stable);
        assert_eq!(live.weight_kg, Some(71.2));

        let locked = parse_weight_packet(make_d5(72_550, true, 0x20), None).unwrap();
        assert_eq!(locked.kind, PacketKind::LockedWeight);
        assert!(locked.is_stable);
        assert_eq!(locked.weight_kg, Some(72.55));
        assert_eq!(locked.raw_unit, "lb");

        let res = parse_weight_packet(make_d6(490, 0x07), locked.weight_kg).unwrap();
        assert_eq!(res.kind, PacketKind::CompositionResult);
        assert_eq!(res.weight_kg, Some(72.55));
        assert_eq!(res.impedance_ohm, Some(490.0));
        assert_eq!(res.ack_frame, Some(AC27_ACK_D6.to_vec()));
    }

    #[test]
    fn test_ac02_and_gatt_2a9d_fallbacks() {
        // AC 02 locked 103.0 kg
        let ac02 = vec![0xAC, 0x02, 0x04, 0x06, 0x00, 0x00, 0xCA, 0xD4];
        let parsed = parse_weight_packet(ac02, None).unwrap();
        assert_eq!(parsed.kind, PacketKind::LockedWeight);
        assert_eq!(parsed.weight_kg, Some(103.0));

        // Standard GATT 0x2A9D: SI 75.00 kg => 75.00 / 0.005 = 15000 = 0x3A98 LE
        let gatt = vec![0x00, 0x98, 0x3A];
        let parsed_gatt = parse_weight_packet(gatt, None).unwrap();
        assert_eq!(parsed_gatt.weight_kg, Some(75.0));
        assert_eq!(parsed_gatt.protocol, "gatt_2a9d");
    }

    #[test]
    fn test_bmi_and_wla07_body_metrics() {
        assert!((ac27_impedance_ohm(3960, 87.62) - 434.92).abs() < 0.05);
        let bmi = calculate_bmi(70.0, 175.0);
        assert!((bmi - 22.86).abs() < 0.01);
        assert_eq!(classify_bmi(bmi), "Normal");

        let metrics = compute_body_metrics(87.62, 178.0, 35, Gender::Male, Some(434.92), Some(0x07));
        assert_eq!(metrics.source, "wla07_bia");
        assert!(metrics.body_fat_pct > 15.0 && metrics.body_fat_pct < 35.0);
        assert!(metrics.body_water_pct > 40.0 && metrics.body_water_pct < 70.0);
        assert!((metrics.fat_mass_kg + metrics.weight_without_fat_kg - metrics.weight_kg).abs() < 0.05);
        assert!((metrics.muscle_mass_kg + metrics.bone_mass_kg - metrics.weight_without_fat_kg).abs() < 0.05);

        // Cross-check against 49yo, 155 cm female at 83.90 kg reference case
        let ref_case = compute_body_metrics(83.90, 155.0, 49, Gender::Female, None, None);
        assert!((ref_case.bmi - 34.92).abs() < 0.05);
        assert!((ref_case.ideal_body_weight_kg - 50.45).abs() < 0.2);
        assert!(ref_case.body_fat_pct > 42.0 && ref_case.body_fat_pct < 50.0);
        assert!(ref_case.bmr_kcal > 1300.0 && ref_case.bmr_kcal < 1450.0);
        assert!(ref_case.weight_control_kg < -20.0);
        assert!(ref_case.protein_g_day > 60 && ref_case.carbs_g_day > 140 && ref_case.fats_g_day > 40);
        assert!(ref_case.body_score < 70);
        assert!(ref_case.body_age > 49);
    }

    #[test]
    fn test_sqlite_crud_and_pdf_export() {
        let dir = tempdir().unwrap();
        let db = dir.path().join("scale.db").to_string_lossy().to_string();
        init_database(db.clone()).unwrap();

        let p_male =
            upsert_profile(db.clone(), "Default".into(), 175.0, 30, Gender::Male, DisplayUnit::Kg)
                .unwrap();
        let p_female =
            upsert_profile(db.clone(), "Female".into(), 162.0, 28, Gender::Female, DisplayUnit::Kg)
                .unwrap();
        assert_eq!(list_profiles(db.clone()).unwrap().len(), 2);

        let id1 = insert_weight_record(
            db.clone(),
            WeightRecord {
                id: 0,
                profile_id: p_male.id,
                timestamp: "2026-12-20T08:00:00Z".into(),
                weight_kg: 74.5,
                raw_unit: "kg".into(),
                bmi: Some(24.33),
                impedance_ohm: Some(480.0),
                body_fat_pct: Some(21.4),
                muscle_pct: Some(74.0),
                bone_mass_kg: Some(3.1),
                body_water_pct: Some(55.2),
                heart_rate_bpm: None,
                device_address: None,
                notes: None,
            },
        )
        .unwrap();

        let id2 = insert_weight_record(
            db.clone(),
            WeightRecord {
                id: 0,
                profile_id: p_male.id,
                timestamp: "2026-12-25T08:00:00Z".into(),
                weight_kg: 73.2,
                raw_unit: "kg".into(),
                bmi: Some(23.90),
                impedance_ohm: Some(475.0),
                body_fat_pct: Some(20.9),
                muscle_pct: Some(74.4),
                bone_mass_kg: Some(3.1),
                body_water_pct: Some(55.6),
                heart_rate_bpm: None,
                device_address: None,
                notes: None,
            },
        )
        .unwrap();

        // Separate user isolation check
        assert!(query_weight_records(db.clone(), p_female.id, None, None)
            .unwrap()
            .is_empty());

        let rows = query_weight_records(db.clone(), p_male.id, None, None).unwrap();
        assert_eq!(rows.len(), 2);

        let stats = compute_summary_stats(rows).unwrap();
        assert_eq!(stats.count, 2);
        assert!((stats.net_change_kg - (-1.3)).abs() < 0.01);

        let pdf_path = dir.path().join("report.pdf").to_string_lossy().to_string();
        let exported = export_profile_pdf(
            db.clone(),
            p_male.id,
            "Default".into(),
            pdf_path.clone(),
            None,
            None,
            Some(330),
        )
        .unwrap();
        let bytes = std::fs::read(&exported).unwrap();
        assert!(bytes.starts_with(b"%PDF-"));
        // Embedded 360x404 RGB logo + vector layout produces a substantial PDF
        assert!(bytes.len() > 50_000);
        if let Ok(preview_out) = std::env::var("BODY_WEIGH_SAMPLE_PDF") {
            std::fs::copy(&exported, preview_out).unwrap();
        }

        delete_weight_record(db.clone(), id1).unwrap();
        let remaining = query_weight_records(db, p_male.id, None, None).unwrap();
        assert_eq!(remaining.len(), 1);
        assert_eq!(remaining[0].id, id2);
    }
}
