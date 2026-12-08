# Phase 7.4 — Mixin Injection and Hook Specification

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 / NeoForge 21.1.265 / Java 21  
**Safety Standard:** `mixin-safety-audit` (strict ban on `@Redirect`, MixinExtras preferred)  

This document provides a detailed specification of integration points for the five subsystems of the Phase 7.4 architecture.

---

## 1. Injection Summary Map

| Minecraft Class | Method | Injection Type | Target Operation | Subsystem |
|---|---|---|---|---|
| `net.minecraft.world.entity.Mob` | `serverAiStep()` | `@Inject(at=@At("HEAD"), cancellable=true)` | Cancel AI goals and navigation | AI Sleep Manager |
| `net.minecraft.world.entity.npc.Villager` | `customServerAiStep()` | `@Inject(at=@At("HEAD"), cancellable=true)` | Throttle villager Brain | AI Sleep Manager |
| `net.minecraft.world.entity.ai.Brain` | `tickSensors(ServerLevel, E)` | `@WrapOperation(at=@At(value="INVOKE", target="Lnet/minecraft/world/entity/ai/sensing/Sensor;tick(...)V"))` | Freeze POI/bed lookups | AI Sleep Manager |
| `net.minecraft.world.entity.LivingEntity` | `pushEntities()` | `@WrapOperation(at=@At(value="INVOKE", target="Lnet/minecraft/world/entity/LivingEntity;doPush(Lnet/minecraft/world/entity/Entity;)V"))` | Damp mutual pushing of sleeping mobs | Physics Sleep Manager |
| `net.minecraft.world.entity.LivingEntity` | `handleRelativeFrictionAndCalculateMovement(...)` | `@WrapOperation(at=@At(value="INVOKE", target="Lnet/minecraft/world/entity/LivingEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))` | Skip `move()` at zero velocity on solid support | Physics Sleep Manager |
| `net.minecraft.world.entity.Entity` | Fields | `@Unique` interface injection | Cache state flags | Entity State Tracker |

---

## 2. Detailed Injection Point Descriptions

### Injection 1: Goal AI Cancellation
- **Class:** `net.minecraft.world.entity.Mob`
- **Method:** `protected final void serverAiStep()`
- **Point:** `@At("HEAD")`, `cancellable = true`
- **Prototype code:**
  ```java
  @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
  private void ktf$onServerAiStep(CallbackInfo ci) {
      Mob mob = (Mob) (Object) this;
      if (AISleepManager.shouldSkipGoalAi(mob)) {
          mob.setNoActionTime(mob.getNoActionTime() + 1); // Vanilla despawn guard
          KtfStats.recordSkippedAiTick();
          ci.cancel();
      }
  }
  ```
- **Safety invariant:** `noActionTime` must be incremented on cancellation to guarantee vanilla despawn timer operation beyond 32 blocks.

---

### Injection 2: Villager Brain Throttling
- **Class:** `net.minecraft.world.entity.npc.Villager`
- **Method:** `protected void customServerAiStep()`
- **Point:** `@At("HEAD")`, `cancellable = true`
- **Prototype code:**
  ```java
  @Inject(method = "customServerAiStep", at = @At("HEAD"), cancellable = true)
  private void ktf$onVillagerCustomServerAiStep(CallbackInfo ci) {
      Villager villager = (Villager) (Object) this;
      if (AISleepManager.shouldThrottleVillager(villager)) {
          ci.cancel(); // Skips getBrain().tick() on intermediate ticks
      }
  }
  ```
- **Safety invariant:** Not invoked while trading with a player (`villager.isTrading()`), during raids, or during panic (`Activity.PANIC`).

---

### Injection 3: Sensor & POI Acquisition Optimization
- **Class:** `net.minecraft.world.entity.ai.Brain`
- **Method:** `private void tickSensors(ServerLevel level, E brainHolder)`
- **Point:** `@WrapOperation(method = "tickSensors", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/sensing/Sensor;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"))`
- **Prototype code:**
  ```java
  @WrapOperation(method = "tickSensors", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/sensing/Sensor;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"))
  private void ktf$wrapSensorTick(Sensor<?> sensor, ServerLevel level, LivingEntity entity, Operation<Void> original) {
      if (AISleepManager.canSkipSensor(sensor, entity)) {
          return; // Skip heavy POI / A* lookup
      }
      original.call(sensor, level, entity);
  }
  ```
- **Safety invariant:** Safe for Mixin chains of other mods (Lithium/Canary), as it uses `@WrapOperation` instead of fragile `@Redirect`.

---

### Injection 4: Mutual Push Damping (Solving the 250-Cow Problem)
- **Class:** `net.minecraft.world.entity.LivingEntity`
- **Method:** `protected void pushEntities()`
- **Point:** `@WrapOperation(method = "pushEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;doPush(Lnet/minecraft/world/entity/Entity;)V"))`
- **Prototype code:**
  ```java
  @WrapOperation(method = "pushEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;doPush(Lnet/minecraft/world/entity/Entity;)V"))
  private void ktf$wrapDoPush(LivingEntity self, Entity other, Operation<Void> original) {
      // Players ALWAYS push mobs
      if (other instanceof Player || self instanceof Player) {
          original.call(self, other);
          return;
      }
      // If BOTH mobs are sleeping in a pen — block mutual push impulse
      if (PhysicsSleepManager.isMutualResting(self, other)) {
          return; // Prevents velocity creep > 0.0004
      }
      original.call(self, other);
  }
  ```
- **Safety invariant:** Cramming damage (`maxEntityCramming`) is computed **before** `doPush()` at line 2886 of `LivingEntity.java` and remains completely vanilla.

---

### Injection 5: Stationary Move Bypass (Blocking Idle Voxel Collisions)
- **Class:** `net.minecraft.world.entity.LivingEntity`
- **Method:** `public Vec3 handleRelativeFrictionAndCalculateMovement(Vec3 deltaMovement, float friction)`
- **Point:** `@WrapOperation(method = "handleRelativeFrictionAndCalculateMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))`
- **Prototype code:**
  ```java
  @WrapOperation(method = "handleRelativeFrictionAndCalculateMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V"))
  private void ktf$wrapMove(LivingEntity self, MoverType type, Vec3 movement, Operation<Void> original) {
      if (PhysicsSleepManager.isStationaryOnGround(self, movement)) {
          // Mob is completely stationary on a solid block:
          // Skip chunk VoxelShape collision traversal
          self.setDeltaMovement(Vec3.ZERO);
          return;
      }
      original.call(self, type, movement);
  }
  ```
- **Safety invariant:** If the block underneath is broken (checked via `NeighborNotifyEvent`), the cache clears and the mob falls under standard vanilla physics.