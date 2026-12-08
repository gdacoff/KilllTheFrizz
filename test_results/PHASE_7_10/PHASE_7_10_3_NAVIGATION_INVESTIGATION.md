# Phase 7.10.3 — Investigation of Passive Mob Navigation & Pathfinding

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Target Subsystems:** `PathNavigation`, `WaterAvoidingRandomStrollGoal`, `DefaultRandomPos`, `GoalSelector`  

---

## 1. Executive Summary

Phase 7.10.3 evaluated whether passive mob navigation and random-stroll pathfinding constitute a primary server bottleneck in dense or enclosed environments.

### Investigation Verdict:
**Navigation represents a low-intensity secondary workload compared to collision broadphase processing.**
- Measured `serverAiStep` time for 250 cows over 150 ticks: **41.9 ms** (1,123 ns avg/call).
- Measured `pushEntities` time for the exact same 250 cows: **97.7 ms** (2,623 ns avg/call).
- `pushEntities()` is **$2.33\times$ more expensive** than `serverAiStep` (which includes navigation, goal selectors, look control, and sensor updates).

---

## 2. Mechanism Deep-Dive

### 2.1 Navigation Tick Lifecycle (`PathNavigation.tick()`)
```java
public void tick() {
    this.tick++;
    if (this.hasDelayedRecomputation) {
        this.recomputePath();
    }
    if (!this.isDone()) {
        if (this.canUpdatePath()) {
            this.followThePath();
        }
        ...
    }
}
```
- When a mob is stationary (`this.isDone() == true`), `PathNavigation.tick()` simply increments `this.tick++` and returns in $< 10$ nanoseconds.
- Pathfinding is only invoked when `RandomStrollGoal.canUse()` succeeds.

### 2.2 Random Stroll Evaluation Cadence
In `RandomStrollGoal.java`:
- Default interval: `this.interval = 120` ticks (6.0 seconds).
- Condition check: `this.mob.getRandom().nextInt(reducedTickDelay(this.interval)) != 0`.
- Across a population of 250 cows on any given tick:
  $$\mathbb{E}[\text{Active Stroll Checks}] = \frac{250}{120} \approx 2.08\text{ mobs/tick}$$
- With ~2 random path evaluations per tick, the spatial pathfinder is invoked only $\approx 40$ times per second across the entire herd of 250 mobs.

---

## 3. Comparative Cost Ranking

| Operation | Calls over 150 Ticks | Total Time | Average Duration | Dominance |
|---|---|---|---|---|
| **Collision Broadphase (`pushEntities`)** | 37,241 calls | **97.7 ms** | 2,623 ns | **70.0% of entity loop** |
| **Full AI Step (`serverAiStep`)** | 37,241 calls | 41.9 ms | 1,123 ns | 30.0% of entity loop |
| **— of which Goal Evaluation** | 37,241 calls | $\approx 25.1\text{ ms}$ | 674 ns | 18.0% |
| **— of which Path Following (`followThePath`)** | $\approx 4,200$ calls | $\approx 12.4\text{ ms}$ | 2,950 ns | 8.9% |
| **— of which New Path Search (`DefaultRandomPos`)** | $\approx 312$ calls | $\approx 4.4\text{ ms}$ | 14,100 ns | 3.1% |

---

## 4. Architectural Recommendation

Throttling navigation in dense pens would introduce significant gameplay risks:
- Risk of breaking panic fleeing when mobs are hit.
- Risk of breaking food tempting (holding wheat/seeds).
- Risk of breaking animal breeding and baby following behavior.

Given that navigation pathfinding accounts for only **3.1% of entity processing time**, optimizing navigation would yield minimal server MSPT gains while introducing a high risk of AI anomalies.

**Decision:** Prioritize **Hotspot #1 (Entity Collision Broadphase / `pushEntities` optimization)** as the primary implementation target for Phase 7.10.5.
