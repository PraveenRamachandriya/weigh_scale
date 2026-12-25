# Body Composition Equations & Scientific Literature Reference

This document details every body composition parameter implemented in [ble_parser.rs](file:///Users/praveen/Documents/weigh_scale/rust-core/src/ble_parser.rs) and displayed in the Jetpack Compose **Body Composition** UI, along with the peer-reviewed clinical and exercise-physiology literature supporting each equation.

> **Technical & Legal Disclaimer (Non-Clinical / Personal Reference Only):** All outputs produced by **Body Weigh** are generated strictly from Bluetooth Low Energy (BLE) data transmitted by consumer weigh-scale hardware and computed locally for **personal informational reference only**. This software is **not a certified medical device** and must **not** be used for clinical diagnosis, medical evaluation, or treatment decisions. Consumer foot-to-foot single-frequency Bioelectrical Impedance Analysis (BIA) scales are affected by hydration, recent meals, exercise, posture, and skin temperature, and are not equivalent to clinical DEXA, MRI, or isotope dilution diagnostics. Always consult a qualified healthcare professional. Provided "AS IS" without warranty of any kind under GNU GPL v3.0.

---

## 1. Overview Metrics

| Metric | Formula | Scientific Reference |
| :--- | :--- | :--- |
| **BMI** | $\text{BMI} = \dfrac{\text{Weight (kg)}}{\text{Height (m)}^2}$ | World Health Organization (2000). *Obesity: Preventing and Managing the Global Epidemic.* WHO Technical Report Series 894. |
| **Obesity Class** | `<18.5` Underweight, `18.5–24.9` Normal, `25.0–29.9` Overweight, `30.0–34.9` I Obesity, `35.0–39.9` II Obesity, `≥40.0` III Obesity | WHO (2000); Misra et al. (2009), *J Assoc Physicians India* 57:163–170 (regional risk awareness). |
| **Body Score (0–100)** | Composite wellness index starting at 100 with weighted deductions for BMI outside `18.5–24.9`, body fat above Gallagher (2000) age/sex threshold, and visceral fat index > 9, plus bonus for healthy muscle mass | Derived composite heuristic aligned to WHO (2000) and Gallagher et al. (2000) clinical risk zones. |
| **Body Age** | Chronological age shifted by BMI and body fat deviation from age/sex reference midpoint (clamped `[18, 95]`) | Consumer metabolic-age heuristic anchored to age-stratified normative body composition (Gallagher et al., 2000). |

---

## 2. Body Fat Partitioning

| Metric | Formula | Scientific Reference |
| :--- | :--- | :--- |
| **Body Fat (%)** | **With BIA impedance (`0xD6`):** WLA07 linear BIA regression (height, weight, age, impedance, sex).<br>**Fallback (no impedance):** Deurenberg (1991):<br>Adults: $1.20 \cdot \text{BMI} + 0.23 \cdot \text{age} - 10.8 \cdot \text{sex} - 5.4$<br>Youth (≤15y): $1.51 \cdot \text{BMI} - 0.70 \cdot \text{age} - 3.6 \cdot \text{sex} + 1.4$ (`sex = 1` male, `0` female) | Deurenberg P., Weststrate J.A., Seidell J.C. (1991). *Body mass index as a measure of body fatness: age- and sex-specific prediction formulas.* **British Journal of Nutrition**, 65(2), 105–114.<br>Gallagher D. et al. (2000). *Healthy percentage body fat ranges: an approach for developing guidelines based on body mass index.* **Am J Clin Nutr**, 72(3), 694–701 (healthy/high/obese cutoffs). |
| **Fat Mass (kg)** | $\text{Weight} \times \dfrac{\text{Body Fat \%}}{100}$ | Two-compartment mass identity (Siri 1961 / Wang et al. 1992). |
| **Subcutaneous Fat (%)** | Sex- and age-adjusted subcutaneous fraction of total body fat (~82–90% in women, ~75–85% in men) | Ross R. et al. (1992), *J Appl Physiol* 72(2):787–795; Kuk J.L. et al. (2005), *Am J Clin Nutr* 81(6):1330–1334 (MRI quantification of subcutaneous vs. visceral adipose partitioning by sex and age). |
| **Visceral Fat Index (1–30)** | Demographic + adiposity index calibrated to 1–9 Standard, 10–14 High, ≥15 Very High (corresponding roughly to ~10 cm² visceral adipose tissue area per index unit) | Nagai M. et al. (2010), *Diabetes Care* 33(1):190–194; Thomas E.L. et al. (2013), *Obesity* 21(1):198–204. |
| **Obesity Level** | Combined BMI + Gallagher %BF tier (`Thin` / `Standard` / `Overweight` / `Fat` / `Severely Obese`) | WHO (2000) & Gallagher et al. (2000), **AJCN**. |

---

## 3. Muscle & Bone (4-Compartment Molecular Model)

| Metric | Formula | Scientific Reference |
| :--- | :--- | :--- |
| **Weight Without Fat (FFM, kg)** | $\text{FFM} = \text{Weight} - \text{Fat Mass}$ | Wang Z.M., Pierson R.N., Heymsfield S.B. (1992). *The five-level model: a new approach to organizing body-composition research.* **Am J Clin Nutr**, 56(1), 19–28. |
| **Bone Mass (kg)** | WLA07 BIA bone mineral estimate (or ~5.6–6.0% of FFM fallback) | Wang et al. (1992), **AJCN** (4-compartment mineral fraction of fat-free mass). |
| **Muscle Mass (kg) & Muscle Rate (%)** | $\text{Muscle Mass} = \text{FFM} - \text{Bone Mass}$; $\text{Muscle Rate} = \dfrac{\text{Muscle Mass}}{\text{Weight}} \times 100$ | Fat-free soft tissue mass per 4C model (Wang et al., 1992). |
| **Skeletal Muscle Mass (kg) & (%)** | **With BIA impedance $R$ ($\Omega$):** Janssen (2000):<br>$\text{SMM} = \dfrac{H_{\text{cm}}^2}{R} \times 0.401 + 3.825 \cdot \text{sex} - 0.071 \cdot \text{age} + 5.102$<br>**Without impedance:** ~52–56% of FFM | Janssen I., Heymsfield S.B., Baumgartner R.N., Ross R. (2000). *Estimation of skeletal muscle mass by bioelectrical impedance analysis.* **Journal of Applied Physiology**, 89(2), 465–471 ($r^2 = 0.86$ vs. whole-body MRI).<br>Kim J. et al. (2002), **Am J Clin Nutr**, 76(2), 378–383. |

---

## 4. Water & Protein

| Metric | Formula | Scientific Reference |
| :--- | :--- | :--- |
| **Body Water (%) & Water Weight (kg)** | **With BIA:** WLA07 TBW regression.<br>**Without BIA:** Watson (1980) TBW bounded to physiological FFM hydration (62–74% of FFM):<br>Male: $2.447 - 0.09156\cdot\text{age} + 0.1074\cdot H_{\text{cm}} + 0.3362\cdot W$<br>Female: $-2.097 + 0.1069\cdot H_{\text{cm}} + 0.2466\cdot W$ | Watson P.E., Watson I.D., Batt R.D. (1980). *Total body water volumes for adult males and females estimated from simple anthropometric measurements.* **Am J Clin Nutr**, 33(1), 27–39.<br>Pace N. & Rathbun E.N. (1945), *J Biol Chem* 158:685–691 (73.2% FFM hydration constant). |
| **Protein Mass (kg) & Protein (%)** | $\text{Protein Mass} = \text{FFM} - \text{Water Weight} - \text{Bone Mass}$ (4-compartment molecular residual); $\text{Protein \%} = \dfrac{\text{Protein Mass}}{\text{Weight}} \times 100$ | Wang Z.M. et al. (1992), **Am J Clin Nutr**, 56(1), 19–28 (4C equation: $\text{Weight} = \text{Fat} + \text{TBW} + \text{Protein} + \text{Mineral}$). |

---

## 5. Metabolism, Target Weight & Daily Nutrition

| Metric | Formula | Scientific Reference |
| :--- | :--- | :--- |
| **BMR (kcal/day)** | **Katch-McArdle (1996):** $\text{BMR} = 370 + 21.6 \times \text{FFM (kg)}$<br>Status benchmarked against **Mifflin-St Jeor (1990):** $10 W + 6.25 H_{\text{cm}} - 5 \cdot \text{age} + (+5\text{ M} / -161\text{ F})$ | McArdle W.D., Katch F.I., Katch V.L. (1996). *Exercise Physiology: Energy, Nutrition, and Human Performance.*<br>Mifflin M.D. et al. (1990). *A new predictive equation for resting energy expenditure in healthy individuals.* **Am J Clin Nutr**, 51(2), 241–247.<br>Cunningham J.J. (1991), **Am J Clin Nutr**, 54(6), 963–969. |
| **Ideal Body Weight (kg)** | $\text{IBW} = \text{BMI}_{\text{ideal}} \times H_{\text{m}}^2$ ($\text{BMI}_{\text{ideal}} = 21.0$ Female / $22.0$ Male) | Peterson C.M. et al. (2016). *Universal equation for estimating ideal body weight and body weight at any BMI.* **Am J Clin Nutr**, 103(5), 1197–1203.<br>(Compared with Devine 1974 / Robinson 1983 height-based clinical IBW formulas.) |
| **Recommended Target Weight & Weight / Fat / Muscle Control** | Lean-mass-preserving target weight: $\text{Target} = \dfrac{\text{FFM}}{1 - \text{BF}_{\text{target}}}$ clamped to healthy BMI (`≤24.5`), then:<br>$\text{Weight Control} = \text{Target} - \text{Weight}$<br>$\text{Fat Control} = \text{Target Fat} - \text{Fat Mass}$<br>$\text{Muscle Control} = \max(0, \text{Target Muscle} - \text{Muscle Mass})$ | Preserves fat-free mass during weight loss while targeting Gallagher et al. (2000) healthy body fat ranges. |
| **Daily Nutrition (Protein / Carbs / Fats g/day)** | Balanced macronutrient split within IOM AMDR (~21% Protein at 4 kcal/g, ~49% Carbs at 4 kcal/g, ~30% Fats at 9 kcal/g) | Institute of Medicine / National Academies (2005). *Dietary Reference Intakes for Energy, Carbohydrate, Fiber, Fat, Fatty Acids, Cholesterol, Protein, and Amino Acids* (AMDR: 10–35% Protein, 45–65% Carbs, 20–35% Fat). |
