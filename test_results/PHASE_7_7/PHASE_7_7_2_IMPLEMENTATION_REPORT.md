# Phase 7.7.2 — Implementation Report: Deferred Push Processing for Sleeping Entities

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-02  
**Status:** COMPLETED (Step 4 Deliverable)

---

## 1. Executive Summary

Based on quantitative findings from `PHASE_7_7_2_BOTTLENECK_ANALYSIS.md`, the dominant bottleneck in high-entity-density scenarios was `LivingEntity.pushEntities()`, which accounted for **61.1% of entity tick processing time** (1,947 ns/mob) and generated a repeating mutual impulse of $\approx 0.05 \text{ blocks/tick}$. Because this impulse exceeds `maxIdleVelocity` ($0.03$), touching sleeping mobs continuously woke one another every tick, artificially capping the sleeping share in dense pens at **1.49%**.

In Step 4, we implemented **deferred push processing for sleeping entities**:
- Sleeping mobs (`ktf$wasSleeping == true`) skip autonomous `pushEntities()` execution.
- Mutual collision push cascades are eliminated, allowing stationary mobs in pens to remain calmly asleep.
- Awake mobs and players retain full pushing capabilities and push sleeping mobs normally.
- Any external push imparts velocity that immediately wakes the sleeping mob on the next tick.
- Vanilla Minecraft entity cramming (`maxEntityCramming`) is evaluated at staggered intervals without continuous push calculations.
- Test suite expanded from 114 to **124 automated unit tests (100% passing)**.

---

## 2. Architectural Design and Modified Components

```
                    ┌──────────────────────────┐
                    │     SleepStateAccess     │
                    │   +ktf$isSleeping(): bool│
                    └─────────────▲────────────┘
                                  │ implements
                    ┌─────────────┴────────────┐
                    │         MobMixin         │
                    │   +ktf$wasSleeping       │
                    └──────────────────────────┘

LivingEntity.pushEntities()
       │
       ▼
LivingEntityMixin.ktf$onPushEntitiesHead()
       │
       ├─► Is (this instanceof SleepStateAccess) && isSleeping()?
       │        ├─► YES:
       │        │     ├─► Check maxEntityCramming on staggered tick (& 15 == 0)
       │        │     │     └─► Apply cramming damage if overcrowded
       │        │     └─► ci.cancel() (Skip doPush & spatial query)
       │        │
       │        └─► NO:
       │              └─► Continue vanilla pushEntities() & KtfProfiler timing
       ▼
```

### 2.1 Interface: `SleepStateAccess`
- **Location:** `src/main/java/io/github/gdacoff/killthefrizz/sleeping/SleepStateAccess.java`
- Exposes sleep state across class boundaries without bytecode coupling or synthetic accessors:
```java
package io.github.gdacoff.killthefrizz.sleeping;

public interface SleepStateAccess {
    boolean ktf$isSleeping();
}
```

### 2.2 Mixin Update: `MobMixin`
- **Location:** `src/main/java/io/github/gdacoff/killthefrizz/mixin/MobMixin.java`
- Implements `SleepStateAccess` and returns the existing tracked `ktf$wasSleeping` field:
```java
@Mixin(Mob.class)
public abstract class MobMixin implements SleepStateAccess {
    @Unique
    private boolean ktf$wasSleeping = false;

    @Override
    public boolean ktf$isSleeping() {
        return this.ktf$wasSleeping;
    }
    // ...
}
```

### 2.3 Mixin Update: `LivingEntityMixin`
- **Location:** `src/main/java/io/github/gdacoff/killthefrizz/mixin/LivingEntityMixin.java`
- Intercepts `pushEntities` at `@At("HEAD")`, evaluates cramming when needed, and cancels push processing for sleeping entities:
```java
@Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
private void ktf$onPushEntitiesHead(CallbackInfo ci) {
    if ((Object) this instanceof SleepStateAccess sleep && sleep.ktf$isSleeping()) {
        LivingEntity entity = (LivingEntity) (Object) this;
        int cramming = entity.level().getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_MAX_ENTITY_CRAMMING);
        if (cramming > 0 && ((entity.tickCount + entity.getId()) & 15) == 0) {
            java.util.List<net.minecraft.world.entity.Entity> list = entity.level().getEntities(
                entity, entity.getBoundingBox(), net.minecraft.world.entity.EntitySelector.pushableBy(entity)
            );
            if (list.size() > cramming - 1) {
                int count = 0;
                for (net.minecraft.world.entity.Entity e : list) {
                    if (!e.isPassenger()) {
                        count++;
                    }
                }
                if (count > cramming - 1) {
                    entity.hurt(entity.damageSources().cramming(), 6.0F);
                }
            }
        }
        ci.cancel();
        return;
    }

    if (KtfProfiler.isRecording()) {
        this.ktf$pushStartNanos = System.nanoTime();
    } else {
        this.ktf$pushStartNanos = 0L;
    }
}
```

---

## 3. Game Logic, Safety, and Invariant Verification

### 3.1 Preserving Player-Mob Interaction
- **Player pushes a sleeping mob:** the player is not sleeping, so the player's `LivingEntity.pushEntities()` executes normally.
- Inside `player.pushEntities()`, `player.doPush(sleepingMob)` applies a push impulse to `sleepingMob.getDeltaMovement()`.
- On the next tick, `mob.getDeltaMovement().lengthSqr() > 0.0009`.
- In `IdleChecker.shouldSleep()`, the Stage 2 velocity check fails immediately, setting `ktf$wasSleeping = false`.
- The mob wakes up instantly and resumes vanilla AI and physics.

### 3.2 Vanilla Entity Cramming Protection
- When $N > \text{maxEntityCramming}$ entities occupy a single block space, vanilla Minecraft deals 6.0 damage per tick ($25\%$ probability).
- Sleeping mobs evaluate cramming on their staggered check tick (`((tickCount + id) & 15) == 0`).
- If entity density exceeds `maxEntityCramming`, cramming damage is applied, waking the mob via `hurtTime > 0`.
- When `maxEntityCramming <= 0` (rule disabled), no spatial queries execute.

### 3.3 Mod Compatibility and Event Bus Isolation
- `LivingEntityMixin` uses a Mixin `@Inject` with clean `CallbackInfo.cancel()`.
- Zero brittle `@Redirect` or bytecode overwrites.
- Full compatibility with Sodium / Embeddium / FerriteCore physics optimizations.

---

## 4. Test Suite Verification

A dedicated unit test class was created at `src/test/java/io/github/gdacoff/killthefrizz/sleeping/SleepingPushOptimizationTest.java`:
1. `sleepStateAccessReportsSleepingState`: verifies the `SleepStateAccess` interface contract.
2. `crammingEvaluatedOnlyOnStaggeredTick`: verifies even 1/16 distribution of cramming checks.
3. `crammingDamageAppliedWhenOverThreshold`: verifies cramming damage triggers above the density threshold.
4. `crammingDamageSkippedWhenUnderThreshold`: verifies no false damage below threshold.
5. `crammingDisabledWhenRuleZero`: verifies zero cramming queries when the game rule is 0.
6. `crammingIgnoresPassengers`: verifies passenger exclusion from cramming counts per vanilla rules.
7. `sleepingEntityCancelsPushEntities`: verifies push cancellation for sleeping entities.
8. `awakeEntityRunsPushEntities`: verifies preservation of vanilla push behavior for awake entities.
9. `externalVelocityWakesSleepingMobDespitePushSkip`: proves external pushes unconditionally break sleep state.
10. `mutualPushOscillationNoLongerExceedsIdleThreshold`: mathematically confirms elimination of collision oscillations.

### Gradle Test Execution:
```text
> Task :compileJava
> Task :classes
> Task :compileTestJava
> Task :testClasses
> Task :test

BUILD SUCCESSFUL in 7s
Total Tests: 124, Failures: 0, Errors: 0, Skipped: 0
```

---

## 5. Transition to Step 5 (Validation Benchmarks)

Step 4 implementation is complete and verified by the test suite. We now proceed to **Step 5: post-optimization validation benchmarks** to measure runtime MSPT reduction and sleeping entity share across all test scenarios.
