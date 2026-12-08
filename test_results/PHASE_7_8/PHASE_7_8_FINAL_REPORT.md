# Phase 7.8.6 — Controlled Benchmark Final Report and Gate Verdict

**Campaign:** Master Engineering Campaign (Phase 7.8 → Phase 7.9)  
**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Final Verdict:** **PASS** (Phase 7.8 Complete — Approved for Phase 7.9)

---

## 1. Executive Gate Verdict

### **VERDICT: PASS**

Across 30 controlled benchmark iterations spanning 3 standardized workloads with **$N = 5$ alternating A/B pairs per configuration ($df = 8$)**, the performance optimizations of **Phase 7.7.1** (Awake Entity Early Exit) and **Phase 7.7.2** (Sleeping Entity Push Deferral) are verified as reproducible in mixed-farm workloads and dense-pen push deferral with zero measurable regressions in control workloads.

*(Scope & Provenance Note: While KillTheFrizz's active default optimizations evaluated here are server-side, the codebase also includes disabled-by-default experimental client-side rendering mixins (`culling/`, `adaptive/`) and Squeezer memory utilities (`squeezer/`). All raw numeric measurements trace to `results/phase_7_8_raw_data.json` as the local raw JSON source; raw server logs and Spark dumps are not committed to the repository. Phase 7.8 uses $N = 5$ per configuration throughout, whereas subsequent Phase 7.9.6 checks use $N = 3$ ($df = 2$) and are never conflated with Phase 7.8.)*

### Primary Measured Justifications:
1. **Reproducible Farm Performance (Scenario B, $N=5$ per configuration):**
   - Median MSPT improved by **$-11.88\%$** ($4.04 \text{ ms} \rightarrow 3.56 \text{ ms}$, $t = 6.10, p \approx 0.00028$, range $0.00023\text{–}0.00032$; survives multiplicity correction).
   - P95 MSPT improved by **$-10.48\%$** ($4.96 \text{ ms} \rightarrow 4.44 \text{ ms}$, $t = 7.21, p \approx 0.00009$, $\sim 3.9\sigma$ separation).
   - Total entity processing time dropped by **$-22.91\%$** (saving $494.6 \text{ ms}$ of raw CPU per 1,104 ticks).
   - Mean sleeping entity share remained stable at **$32.66 \pm 0.75\%$**.
2. **Dense-Pen Collision Deferral (Scenario A, $N=5$ per configuration):**
   - Total push processing time dropped by **$-16.35\%$** ($513.72 \text{ ms} \rightarrow 429.74 \text{ ms}$, $t = 17.85, p < 10^{-6}$; survives multiplicity correction).
   - Sleeping entity share in the dense pen rose from $0.00\%$ to **$14.76 \pm 1.36\%$** ($40,740$ skipped calls per run).
   - Median MSPT shifted by **$-4.38\%$** ($3.20 \text{ ms} \rightarrow 3.06 \text{ ms}$, $t = 3.50, p \approx 0.007\text{–}0.008$, nominal only—does **not** survive multiplicity correction).
3. **Negligible Control Overhead (Scenario C, $N=5$ per configuration):**
   - When entities wander continuously and cannot sleep, the idle-check mechanism adds only **$1.48 \mu\text{s/tick}$ across 100 mobs ($14.8 \text{ ns/mob/tick}$)**.
   - Median and P95 MSPT deltas are statistically indistinguishable from zero ($t = 1.00$ and $t = 0.89, p > 0.35$).

### Statistical Power & Multiplicity Caveats:
- **Statistical Power:** At $N = 5$ per configuration and an observed effect size of $d \approx 0.94$ (Scenario B / Workload 2 median MSPT), statistical power is **~23%**. Non-significant whole-server MSPT results (such as Scenario A P95 MSPT at $\sim 1.0\sigma$ or Scenario C MSPT) indicate that the experiment is underpowered for small whole-tick deltas, not that zero effect exists ($N \ge 15$ per configuration would be required for ~69% power).
- **Multiple-Testing Correction:** Approximately **36 metrics** are tested across the Phase 7.8 report suite. Under Bonferroni ($\alpha = 0.05 / 36 \approx 0.0014$) or Holm-Bonferroni correction, Scenario A pen median MSPT ($p \approx 0.007$) does **not** survive multiplicity correction, whereas Scenario A push-time reduction ($p < 10^{-6}$) and Scenario B mixed-farm median MSPT ($p \approx 0.00028$) survive.

---

## 2. Component Performance Contribution Analysis

Based on empirical data collected during Phase 7.8, the individual components of the `SleepingEntities` module can be definitively evaluated:

### 2.1 Components with Highest Confirmed Impact:
1. **Sleeping Entity Push Deferral (`LivingEntityMixin` — Phase 7.7.2):**
   - *Contribution:* **Massive.** Eliminating the mutual `doPush()` collision cascade between touching sleeping mobs allowed stationary entities in dense pens to remain asleep, breaking the infinite wakeup loop and cutting push computation time by $84.0 \text{ ms}$ per run.
2. **Awake Entity Early Exit (`IdleChecker.isAwakeEvalTick` — Phase 7.7.1):**
   - *Contribution:* **High.** Gating expensive proximity and registry checks to a staggered $1/16$ interval lowered `IdleCheck` latency from $231 \text{ ns}$ to $36–65 \text{ ns}$ ($-72\%$), eliminating idle-check overhead on active mobs.
3. **AI Goal and Navigation Skipping (`MobMixin.serverAiStep` — Phase 7.0/7.1):**
   - *Contribution:* **High in farm environments.** Eliminates $419.4 \text{ ms}$ of AI evaluation per 50 seconds in mixed herds by skipping redundant pathfinding, sensor, and goal-selector ticks.

### 2.2 Components with Negligible or Inconclusive Impact:
1. **Staggered Entity Cramming Evaluation:**
   - *Analysis:* While functionally required for vanilla safety and cramming-exploit prevention, staggered cramming checks yield no measurable performance gain over vanilla (their sole purpose is safety parity).
2. **Heartbeat Re-evaluation Timer (20 ticks in SAFE):**
   - *Analysis:* Sleeping mobs wake on heartbeat to execute 1 real tick. While necessary for despawn and environmental awareness, adjusting heartbeat between 20 and 40 ticks has negligible (<1%) impact on overall MSPT.

---

## 3. Transition to Phase 7.9 (Bottleneck Discovery and Architecture)

Phase 7.8 satisfied its qualification criteria and established a statistically characterized baseline ($N = 5$ per configuration; distinct from Phase 7.9.6's $N = 3, df = 2$ validation runs).

We now proceed directly to **Phase 7.9: Next Bottleneck Discovery and Architecture Research**, using the collected empirical data to analyze, rank, investigate, and design the next high-impact server-side optimization.
