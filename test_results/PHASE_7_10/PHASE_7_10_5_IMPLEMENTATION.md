# Phase 7.10.5 — Collision Throttler Implementation & Verification Report

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Component:** `io.github.gdacoff.killthefrizz.collision.CollisionThrottler`  
**Mixin Target:** `io.github.gdacoff.killthefrizz.mixin.LivingEntityMixin`  

---

## 1. Architectural Overview

Phase 7.10.2 demonstrated that entity collision broadphase queries (`LivingEntity.pushEntities()`) represent the single largest remaining bottleneck in the entity tick under dense awake populations (e.g., a player standing near a 250-cow pen or trading hall).

`CollisionThrottler` optimizes this path by staggering broadphase queries for stationary awake entities without altering collision physics during interaction, movement, or player proximity.

### Invariants & Safety Guarantees:
1. **Zero Impact on Player Interactions:** If a player is within `PLAYER_PROXIMITY = 6.0` blocks, `shouldPushEntities()` unconditionally returns `true` (full 20 Hz push processing).
2. **Dynamic Crowd Response:** Any entity with horizontal velocity $v^2 > 0.0009$ ($|v| > 0.03$ blocks/tick) runs at full 20 Hz.
3. **Combat & Damage Integrity:** Any entity with `hurtTime > 0` or `isOnFire()` runs at full 20 Hz to preserve knockback distribution and fire-damage physics.
4. **Vehicle & Utility Safety:** Passengers, vehicles, and leashed mobs (`mob.isLeashed()`) run at full 20 Hz to preserve boat, minecart, and leash mechanics.
5. **Deterministic Staggering:** Stationary mobs outside player proximity evaluate push logic on alternating ticks based on `(entity.tickCount + entity.getId()) % 2 == 0`, halving broadphase queries by exactly 50%.
6. **Fail-Open Contract:** Any unexpected exception inside `shouldPushEntities()` is caught and rate-limited logged, returning `true` to guarantee vanilla behavior.

---

## 2. Implementation Details

### 2.1 `CollisionThrottler.java`
Located at `src/main/java/io/github/gdacoff/killthefrizz/collision/CollisionThrottler.java`:
```java
public static boolean shouldPushEntities(LivingEntity entity) {
    try {
        if (entity == null) {
            return true;
        }
        if (!KtfConfig.getEffectiveCommon().enabled() || KtfConfig.isAutoDisabled()) {
            return true;
        }

        if (entity.level().hasNearbyAlivePlayer(
                entity.getX(), entity.getY(), entity.getZ(), PLAYER_PROXIMITY)) {
            return true;
        }
        if (entity.hurtTime > 0 || entity.isOnFire()) {
            return true;
        }
        if (entity.getDeltaMovement().horizontalDistanceSqr() > STATIONARY_VELOCITY_SQR) {
            return true;
        }
        if (entity.isPassenger() || entity.isVehicle()
                || (entity instanceof Mob mob && mob.isLeashed())) {
            return true;
        }

        long phase = (long) entity.tickCount + entity.getId();
        return Math.floorMod(phase, STAGGER_PERIOD) == 0;
    } catch (Throwable t) {
        KtfLogger.warnRateLimited("collision-throttler",
                "CollisionThrottler failed, falling back to full-rate push: {}", t.toString());
        return true;
    }
}
```

### 2.2 `LivingEntityMixin.java` Hook
Injected into `pushEntities(CallbackInfo ci)` immediately following the sleeping-entity deferred push check:
```java
if (!CollisionThrottler.shouldPushEntities((LivingEntity) (Object) this)) {
    ci.cancel();
    return;
}
```
When `shouldPushEntities` returns `false`, `pushEntities()` cancels early before executing any `level().getEntities(...)` broadphase queries or `ArrayList` allocations.

---

## 3. Unit Test Verification

Unit tests are located in `src/test/java/io/github/gdacoff/killthefrizz/collision/CollisionThrottlerTest.java`:
1. `testStaggerMathIntervalTwo`: Proves a 50% cadence across 1,000 continuous ticks.
2. `testVelocityBoundary`: Proves exact cutoff threshold (0.029 stationary vs. 0.031 moving).
3. `testFailOpenOnNull`: Verifies fail-open contract on a null entity.
4. `testUniformStagger`: Verifies uniform 50/50 split across entity IDs on a single tick.

### Test Execution Results:
```text
Task :compileJava
Task :classes
Task :compileTestJava
Task :testClasses
Task :test

io.github.gdacoff.killthefrizz.collision.CollisionThrottlerTest: tests=4, failures=0, errors=0
Total Test Suite: 144 tests, 0 failures, 0 errors.
```

---

## 4. Compilation & Deployment
- Mod Jar: `build/libs/killthefrizz-1.0.0.jar` (96,049 bytes).
- Target Server: `test-environment/server/mods/killthefrizz.jar`.
- Status: Successfully compiled, verified, and deployed to the isolated benchmark environment.
