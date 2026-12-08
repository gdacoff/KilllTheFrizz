# Phase 7.10.1 — Post-7.9 Performance Baseline Profile

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Baseline State:** `phase-7-core-sleepingentities` (eb2408b) + hardened `VillagerBrainThrottler`  
**Configuration:** SAFE preset (SleepingEntities active, VillagerBrainThrottler active, stall=4, bed=10)  
**Profiling Window:** 150 recorded game ticks per workload after a 10.0 s JVM HotSpot C2 warmup  

---

## 1. Executive Summary

Phase 7.10.1 captured a comprehensive new baseline performance profile across 6 distinct entity simulation workloads to identify remaining computational bottlenecks following the stabilization and hardening of `VillagerBrainThrottler` in Phase 7.9.

### Key Baseline Findings:
1. **Villager Brain Throttling Performs as Designed:** In trading halls and structured villages, stationary villagers consume only $\approx 187\text{ ms}$ over 150 ticks (down from $>500\text{ ms}$ unthrottled), and `pushEntities` cost is minimal ($2.1–4.7\text{ ms}$) due to spatial isolation inside booths.
2. **Dense Pen Bottleneck: `pushEntities()` Dominates AI:** In dense livestock pens (250 cows in a 5x5 pen), `pushEntities()` consumes **97.7 ms** over 150 ticks, whereas `serverAiStep` consumes only **41.9 ms**. Collision broadphase and pushing consume **$2.33\times$ more CPU time than all AI navigation and goals combined**.
3. **Mixed Roaming Village Workload:** In mixed roaming environments (Workload 2), villager Brain execution (424.2 ms) and passive animal navigation (46.9 ms pushEntities + 36 ms AI) together raise MSPT to a median of 6.5 ms (9.7 ms P95).

---

## 2. Baseline Profile Summary Across Workloads

| Workload ID | Description & Topology | Median MSPT | P95 MSPT | Max MSPT | serverAiStep Total | pushEntities Total | Brain.tick Total |
|---|---|---|---|---|---|---|---|
| **WL1_Dense_250_Cows** | 250 cows in a 5x5 pen | **3.10 ms** | 4.70 ms | 16.60 ms | 41.9 ms | **97.7 ms** | 0.0 ms |
| **WL2_Mixed_200** | 40 villagers + 160 passive animals | **6.50 ms** | 9.70 ms | 13.60 ms | 460.1 ms | 46.9 ms | **424.2 ms** |
| **WL3_Roaming_100_Cows** | 100 cows distributed over a 30x30 area | **2.20 ms** | 2.90 ms | 16.70 ms | 16.8 ms | 17.8 ms | 0.0 ms |
| **WL4_Trading_Hall_40** | 40 stationary villagers in booths | **2.70 ms** | 4.60 ms | 9.40 ms | 196.1 ms | 4.7 ms | **187.5 ms** |
| **WL5_Village_Workload_40** | 40 villagers + lecterns | **2.90 ms** | 6.70 ms | 16.10 ms | 393.4 ms | 2.1 ms | **383.6 ms** |
| **WL6_Collision_Heavy_100** | 100 sheep in a 3x3 pen | **1.30 ms** | 1.60 ms | 7.90 ms | 17.4 ms | 17.3 ms | 0.0 ms |

---

## 3. Detailed Workload Characterization

### Workload 1: 250 Cows in a Dense 5x5 Pen
- **Total Entities:** 250 cows.
- **Per-Tick Cost Breakdown:**
  - `pushEntities()`: **97.7 ms** (2,623 ns avg/call across 37,241 calls).
  - `serverAiStep()`: **41.9 ms** (1,123 ns avg/call).
  - `IdleChecker` evaluations: **37,241 calls**, 2.1 ms total.
- **Diagnosis:** Every tick, all 250 cows execute `Level.getEntities(this, this.getBoundingBox(), EntitySelector.pushableBy(this))`. This generates $250 \times 250 = 62,500$ candidate entity evaluations per tick, creating heavy allocation churn (`new ArrayList`) and redundant pairwise impulse recalculations.

### Workload 2: Mixed Population (40 Villagers + 160 Animals)
- **Total Entities:** 200 mobs.
- **Per-Tick Cost Breakdown:**
  - `Brain.tick()` (villagers): **424.2 ms** (1,704 calls, 248,923 ns avg).
  - `pushEntities()`: **46.9 ms** (27,752 calls).
  - `serverAiStep()`: **35.9 ms** (animals only).
- **Diagnosis:** Roaming villagers perform active pathfinding, schedule checks, and sensor updates. Animal collisions add another 46.9 ms.

### Workloads 4 & 5: Villager Trading Hall & Village
- `pushEntities()` is near zero ($2.1–4.7\text{ ms}$) because villagers are stationary in individual stalls.
- Brain throttling reduces call counts from 5,960 to 1,490–1,515 (a 75% reduction).
- Residual villager Brain time accounts for $\approx 187–383\text{ ms}$ of total AI load.
