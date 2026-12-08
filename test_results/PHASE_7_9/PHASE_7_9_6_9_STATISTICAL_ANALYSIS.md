# Phase 7.9.6.9 — Controlled Benchmark Statistical Analysis

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** COMPLETED (Deliverable Subphase 7.9.6.9 Stats)

---

## 1. Statistical Testing Methodology & Sample-Size Caveats

To evaluate the statistical significance of observed differences, a two-sample unpaired Welch's $t$-test (unequal variances $t$-test) with significance level $\alpha = 0.05$ was applied across **`N=3` replicates per configuration (`df=2` per group)** for the Phase 7.9.6 campaign.

### Important Caveat: Zero-Variance Quantization Artifact & Small `N`
- Each configuration in Phase 7.9.6 has only `N=3` independent replicates (`df=2`).
- Spark reports median MSPT rounded to `0.1 ms` resolution. On the ON runs in Scenario 1 (and Scenarios 3 and 4), all 3 replicates quantized to the exact same value (`1.100 ± 0.000 ms` in Scenario 1).
- When one sample has zero variance ($\text{SD} = 0.000$), Welch's Satterthwaite degrees-of-freedom formula collapses strictly to $df = N_{\text{OFF}} - 1 = 2$.
- Consequently, parametric p-values derived from quantized MSPT under `N=3` (`df=2`) must be **treated cautiously**; the primary, non-quantized statistical evidence comes from the continuous nanosecond-resolution `KtfProfiler` CPU timings (`Brain.tick` and total `serverAiStep` CPU time), where both groups exhibit natural continuous variance.

---

## 2. Statistical Test Results (`N=3` per configuration)

### 2.1 Scenario 1: Stationary Villagers in Stalls
- **Median MSPT (quantized, treat p-value cautiously):**
  - OFF (`N=3`): $1.533 \pm 0.153 \text{ ms}$
  - ON (`N=3`): $1.100 \pm 0.000 \text{ ms}$ *(zero-variance quantization artifact collapses Welch's `df` to 2)*
  - $t = 4.91$, $df = 2$, $p = 0.03901$ ($p < 0.05$).
  - **Conclusion:** Nominally significant at $\alpha = 0.05$, though treated cautiously due to `N=3` and zero-variance 0.1 ms quantization in the ON sample.
- **Villager Brain CPU Time (continuous nanosecond instrumentation):**
  - OFF (`N=3`): $281.17 \pm 6.00 \text{ ms}$
  - ON (`N=3`): $211.07 \pm 5.46 \text{ ms}$
  - $t = 14.94$, $p = 0.00012$ ($p < 0.001$).
  - **Conclusion:** Strong, consistent reduction in continuous CPU time ($-70.10 \text{ ms}$ per 200 ticks), corroborated by deterministic call-count reduction.
- **`Brain.tick` Call Count:**
  - Reduced from $7,960$ to $2,016$ ($-74.67\%$). Deterministic mathematical effect of 1-in-4 tick gating.

### 2.2 Scenario 2: Mixed Population of 200 Entities (Mixed Farm)
- **Total Entity AI CPU Time (continuous nanosecond instrumentation):**
  - OFF (`N=3`): $607.87 \pm 22.12 \text{ ms}$
  - ON (`N=3`): $464.63 \pm 14.28 \text{ ms}$
  - $t = 9.44$, $p = 0.00144$ ($p < 0.01$).
  - **Conclusion:** Even with `N=3`, the optimization demonstrates a large, consistent reduction of $143.2 \text{ ms}$ per 10 seconds in mixed survival farms.

### 2.3 Scenario 4: Control Group (0 Villagers)
- **Median MSPT (quantized):**
  - OFF (`N=3`): $1.833 \pm 0.115 \text{ ms}$ vs ON (`N=3`): $1.900 \pm 0.000 \text{ ms}$ *(zero-variance quantization artifact, Welch's `df=2`)*
  - $t = 1.00$, $df = 2$, $p = 0.4226$ ($p \gg 0.05$).
  - **Conclusion:** Null hypothesis ($H_0$) retained. Differences between OFF and ON are indistinguishable from noise. Instrumentation and optimization introduce no measurable side-effect overhead on passive mobs (continuous animal AI CPU time: $187.27 \text{ ms}$ OFF vs $186.67 \text{ ms}$ ON).

---

## 3. Final Conclusion

With `N=3` replicates per configuration (`df=2`) and while treating quantized MSPT parametric p-values cautiously due to the zero-variance quantization artifact (`1.100 ± 0.000 ms` on ON runs), the continuous nanosecond CPU instrumentation and deterministic call-count reductions confirm that **Adaptive Villager Brain Throttling delivers a reproducible reduction in server CPU load** ($-74.7\%$ `Brain.tick` calls, $-24.9\%$ villager Brain CPU time in stalls, and $-23.6\%$ total entity AI time on mixed farms) with zero observed gameplay regressions.
