# Phase 7.9.7.5 — Controlled Benchmark Raw Results

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Source Data:** `results/phase_7_9_7_benchmark_data.json`  
**Execution:** 3 alternating replicates per scenario (30 total runs) across 5 scenarios

---

## 1. Raw Replicate Data Tables

### Scenario 1: 40 Stationary Villagers in Stalls (`Scenario_1_Stall_40`)
| Rep. | Configuration | Median MSPT (ms) | P95 MSPT (ms) | Max MSPT (ms) | CPU (%) | `Brain.tick` Calls | Total Brain Time (ms) | Mean Brain Time (ns) |
|---|---|---|---|---|---|---|---|---|
| 1 | OFF | 2.40 | 4.10 | 18.00 | 0.0 | 5,960 | 266.8 | 44,772 |
| 1 | SAFE | 1.60 | 4.10 | 18.00 | 0.0 | 1,524 | 196.3 | 128,818 |
| 2 | SAFE | 1.50 | 3.40 | 17.50 | 0.0 | 1,567 | 204.8 | 130,757 |
| 2 | OFF | 2.00 | 3.70 | 18.40 | 0.0 | 5,960 | 264.2 | 44,342 |
| 3 | OFF | 2.00 | 4.20 | 18.30 | 0.0 | 5,960 | 278.5 | 46,741 |
| 3 | SAFE | 1.40 | 3.40 | 18.00 | 0.0 | 1,490 | 189.3 | 127,088 |

### Scenario 2: Mixed 200 Mobs (40 Villagers + 160 Passive Animals) (`Scenario_2_Mixed_200`)
| Rep. | Configuration | Median MSPT (ms) | P95 MSPT (ms) | Max MSPT (ms) | CPU (%) | `Brain.tick` Calls | Total Brain Time (ms) | Mean Brain Time (ns) |
|---|---|---|---|---|---|---|---|---|
| 1 | OFF | 4.00 | 7.00 | 21.20 | 0.0 | 5,960 | 352.3 | 59,119 |
| 1 | SAFE | 6.00 | 9.50 | 22.30 | 0.0 | 1,716 | 273.9 | 159,657 |
| 2 | SAFE | 5.70 | 9.10 | 20.30 | 0.0 | 1,490 | 277.9 | 186,523 |
| 2 | OFF | 5.90 | 9.60 | 21.00 | 0.0 | 5,960 | 348.4 | 58,470 |
| 3 | OFF | 5.40 | 7.80 | 19.80 | 0.0 | 5,960 | 307.0 | 51,523 |
| 3 | SAFE | 4.90 | 8.20 | 19.80 | 0.0 | 1,737 | 263.1 | 151,507 |

### Scenario 3: 40 Active Wandering Villagers (`Scenario_3_Active_40`)
| Rep. | Configuration | Median MSPT (ms) | P95 MSPT (ms) | Max MSPT (ms) | CPU (%) | `Brain.tick` Calls | Total Brain Time (ms) | Mean Brain Time (ns) |
|---|---|---|---|---|---|---|---|---|
| 1 | OFF | 3.40 | 5.50 | 18.70 | 0.0 | 5,960 | 306.8 | 51,489 |
| 1 | SAFE | 1.90 | 4.50 | 18.00 | 0.0 | 1,647 | 237.0 | 143,923 |
| 2 | SAFE | 1.80 | 4.20 | 18.20 | 0.0 | 1,623 | 234.0 | 144,222 |
| 2 | OFF | 2.40 | 5.50 | 18.70 | 0.0 | 5,960 | 349.6 | 58,666 |
| 3 | OFF | 1.80 | 4.40 | 18.00 | 0.0 | 5,960 | 291.8 | 48,962 |
| 3 | SAFE | 1.40 | 3.50 | 17.60 | 0.0 | 1,554 | 216.2 | 139,178 |

### Scenario 4: Control — 160 Passive Animals Only (`Scenario_4_Control_160`)
| Rep. | Configuration | Median MSPT (ms) | P95 MSPT (ms) | Max MSPT (ms) | CPU (%) | `Brain.tick` Calls | Total Brain Time (ms) | Mean Brain Time (ns) |
|---|---|---|---|---|---|---|---|---|
| 1 | OFF | 2.10 | 2.60 | 17.50 | 0.0 | 0 | 0.0 | 0 |
| 1 | SAFE | 2.50 | 3.10 | 18.00 | 0.0 | 0 | 0.0 | 0 |
| 2 | SAFE | 2.40 | 2.90 | 18.00 | 0.0 | 0 | 0.0 | 0 |
| 2 | OFF | 2.50 | 3.20 | 18.00 | 0.0 | 0 | 0.0 | 0 |
| 3 | OFF | 2.60 | 3.20 | 18.00 | 0.0 | 0 | 0.0 | 0 |
| 3 | SAFE | 2.50 | 2.90 | 18.00 | 0.0 | 0 | 0.0 | 0 |

### Scenario 5: 40 Villagers with Workstations (`Scenario_5_Village_Workload`)
| Rep. | Configuration | Median MSPT (ms) | P95 MSPT (ms) | Max MSPT (ms) | CPU (%) | `Brain.tick` Calls | Total Brain Time (ms) | Mean Brain Time (ns) |
|---|---|---|---|---|---|---|---|---|
| 1 | OFF | 3.80 | 8.40 | 20.30 | 0.0 | 5,960 | 506.6 | 85,009 |
| 1 | SAFE | 2.70 | 5.50 | 19.80 | 0.0 | 1,515 | 369.3 | 243,767 |
| 2 | SAFE | 2.80 | 5.30 | 18.40 | 0.0 | 1,502 | 360.1 | 239,788 |
| 2 | OFF | 3.20 | 7.30 | 20.20 | 0.0 | 5,960 | 479.5 | 80,466 |
| 3 | OFF | 3.30 | 6.70 | 18.80 | 0.0 | 5,960 | 453.3 | 76,066 |
| 3 | SAFE | 2.80 | 5.40 | 19.30 | 0.0 | 1,510 | 358.6 | 237,508 |
