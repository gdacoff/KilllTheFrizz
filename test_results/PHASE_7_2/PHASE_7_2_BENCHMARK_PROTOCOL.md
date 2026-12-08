# Phase 7.2 — Reproducible Benchmark Protocol: SAFE vs OFF

**Project:** KilllTheFrizz  
**Module Under Test:** `SleepingEntities`  
**Platform:** Minecraft 1.21.1 / NeoForge 21.1.265 / Java 21  
**Profiling Tool:** Spark 1.10.124-neoforge  

---

## 1. Scientific Protocol and Integrity Guard (`mc-benchmark-integrity`)

To eliminate random fluctuations, OS throttling, and uneven JIT C2 compiler warmup, strict rules are enforced:

1. **Test environment isolation:**
   - Testing is conducted on a dedicated local server (`test-environment/server/`).
   - Game world: superflat (`generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:stone","height":3},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}`).
   - Freeze time: `/gamerule doDaylightCycle false` and `/time set noon`.
   - Freeze weather: `/gamerule doWeatherCycle false` and `/weather clear`.
   - Disable random spawns: `/gamerule doMobSpawning false`.
2. **Load fixation:**
   - Mob pool: exactly **250 adult cows** (`cow`), enclosed in a 16x16 transparent cube at Y=65.
   - The `{PersistenceRequired: 1b}` tag prevents unintended despawns during measurement.
   - Observer position: player in spectator mode fixed at coordinates `0, 70, 0` (distance to pen center is exactly 40 blocks, strictly exceeding `sleepRadius = 16`).
3. **Mandatory JVM warmup (JIT C2 Warmup):**
   - Before starting measurement, the server must run for at least **1200 ticks (60 seconds)** under target load.
   - During warmup, the HotSpot JIT compiler compiles and inlines `Mob.serverAiStep()`, `IdleChecker.shouldSleep()`, and NeoForge EventBus calls.
4. **Measurement sample size:**
   - At least **1200 ticks** (1 minute at 20 TPS) per mode (`SAFE` and `OFF`).
5. **Statistical rigor:**
   - Drawing conclusions solely from mean MSPT (`Mean`) is prohibited.
   - Latency percentiles must be collected: **P50 (median)**, **P95 (tail latency)**, **P99 (micro-spikes)**.
   - Garbage collector (GC) pauses must be recorded via `/spark gc`.

---

## 2. Step-by-Step Measurement Procedure

### Phase A. Baseline Measurement (OFF Mode)

1. **Prepare the server:**
   ```bash
   python tools/validation/scripts/setup_test_environment.py off
   ```
2. **Start the test server:**
   Run:
   `test-environment/server/start_benchmark_server.bat` (Windows) or `.sh` (Linux).
3. **Connect to the server:**
   Join the game at `localhost:25565`.
4. **Initialize the environment (execute in server console or chat):**
   ```text
   /gamerule doDaylightCycle false
   /gamerule doWeatherCycle false
   /gamerule doMobSpawning false
   /time set noon
   /weather clear
   /kill @e[type=!player]
   /fill -8 64 32 8 67 48 glass outline
   /fill -7 64 33 7 64 47 grass_block
   /gamemode spectator @p
   /teleport @p 0 70 0 0 0
   ```
5. **Spawn 250 cows:**
   Spawn mobs at the center of the pen `(0, 65, 40)`:
   ```text
   /execute positioned 0 65 40 run summon cow ~ ~ ~ {Age:0,PersistenceRequired:1b}
   ```
   *(Repeat until reaching 250 cows. Count verification: `/execute if entity @e[type=cow]`)*.
6. **JIT Warmup (60 seconds):**
   Wait 60 seconds.
7. **Start Spark Measurement (Baseline):**
   ```text
   /spark sampler --timeout 60
   /spark tickmonitoring --threshold 40
   ```
8. **Record results:**
   - Once the timer completes, Spark will output a link to the online report (save the URL).
   - Request the tick summary:
     ```text
     /spark health --memory
     ```
   - Request KillTheFrizz statistics:
     ```text
     /killthefrizz stats
     ```
   - Save the measurement log to `results/benchmark_off_log.txt`.

---

### Phase B. Optimization Measurement (SAFE Mode)

1. **Switch to SAFE mode:**
   ```text
   /killthefrizz preset SAFE
   /killthefrizz config reload
   ```
   *(Or stop the server, run `python tools/validation/scripts/setup_test_environment.py safe`, and restart)*.
2. **Verify sleep mode activation:**
   Run:
   ```text
   /killthefrizz stats
   ```
   Verify that:
   - `Sleeping entities (last published)` is around **240–250**.
   - `Skipped AI ticks` continuously increases at ~5000 ticks/sec.
3. **JIT Warmup (60 seconds):**
   Wait 60 seconds for the optimized execution path to stabilize.
4. **Start Spark Measurement (SAFE Mode):**
   ```text
   /spark sampler --timeout 60
   /spark tickmonitoring --threshold 40
   ```
5. **Record results:**
   - Copy the generated Spark URL.
   - Capture metrics:
     ```text
     /spark health --memory
     /killthefrizz stats
     ```
   - Save the measurement log to `results/benchmark_safe_log.txt`.

---

## 3. Automated Processing and Result Comparison

After saving the measurement logs, run the analysis utility:

```bash
python tools/validation/scripts/parse_benchmark_results.py results/benchmark_safe_log.txt results/benchmark_off_log.txt results/
```

The script automatically:
1. Computes exact latency quantiles: Mean, P50, P95, P99, Min, Max, StDev.
2. Calculates MSPT reduction delta and percentage savings.
3. Generates reports:
   - `results/benchmark_comparison.json`
   - `results/benchmark_comparison.csv`
4. Produces a ready-to-use comparison table for the report.

---

## 4. Measurement Validity Checklist

Before approving results, check off every item:
- [ ] Was the cow count identical (exactly 250) in both tests?
- [ ] Did the player distance match (exactly 40 blocks)?
- [ ] Was the 60-second warmup observed before starting measurement?
- [ ] Were there no background OS tasks (updates, disk indexing) running during measurement?
- [ ] Does the Spark flame graph reflect a reduced share of `serverAiStep` in total tick time?