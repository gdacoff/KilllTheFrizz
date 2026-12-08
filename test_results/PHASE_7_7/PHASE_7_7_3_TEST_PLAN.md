# Phase 7.7.3 — Test Plan: Gameplay Regression and Compatibility Verification

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Branch:** `phase-7-core-sleepingentities` | **Base Commit:** `eb2408b`  
**Date:** 2026-11-02  
**Status:** DRAFT / IN PROGRESS

---

## 1. Objective and Scope

The objective of Phase 7.7.3 is comprehensive verification of gameplay behavior during execution of the **Sleeping Entity Push Deferral** optimization implemented in Phase 7.7.2.

The sleeping entity system must reduce idle computation while preserving authentic Minecraft 1.21.1 gameplay dynamics, physics invariants, mob interactions, and survival mechanics.

### Constraints and Rules
- STRICTLY NO code changes during the primary validation audit.
- No git commits or pushes.
- Preserve all existing benchmark results and user data.
- Execute exclusively in the isolated dedicated test environment `test-environment/server`.
- Full documentation of each scenario with empirical server observations.

---

## 2. Test Environment Architecture

- **Server Distribution:** NeoForge 21.1.265 DevLaunch Dedicated Server (`test-environment/server/start_benchmark_server.bat`).
- **Java Runtime:** Eclipse Temurin JDK 21.0.6+7-LTS (64-bit).
- **JVM Arguments:** `-Xms4G -Xmx4G -XX:+UseG1GC`.
- **Mod Environment:** KillTheFrizz (active branch `phase-7-core-sleepingentities`) + Spark profiler 1.10.124.
- **World State:**
  - `doDaylightCycle`: `false` (time set to 6000, noon).
  - `doWeatherCycle`: `false` (weather clear).
  - `doMobSpawning`: `false` (deterministic entity control).
  - `forceload`: active across coordinates `[-48, -48]` to `[48, 48]`.

---

## 3. Test Matrix and Verification Protocols

| Test ID | Scenario Description | Action / Stimulus | Expected Vanilla Invariant | Verification Mechanism |
|---|---|---|---|---|
| **TM-01** | **Player Interaction** | Player walks into sleeping cow / pushes it; player attacks sleeping cow | Push imparts velocity > 0.03, waking cow on next tick; attack causes `hurtTime > 0`, waking cow immediately | Position delta, velocity check, wakeup registration in `KtfProfiler` |
| **TM-02** | **Awake vs. Sleeping Entity Collision** | Awake moving cow collides with stationary sleeping cow | Moving cow runs `pushEntities()`, `doPush` imparts impulse to sleeping cow, waking it on next tick | Wakeup event capture, trajectory change |
| **TM-03** | **Dense Enclosure Dynamics** | 250 cows enclosed in a 16x16 glass pen | No permanent freezes or deadlocks; cows do not clip through walls; MSPT stays under 10 ms | Tick duration, boundary checks, entity count stability |
| **TM-04** | **Animal Feeding and Breeding** | Feeding 2 sleeping cows with wheat (`InLove > 0`) | `InLove > 0` triggers wakeup in Stage 4; cows pathfind to each other, breed, spawn a calf (`Age < 0`), calf stays awake | NBT `InLove`, `Age`, entity count increase (+1) |
| **TM-05** | **Leash Attachment and Dragging** | Attaching a lead from a sleeping mob to a fence or moving player | Leashed mobs (`isLeashed() == true`) rejected in Stage 2; mob follows leash physics without snapping | `Leash` tag check, velocity tracking |
| **TM-06** | **Boat and Minecart Transport** | Sleeping mob boards a boat or minecart | `isPassenger() == true` rejected in Stage 2; vehicle movement drives entity movement; entity does not sleep inside vehicle | `isPassenger()` check, vehicle movement |
| **TM-07A** | **Entity Cramming (Enabled)** | 30 cows in a 1x1 shaft with `maxEntityCramming = 24` | Entities above 24 take cramming suffocation damage (6.0F), damage sets `hurtTime > 0`, waking the entity | Entity count drops to 24, death logs in server output |
| **TM-07B** | **Entity Cramming (Disabled)** | 30 cows in a 1x1 shaft with `maxEntityCramming = 0` | Zero cramming damage; zero redundant spatial queries; mobs stay alive indefinitely | Entity count stays at exactly 30, zero damage events |
| **TM-08** | **World Save and Restart** | Forced world save (`save-all flush`), server stop, restart | Entities deserialize with exact positions, health, and NBT; `ktf$wasSleeping` cleanly recomputed at startup | Server startup logs, entity preservation check |
| **TM-09** | **Nether Portal Transfer** | Sleeping mob pushed into an active Nether portal | Mob transfers to Nether dimension (`dim -1`); portal cooldown set; mob wakes during and after transfer | Dimension query, portal tags |
| **TM-10** | **Explosion and External Damage** | Summoning primed TNT or creeper near a sleeping cow | Explosion deals damage and knockback; cow wakes immediately from `hurtTime > 0` and velocity; panic AI starts | Damage logs, panic goal execution |

---

## 4. Execution Methodology

1. **Automated Server Harness:** Dedicated Python test runner will interact with server stdin and stdout streams.
2. **Command Sequence:** Each test executes in a dedicated cleared zone with explicit pre- and post-stimulus state logging.
3. **Telemetry Collection:** Server logs, Spark diagnostics, and `KtfProfiler` output will be parsed and recorded in `PHASE_7_7_3_GAMEPLAY_RESULTS.md`.
4. **Discrepancy Analysis:** Any divergence between vanilla behavior and KillTheFrizz behavior will be cataloged and evaluated in `PHASE_7_7_3_REGRESSION_REPORT.md`.
