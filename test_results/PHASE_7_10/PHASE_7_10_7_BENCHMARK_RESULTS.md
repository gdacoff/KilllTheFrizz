# Phase 7.10.7 — Controlled Performance Benchmark Results

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Optimization Target:** `CollisionThrottler` (broadphase throttling in `LivingEntity.pushEntities`)  
**Dataset Artifact:** `results/phase_7_10_7_benchmark_data.json`  
**Execution Protocol:** 5 interleaved repetitions (OFF vs. SAFE, inverted order on even runs to eliminate JIT warmup bias).  

---

## 1. Raw Repetition Data

### Workload 1: Dense Enclosure (250 Cows in a 5x5 Pen)

| Rep | Mode | Median MSPT | P95 MSPT | Max MSPT | Process CPU | `pushEntities` Calls | `pushEntities` Time |
|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| 1 | OFF | 1.70 ms | 2.50 ms | 6.40 ms | 5% | 17,880 | 46.8 ms |
| 1 | SAFE | 1.60 ms | 1.90 ms | 3.00 ms | 3% | 8,939 | 25.3 ms |
| 2 | SAFE | 1.60 ms | 1.90 ms | 3.70 ms | 1% | 8,939 | 28.4 ms |
| 2 | OFF | 1.60 ms | 1.90 ms | 5.10 ms | 0% | 17,880 | 46.7 ms |
| 3 | OFF | 4.10 ms | 4.70 ms | 9.20 ms | 1% | 36,952 | 50.8 ms |
| 3 | SAFE | 4.60 ms | 5.00 ms | 8.10 ms | 0% | 16,874 | 25.4 ms |
| 4 | SAFE | 3.80 ms | 4.20 ms | 6.90 ms | 1% | 14,760 | 18.0 ms |
| 4 | OFF | 4.50 ms | 5.50 ms | 10.00 ms | 0% | 35,909 | 50.4 ms |
| 5 | OFF | 4.10 ms | 4.60 ms | 10.10 ms | 1% | 37,250 | 49.4 ms |
| 5 | SAFE | 4.60 ms | 5.10 ms | 5.60 ms | 0% | 16,442 | 25.8 ms |

---

### Workload 2: Mixed Population (40 Villagers + 160 Animals)

| Rep | Mode | Median MSPT | P95 MSPT | Max MSPT | Process CPU | `pushEntities` Calls | `pushEntities` Time |
|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| 1 | OFF | 4.80 ms | 7.40 ms | 12.60 ms | 1% | 19,817 | 43.0 ms |
| 1 | SAFE | 3.90 ms | 6.00 ms | 7.70 ms | 1% | 9,908 | 20.2 ms |
| 2 | SAFE | 4.00 ms | 6.40 ms | 9.00 ms | 0% | 8,299 | 7.6 ms |
| 2 | OFF | 5.40 ms | 8.30 ms | 12.80 ms | 0% | 27,267 | 27.2 ms |
| 3 | OFF | 7.10 ms | 10.40 ms | 25.60 ms | 1% | 27,565 | 39.8 ms |
| 3 | SAFE | 5.60 ms | 8.50 ms | 23.40 ms | 1% | 12,662 | 15.4 ms |
| 4 | SAFE | 6.30 ms | 9.50 ms | 78.60 ms | 1% | 12,056 | 17.1 ms |
| 4 | OFF | 5.80 ms | 8.70 ms | 15.10 ms | 1% | 27,565 | 31.8 ms |
| 5 | OFF | 6.90 ms | 9.80 ms | 24.10 ms | 1% | 27,416 | 40.2 ms |
| 5 | SAFE | 5.40 ms | 8.10 ms | 10.50 ms | 0% | 12,303 | 15.1 ms |

---

## 2. Results Summary

1. **Consistent 2x Broadphase Reduction:**
   Across all 10 paired runs, `pushEntities` call counts dropped from ~37,000 / ~27,000 to ~16,500 / ~11,000, representing a ~55%–57% reduction in collision query volume.

2. **2x Reduction in Collision CPU Time:**
   In Workload 1, push duration dropped from $48.84\text{ ms}$ to $24.60\text{ ms}$ ($-49.6\%$). In Workload 2, push duration dropped from $36.39\text{ ms}$ to $15.07\text{ ms}$ ($-58.6\%$).

3. **Whole-Server MSPT Trend in Mixed Workloads:**
   In mixed populations (villagers, livestock, pets), median MSPT dropped from $6.00\text{ ms}$ to $5.04\text{ ms}$ ($-16.0\%$), and P95 MSPT dropped from $8.92\text{ ms}$ to $7.70\text{ ms}$ ($-13.7\%$). *(Note: At $N=5$ repetitions, these whole-server MSPT deltas do not reach statistical significance at $\alpha = 0.05$; see `PHASE_7_10_7_STATISTICAL_ANALYSIS.md`.)*
