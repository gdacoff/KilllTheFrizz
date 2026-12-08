# Phase 7.2 — In-Game Manual Testing Guide (9 Scenarios)

**Project:** KilllTheFrizz  
**Module:** `SleepingEntities` (Phase 7.1 Hardened)  
**Tool:** Dedicated server `test-environment/server/`  

This document provides a step-by-step guide for manually verifying 9 critical Minecraft game-logic scenarios. No scenario is marked as passed ("PASS") until it is verified in practice on a running client/server.

---

## Scenario 1: Natural Despawn

### Initial Conditions:
- Time: midnight (`/time set midnight`), difficulty Hard (`/difficulty hard`), natural spawning disabled (`/gamerule doMobSpawning false`).
- Mod mode: `SAFE` (`/killthefrizz preset SAFE`).

### Procedure:
1. Place the player at `0, 65, 0`.
2. Spawn 3 groups of hostile zombies without name tags:
   - **Group 1 (distance 20 blocks):** `/summon zombie 0 65 20 {PersistenceRequired:0b}`
   - **Group 2 (distance 45 blocks):** `/summon zombie 0 65 45 {PersistenceRequired:0b}` and 2 more zombies at `5 65 45` and `-5 65 45`.
   - **Group 3 (distance 140 blocks):** `/summon zombie 0 65 140 {PersistenceRequired:0b}`
3. Observe for 60 seconds (1200 ticks).

### Expected Vanilla Behavior:
- Group 3 (> 128 blocks): despawns immediately on the next tick.
- Group 2 (45 blocks): within the probabilistic despawn zone (> 32 blocks). Every tick `noActionTime` is incremented in `MobMixin`. Once `noActionTime > 600`, a 1/800 per-tick despawn chance engages. All Group 2 zombies should despawn within 800–2400 ticks.
- Group 1 (20 blocks): within < 32 blocks, zombies do not despawn.

### What to Record:
- Check command: `/execute if entity @e[type=zombie]`.
- `/killthefrizz stats` counter (`Skipped AI ticks` should increase while Group 2 zombies are alive).

### Criteria:
- **PASS:** Zombie at 140 blocks disappears immediately; zombies at 45 blocks disappear within 1–2 minutes; zombie at 20 blocks remains alive.
- **FAIL:** Zombies at 45 blocks do not despawn after 3000 ticks (`noActionTime` freeze bug).

---

## Scenario 2: Player Proximity Wakeup

### Initial Conditions:
- Player stands at `0, 65, 0`. Mode `SAFE`.
- 10 cows (`PersistenceRequired:1b`) spawned at `0, 65, 25`.
- Distance 25 blocks > `sleepRadius` (16 blocks).

### Procedure:
1. Verify sleep: `/killthefrizz stats` -> `Sleeping entities (last published)` shows 10.
2. Player approaches cows to `0, 65, 12` (distance 13 blocks < 16).
3. Verify wakeup.

### Expected Vanilla Behavior:
- Cows wake up immediately upon crossing the 16-block boundary and resume head movement and animations.

### What to Record:
- In `/killthefrizz stats`, `Sleeping entities (current tick)` drops to `0`.
- Under `Top idle rejection reasons`, `PLAYER_NEARBY` rises rapidly.

### Criteria:
- **PASS:** All 10 cows are active, `PLAYER_NEARBY` increments by 10 each tick while the player is nearby.
- **FAIL:** Cows remain asleep closer than 16 blocks.

---

## Scenario 3: Navigation Wakeup

### Initial Conditions:
- Cows are sleeping 25 blocks away from the player.

### Procedure:
1. Player equips wheat in their main hand and holds it.
2. Cows notice the food and pathfind toward the player.

### Expected Vanilla Behavior:
- Thanks to the `!mob.getNavigation().isDone()` check in Tier 1, a sleeping mob wakes up **on the exact tick** the navigator creates a path to the wheat.
- Cows begin walking toward the player immediately without a 1-second reaction delay.

### What to Record:
- Mob reaction to holding wheat.
- Appearance of the `NAVIGATING` rejection reason in `/killthefrizz stats`.

### Criteria:
- **PASS:** Cows walk toward the wheat smoothly and immediately.
- **FAIL:** 1–20 tick delay before starting to move toward the wheat.

---

## Scenario 4: Explosion Wakeup

### Initial Conditions:
- 5 cows sleeping in a pen at `0, 65, 25`.
- TNT placed at `4, 65, 25`.

### Procedure:
1. Ignite TNT: `/summon tnt 4 65 25 {Fuse:20}`.
2. Observe detonation.

### Expected Vanilla Behavior:
- `ExplosionEvent.Detonate` computes a bounding AABB `[0, 32]`.
- All mobs receive forced wakeup `wakeUp(mob, 40)`.
- Cows panic, emit hurt/panic sounds, and scatter in all directions.

### What to Record:
- `FORCE_AWAKE` counter in `/killthefrizz stats`.
- Panicked mob behavior for at least 40 ticks (2 seconds).

### Criteria:
- **PASS:** All surviving cows near the explosion panic and run.
- **FAIL:** Cows remain frozen asleep immediately after the explosion.

---

## Scenario 5: Named Mob Persistence

### Initial Conditions:
- Player at `0, 65, 0`.

### Procedure:
1. Spawn a named mob at 40 blocks distance:
   ```text
   /summon zombie 0 65 40 {CustomName:'"TestBessie"',PersistenceRequired:0b}
   ```
2. Verify that the zombie falls asleep (distance from player > 16 blocks).
3. Player teleports 200 blocks away: `/teleport @p 0 70 240`.
4. Wait 2000 ticks (100 seconds).
5. Player returns: `/teleport @p 0 70 40`.

### Expected Vanilla Behavior:
- A named mob is immune to despawning in vanilla (`mob.hasCustomName()`).
- The mob must remain in place.

### Criteria:
- **PASS:** `/execute if entity @e[name="TestBessie"]` returns `1`.
- **FAIL:** The mob despawned.

---

## Scenario 6: Leashed Mob Protection

### Initial Conditions:
- Fence at `0, 65, 20`.

### Procedure:
1. Spawn a cow at `0, 65, 22` and attach it to the fence with a Lead.
2. Player moves back 30 blocks (`0, 65, -10`).
3. Check mod status: `/killthefrizz stats`.

### Expected Vanilla Behavior:
- The `mob.isLeashed()` check in Tier 1 excludes a leashed mob from sleeping.
- The lead does not sag through the ground or snap due to client-server physics desync.

### What to Record:
- In `/killthefrizz stats` rejection reasons, `PASSENGER_OR_LEASHED` increments.

### Criteria:
- **PASS:** The leashed cow never sleeps, and the lead remains stable.
- **FAIL:** The cow fell asleep, or the lead snapped/disappeared.

---

## Scenario 7: PersistenceRequired Protection

### Initial Conditions:
- Hostile mob with `PersistenceRequired: 1b` at 50 blocks distance:
  ```text
  /summon skeleton 0 65 50 {PersistenceRequired:1b}
  ```

### Procedure:
1. Verify that the skeleton falls asleep (`Skipped AI ticks` increases).
2. Move 150 blocks away, wait 2000 ticks, and return.

### Expected Vanilla Behavior:
- The skeleton may sleep to save MSPT, but despawning is blocked by the `persistenceRequired` flag.

### Criteria:
- **PASS:** Skeleton is still present upon return.
- **FAIL:** Skeleton disappeared.

---

## Scenario 8: Dimension Change

### Procedure:
1. Build a Nether portal.
2. Push a sleeping entity (e.g., sheep or cow) into the portal.
3. Follow it through the portal.

### Expected Vanilla Behavior:
- The mob appears properly in the Nether, wakeup timers re-initialize cleanly, and the server does not crash with `NullPointerException` or `ConcurrentModificationException`.

### Criteria:
- **PASS:** Mob is found in the Nether, server remains stable.
- **FAIL:** Server crash or entity lost in limbo.

---

## Scenario 9: Third-party AI / Blacklist Invariant (Boss & Third-Party Mob Isolation)

### Procedure:
1. Spawn a Warden or Wither at 40 blocks distance:
   ```text
   /summon warden 0 65 40
   ```
2. Check `/killthefrizz stats`.

### Expected Vanilla Behavior:
- The entity is blocked by the blacklist (`entityBlacklist`) or by namespace (for third-party mods).
- In stats, the `BLACKLISTED` counter increments.

### Criteria:
- **PASS:** Boss does not fall asleep, seeks targets, and `BLACKLISTED` increments.
- **FAIL:** Boss fell asleep and fails to react to surroundings.