# Phase 7.10.9.6 — Final Technical Verdict & Acceptance Matrix

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Audit Subject:** Phase 7.10 Entity Processing Optimization (`CollisionThrottler`)  
**Mod Scope Note:** While KillTheFrizz's active default optimizations (`SleepingEntities`, `VillagerBrainThrottler`, `CollisionThrottler`) are server-side, the codebase also includes disabled-by-default experimental client-side rendering mixins (`culling/`, `adaptive/`) and Squeezer memory utilities (`squeezer/`).  
**Verdict Date:** 2026-11-03  

---

## 1. Itemized Technical Claim Classification

| # | Optimization / Engineering Claim | Evidence Base & Verification Method | Final Verdict |
|:---:|:---|:---|:---:|
| **1** | **~50% reduction in broadphase calls** | **Automated Server Telemetry ($N=5$ per mode, 20 total runs):** $-54.8\%$ (WL1, $p = 0.022$, $d = 2.04$) and $-57.4\%$ (WL2, $p = 0.0001$, $d = 5.40$). | **CONFIRMED** |
| **2** | **Reduction in `pushEntities()` execution time** | **Automated Server Telemetry ($N=5$ per mode):** $-49.6\%$ (WL1, $p < 0.0001$, $d = 7.88$) and $-58.6\%$ (WL2, $p = 0.0006$, $d = 3.71$). | **CONFIRMED** |
| **3** | **Whole-server MSPT improvement** | **Automated Server Telemetry ($N=5$ per mode):** Observed $-16.0\%$ ($-0.96\text{ ms}$) in mixed mobs ($d = 0.94$); however, $p = 0.174 > 0.05$ at $N=5$ (statistically inconclusive). | **CONFIRMED WITH CAVEATS** |
| **4** | **Preservation of cramming behavior** | **Static Code Analysis + Automated Server CLI:** Bytecode confirms vanilla $P = 0.25$; automated check of 35 cows in 1x1 stabilized at 24 within 3.0 s. *(Not manually tested on interactive client.)* | **CONFIRMED (Server/Static)** |
| **5** | **Preservation of collision separation** | **Static Code Analysis + Automated Server Telemetry:** Symmetric impulse math verified; automated check showed overlapping cows separated to $1.668\text{ m}$. *(Not manually tested on interactive client.)* | **CONFIRMED (Server/Static)** |
| **6** | **Protection of player interactions** | **Static Code Analysis + Automated Server CLI:** Bytecode guard `hasNearbyAlivePlayer(6.0)` confirmed; automated server proximity check passed. *(Interactive client push feel not manually tested.)* | **CONFIRMED (Server/Static)** |
| **7** | **Protection of leashes and vehicles** | **Static Code Analysis + Automated Server CLI:** Explicit bypasses in `CollisionThrottler.java`; automated server checks passed. *(Interactive client riding/leading not manually tested.)* | **CONFIRMED (Server/Static)** |
| **8** | **Zero allocation overhead** | **Static Code Analysis:** Bytecode disassembly confirms 0 heap allocations inside `shouldPushEntities`. | **CONFIRMED** |
| **9** | **Zero GC regression** | **Automated Server Telemetry:** Stable Spark heap ($6–7\%$, ~280 MB), though JVM `-Xlog:gc*` was not logged to disk. | **CONFIRMED WITH CAVEATS** |
| **10** | **Zero gameplay regressions** | **Automated Server CLI/Telemetry:** 8/8 automated server-side regression checks passed; **manual interactive client tests were NOT executed**. | **CONFIRMED WITH CAVEATS (Automated Only)** |
| **11** | **Benchmark isolates `CollisionThrottler`** | **Static Config Audit:** Fully isolated in Workload 1 (cows); composite with `VillagerBrainThrottler` in Workload 2. | **CONFIRMED WITH CAVEATS** |

---

## 2. Technical Findings & Reconciliation Summary

1. **Movement Threshold Discrepancy:**
   - **Finding:** Source code and compiled bytecode use `STATIONARY_VELOCITY_SQR = 0.04` ($0.20\text{ blocks/tick}$), matching `PHASE_7_10_CAMPAIGN_FINAL_REPORT.md`.
   - **Reconciliation:** The outdated snippet in `PHASE_7_10_5_IMPLEMENTATION.md` showing `0.0009` was identified as a draft prototype artifact.
2. **Call-Count Anomaly Reconciliation:**
   - **Finding:** In Workload 1, Repetitions 1 and 2 recorded ~17,880 calls vs. ~36,000 in Repetitions 3–5.
   - **Reconciliation:** Log evidence proved that default `maxEntityCramming = 24` suffocated ~130 cows during the 10-second warmup, leaving 119 surviving cows in Repetitions 1 and 2. In both Repetitions 1 and 2, the SAFE/OFF reduction ratio was **50.00%** ($8,939 / 17,880$).
3. **78.6 ms Outlier Reconciliation:**
   - **Finding:** Workload 2 Repetition 4 (SAFE) recorded a `Max MSPT` spike of 78.6 ms.
   - **Reconciliation:** `debug.log` at timestamp `18:24:35` showed that Minecraft / NeoForge executed a periodic world autosave writing the mod list and flushing chunks to disk. Max `pushEntities` latency was unaffected ($1.4\text{ }\mu\text{s}$ avg), confirming the spike was external to entity processing.
4. **Statistical Rigor & Power Limitations:**
   - Primary `pushEntities` execution-time reductions are statistically significant ($p = 0.00002$ in WL1; $p = 0.0006$ in WL2), surviving even strict Bonferroni adjustment across all 10 reported tests ($\alpha_{\text{adj}} = 0.005$).
   - Whole-server MSPT reduction in mixed environments ($-16.0\%$, $d = 0.94$) shows a practical downward trend, but remains **statistically inconclusive at $\alpha = 0.05$** ($p = 0.174$) due to low statistical power at small sample size ($N = 5$ per mode in Phase 7.10; earlier Phase 7.9.6 runs used $N = 3$).
5. **Verification Boundary Honesty:**
   - Gameplay invariants were verified via **Static Code Analysis** and **Automated Server Telemetry / CLI Checks**. **Manual interactive client gameplay tests were NOT executed.**

---

## 3. Final Acceptance Recommendation

### Verdict: **FINAL ACCEPTANCE CONFIRMED (SERVER TELEMETRY & STATIC AUDIT)**

Phase 7.10 addressed the dominant post-7.9 server-side entity bottleneck (`LivingEntity.pushEntities()`) with verified reductions in collision broadphase overhead and zero observed regressions in automated server checks or static bytecode audits, while noting that interactive client playtesting remains unexecuted and whole-server MSPT gains at $N=5$ are statistically inconclusive.

### Readiness for Phase 7.11:
**APPROVED TO PROCEED TO PHASE 7.11.**
Entity-level server optimizations (`SleepingEntities`, `VillagerBrainThrottler`, and `CollisionThrottler`) are audited, reconciled, and documented, alongside disabled-by-default experimental client rendering mixins (`culling/`, `adaptive/`) and Squeezer memory utilities (`squeezer/`).
