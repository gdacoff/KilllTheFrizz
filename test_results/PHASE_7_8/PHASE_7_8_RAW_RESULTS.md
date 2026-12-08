# Phase 7.8 — Raw Benchmark Results: Controlled A/B Telemetry

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-02  
**Testbed:** Dedicated NeoForge Server | Execution Order: Alternating A/B Pairs ($N=5$ replications per configuration)

---

## 1. Scenario A: Dense Enclosure (250 Cows in a 16x16 Pen)

### Configuration A — OFF (Vanilla Baseline)

| Rep | Ticks | Med. MSPT | P95 MSPT | Max MSPT | Push Calls | Push Total | Push Avg | AI Calls | AI Total | AI Avg | Idle Calls | Idle Total | Idle Avg | Skipped Calls | Skipped % |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **1** | 1,105 | 3.2 ms | 3.8 ms | 5.9 ms | 276,250 | 522.92 ms | 1,892 ns | 276,250 | 344.57 ms | 1,247 ns | 276,250 | 11.14 ms | 40 ns | 0 | 0.00% |
| **2** | 1,103 | 3.3 ms | 3.9 ms | 4.6 ms | 275,750 | 520.78 ms | 1,888 ns | 275,750 | 309.74 ms | 1,123 ns | 275,750 | 10.03 ms | 36 ns | 0 | 0.00% |
| **3** | 1,103 | 3.2 ms | 3.9 ms | 5.1 ms | 275,750 | 509.44 ms | 1,847 ns | 275,750 | 327.57 ms | 1,187 ns | 275,750 | 9.53 ms | 34 ns | 0 | 0.00% |
| **4** | 1,103 | 3.1 ms | 3.7 ms | 4.3 ms | 275,750 | 505.34 ms | 1,832 ns | 275,750 | 309.25 ms | 1,121 ns | 275,750 | 9.99 ms | 36 ns | 0 | 0.00% |
| **5** | 1,104 | 3.2 ms | 3.9 ms | 8.6 ms | 276,000 | 510.12 ms | 1,848 ns | 276,000 | 313.88 ms | 1,137 ns | 276,000 | 9.72 ms | 35 ns | 0 | 0.00% |

### Configuration B — SAFE (Optimized Candidate)

| Rep | Ticks | Med. MSPT | P95 MSPT | Max MSPT | Push Calls | Push Total | Push Avg | AI Calls | AI Total | AI Avg | Idle Calls | Idle Total | Idle Avg | Skipped Calls | Skipped % |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **1** | 1,104 | 3.1 ms | 4.1 ms | 6.0 ms | 230,653 | 423.02 ms | 1,834 ns | 230,653 | 273.34 ms | 1,185 ns | 276,250 | 18.57 ms | 67 ns | 45,597 | 16.51% |
| **2** | 1,104 | 3.1 ms | 3.7 ms | 4.3 ms | 234,481 | 440.16 ms | 1,877 ns | 234,481 | 284.15 ms | 1,212 ns | 275,950 | 18.51 ms | 67 ns | 41,469 | 15.03% |
| **3** | 1,104 | 3.0 ms | 3.6 ms | 5.0 ms | 235,530 | 430.77 ms | 1,829 ns | 235,530 | 268.51 ms | 1,140 ns | 275,750 | 18.00 ms | 65 ns | 40,220 | 14.59% |
| **4** | 1,104 | 3.0 ms | 3.5 ms | 4.6 ms | 240,735 | 430.19 ms | 1,787 ns | 240,735 | 271.80 ms | 1,129 ns | 275,780 | 17.20 ms | 62 ns | 35,045 | 12.71% |
| **5** | 1,104 | 3.1 ms | 3.7 ms | 7.0 ms | 234,630 | 424.37 ms | 1,805 ns | 234,630 | 278.20 ms | 1,182 ns | 275,900 | 18.33 ms | 66 ns | 41,270 | 14.96% |

---

## 2. Scenario B: Mixed Population (160 Passive Mobs + 40 Villagers in 24x24)

### Configuration A — OFF (Vanilla Baseline)

| Rep | Ticks | Med. MSPT | P95 MSPT | Max MSPT | Push Calls | Push Total | Push Avg | AI Calls | AI Total | AI Avg | Idle Calls | Idle Total | Idle Avg | Skipped Calls | Skipped % |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **1** | 1,104 | 4.1 ms | 4.8 ms | 6.7 ms | 220,800 | 329.74 ms | 1,493 ns | 220,800 | 1,908.20 ms | 8,642 ns | 220,800 | 8.27 ms | 37 ns | 0 | 0.00% |
| **2** | 1,104 | 3.9 ms | 5.0 ms | 5.5 ms | 220,800 | 322.81 ms | 1,462 ns | 220,800 | 1,777.20 ms | 8,049 ns | 220,800 | 8.16 ms | 37 ns | 0 | 0.00% |
| **3** | 1,104 | 3.9 ms | 4.9 ms | 6.0 ms | 220,800 | 332.84 ms | 1,507 ns | 220,800 | 1,803.10 ms | 8,166 ns | 220,800 | 8.24 ms | 37 ns | 0 | 0.00% |
| **4** | 1,104 | 4.1 ms | 5.0 ms | 15.6 ms | 220,800 | 349.08 ms | 1,581 ns | 220,800 | 1,792.70 ms | 8,119 ns | 220,800 | 8.25 ms | 37 ns | 0 | 0.00% |
| **5** | 1,104 | 4.2 ms | 5.1 ms | 5.7 ms | 220,800 | 374.23 ms | 1,694 ns | 220,800 | 1,763.90 ms | 7,989 ns | 220,800 | 8.04 ms | 36 ns | 0 | 0.00% |

### Configuration B — SAFE (Optimized Candidate)

| Rep | Ticks | Med. MSPT | P95 MSPT | Max MSPT | Push Calls | Push Total | Push Avg | AI Calls | AI Total | AI Avg | Idle Calls | Idle Total | Idle Avg | Skipped Calls | Skipped % |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **1** | 1,104 | 3.6 ms | 4.4 ms | 5.1 ms | 150,343 | 238.74 ms | 1,588 ns | 150,343 | 1,463.70 ms | 9,736 ns | 220,800 | 29.14 ms | 132 ns | 70,457 | 31.91% |
| **2** | 1,104 | 3.4 ms | 4.6 ms | 6.2 ms | 148,532 | 231.11 ms | 1,556 ns | 148,532 | 1,355.50 ms | 9,126 ns | 220,800 | 28.48 ms | 129 ns | 72,268 | 32.73% |
| **3** | 1,104 | 3.5 ms | 4.3 ms | 4.9 ms | 149,702 | 238.48 ms | 1,593 ns | 149,702 | 1,377.10 ms | 9,199 ns | 220,800 | 28.92 ms | 131 ns | 71,098 | 32.20% |
| **4** | 1,104 | 3.6 ms | 4.5 ms | 5.4 ms | 146,037 | 249.72 ms | 1,710 ns | 146,037 | 1,385.30 ms | 9,486 ns | 220,800 | 31.13 ms | 141 ns | 74,763 | 33.86% |
| **5** | 1,104 | 3.7 ms | 4.4 ms | 5.2 ms | 148,819 | 268.76 ms | 1,806 ns | 148,819 | 1,365.20 ms | 9,179 ns | 220,800 | 29.02 ms | 131 ns | 71,981 | 32.60% |

---

## 3. Scenario C: Control Scenario (100 Scattered Wandering Cows)

### Configuration A — OFF (Vanilla Baseline)

| Rep | Ticks | Med. MSPT | P95 MSPT | Max MSPT | Push Calls | Push Total | Push Avg | AI Calls | AI Total | AI Avg | Idle Calls | Idle Total | Idle Avg | Skipped Calls | Skipped % |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **1** | 1,104 | 0.8 ms | 1.0 ms | 1.6 ms | 110,400 | 23.40 ms | 212 ns | 110,400 | 98.48 ms | 892 ns | 110,400 | 4.30 ms | 39 ns | 0 | 0.00% |
| **2** | 1,104 | 0.8 ms | 1.0 ms | 1.4 ms | 110,400 | 23.51 ms | 213 ns | 110,400 | 101.24 ms | 917 ns | 110,400 | 4.41 ms | 40 ns | 0 | 0.00% |
| **3** | 1,104 | 0.8 ms | 1.0 ms | 1.1 ms | 110,400 | 23.07 ms | 209 ns | 110,400 | 99.91 ms | 905 ns | 110,400 | 4.30 ms | 39 ns | 0 | 0.00% |
| **4** | 1,104 | 0.8 ms | 1.1 ms | 1.5 ms | 110,400 | 22.41 ms | 203 ns | 110,400 | 99.69 ms | 903 ns | 110,400 | 4.08 ms | 37 ns | 0 | 0.00% |
| **5** | 1,104 | 0.8 ms | 1.2 ms | 2.6 ms | 110,400 | 22.19 ms | 201 ns | 110,400 | 99.69 ms | 903 ns | 110,400 | 4.08 ms | 37 ns | 0 | 0.00% |

### Configuration B — SAFE (Optimized Candidate)

| Rep | Ticks | Med. MSPT | P95 MSPT | Max MSPT | Push Calls | Push Total | Push Avg | AI Calls | AI Total | AI Avg | Idle Calls | Idle Total | Idle Avg | Skipped Calls | Skipped % |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| **1** | 1,104 | 0.8 ms | 1.0 ms | 1.2 ms | 110,400 | 23.51 ms | 213 ns | 110,400 | 99.14 ms | 898 ns | 110,400 | 6.18 ms | 56 ns | 0 | 0.00% |
| **2** | 1,104 | 0.8 ms | 1.0 ms | 1.4 ms | 110,400 | 23.29 ms | 211 ns | 110,400 | 102.45 ms | 928 ns | 110,400 | 6.51 ms | 59 ns | 0 | 0.00% |
| **3** | 1,104 | 0.7 ms | 1.0 ms | 1.2 ms | 110,400 | 22.52 ms | 204 ns | 110,400 | 98.81 ms | 895 ns | 110,400 | 6.29 ms | 57 ns | 0 | 0.00% |
| **4** | 1,104 | 0.8 ms | 1.0 ms | 2.5 ms | 110,400 | 22.08 ms | 200 ns | 110,400 | 97.59 ms | 884 ns | 110,400 | 6.29 ms | 57 ns | 0 | 0.00% |
| **5** | 1,104 | 0.8 ms | 1.1 ms | 3.7 ms | 110,400 | 22.30 ms | 202 ns | 110,400 | 99.91 ms | 905 ns | 110,400 | 6.29 ms | 57 ns | 0 | 0.00% |

---

## 4. Counter Verification and Discrepancy Audit

### Mathematical Consistency Check:
Across all 30 benchmark runs, the counters satisfy the theoretical invariant:
$$\text{IdleCheck Calls} - \text{Skipped AI Calls} = \text{serverAiStep Calls} = \text{pushEntities Calls}$$

For example, in Scenario B SAFE, Rep 1:
- IdleCheck Calls: $220,800$
- Skipped Calls: $70,457$
- Expected Active Calls: $220,800 - 70,457 = 150,343$
- Recorded `serverAiStep` Calls: $150,343$
- Recorded `pushEntities` Calls: $150,343$
- Discrepancy: **0 (zero)**.

All raw values are preserved in `results/phase_7_8_raw_data.json` as the local raw JSON source (raw server logs and Spark dumps are not committed to the repository).
