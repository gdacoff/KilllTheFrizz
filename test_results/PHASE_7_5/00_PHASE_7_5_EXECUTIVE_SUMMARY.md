# Phase 7.5 — Executive Summary: Hot-Path Audit and Profiling Architecture

**Project:** KilllTheFrizz  
**Branch:** `phase-7-core-sleepingentities`  
**Base Commit:** `eb2408b`  
**Mode:** READ-ONLY TECHNICAL AUDIT  
**Audit Date:** 2026-11-02  

---

## 1. Key Technical Audit Findings

During the Phase 7.1 hot-path audit, **4 critical hidden performance defects** were identified, explaining why the mod did not deliver a noticeable MSPT reduction on a live server:

```mermaid
graph TD
    A["Call Mob.serverAiStep()"] --> B{"wasSleeping == false?"}
    B -->|YES (Mob is awake)| C["DEFECT 1: Fall-through into Stage 4 every tick!"]
    C --> D["hasNearbyAlivePlayer() every 50ms"]
    C --> E["DEFECT 3: id.toString() -> 5,000 string allocations/sec"]
    C --> F["DEFECT 4: recordRejection() -> LOCK XADD on CPU bus"]
    
    A --> G["DEFECT 2: isForceAwake(mob)"]
    G --> H["ConcurrentHashMap + UUID hashing + Memory Leak on death"]
```

### Defect 1: Fall-Through Overhead on Awake Mobs
The condition `if (wasSleeping && !isEvalTick) return true;` on line 98 of `IdleChecker.java` protects **only sleeping mobs** from redundant work. When a mob is awake (`wasSleeping == false`), it falls through **every tick** into the expensive Stage 4 block: searching for players via `hasNearbyAlivePlayer()`, checking lists, and allocating strings. On a server with 200 awake mobs, the sleep manager itself becomes a noticeable CPU consumer.

### Defect 2: Hidden Memory Leak in `WAKE_TIMERS`
The static map `ConcurrentHashMap<UUID, Long>` removes entries only when a living mob is polled after its timer expires. If a mob dies, burns up, or its chunk unloads, the `(UUID, Long)` entry remains in JVM memory **forever**. Over multi-hour server uptime, the map grows unboundedly.

### Defect 3: String Allocation Storm from `id.toString()`
In `IdleChecker.java:127`, `ResourceLocation.toString()` is called for every polled mob, creating a new `String` object and byte array on the heap. With 250 mobs in a pen, this generates **up to 300,000 temporary strings per minute**, causing garbage collector spikes (GC pressure).

### Defect 4: Pointless `AtomicLong` Atomic Locks
All 15 diagnostic `REJECTION_REASONS` counters are updated via `incrementAndGet()`. In the single-threaded server entity tick loop, this triggers `LOCK XADD` instructions on the CPU system bus, stalling core L1/L2 caches without any necessity.

---

## 2. Phase 8 Architectural Optimization Plan

Based on the audits, a roadmap for eliminating these bottlenecks has been prepared:

```text
+---------------------------------------------------------------------------------------+
|                                 PHASE 8 ROADMAP                                       |
+----+-----------------------------+----------------------------------------------------+
| #  | Component                   | Action and Expected Effect                         |
+----+-----------------------------+----------------------------------------------------+
| 1  | KtfProfiler                 | Introduce instrumented ns-per-tick measurement     |
|    |                             | (proves exact costs without guesswork)             |
+----+-----------------------------+----------------------------------------------------+
| 2  | Awake Mob Throttling        | Filter `!wasSleeping && & 15 != 0 -> return false` |
|    |                             | (cuts 93.75% of awake mob checks)                  |
+----+-----------------------------+----------------------------------------------------+
| 3  | Fast Wake Timers            | Replace ConcurrentHashMap with `@Unique long` in   |
|    |                             | mob (0 ns overhead, 0 allocations, 0 memory leaks) |
+----+-----------------------------+----------------------------------------------------+
| 4  | EntityType Identity Cache   | Cache `IdentityHashMap<EntityType, Boolean>`       |
|    |                             | (eliminates 5,000 string allocations per second)   |
+----+-----------------------------+----------------------------------------------------+
| 5  | Debug Stats Isolation       | Separate Production / Debug metrics                |
|    |                             | (disables CAS locks in normal mode)                |
+----+-----------------------------+----------------------------------------------------+
| 6  | Physics Damping (Prototype) | Dampen pushEntities for sleeping cows              |
|    |                             | (solves the 250-cows-in-a-pen problem)             |
+----+-----------------------------+----------------------------------------------------+
```

---

## 3. Navigation to Detailed Phase 7.5 Reports

- 📄 [`01_IDLE_CHECKER_HOT_PATH.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/docs/phase-7.5-audit/01_IDLE_CHECKER_HOT_PATH.md) — Step-by-step hot-path analysis, nanosecond cost table, and study of sparse checking for awake mobs (`& 15 == 0`).
- 📄 [`02_WAKE_TIMERS_AUDIT.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/docs/phase-7.5-audit/02_WAKE_TIMERS_AUDIT.md) — Proof of the memory leak, UUID lifecycle, and choosing a `@Unique` field in `MobMixin`.
- 📄 [`03_ENTITY_TYPE_CACHE_AUDIT.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/docs/phase-7.5-audit/03_ENTITY_TYPE_CACHE_AUDIT.md) — Analysis of `id.toString()` allocations, `IdentityHashMap` architecture, and cache snapshotting.
- 📄 [`04_STATISTICS_OVERHEAD_AUDIT.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/docs/phase-7.5-audit/04_STATISTICS_OVERHEAD_AUDIT.md) — `AtomicLong` cost on a single-threaded server, separation into Production and Debug levels.
- 📄 [`05_REAL_PROFILING_DESIGN.md`](file:///C:/Users/gdacp/IdeaProjects/KilllTheFrizz/docs/phase-7.5-audit/05_REAL_PROFILING_DESIGN.md) — Specification of the `KtfProfiler` engine, measuring `shouldSleep`, `serverAiStep`, `pushEntities`, and MixinExtras integration.
