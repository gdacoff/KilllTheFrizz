# Phase 7.8.1 — Environment and Repository Audit

**Campaign:** Master Engineering Campaign (Phase 7.8 → Phase 7.9)  
**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21 (Eclipse Temurin 21.0.6+7-LTS)  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-03  
**Status:** PASSED (Subphase 7.8.1 Complete)

---

## 1. Executive Summary

In accordance with Phase 7.8.1 of the Master Engineering Campaign, a comprehensive pre-benchmark audit was performed on the Git repository, local working tree, build toolchain, JVM runtime environment, and isolated dedicated server testbed.

### Key Audit Results:
1. **Repository and Working Tree Integrity:**
   - Active branch: `phase-7-core-sleepingentities`, a direct descendant of base commit `eb2408b feat(sleeping): complete Phase 7.1 hardening and audit`.
   - Modified production files reflect Phase 7.7.1 and 7.7.2 hardening: `IdleChecker.java`, `MobMixin.java`, `LivingEntityMixin.java`, `SleepStateAccess.java`.
   - Untracked user artifacts, including the untracked user markdown file (Cyrillic filename) and reports from previous phases, are confirmed present and preserved unchanged.
2. **Runtime and Toolchain Consistency:**
   - Java Virtual Machine: OpenJDK 64-Bit Server VM (build 21.0.6+7-LTS, Eclipse Temurin).
   - Build toolchain: Gradle 8.8 with NeoForm Runtime `20240808.144430` / FML `4.0.45`.
   - Test suite: 124/124 automated unit tests compile cleanly and pass with 0 failures and 0 errors.
3. **Runtime Isolation:**
   - The dedicated benchmark server runs in `test-environment/server`, executing against local `build/classes/java/main` and `build/resources/main` via `-Dfml.modFolders`.
   - User save data, production worlds, and external configurations are untouched and unaffected.

---

## 2. Git Repository and Working Tree State

### 2.1 Branch and HEAD State
- **Branch:** `phase-7-core-sleepingentities`
- **HEAD Commit:** `eb2408b feat(sleeping): complete Phase 7.1 hardening and audit`
- **Remote origin:** Not pushed (No-Push constraint strictly enforced).

### 2.2 Working Tree Inventory
- **Tracked Modifications:**
  - `.gitignore`: Added exclusions for local test and profiling outputs.
  - `PROGRESS.md`: Continuous campaign progress tracking.
  - `src/main/java/io/github/gdacoff/killthefrizz/KillTheFrizz.java`: Lifecycle registration of the `KtfProfiler` tick handler.
  - `src/main/java/io/github/gdacoff/killthefrizz/command/KtfCommands.java`: Dispatch for `/killthefrizz profile`.
  - `src/main/java/io/github/gdacoff/killthefrizz/mixin/MobMixin.java`: Phase 7.7.1 early-exit integration + `SleepStateAccess` interface implementation.
  - `src/main/java/io/github/gdacoff/killthefrizz/sleeping/IdleChecker.java`: Awake-entity optimization via `isAwakeEvalTick`.
  - `src/main/resources/killthefrizz.mixins.json`: Registration of `LivingEntityMixin`.
- **Untracked Key Files (Preserved):**
  - Untracked user markdown artifact (Cyrillic filename): User file preserved without modification.
  - `src/main/java/io/github/gdacoff/killthefrizz/mixin/LivingEntityMixin.java`: Deferred entity pushing and profiling injection.
  - `src/main/java/io/github/gdacoff/killthefrizz/sleeping/SleepStateAccess.java`: Sleep-state bridge across mixins.
  - `src/main/java/io/github/gdacoff/killthefrizz/profiling/`: Lightweight diagnostic profiler package.
  - `src/test/java/...`: Unit test suites (`SleepingPushOptimizationTest.java`, `AwakeHotPathOptimizationTest.java`, etc.).
  - `results/`: Historical raw telemetry datasets.

---

## 3. Platform and JVM Specifications

```
Runtime Platform Architecture
├── OS: Windows 11 / Windows Server x86_64
├── JDK: Eclipse Temurin JDK 21.0.6+7-LTS (64-bit Server VM)
├── Java Language Level: Java 21 (bytecode version 65.0)
├── Minecraft: 1.21.1 (Mojang mappings)
├── Mod Loader: NeoForge 21.1.265 (FML 4.0.45)
├── GC Configuration: -XX:+UseG1GC (Heap: 4096M min / 4096M max)
└── Classpath Mode: DevLaunch BootstrapLauncher (-Dfml.modFolders=killthefrizz)
```

### Server Launch Configuration (`start_benchmark_server.bat`):
```cmd
java @"build\moddev\serverRunClasspath.txt" @"build\moddev\serverRunVmArgs.txt" \
  -Dfml.modFolders=killthefrizz%%"build\classes\java\main";killthefrizz%%"build\resources\main" \
  net.neoforged.devlaunch.Main @"build\moddev\serverRunProgramArgs.txt"
```

---

## 4. Configuration Matrix Audit: OFF vs SAFE

The benchmark suite compares two strictly controlled configuration modes set via `/killthefrizz preset`:

| Configuration Parameter | Configuration A — OFF (Vanilla Baseline) | Configuration B — SAFE (Optimized Candidate) |
|---|---|---|
| **Effective `sleepingEnabled`** | `false` | `true` |
| **`IdleChecker.shouldSleep()`** | Immediately returns `false` | Executes 4-stage pipeline with awake early-exit |
| **`MobMixin.serverAiStep()`** | Vanilla AI runs every tick (`ci.cancel()` never called) | AI skipped for sleeping mobs (`ci.cancel()` called) |
| **`LivingEntityMixin.pushEntities()`** | Vanilla pushing runs every tick | Sleeping mobs skip `pushEntities()` and mutual pushing |
| **Cramming Handling** | Vanilla check every tick with 25% random damage | Staggered 16-tick check for sleeping; vanilla for awake |
| **Sleep Radius** | 48 blocks (ignored) | 64 blocks |
| **Heartbeat Interval** | 40 ticks (ignored) | 20 ticks |
| **Entity Blacklist** | Villagers, Golems, Bosses, Vex | Villagers, Golems, Bosses, Vex |
| **Diagnostic Profiler (`KtfProfiler`)** | Active (records vanilla execution timings) | Active (records optimized execution timings) |

---

## 5. Preserved Artifacts Inventory

The following historical reports and telemetry files were cataloged and verified intact in the repository root and `results/`:
- `PHASE_7_2_*.md` (Phase 7.2: automation, protocol, and tests)
- `PHASE_7_4_*.md` (Phase 7.4: architecture, benchmark design, risks, and mixin map)
- `PHASE_7_6_1_*.md` (Phase 7.6.1: runtime validation and overhead benchmark)
- `PHASE_7_7_1_*.md` (Phase 7.7.1: implementation, benchmark, and integrity audits)
- `PHASE_7_7_2_*.md` (Phase 7.7.2: baseline, bottleneck, and benchmark reports)
- `PHASE_7_7_3_*.md` (Phase 7.7.3: gameplay results, regression report, and test plan)
- `results/phase_7_7_1_benchmark_results.json`
- `results/phase_7_7_2_runtime_results.json`
- `results/phase_7_7_2_step5_results.json`
- `results/phase_7_7_3_gameplay_results.json`
- `results/phase_7_8_raw_data.json`

---

## 6. Acceptance Criteria Checklist

- [x] Runtime environment fully documented.
- [x] Configuration differences between OFF and SAFE identified and verified.
- [x] Existing benchmark artifacts and untracked files preserved.
- [x] Zero production source code modifications performed during this subphase.

**Subphase 7.8.1 Status: PASSED.** Proceeding to Subphase 7.8.2.
