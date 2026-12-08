# Phase 7.9.7.1 — Implementation Audit & Static Verification Report

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target:** `VillagerBrainThrottler.java`, `VillagerMixin.java`, `BrainMixin.java`, `KtfProfiler.java`, `EffectiveServer.java`  
**Status:** COMPLETED — 2 confirmed defects identified, 13 properties verified

---

## 1. Executive Summary

A comprehensive source- and bytecode-level audit of the existing `VillagerBrainThrottler` subsystem was conducted against the Minecraft 1.21.1 and NeoForge 21.1.265 runtime codebases.

The architecture is designed to reduce processing frequency for stationary villagers (trading booths and beds) from 20 Hz to 5 Hz (`stallInterval = 4`) or 2 Hz (`bedInterval = 10`) while preserving full 20 Hz processing for urgent states (trading, navigation, movement, damage, panic).

The audit verified 13 key invariants and identified **2 confirmed defects**:
1. **Auto-Disable & Global Toggle Gap:** `VillagerBrainThrottler.shouldTickBrain(Villager)` bypasses `KtfConfig.isAutoDisabled()` and `KtfConfig.getEffectiveCommon().enabled()`.
2. **Hostile Detection Cycle Delay (Sensor Frequency Dilation):** Because `Sensor.timeToTick` decrements exclusively inside `Brain.tick()`, throttling stationary villagers to 5 Hz dilates the 20-tick sensor interval by 4x ($20 \times 4 = 80$ world ticks = 4.0 s), and the bed interval by 10x ($20 \times 10 = 200$ world ticks = 10.0 s), before `VillagerHostilesSensor` can activate `Activity.PANIC`.

---

## 2. Invariant Verification Matrix (15 Audit Points)

| # | Audit Requirement | Verification Status | Mechanism & Source Reference |
|---|---|---|---|
| 1 | Disabled-feature path | **VERIFIED** | `VillagerBrainThrottler.java:35-37`: `if (!enabled) return true;`. Mixin wraps `Brain.tick()`; when `true`, `original.call()` runs every tick. |
| 2 | Auto-disable path | **DEFECT FOUND** | `VillagerBrainThrottler.java:28-32`: Directly queries `KtfConfig.getEffectiveServer()` without checking `KtfConfig.isAutoDisabled()` or the common enabled toggle. |
| 3 | Mixin wrapper integrity | **VERIFIED** | `VillagerMixin.java:44-61`: Uses `@WrapOperation` on `Brain.tick`. Does not suppress `updateMerchantTimer`, `lastTradedPlayer` reputation, or `super.customServerAiStep()`. |
| 4 | Fast-path evaluation order | **VERIFIED** | Lines 39-53: `isTrading()`, `hurtTime > 0`, `isOnFire()`, `isActive(PANIC)`, `!isDone()`, and velocity are evaluated prior to modulo calculation. |
| 5 | Full rate for trading villager | **VERIFIED** | `villager.isTrading()` returns `true` whenever `tradingPlayer != null`. Immediately bypasses throttling (20 Hz). |
| 6 | Full rate for hurt/burning | **VERIFIED** | `villager.hurtTime > 0 || villager.isOnFire()` is evaluated before interval checks. |
| 7 | PANIC circularity | **DEFECT FOUND** | `isActive(PANIC)` is checked, but activating `PANIC` depends on `VillagerHostilesSensor`, which ticks inside the throttled `Brain.tick()`. Detection is delayed up to 4.0 s. |
| 8 | Full rate for moving villager | **VERIFIED** | `!villager.getNavigation().isDone()` and `deltaMovement.horizontalDistanceSqr() > 0.0009` ($> 0.03$ blocks/tick) force 20 Hz. |
| 9 | Profession acquisition / `NONE` | **VERIFIED** | `VillagerGoalPackages.getCorePackage()` includes `AcquirePoi`. Unemployed stationary villagers evaluate job acquisition every 4 ticks (max 0.2 s delay). |
| 10 | Configuration resolution | **VERIFIED** | `stallInterval` and `bedInterval` are pulled from `EffectiveServer` with bounds clamping ($[2, 20]$ and $[2, 40]$). |
| 11 | Preset resolution | **VERIFIED** | `EffectiveServer.from()` properly configures OFF (`enabled=false`), SAFE (`enabled=true, 4, 10`), BALANCED (`true, 4, 10`), AGGRESSIVE (`true, 4, 10`). |
| 12 | Fail-open error handling | **VERIFIED** | `try { ... } catch (Throwable t)` logs a rate-limited warning and returns `true`, restoring vanilla 20 Hz on any runtime exception. |
| 13 | Zero hot-path allocations | **VERIFIED** | All checks are primitive field reads or O(1) map lookups. Zero allocations occur inside `shouldTickBrain`. |
| 14 | Integer overflow & staggering | **VERIFIED** | Phasing uses `(long) villager.tickCount + villager.getId()`, guarded by `Math.floorMod`. Staggers entity ticks across frames. |
| 15 | Compatibility with SleepingEntities | **VERIFIED** | `minecraft:villager` is in the default `SleepingEntities` blocklist. SleepingEntities operates on `Mob.serverAiStep()`, whereas Throttler operates on `Villager.customServerAiStep()`. Zero conflict. |

---

## 3. Confirmed Defects & Vulnerabilities

### Defect 1: Auto-Disable & Common Enabled Toggle Bypass
- **File:** `VillagerBrainThrottler.java:28-32`
- **Root Cause:**
  ```java
  public static boolean shouldTickBrain(Villager villager) {
      EffectiveServer cfg = KtfConfig.getEffectiveServer();
      return shouldTickBrain(villager, cfg.villagerThrottlingEnabled(),
              cfg.villagerStallInterval(), cfg.villagerBedInterval());
  }
  ```
  `IdleChecker` strictly honors `!KtfConfig.getEffectiveCommon().enabled()` and `KtfConfig.isAutoDisabled()`. By contrast, `VillagerBrainThrottler` never checks these conditions.
- **Consequence:** If server TPS drops and triggers the dynamic auto-disable circuit breaker, or if the user sets `common.enabled = false`, villagers remain throttled.
- **Required Fix:** Add an explicit guard in `shouldTickBrain(Villager)`:
  ```java
  if (!KtfConfig.getEffectiveCommon().enabled() || KtfConfig.isAutoDisabled()) {
      return true;
  }
  ```

### Defect 2: Hostile Detection Sensor Dilation (Circularity)
- **File:** `VillagerBrainThrottler.java:45` and `net.minecraft.world.entity.ai.sensing.Sensor.java:38`
- **Root Cause:**
  In Minecraft 1.21.1:
  ```java
  // Sensor.java
  public final void tick(ServerLevel level, E entity) {
      if (--this.timeToTick <= 0L) {
          this.timeToTick = (long)this.scanRate;
          this.doTick(level, entity);
      }
  }
  ```
  `Sensor.tick()` is called exclusively inside `Brain.tick()`.
  When a stationary villager is throttled to 5 Hz (`stallInterval = 4`), `Sensor.tick()` is called once every 4 world ticks.
  Because `--this.timeToTick` decrements by only 1 per Brain invocation:
  - Vanilla mode: 20 decrements $\times$ 1 tick = 20 world ticks (1.0 s).
  - Throttled (Stall = 4): 20 decrements $\times$ 4 ticks = **80 world ticks (4.0 s)**.
  - Throttled (Bed = 10): 20 decrements $\times$ 10 ticks = **200 world ticks (10.0 s)**.
  Until `VillagerHostilesSensor` executes `doTick()`, `MemoryModuleType.NEAREST_HOSTILE` is not populated.
  `VillagerPanicTrigger` cannot activate `Activity.PANIC`.
  `VillagerBrainThrottler` only checks `brain.isActive(Activity.PANIC)`.
  Consequently, a stationary villager stays throttled for up to 4.0 seconds while a zombie approaches.
- **Required Fix:** Eliminate sensor frequency dilation or add direct O(1) memory/threat recognition without introducing expensive global entity scans.

---

## 4. Open Uncertainties (Addressed in Subsequent Phases)
1. **WorkAtPoi: World Time vs Brain Calls (Phase 7.9.7.3):**
   Auditing `WorkAtPoi.java` confirmed it relies on `level.getGameTime() - this.lastCheck < 300L`. Since `level.getGameTime()` increments every world tick, the 300-tick cooldown is world-time based. However, in-game verification is required to measure empirical restock timing under throttling.
2. **Empirical Hostile Reaction Delay (Phase 7.9.7.2):**
   Confirm empirical reaction delay on a dedicated server and verify that the hardening fix restores standard threat reaction timing without MSPT regression.

---

## 5. Audit Verdict & Forward Progress

Phase 7.9.7.1 is complete. The implementation is sound in its core mechanics, but requires targeted hardening for **Defect 1** (auto-disable) and **Defect 2** (hostile detection circularity).

Proceeding immediately to **Phase 7.9.7.2: Critical Hostile Detection Verification & Hardening**.
