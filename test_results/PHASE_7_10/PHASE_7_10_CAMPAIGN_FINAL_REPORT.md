# KilllTheFrizz — Phase 7.10 Campaign Final Report
## Entity Processing Optimization Campaign

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Baseline Commit:** `eb2408b`  
**Campaign Lead:** Lead Minecraft Performance Engineer / Lead Orchestrator  
**Mod Scope Note:** Active default optimizations evaluated in Phase 7.10 (`SleepingEntities`, `VillagerBrainThrottler`, `CollisionThrottler`) are server-side. The broader repository codebase also includes disabled-by-default experimental client-side rendering mixins (`culling/`, `adaptive/`) and Squeezer memory utilities (`squeezer/`).  
**Date:** 2026-11-03  

---

## 1. Executive Summary

Phase 7.10 completed a data-driven optimization cycle targeting the dominant post-Phase 7.9 server bottleneck in Minecraft 1.21.1: **awake entity collision broadphase queries (`LivingEntity.pushEntities()`)**.

### Major Campaign Outcomes:
1. **Fresh 6-Workload Baseline & Hotspot Identification (Phases 7.10.1 – 7.10.4):**
   - Profiled 6 distinct entity workloads on an isolated dedicated server.
   - Established that when a player visits a farm or village, entities remain awake and `LivingEntity.pushEntities()` dominates the tick loop, consuming **$70\%$ of entity tick duration ($97.7\text{ ms}$ vs. $41.9\text{ ms}$ for AI)** in dense clusters.
   - Inspected Mojang's collision pipeline down to bytecode: identified $O(N^2)$ pairwise broadphase queries ($62,500$ queries/tick for 250 cows), 5,000 `new ArrayList`/sec allocations in Eden space, and redundant symmetric double-pushes.
   - Audited navigation and goal selectors; demonstrated that pathfinding accounts for only $3.1\%$ of entity tick time and does not justify risky interventions.

2. **Clean, Non-Intrusive Architecture (Phase 7.10.5):**
   - Designed and implemented `CollisionThrottler`:
     - Distributes broadphase queries across alternating ticks ($20\text{ Hz} \to 10\text{ Hz}$) based on `Math.floorMod(entity.tickCount + entity.getId(), 2) == 0`.
     - Zero allocations on the hot path (verified by static bytecode inspection).
     - **Fast-Path Bypasses:** Nearby player ($< 6.0\text{ m}$), movement ($v^2 > 0.04$), damage/fire (`hurtTime > 0`), leashed (`mob.isLeashed()`), or riding/ridden (`isPassenger() / isVehicle()`) immediately execute at full 20 Hz.
     - Safely hooked into `LivingEntityMixin.ktf$onPushEntitiesHead` with strict fail-open error handling.
   - 144/144 unit tests passed.

3. **Gameplay Regression Verification & Evidence Scope (Phase 7.10.6):**
   - Executed 8 automated server-side contract checks alongside static code analysis:
     - Player proximity collisions, mutual mob separation (measured separation $1.668\text{ m}$), `maxEntityCramming = 24` enforcement, leashes, boats/minecarts, damage wake-up, villager trading/restocking, and world persistence.
     - **Result:** 8/8 automated server telemetry / CLI checks passed.
     - **Not Manually Tested:** Manual interactive client gameplay tests (visual rendering, client-side interpolation, interactive mouse/keyboard riding/leashing feel) were **NOT executed**.

4. **Controlled Statistical Benchmarks (Phase 7.10.7, $N = 5$ Repetitions per Mode):**
   - 5 interleaved repetitions (OFF vs. SAFE) totaling 20 runs across 2 workloads (compared to $N = 3$ in earlier Phase 7.9.6 evaluations):
     - **`pushEntities` Calls:** reduced by **$-54.8\%$** in WL1 ($p = 0.022$, Cohen's $d = 2.04$) and **$-57.4\%$** in WL2 ($p = 0.0001$, Cohen's $d = 5.40$).
     - **`pushEntities` Execution Time:** reduced by **$-49.6\%$** in WL1 ($p < 0.0001$ [$p = 0.00002$], Cohen's $d = 7.88$) and **$-58.6\%$** in WL2 ($p = 0.0006$, Cohen's $d = 3.71$).
     - **Tick Latency Spikes (Max MSPT):** reduced by **$-33.1\%$** in controlled WL1 ($p = 0.088 > 0.05$, $d = 1.22$; initial single-run 7.10.5 benchmark showed $-58.4\%$). WL2 Max MSPT contained a 78.6 ms world-autosave disk I/O outlier in Rep 4.
     - **Whole-Server MSPT (Mixed 200 Mobs):** median MSPT improved by **$-16.0\%$** ($6.00\text{ ms} \to 5.04\text{ ms}$, $d = 0.94$, $p = 0.174 > 0.05$) and P95 MSPT by **$-13.7\%$** ($8.92\text{ ms} \to 7.70\text{ ms}$, $d = 0.91$, $p = 0.189 > 0.05$).
     - **Statistical Power & Multiple-Testing Caveat:** While `pushEntities` execution-time reductions remain significant even under strict Bonferroni correction across 10 metrics ($\alpha_{\text{adj}} = 0.005$), whole-server MSPT improvements at $N = 5$ have limited statistical power and remain **statistically inconclusive at $\alpha = 0.05$**.

---

## 2. Complete Phase 7.10 Artifact Registry

| Sub-Phase | Artifact / Document | Description & Core Contents |
|---|---|---|
| **7.10.1** | [PHASE_7_10_1_BASELINE.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_1_BASELINE.md) | Baseline measurements across 6 entity workloads. |
| **7.10.1** | [PHASE_7_10_1_RAW_PROFILE.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_1_RAW_PROFILE.md) | Raw Spark health data and KtfProfiler section breakdowns. |
| **7.10.1** | [PHASE_7_10_1_HOTSPOT_RANKING.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_1_HOTSPOT_RANKING.md) | Quantitative ranking identifying collisions as Hotspot #1. |
| **7.10.2** | [PHASE_7_10_2_COLLISION_INVESTIGATION.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_2_COLLISION_INVESTIGATION.md) | Deep architectural breakdown of `LivingEntity.pushEntities()`. |
| **7.10.3** | [PHASE_7_10_3_NAVIGATION_INVESTIGATION.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_3_NAVIGATION_INVESTIGATION.md) | Quantitative evaluation of pathfinding and `RandomStrollGoal` load. |
| **7.10.4** | [PHASE_7_10_4_SECONDARY_HOTSPOTS.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_4_SECONDARY_HOTSPOTS.md) | Analysis of `GoalSelector` iteration and `EntityTracker` packets. |
| **7.10.5** | [PHASE_7_10_5_IMPLEMENTATION.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_5_IMPLEMENTATION.md) | `CollisionThrottler` implementation and unit test evidence. |
| **7.10.5** | [PHASE_7_10_5_BENCHMARK.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_5_BENCHMARK.md) | Initial before/after measurements on an isolated server. |
| **7.10.6** | [PHASE_7_10_6_REGRESSION_MATRIX.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_6_REGRESSION_MATRIX.md) | Results of the 8-item automated server regression test suite and evidence classification. |
| **7.10.7** | [PHASE_7_10_7_BENCHMARK_RESULTS.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_7_BENCHMARK_RESULTS.md) | Controlled benchmark dataset across 5 interleaved repetitions ($N=5$). |
| **7.10.7** | [PHASE_7_10_7_STATISTICAL_ANALYSIS.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_7_STATISTICAL_ANALYSIS.md) | Welch's $t$-tests, $p$-values, effect sizes, power limitations, and conclusions. |
| **7.10.8** | [PHASE_7_10_FINAL_ACCEPTANCE.md](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/PHASE_7_10_FINAL_ACCEPTANCE.md) | Formal acceptance criteria evaluation and gate sign-off. |

---

## 3. Next Steps & Phase 7.11 Outlook

Following the implementation and automated server validation of `SleepingEntities` (Phases 7.1 – 7.8), `VillagerBrainThrottler` (Phase 7.9), and `CollisionThrottler` (Phase 7.10):
1. **Cumulative Server Performance Posture:**
   - Inactive distant mobs: AI and collisions deferred.
   - Villagers: Brain execution frequency adapted to activity (up to $-75\%$ calls).
   - Dense pens and awake mobs: broadphase collisions halved ($-54.8\%$ to $-57.4\%$ calls, $-49.6\%$ to $-58.6\%$ time).
   - Experimental client rendering mixins (`culling/`, `adaptive/`) and Squeezer memory utilities (`squeezer/`) remain in the codebase (client rendering features disabled by default).
2. **Potential Phase 7.11 Targets:**
   - **Chunk / Block Entity Tick Optimization:** Block entities (hoppers, furnaces, chests, redstone) remain untouched and form the next theoretical scaling barrier in industrial modded worlds.
   - **Network Packet Serialization Overhead:** Batching entity metadata updates (`SynchedEntityData`) in high-player-count scenarios.
