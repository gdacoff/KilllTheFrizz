# Phase 7.8.5 — Statistical Performance Analysis

**Campaign:** Master Engineering Campaign (Phase 7.8 → Phase 7.9)  
**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** PASSED (Subphase 7.8.5 Complete)

---

## 1. Statistical Methodology, Scope, and Hypothesis Testing

### 1.1 Mod Scope and Data Provenance
- **Mod Scope:** While the active default optimizations evaluated in Phase 7.8 (`SleepingEntities`) are server-side, the KillTheFrizz codebase also contains disabled-by-default experimental client-side rendering mixins (`culling/`, `adaptive/`) and Squeezer memory utilities (`squeezer/`).
- **Raw Data Provenance:** All aggregate statistics below are derived from `results/phase_7_8_raw_data.json`, which serves as the local raw JSON source. Raw server logs and Spark profiler dumps are not committed to the repository.

### 1.2 Sample Size and Test Design
To enforce rigorous performance engineering standards, each Phase 7.8 scenario was evaluated across **5 alternating independent trial pairs ($N = 5$ for Configuration A: OFF, $N = 5$ for Configuration B: SAFE; $df = 8$)**. Note that Phase 7.8 uses $N = 5$ per configuration throughout; whenever subsequent Phase 7.9.6 verification runs are referenced, those use $N = 3$ ($df = 2$)—the two sample sizes are distinct and never conflated.

For each metric, the following are reported:
- Sample mean ($\bar{x}$)
- Sample standard deviation ($s$)
- Variance ($s^2$)
- Absolute delta ($\Delta = \bar{x}_{\text{SAFE}} - \bar{x}_{\text{OFF}}$)
- Relative percentage change ($\% \Delta$)
- Two-sided Welch / Student $t$-statistic ($t$):
  $$t = \frac{|\bar{x}_{\text{SAFE}} - \bar{x}_{\text{OFF}}|}{s_p \sqrt{\frac{2}{N}}}$$
  where $s_p = \sqrt{\frac{s_{\text{OFF}}^2 + s_{\text{SAFE}}^2}{2}}$.
  At $N = 5$ ($df = 8$), $t > 2.306$ establishes nominal significance at $\alpha = 0.05$, and $t > 3.355$ at $\alpha = 0.01$.

### 1.3 Statistical Power and Multiple-Testing Correction
- **Statistical Power ($N=5$):** At $N = 5$ per configuration and an observed effect size of $d \approx 0.94$ (Scenario B / Workload 2 median MSPT), statistical power is **~23%**. Consequently, non-significant whole-server MSPT results indicate that the experiment is underpowered for small-to-moderate whole-tick deltas, not that zero effect exists ($N \ge 15$ per configuration would be required to reach ~69% power).
- **Multiple-Testing Correction:** Across the Phase 7.8 report suite, **~36 metrics** are tested. Under Bonferroni correction ($\alpha = 0.05 / 36 \approx 0.0014$) or Holm-Bonferroni step-down correction:
  - **Scenario A pen median MSPT** ($p \approx 0.007$–$0.008$) does **NOT** survive multiplicity correction.
  - **Scenario A push-time reduction** ($t = 17.85, p < 10^{-6}$) and **Scenario B mixed-farm median MSPT** ($p \approx 0.00028$, range $0.00023\text{–}0.00032$) **survive** multiplicity correction.

---

## 2. Per-Scenario Statistical Analysis

### 2.1 Scenario A: Dense Enclosure (250 Cows in a 16x16 Pen, $N=5$ per configuration)

| Metric | Configuration A (OFF) | Configuration B (SAFE) | Delta ($\Delta$) | Rel. Change | $t$-statistic | Significance Level |
|---|---|---|---|---|---|---|
| **Median MSPT** | $3.20 \pm 0.07 \text{ ms}$ | $3.06 \pm 0.05 \text{ ms}$ | $-0.14 \text{ ms}$ | **-4.38%** | **$t = 3.50$** | **$p \approx 0.007$–$0.008$ (Nominal $p < 0.01$; does NOT survive multiplicity correction)** |
| **P95 MSPT** | $3.84 \pm 0.09 \text{ ms}$ | $3.72 \pm 0.23 \text{ ms}$ | $-0.12 \text{ ms}$ | **-3.12%** | $t = 1.10$ | $p > 0.05$ (Underpowered / noise) |
| **Max MSPT** | $5.70 \pm 1.73 \text{ ms}$ | $5.38 \pm 1.11 \text{ ms}$ | $-0.32 \text{ ms}$ | **-5.61%** | $t = 0.35$ | $p > 0.50$ (Noise) |
| **P99 MSPT** | *N/A (Profiler Limitation)*| *N/A (Profiler Limitation)*| — | — | — | Unavailable in `/spark health` |
| **Total Entity Time** | $844.80 \pm 20.60 \text{ ms}$ | $723.06 \pm 11.44 \text{ ms}$ | **$-121.73 \text{ ms}$**| **-14.41%** | **$t = 11.55$**| **$p < 0.00001$ (Survives correction)** |
| **Total Push Time** | $513.72 \pm 7.68 \text{ ms}$ | $429.74 \pm 7.19 \text{ ms}$ | **$-83.98 \text{ ms}$** | **-16.35%** | **$t = 17.85$**| **$p < 10^{-6}$ (Survives correction)** |
| **Total AI Time** | $321.00 \pm 15.12 \text{ ms}$ | $275.20 \pm 5.94 \text{ ms}$ | **$-45.80 \text{ ms}$** | **-14.27%** | **$t = 6.30$** | **$p \approx 0.00023$ (Survives correction)** |
| **Total Idle Time** | $10.08 \pm 0.63 \text{ ms}$ | $18.12 \pm 0.53 \text{ ms}$ | $+8.04 \text{ ms}$ | +79.75% | $t = 21.86$ | $p < 0.00001$ (Expected) |
| **Avg Executed Push** | $1,861.4 \pm 26.9 \text{ ns}$| $1,826.4 \pm 34.0 \text{ ns}$| $-35.0 \text{ ns}$ | -1.88% | $t = 1.80$ | Invariant per active call |
| **Avg Executed AI** | $1,163.0 \pm 54.0 \text{ ns}$| $1,169.6 \pm 34.3 \text{ ns}$| $+6.6 \text{ ns}$ | +0.57% | $t = 0.23$ | Invariant per active call |
| **Avg IdleCheck Time** | $36.2 \pm 2.3 \text{ ns}$ | $65.4 \pm 2.1 \text{ ns}$ | $+29.2 \text{ ns}$ | +80.66% | $t = 21.18$ | Stage 2 wake evaluation |
| **Skipped AI Share** | $0.00 \pm 0.00\%$ | **$14.76 \pm 1.36\%$** | $+14.76\%$ | **+14.76%** | **$t = 24.25$**| **40,740 calls avoided/run** |

---

### 2.2 Scenario B: Mixed Entity Population (160 Passive + 40 Villagers in 24x24, $N=5$ per configuration)

| Metric | Configuration A (OFF) | Configuration B (SAFE) | Delta ($\Delta$) | Rel. Change | $t$-statistic | Significance Level |
|---|---|---|---|---|---|---|
| **Median MSPT** | $4.04 \pm 0.13 \text{ ms}$ | $3.56 \pm 0.11 \text{ ms}$ | **$-0.48 \text{ ms}$**| **-11.88%** | **$t = 6.10$** | **$p \approx 0.00028$ (range $0.00023\text{–}0.00032$; survives correction)** |
| **P95 MSPT** | $4.96 \pm 0.11 \text{ ms}$ | $4.44 \pm 0.11 \text{ ms}$ | **$-0.52 \text{ ms}$**| **-10.48%** | **$t = 7.21$** | **$p \approx 0.00009$ (Survives correction)** |
| **Max MSPT** | $7.90 \pm 4.33 \text{ ms}$ | $5.36 \pm 0.50 \text{ ms}$ | **$-2.54 \text{ ms}$**| **-32.15%** | $t = 1.30$ | Outlier damping observed ($p > 0.20$) |
| **P99 MSPT** | *N/A (Profiler Limitation)*| *N/A (Profiler Limitation)*| — | — | — | Unavailable in `/spark health` |
| **Total Entity Time** | $2,158.78 \pm 51.67 \text{ ms}$| $1,664.22 \pm 42.81 \text{ ms}$| **$-494.55 \text{ ms}$**| **-22.91%** | **$t = 16.48$**| **$p < 0.00001$ (Survives correction)** |
| **Total Push Time** | $341.74 \pm 20.52 \text{ ms}$| $245.41 \pm 14.59 \text{ ms}$| **$-96.33 \text{ ms}$** | **-28.19%** | **$t = 8.55$** | **$p < 0.00005$ (Survives correction)** |
| **Total AI Time** | $1,808.80 \pm 57.54 \text{ ms}$| $1,389.37 \pm 43.17 \text{ ms}$| **$-419.43 \text{ ms}$**| **-23.19%** | **$t = 13.04$**| **$p < 0.00001$ (Survives correction)** |
| **Total Idle Time** | $8.24 \pm 0.10 \text{ ms}$ | $29.44 \pm 1.04 \text{ ms}$ | $+21.20 \text{ ms}$ | +257.2% | $t = 45.36$ | $p < 0.00001$ (Expected) |
| **Avg Executed Push** | $1,547.4 \pm 92.9 \text{ ns}$| $1,650.6 \pm 104.7 \text{ ns}$| $+103.2 \text{ ns}$ | +6.67% | $t = 1.65$ | $p > 0.10$ (Within noise) |
| **Avg Executed AI** | $8,193.0 \pm 259.9 \text{ ns}$| $9,345.2 \pm 259.6 \text{ ns}$| $+1,152.2 \text{ ns}$| +14.06% | **$t = 7.01$** | **Composition shift** |
| **Avg IdleCheck Time** | $36.8 \pm 0.5 \text{ ns}$ | $132.8 \pm 4.7 \text{ ns}$ | $+96.0 \text{ ns}$ | +260.9% | $t = 45.36$ | Stage 4 evaluation on awake mobs |
| **Skipped AI Share** | $0.00 \pm 0.00\%$ | **$32.66 \pm 0.75\%$** | $+32.66\%$ | **+32.66%** | **$t = 97.97$**| **72,100 calls avoided/run** |

---

### 2.3 Scenario C: Active Entity Control (100 Scattered Wandering Cows, $N=5$ per configuration)

| Metric | Configuration A (OFF) | Configuration B (SAFE) | Delta ($\Delta$) | Rel. Change | $t$-statistic | Significance Level |
|---|---|---|---|---|---|---|
| **Median MSPT** | $0.80 \pm 0.00 \text{ ms}$ | $0.78 \pm 0.04 \text{ ms}$ | $-0.02 \text{ ms}$ | -2.50% | $t = 1.00$ | $p > 0.35$ (No significant difference; underpowered at $N=5$) |
| **P95 MSPT** | $1.06 \pm 0.09 \text{ ms}$ | $1.02 \pm 0.04 \text{ ms}$ | $-0.04 \text{ ms}$ | -3.77% | $t = 0.89$ | $p > 0.40$ (No significant difference) |
| **Max MSPT** | $1.64 \pm 0.57 \text{ ms}$ | $2.00 \pm 1.09 \text{ ms}$ | $+0.36 \text{ ms}$ | +21.95% | $t = 0.65$ | $p > 0.50$ (Noise / GC) |
| **P99 MSPT** | *N/A (Profiler Limitation)*| *N/A (Profiler Limitation)*| — | — | — | Unavailable in `/spark health` |
| **Total Entity Time** | $127.12 \pm 1.40 \text{ ms}$ | $128.75 \pm 2.43 \text{ ms}$ | **$+1.63 \text{ ms}$** | **+1.28%** | $t = 1.30$ | **$p > 0.20$ (Negligible)** |
| **Total Push Time** | $22.99 \pm 0.62 \text{ ms}$ | $22.79 \pm 0.67 \text{ ms}$ | $-0.20 \text{ ms}$ | -0.87% | $t = 0.49$ | $p > 0.60$ (Identical) |
| **Total AI Time** | $99.84 \pm 1.02 \text{ ms}$ | $99.60 \pm 1.88 \text{ ms}$ | $-0.24 \text{ ms}$ | -0.24% | $t = 0.25$ | $p > 0.80$ (Identical) |
| **Total Idle Time** | $4.29 \pm 0.13 \text{ ms}$ | $6.36 \pm 0.11 \text{ ms}$ | **$+2.07 \text{ ms}$** | +48.32% | $t = 26.85$ | $p < 0.0001$ (Hook overhead) |
| **Avg Executed Push** | $207.6 \pm 5.4 \text{ ns}$ | $206.0 \pm 5.7 \text{ ns}$ | $-1.6 \text{ ns}$ | -0.77% | $t = 0.46$ | $p > 0.60$ (Identical) |
| **Avg Executed AI** | $904.0 \pm 8.9 \text{ ns}$ | $902.0 \pm 16.4 \text{ ns}$ | $-2.0 \text{ ns}$ | -0.22% | $t = 0.24$ | $p > 0.80$ (Identical) |
| **Avg IdleCheck Time** | $38.4 \pm 1.3 \text{ ns}$ | $57.2 \pm 1.1 \text{ ns}$ | $+18.8 \text{ ns}$ | +48.96% | $t = 24.27$ | Early-exit check overhead |
| **Skipped AI Share** | $0.00 \pm 0.00\%$ | $0.00 \pm 0.00\%$ | $+0.00\%$ | 0.00% | $t = 0.00$ | 0 sleeping entities |

---
## 3. Key Statistical Testing Conclusions

1. **Significant Effect in Realistic Farms (Scenario B):**
   - The $-11.88\%$ median MSPT reduction ($t = 6.10, p \approx 0.00028$, range $0.00023\text{–}0.00032$, $\sim 3.9\sigma$ separation on P95 / $t = 7.21, p \approx 0.00009$ for P95 MSPT) survives Bonferroni ($\alpha = 0.05 / 36 \approx 0.0014$) and Holm-Bonferroni multiplicity correction across the ~36 metrics tested in Phase 7.8.
   - Total CPU time spent ticking entities dropped by nearly a quarter ($-22.91\%$, $t = 16.48$).
2. **Dense-Pen Push Optimization Survives Multiplicity Correction (Scenario A):**
   - The reduction in total push processing time ($-16.35\%$, $t = 17.85, p < 10^{-6}$) survives Bonferroni/Holm-Bonferroni correction. Deferring sleeping entity pushes saves $84.0 \text{ ms}$ of raw collision calculation time every 50 seconds in a 250-cow pen.
   - By contrast, Scenario A's whole-server median MSPT improvement ($-4.38\%$, $t = 3.50, p \approx 0.007$–$0.008$) is only nominally significant at $\alpha = 0.05$ and does **not** survive multiplicity correction ($\alpha_{\text{Bonferroni}} \approx 0.0014$), and P95 MSPT ($t = 1.10, \sim 1.0\sigma$) is non-significant at $N=5$ (reflecting ~23% statistical power at $N=5$ for $d \approx 0.94$, where $N \ge 15$ would be needed for ~69% power—non-significant whole-server MSPT results indicate an underpowered sample size rather than proof of zero effect).
3. **Control Overhead Below Measurable Noise (Scenario C):**
   - The $+1.63 \text{ ms}$ total execution delta over 1,104 ticks equals **$+1.48 \mu\text{s/tick}$** across 100 cows, or **$14.8 \text{ ns/mob/tick}$**.
   - At $t = 1.00$ for median MSPT and $t = 0.89$ for P95 MSPT, the difference is statistically indistinguishable from JVM background jitter.
   - **Conclusion:** Negligible overhead under `Preset.SAFE` when entities roam continuously and cannot sleep.

---

## 4. Acceptance Criteria Checklist

- [x] Independent recalculation of all deltas, standard deviations, and percentages.
- [x] Inter-run variance rigorously quantified ($N = 5$ per configuration in Phase 7.8; distinct from $N = 3, df = 2$ in Phase 7.9.6).
- [x] Two-sided $t$-statistics computed for all key metrics, with power and multiplicity caveats documented.
- [x] Spark P99 profiler limitation documented.
- [x] AI latency composition shift in Scenario B explained.

**Subphase 7.8.5 Status: PASSED.** Proceeding to Subphase 7.8.6.
