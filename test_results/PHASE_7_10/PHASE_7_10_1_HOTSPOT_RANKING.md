# Phase 7.10.1 — Post-7.9 Hotspot Ranking

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Objective:** Identify and prioritize remaining entity processing bottlenecks  

---

## 1. Hotspot Ranking Matrix

| Rank | Bottleneck Subsystem | Target Methods | Measured CPU Cost (150 Ticks) | Optimization Potential | Complexity | Gameplay Risk | Recommendation |
|:---:|---|---|:---:|:---:|:---:|:---:|:---:|
| **#1** | **Entity Collision Broadphase & Pushing** | `LivingEntity.pushEntities()`, `Level.getEntities()`, `doPush()` | **97.7 ms** on 250 cows (70% of entity tick) | **High (40–60%)** | Medium | Low | **PRIMARY TARGET (Phase 7.10.2 / 7.10.5)** |
| **#2** | **Passive Mob Navigation & Pen Wandering** | `PathNavigation.tick()`, `RandomStroll.tick()` | **41.9 ms** on 250 cows | Medium (20–30%) | High | Medium | Secondary Investigation (Phase 7.10.3) |
| **#3** | **Residual Active Villager Brain Load** | `Brain.startEachNonRunningBehavior()` | **383.6 ms** across 40 villagers | Medium (15–25%) | High | High | Stabilized in 7.9; keep in reserve |
| **#4** | **Entity List Allocation Churn** | `Level.getEntities()` $\to$ `new ArrayList()` | Thousands of allocations/tick | Medium (GC pressure) | Low | Low | Synergizes with Bottleneck #1 |

---

## 2. Deep-Dive Analysis: Bottleneck #1 — `pushEntities()` Dominance

### Empirical Data
In Workload 1 (250 cows in a 5x5 pen):
- `pushEntities()`: **97.7 ms** (2,623 ns avg/call across 37,241 calls).
- `serverAiStep()`: **41.9 ms** (1,123 ns avg/call).
- `pushEntities()` consumes **2.33x more CPU time** than AI navigation, goals, and sensor updates combined.

### Why Is `pushEntities()` So Expensive?
1. **Pairwise $O(N^2)$ Complexity:** Every living entity runs `level().getEntities(this, this.getBoundingBox(), pushableBy(this))` every tick. With 250 cows in a confined space, this produces $250 \times 250 = 62,500$ checks every tick ($1,250,000$ per second).
2. **Allocation Churn:** Every entity call creates `new ArrayList()` inside `Level.getEntities()`. 250 calls/tick $= 5,000$ list allocations per second in Eden space.
3. **Double-Push Duplication:** When Cow A processes Cow B, `doPush(B)` pushes both A and B. When Cow B ticks later in the same tick, `doPush(A)` pushes both B and A a second time. Collision physics impulse is computed and applied twice per colliding pair.

---

## 3. Sub-Phase Execution Plan

- **Phase 7.10.2:** Conduct an in-depth source-level investigation of entity collision broadphase (`pushEntities()`).
- **Phase 7.10.3:** Conduct an investigation of passive mob navigation (`PathNavigation`).
- **Phase 7.10.4:** Profile secondary hotspots.
- **Phase 7.10.5:** Implement targeted optimization for **Bottleneck #1** (collision broadphase / push optimization).
