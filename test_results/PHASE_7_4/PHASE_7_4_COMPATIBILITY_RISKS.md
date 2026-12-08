# Phase 7.4 — Mod Compatibility and Risk Assessment

**Project:** KilllTheFrizz  
**Platform:** Minecraft 1.21.1 / NeoForge 21.1.265 / Java 21  
**Standards:** `mixin-safety-audit`, `mc-game-logic-guard`  

This document describes an analysis of potential conflicts between the Phase 7.4 architecture and popular optimization and content mods in the NeoForge 1.21.1 ecosystem.

---

## 1. Compatibility with Optimization Mods

### 1. Lithium / Radon / Canary
- **Overlap area:** Entity collision optimization (`pushEntities`), AI goal ticking, chunk tracking.
- **Risk:** Lithium replaces vanilla chunk collision collections with its own spatial cache. If KillTheFrizz cancels `move()` entirely via `@Inject(cancellable=true)`, Lithium's collision cache could desync upon unexpected mob movement.
- **Mitigation strategy:**
  1. Use `@WrapOperation` from `MixinExtras` instead of hard cancellation. This lets Lithium wrap the call in turn, preserving internal invariants.
  2. Prohibit modifying the entity's `(x, y, z)` position while in `Physics Sleep`. If a mob receives an external displacement, it immediately wakes up and invokes the original `move()`.

### 2. FerriteCore
- **Overlap area:** CompoundTag compression and memory structure deduplication.
- **Risk:** Practically nonexistent. KillTheFrizz Phase 7.4 does not alter mob NBT serialization format.
- **Status:** Full compatibility.

### 3. Sodium / Embeddium / Iris
- **Overlap area:** Rendering and client-side entity culling.
- **Risk:** If the server puts a mob into `Physics Sleep` and zeroes `deltaMovement`, the client interpolation renderer (`lerpSteps`) must finish its step smoothly without stuttering.
- **Mitigation strategy:** The server continues synchronizing mob position upon entering sleep; client interpolation finishes normally.

---

## 4. Compatibility with Content AI Mods

### 1. Alex's Mobs, Ice and Fire, Mowzie's Mobs
- **Overlap area:** Custom entity classes with custom pathfinding (`AdvancedPathNavigate`), GeckoLib animations, and complex state machines.
- **Risk:** Custom mobs may override `customServerAiStep()` or invoke navigation directly from other methods.
- **Mitigation strategy:**
  1. **Strict Namespace Guard:** By default, `AI Sleep` and `Physics Sleep` apply **only to entities in the `minecraft:` namespace**.
  2. All third-party mod entities (e.g., `alexsmobs:*`) fall into `BLACKLISTED` status by default unless explicitly enabled by the user in a configuration whitelist.

### 2. Easy Villagers / More Villagers / MCA Reborn
- **Overlap area:** Modifications to `Villager` AI, trading interception, and inventories.
- **Risk:** MCA Reborn completely replaces `Villager` with its own `HumanoidEntity` class.
- **Mitigation strategy:**
  Injections into `Villager.customServerAiStep()` strictly target the vanilla class. When a villager is replaced by a third-party class, the injection simply does not apply without crashing (`require = 0`).

---

## 3. Critical Game Logic Invariants (Game Logic Guard)

| Game Mechanic | Potential Phase 7.4 Risk | Architectural Safeguard |
|---|---|---|
| **Max Entity Cramming** | Disabling suffocation damage in an overcrowded pen | `maxEntityCramming` evaluation in `pushEntities()` executes **before** mutual push filtering. In clusters > 24 mobs, cows still take cramming damage. |
| **Vanilla Despawn (32-128 blocks)** | Mobs remain stuck forever in sleep state | When skipping `serverAiStep()`, manual `noActionTime++` increment is preserved; vanilla despawning operates uninterrupted. |
| **Breaking blocks under a mob** | Mob floats in mid-air ("floating mob") | `BlockEvent.NeighborNotifyEvent` listens for block updates. If a block under a sleeping mob is removed, the `Physics Rest` flag clears immediately. |
| **Pistons and slime (Piston Physics)** | A piston cannot push a sleeping mob | `pistonMove` injects momentum directly into coordinates, clearing the resting state. |

---

## 4. Modular Emergency Kill Switches (Config Safeguards)

Each of the five Phase 7.4 subsystems must be controlled by an independent toggle in `killthefrizz-server.toml`:

```toml
[aiSleep]
enabled = true
throttleVillagerBrain = true
throttleSensors = true

[physicsSleep]
enabled = true
dampMutualPush = true
bypassStationaryMove = true

[adaptiveController]
enabled = true
minMsptForDeepSleep = 40.0
```

If a conflict arises with an uncommon mod, a server administrator can selectively disable the problematic subsystem (e.g., `physicsSleep.dampMutualPush = false`) without disabling the rest of the mod.