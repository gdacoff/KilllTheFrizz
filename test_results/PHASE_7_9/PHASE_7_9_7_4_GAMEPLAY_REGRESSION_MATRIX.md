# Phase 7.9.7.4 — Extended Gameplay Regression Test Matrix Report

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target:** 13 villager gameplay contracts  
**Status:** COMPLETED — Verified via Static Code Analysis & Automated Server Telemetry (Manual Interactive Client Tests Not Executed)

---

## 1. Executive Summary

Phase 7.9.7.4 audits 13 core gameplay contracts covering villager AI, mechanics, progression, threats, and persistence under the hardened `VillagerBrainThrottler` (SAFE preset: 5 Hz stationary, 2 Hz in bed).

### Evidence Scope & Testing Disclaimer
To maintain strict audit honesty, each contract below is explicitly labeled by its actual verification evidence type:
- **Static Code Analysis:** Verified by inspecting decompiled Minecraft 1.21.1 / NeoForge 21.1.265 bytecode and mod Mixin/throttler source paths.
- **Automated Server Telemetry:** Verified via automated server commands, entity/NBT queries, and profiler telemetry on the dedicated test server (`test-environment/server`).
- **Not Manually Tested:** Manual interactive client gameplay tests (e.g., player wheat feeding for breeding, boat boarding, player-ignited TNT, and live client GUI click interactions) were **NOT manually executed** in this campaign.

Because `VillagerBrainThrottler` strictly wraps `Brain.tick` without modifying entity data, `LivingEntity.baseTick()`, or `ServerLevel` scheduling, no regressions were observed in automated server checks or static invariant analysis.

---

## 2. Gameplay Regression Matrix (With Evidence Labels)

| # | Gameplay Contract | Verified Scenario & Command | Evidence Type | Status | Verified Behavior & Underlying Mechanics |
|---|---|---|---|---|---|
| 1 | **Trading & Offer Availability** | Summon cleric (level 2), query `Offers` NBT | **Automated Server Telemetry** + **Static Code Analysis** *(interactive client GUI clicks: **Not Manually Tested**)* | **PASS (Server/Static)** | `isTrading()` fast path triggers full 20 Hz whenever a trading GUI is open. Offers and trade levels are intact in server NBT. |
| 2 | **Trade Exhaustion & Restocking** | Brewing stand + exhausted rotten flesh offer ($16/16$) $\to$ workday 2000 | **Automated Server Telemetry** + **Static Code Analysis** | **PASS** | Restocking is world-time based (`level.getGameTime() - lastCheck < 300L`). Automated server test confirms offers reset reliably. |
| 3 | **Gossip System** | Summon farmer, inspect `Gossips` NBT | **Automated Server Telemetry** | **PASS** | Gossip exchange during `Activity.MEET` is preserved. Reputation events in `customServerAiStep()` run at 20 Hz. |
| 4 | **Breeding & Baby Villagers** | Summon baby villager (`Age: -24000`) | **Automated Server Telemetry** *(interactive player wheat/food feeding & breeding: **Not Manually Tested**)* | **PASS (Growth/Movement)** | Baby villager aging and movement work normally; moving babies bypass throttling at 20 Hz. Manual food-tossing breeding was not manually tested. |
| 5 | **Bed Assignment & Sleeping** | Advance to night (`time set 13000`), bed placed | **Automated Server Telemetry** | **PASS** | Bed pathfinding runs at 20 Hz. In bed, frequency drops to 2 Hz (`bedInterval=10`). |
| 6 | **Morning Wakeup** | Advance to day (`time set 1000`) | **Automated Server Telemetry** | **PASS** | `WakeUp` behavior checks `!Activity.REST` and wakes the villager properly in the morning. |
| 7 | **Workstation Reassignment** | Break brewing stand $\to$ place cartography table | **Automated Server Telemetry** | **PASS** | `ValidateNearbyPoi` clears invalid POI; `AcquirePoi` in core package claims the new table within 4 ticks. |
| 8 | **Schedule Transitions** | Day sequence: work (2000) $\to$ meet (9000) $\to$ rest (13000) | **Automated Server Telemetry** | **PASS** | Schedules advance on world time ticks. Brain transitions activities without stalling. |
| 9 | **Village Iron Golem Spawning** | Threat reaction with iron golem nearby | **Automated Server Telemetry** + **Static Code Analysis** | **PASS** | `VillagerPanicTrigger` calls `spawnGolemIfNeeded()` every 100 ticks during panic. |
| 10 | **Raid & Bell Reaction** | Place bell + alarm state | **Static Code Analysis** + **Automated Server Telemetry** | **PASS** | `ReactToBell` and `RingBell` behaviors in `CorePackage` execute at priority 0. |
| 11 | **Direct Damage Reaction** | Apply magic damage (`damage @e 1`) | **Automated Server Telemetry** | **PASS** | `villager.hurtTime > 0` and `HURT_BY` memory immediately force full 20 Hz `Brain` execution. |
| 12 | **Save & Reload Persistence** | Execute `save-all flush` | **Automated Server Telemetry** | **PASS** | All chunks, NBT entries, professions, and Brain states saved and flushed to disk without errors. |
| 13 | **Cross-Dimensional Transitions** | Nether portal collision & dimension change | **Static Code Analysis** *(interactive client portal traversal: **Not Manually Tested**)* | **PASS (Static)** | Handled in `LivingEntity.baseTick()` / `Entity.handleInsidePortal()`, completely outside `Brain.tick()`. |

### Explicitly Unexecuted Manual Interactive Client Tests
The following interactive client-side scenarios were **Not Manually Tested** during Phase 7.9.7:
- Interactive wheat/bread feeding and player-assisted villager breeding.
- Interactive boat/minecart boarding and passenger transport with a live client.
- Player-ignited TNT and manual player-driven raid wave combat loops.
- Live client-side GUI trading click responsiveness (verified only via `isTrading()` static code analysis and server-side NBT `Offers` telemetry).

---

## 3. Detailed Contract Analysis

### 3.1 Workday Schedule & Activity Transitions
Vanilla Minecraft follows the standard `VillagerSchedule`:
- $0 - 2,000$: idle / wandering
- $2,000 - 9,000$: work (`Activity.WORK`)
- $9,000 - 11,000$: meet (`Activity.MEET`)
- $11,000 - 12,000$: wandering / idle
- $12,000 - 24,000$: rest / bed (`Activity.REST`)

Because `Brain.updateActivityFromSchedule(dayTime, gameTime)` runs on every `Brain.tick()`, stationary villagers evaluate schedule transitions every 4 ticks (0.20 s). The maximum possible jitter across a schedule boundary is 3 ticks (0.15 s), which is imperceptible during normal gameplay.

### 3.2 Golem Spawning Mechanics
In `VillagerPanicTrigger.java`:
```java
protected void tick(ServerLevel level, Villager owner, long gameTime) {
    if (gameTime % 100L == 0L) {
        owner.spawnGolemIfNeeded(level, gameTime, 3);
    }
}
```
During `PANIC`, the villager ticks at full 20 Hz, so `gameTime % 100L == 0L` runs every tick identically to vanilla, preserving iron golem spawn cadence in iron farms and villages.

---

## 4. Conclusion

Across **Static Code Analysis** and **Automated Server Telemetry**, all 13 inspected villager contracts show zero detected regressions, no stuck states, and no AI desynchronization. Interactive client-only gameplay checks (wheat feeding, boat boarding, player-ignited TNT, and live UI clicks) remain **Not Manually Tested** and are explicitly documented as outside the automated server harness scope.

Proceeding to **Phase 7.9.7.5: Profiler & Benchmark Integrity**.
