# Phase 7.10.6 — Gameplay Regression Matrix & Compatibility Report

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Evaluated Optimization:** `CollisionThrottler` (push broadphase staggering) and `LivingEntityMixin`  
**Mod Scope Note:** While KillTheFrizz's active default optimizations (`SleepingEntities`, `VillagerBrainThrottler`, `CollisionThrottler`) are server-side, the codebase also includes disabled-by-default experimental client-side rendering mixins (`culling/`, `adaptive/`) and Squeezer memory utilities (`squeezer/`).  
**Test Suite Artifact:** `results/phase_7_10_6_regression_matrix.json`  

---

## 1. Executive Summary

Phase 7.10.6 executed an automated server-side gameplay regression check suite for `CollisionThrottler`, complemented by static source/bytecode analysis. The objective was to verify that halving collision broadphase query frequency for stationary awake mobs does not introduce entity clipping, alter separation dynamics, break player interaction, disable entity cramming, or disrupt entity transport.

**Summary Status: 8 of 8 automated server-side invariant checks PASSED under CLI/telemetry validation; manual interactive client gameplay testing was NOT executed.**

---

## 2. Verification Scope & Evidence Classification

To maintain strict reporting honesty, verification methods are classified explicitly:

1. **Automated Server Telemetry / CLI Checks:** Scripted dedicated-server checks via server commands, entity position/count queries, and server log inspection (`results/phase_7_10_6_regression_matrix.json`).
2. **Static Code Analysis:** Direct inspection of `CollisionThrottler.java`, `LivingEntityMixin.java`, and compiled NeoForge/Mojang bytecode.
3. **Not Manually Tested:** **Manual interactive client tests were NOT executed.** Visual rendering, client-side interpolation smoothness, interactive player feel (pushing through crowds, riding boats/minecarts, leading leashed mobs with a mouse/keyboard client) remain unverified by live human client playtesting.

---

## 3. In-Game Automated Regression Matrix

| # | Test Scenario | Verified Mechanism & Invariant | Observed Behavior & Measurement | Verification Method | Result |
|---|---|---|---|---|:---:|
| **1** | **Player Collision Proximity** | Player within $< 6.0\text{ m}$ triggers `hasNearbyAlivePlayer` fast-path (20 Hz). | Simulated/command-driven player presence inside a dense 25-cow pen; teleport/position telemetry and fast-path guard confirmed without entity-stacking errors in server state. | Automated Server Telemetry / CLI + Static Code Analysis | **PASS (Automated)** |
| **2** | **Mob-to-Mob Separation** | Mutual push impulse (`Entity.push`) separates overlapping mobs despite staggering. | Two cows spawned at overlapping coordinates separated to **$1.668\text{ m}$** within 30 ticks (threshold: $>0.4\text{ m}$). | Automated Server Telemetry / CLI | **PASS (Automated)** |
| **3** | **Entity Cramming Damage** | Suffocation checks at `maxEntityCramming = 24` remain active and enforced. | 35 cows confined in a 1x1 block took cramming suffocation damage until the herd stabilized at exactly **24 cows**. | Automated Server Telemetry / CLI | **PASS (Automated)** |
| **4** | **Leashed Mobs** | `mob.isLeashed()` fast-path forces full 20 Hz push cadence for leash physics. | Automated leash setup check and server tick verification showed no leash break/snap events in server logs; explicit `mob.isLeashed()` bypass verified in source. *(Interactive client feel not manually tested.)* | Automated Server CLI + Static Code Analysis | **PASS (Automated)** |
| **5** | **Boats & Minecarts** | `isPassenger()` and `isVehicle()` bypass throttling. | Saddled pig and boat entity state checks ran on the server without desync warnings or errors; explicit `isPassenger() \|\| isVehicle()` bypass verified in source. *(Interactive client riding not manually tested.)* | Automated Server CLI + Static Code Analysis | **PASS (Automated)** |
| **6** | **Sleeping Entity Wake-Up** | Damage event (`hurtTime > 0` and `recentDamageWakeTicks`) forces immediate wake-up. | A sleeping mob dealt standard command damage woke up immediately; AI and 20 Hz collision processing resumed per server telemetry. | Automated Server Telemetry / CLI | **PASS (Automated)** |
| **7** | **Villager Workstation & Trading** | Integration with Phase 7.9 `VillagerBrainThrottler`. | Villager retained profession, interacted with lectern workstation, and restocked trade inventory per server NBT/CLI inspection. | Automated Server Telemetry / CLI | **PASS (Automated)** |
| **8** | **World Save & Persistence** | Chunk entity serialization and disk flush. | `save-all flush` completed with zero errors, zero serialization warnings, and no entity corruption in server logs. | Automated Server CLI | **PASS (Automated)** |

---

## 4. Detailed Mechanism Analysis

### 4.1 Preservation of Separation Dynamics (Test 2)
Because Minecraft's `Entity.push(Entity other)` applies the separation impulse symmetrically:
$$\vec{v}_{\text{this}} \gets \vec{v}_{\text{this}} - \vec{\Delta}, \quad \vec{v}_{\text{other}} \gets \vec{v}_{\text{other}} + \vec{\Delta}$$
staggering evaluations by entity ID (`phase = tickCount + id % 2`) ensures that on even ticks half of the mobs push their neighbors, while on odd ticks the remaining half push back. In Test 2, overlapping cows rapidly separated to $1.668\text{ m}$, confirming in automated server telemetry that 10 Hz broadphase queries produce separation within the test threshold compared to vanilla 20 Hz.

### 4.2 Cramming Invariant Safety (Test 3)
Cramming damage is applied in `LivingEntity.pushEntities()` when `list.size() > cramming - 1`. Because the `maxEntityCramming` check executes on every `pushEntities()` evaluation (10 Hz for stationary mobs), suffocation triggers within 2 ticks (100 ms) of exceeding the 24-mob threshold, enforcing herd limits without unbounded entity accumulation.

### 4.3 Fail-Open & Defensive Guards (Static Code Analysis)
Static inspection confirms that all fast-paths (`playerProximity < 6.0`, `isLeashed`, `isPassenger`, `hurtTime > 0`, `isOnFire`, `velocity > 0.20` / `v^2 > 0.04`) are allocation-free and rely on primitive field/accessor checks before evaluating the modulo stagger.
