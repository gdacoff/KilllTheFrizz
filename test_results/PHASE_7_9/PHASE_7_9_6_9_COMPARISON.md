# Phase 7.9.6.9 — OFF vs ON Configuration Comparison Report

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** COMPLETED (Deliverable Subphase 7.9.6.9 Comparison)

---

## 1. Summary Comparison Table of Means (`N=3` per configuration, `df=2`)

| Scenario & Metric | Baseline OFF (Mean ± SD, `N=3`) | Optimized ON (Mean ± SD, `N=3`) | Absolute Delta | Relative Improvement (%) |
|---|---|---|---|---|
| **Scenario 1: 40 Stationary Villagers in Stalls** | | | | |
| Median MSPT (ms) | $1.533 \pm 0.153 \text{ ms}$ | **$1.100 \pm 0.000 \text{ ms}$** *(zero-variance quantization artifact)* | **$-0.433 \text{ ms}$** | **$-28.25\%$** |
| P95 MSPT (ms) | $3.567 \pm 0.058 \text{ ms}$ | **$2.867 \pm 0.208 \text{ ms}$** | **$-0.700 \text{ ms}$** | **$-19.62\%$** |
| `Brain.tick` Calls | $7,960 \pm 0$ | **$2,016 \pm 10$** | **$-5,944$** | **$-74.67\%$ (3/4 ticks eliminated)** |
| Brain CPU Time (ms) | $281.17 \pm 6.00 \text{ ms}$ | **$211.07 \pm 5.46 \text{ ms}$** | **$-70.10 \text{ ms}$** | **$-24.93\%$** |
| **Scenario 2: Mixed Population of 200 Mobs (40 Villagers + 160 Animals)** | | | | |
| Median MSPT (ms) | $4.400 \pm 1.323 \text{ ms}$ | **$4.133 \pm 0.635 \text{ ms}$** | **$-0.267 \text{ ms}$** | **$-6.07\%$** |
| P95 MSPT (ms) | $6.267 \pm 1.350 \text{ ms}$ | **$5.833 \pm 0.577 \text{ ms}$** | **$-0.434 \text{ ms}$** | **$-6.92\%$** |
| `Brain.tick` Calls | $7,960 \pm 0$ | **$2,265 \pm 211$** | **$-5,695$** | **$-71.54\%$** |
| Brain CPU Time (ms) | $306.60 \pm 11.52 \text{ ms}$ | **$211.23 \pm 8.78 \text{ ms}$** | **$-95.37 \text{ ms}$** | **$-31.11\%$** |
| Total Entity AI Time (ms)| $607.87 \pm 22.12 \text{ ms}$ | **$464.63 \pm 14.28 \text{ ms}$** | **$-143.24 \text{ ms}$** | **$-23.56\%$** |
| **Scenario 3: 40 Active Wandering Villagers** | | | | |
| Median MSPT (ms) | $1.833 \pm 0.666 \text{ ms}$ | **$1.200 \pm 0.000 \text{ ms}$** *(zero-variance quantization artifact)* | **$-0.633 \text{ ms}$** | **$-34.53\%$** |
| P95 MSPT (ms) | $3.633 \pm 0.839 \text{ ms}$ | **$2.900 \pm 0.100 \text{ ms}$** | **$-0.733 \text{ ms}$** | **$-20.18\%$** |
| `Brain.tick` Calls | $7,960 \pm 0$ | **$2,056 \pm 113$** | **$-5,904$** | **$-74.17\%$** |
| Brain CPU Time (ms) | $254.97 \pm 11.85 \text{ ms}$ | **$199.73 \pm 3.12 \text{ ms}$** | **$-55.24 \text{ ms}$** | **$-21.67\%$** |
| **Scenario 4: Control Group 160 Animals (0 Villagers)** | | | | |
| Median MSPT (ms) | $1.833 \pm 0.115 \text{ ms}$ | $1.900 \pm 0.000 \text{ ms}$ *(zero-variance quantization artifact)* | $+0.067 \text{ ms}$ | Within noise ($p > 0.40$) |
| P95 MSPT (ms) | $2.233 \pm 0.208 \text{ ms}$ | $2.333 \pm 0.115 \text{ ms}$ | $+0.100 \text{ ms}$ | Within noise ($p > 0.45$) |
| Total Entity AI Time (ms)| $187.27 \pm 2.74 \text{ ms}$ | $186.67 \pm 1.14 \text{ ms}$ | $-0.60 \text{ ms}$ | $-0.32\%$ (Equivalent) |

> **Statistical Note (`N=3`, `df=2`):** All Phase 7.9.6 comparisons are based on `N=3` replicates per configuration (`df=2`). For ON runs in Scenarios 1, 3, and 4, Spark MSPT quantization at 0.1 ms resolution produced a zero-variance quantization artifact (e.g., `1.100 ± 0.000 ms`, `1.200 ± 0.000 ms`, `1.900 ± 0.000 ms`), which collapses Welch's degrees of freedom to `df=2`. Parametric p-values on quantized MSPT should be treated cautiously; direct nanosecond `KtfProfiler` CPU timings (which have continuous resolution and nonzero variance) provide the primary evidence of speedup.

---

## 2. Acceptance Criteria Verification

- **Criterion 1 (At least 30% reduction in Brain calls in target scenario):**
  - Actual result: **$-74.67\%$ of calls eliminated** (more than 2x the target threshold).
- **Criterion 2 (At least 20% reduction in direct Brain CPU time):**
  - Actual result: **$-24.93\%$ in stalls and $-31.11\%$ in the mixed enclosure**.
- **Criterion 3 (Reduction in total AI time in mixed enclosure):**
  - Actual result: **$-23.56\%$ total AI time** (saving $143.2 \text{ ms}$ per 200 ticks).
- **Criterion 4 (Zero regressions in control group):**
  - Actual result: total animal AI time was $187.27 \text{ ms}$ in OFF and $186.67 \text{ ms}$ in ON. Overhead is zero.
