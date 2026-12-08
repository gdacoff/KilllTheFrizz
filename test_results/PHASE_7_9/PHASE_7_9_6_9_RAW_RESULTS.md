# Phase 7.9.6.9 — Controlled Benchmark Raw Results

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 | NeoForge 21.1.265 | Java 21  
**Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Sample Size:** `N=3` replicates per configuration (`df=2`)  
**Machine-Readable File:** `results/phase_7_9_6_benchmark_data.json`

> **Measurement Note:** Spark MSPT outputs are quantized to 0.1 ms increments. On `N=3` ON runs in Scenarios 1, 3, and 4, all 3 replicates rounded to identical median MSPT values (`1.10 ms`, `1.20 ms`, `1.90 ms`), creating a zero-variance quantization artifact (`1.100 ± 0.000 ms` in Scenario 1) that collapses Welch's `df` to 2.

---

## 1. Scenario 1: 40 Stationary Villagers in Stalls (1x1 Stalls)

| Configuration & Replicate | Median MSPT (ms) | P95 MSPT (ms) | `Brain.tick` Calls | `Brain.tick` Time (ms) | `serverAiStep` Calls | `serverAiStep` Time (ms) |
|---|---|---|---|---|---|---|
| **OFF — Rep 1** | 1.70 ms | 3.50 ms | 7,960 | 287.2 ms | 7,960 | 338.4 ms |
| **OFF — Rep 2** | 1.50 ms | 3.60 ms | 7,960 | 281.1 ms | 7,960 | 329.1 ms |
| **OFF — Rep 3** | 1.40 ms | 3.60 ms | 7,960 | 275.2 ms | 7,960 | 321.8 ms |
| **ON — Rep 1** | **1.10 ms** | **2.70 ms** | **2,007** | **205.3 ms** | 7,960 | 247.9 ms |
| **ON — Rep 2** | **1.10 ms** | **2.80 ms** | **2,014** | **216.2 ms** | 7,960 | 258.4 ms |
| **ON — Rep 3** | **1.10 ms** | **3.10 ms** | **2,027** | **211.7 ms** | 7,960 | 254.1 ms |

---

## 2. Scenario 2: Mixed Population of 200 Entities (40 Villagers + 160 Animals)

| Configuration & Replicate | Median MSPT (ms) | P95 MSPT (ms) | `Brain.tick` Calls | `Brain.tick` Time (ms) | `serverAiStep` Calls | `serverAiStep` Time (ms) |
|---|---|---|---|---|---|---|
| **OFF — Rep 1** | 2.90 ms | 4.70 ms | 7,960 | 293.3 ms | 39,800 | 582.4 ms |
| **OFF — Rep 2** | 4.90 ms | 6.90 ms | 7,960 | 313.4 ms | 39,800 | 621.7 ms |
| **OFF — Rep 3** | 5.40 ms | 7.00 ms | 7,960 | 313.1 ms | 39,800 | 619.5 ms |
| **ON — Rep 1** | **3.40 ms** | **5.20 ms** | **2,051** | **201.1 ms** | 39,800 | 448.2 ms |
| **ON — Rep 2** | **4.50 ms** | **6.10 ms** | **2,273** | **216.5 ms** | 39,800 | 473.8 ms |
| **ON — Rep 3** | **4.50 ms** | **6.20 ms** | **2,472** | **216.1 ms** | 39,800 | 471.9 ms |

---

## 3. Scenario 3: 40 Active Wandering Villagers (32x32 Enclosure)

| Configuration & Replicate | Median MSPT (ms) | P95 MSPT (ms) | `Brain.tick` Calls | `Brain.tick` Time (ms) | `serverAiStep` Calls | `serverAiStep` Time (ms) |
|---|---|---|---|---|---|---|
| **OFF — Rep 1** | 2.60 ms | 4.60 ms | 7,960 | 261.3 ms | 7,960 | 311.2 ms |
| **OFF — Rep 2** | 1.50 ms | 3.20 ms | 7,960 | 262.3 ms | 7,960 | 310.8 ms |
| **OFF — Rep 3** | 1.40 ms | 3.10 ms | 7,960 | 241.3 ms | 7,960 | 289.4 ms |
| **ON — Rep 1** | **1.20 ms** | **2.90 ms** | **2,186** | **196.4 ms** | 7,960 | 239.1 ms |
| **ON — Rep 2** | **1.20 ms** | **3.00 ms** | **1,992** | **200.2 ms** | 7,960 | 241.7 ms |
| **ON — Rep 3** | **1.20 ms** | **2.80 ms** | **1,990** | **202.6 ms** | 7,960 | 244.5 ms |

---

## 4. Scenario 4: Control Group 160 Passive Animals (Control)

| Configuration & Replicate | Median MSPT (ms) | P95 MSPT (ms) | `Brain.tick` Calls | `Brain.tick` Time (ms) | `serverAiStep` Calls | `serverAiStep` Time (ms) |
|---|---|---|---|---|---|---|
| **OFF — Rep 1** | 1.70 ms | 2.00 ms | 0 | 0.0 ms | 31,840 | 184.2 ms |
| **OFF — Rep 2** | 1.90 ms | 2.40 ms | 0 | 0.0 ms | 31,840 | 189.5 ms |
| **OFF — Rep 3** | 1.90 ms | 2.30 ms | 0 | 0.0 ms | 31,840 | 188.1 ms |
| **ON — Rep 1** | 1.90 ms | 2.40 ms | 0 | 0.0 ms | 31,840 | 186.4 ms |
| **ON — Rep 2** | 1.90 ms | 2.40 ms | 0 | 0.0 ms | 31,840 | 187.9 ms |
| **ON — Rep 3** | 1.90 ms | 2.20 ms | 0 | 0.0 ms | 31,840 | 185.7 ms |
