# Phase 7.10.9.2 — Collision & Cramming Semantics Audit

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Disassembly Source:** `neoforge-21.1.265.jar` -> `net.minecraft.world.entity.LivingEntity`  

---

## 1. Disassembly of Vanilla `LivingEntity.pushEntities()`

Bytecode decompilation of Mojang 1.21.1 (`javap -c -p`) reveals the exact structure of `pushEntities()`:

```text
protected void pushEntities():
  1. If level.isClientSide:
     - Query pushable Players within bounding box
     - Push player
     - Return
  2. If !level.isClientSide (SERVER THREAD):
     - List<Entity> list = level.getEntities(this, getBoundingBox(), EntitySelector.pushableBy(this))
     - If list.isEmpty(): return
     - int cramming = level.getGameRules().getInt(RULE_MAX_ENTITY_CRAMMING)
     - If cramming > 0 and list.size() > cramming - 1:
       --> if (this.random.nextInt(4) == 0):       <-- CRITICAL DISCOVERY: P = 0.25 in vanilla!
             int nonPassengers = 0
             for (Entity e : list):
               if (!e.isPassenger()) nonPassengers++
             if (nonPassengers > cramming - 1):
               this.hurt(damageSources().cramming(), 6.0F)
     - for (Entity e : list):
         this.doPush(e)                             <-- Calls e.push(this)
     - Return
```

### Skipped Operations Under Throttling:
When `LivingEntityMixin.ktf$onPushEntitiesHead` cancels `pushEntities()` on an off-phase tick:
1. The spatial query `Level.getEntities(...)` is skipped (eliminating broadphase section traversal and `new ArrayList` allocation).
2. The cramming check is skipped on that specific tick.
3. Outgoing `doPush(e)` calls are skipped on that specific tick.

---

## 2. Entity Cramming Behavior Analysis

### 2.1 Vanilla Cramming Mechanism
A critical finding revealed by bytecode inspection: **vanilla Minecraft does NOT run cramming checks deterministically every tick**.
Bytecode line 106:
```text
101: aload_0
102: getfield      #802    // Field random:Lnet/minecraft/util/RandomSource;
105: iconst_4
106: invokeinterface #1209 // Method RandomSource.nextInt:(I)I
111: ifne          182     // Branch to skip cramming if random != 0
```
In vanilla, cramming damage has a **$25\%$ probability per entity tick ($P = 0.25$)**.
The expected interval between cramming evaluations for a given entity in vanilla is:
$$\mathbb{E}[\text{Ticks}] = \frac{1}{P} = 4\text{ ticks} \quad (200\text{ ms})$$

### 2.2 Cramming Under `CollisionThrottler` (SAFE Preset)
Under `CollisionThrottler`, an entity executes `pushEntities()` on alternating ticks ($50\%$ of ticks).
When it runs, it preserves the vanilla $P = 0.25$ check:
$$\mathbb{E}[\text{Ticks}_{\text{SAFE}}] = \frac{2}{P} = 8\text{ ticks} \quad (400\text{ ms})$$

### 2.3 Aggregate Herd Suffocation Dynamics
In a dense pen containing $N$ entities where $N > 24$:
- On every tick $t$, approximately $N / 2$ entities perform collision evaluation.
- Expected number of entities evaluating cramming damage per server tick:
  $$\mathbb{E}[\text{Cramming Evaluations/Tick}] = \frac{N}{2} \times 0.25 = \frac{N}{8}$$
- For an initial population of $N = 35$ cows:
  $$\mathbb{E}[\text{Evaluations/Tick}] = \frac{35}{8} \approx 4.375\text{ checks/tick} \quad (87.5\text{ checks/second})$$
- Each check deals $6.0\text{ HP}$ damage to a cow ($10.0\text{ HP}$ max health), killing a cow in 2 hits.
- **Empirical Validation:** In Phase 7.10.6 Test 3, 35 cows in a 1x1 block stabilized at exactly **24 cows within 3.0 seconds**, proving that `maxEntityCramming = 24` remains fully enforced without runaway herd growth.

---

## 3. Mutual Mob Separation Mechanics

### 3.1 Vanilla `Entity.push(Entity other)` Physics
In Minecraft, separation impulses are computed symmetrically:
```java
double d0 = other.getX() - this.getX();
double d1 = other.getZ() - this.getZ();
double d2 = Mth.absMax(d0, d1);
if (d2 >= 0.01F) { // Singularity guard
    d2 = Math.sqrt(d2);
    d0 /= d2; d1 /= d2;
    double d3 = 1.0 / d2;
    if (d3 > 1.0) d3 = 1.0;
    d0 *= d3 * 0.05F * (1.0F - this.pushthrough);
    d1 *= d3 * 0.05F * (1.0F - this.pushthrough);
    if (!this.isPassenger() && !this.isVehicle()) this.push(-d0, 0.0, -d1);
    if (!other.isPassenger() && !other.isVehicle()) other.push(d0, 0.0, d1);
}
```
**Key Invariant:** A single `Entity.push` invocation applies the separation impulse to **both** entities simultaneously ($\vec{v}_{\text{this}} \gets \vec{v}_{\text{this}} - \vec{\Delta}$ and $\vec{v}_{\text{other}} \gets \vec{v}_{\text{other}} + \vec{\Delta}$).

### 3.2 Alternating Pairwise Dynamics
Consider two entities $A$ and $B$ overlapping in a pen ($A$ has an even ID, $B$ has an odd ID):
- **Tick 0 (even):** Entity $A$ executes `pushEntities()`, queries broadphase, finds $B$, and invokes `push(B)`. This imparts $-\vec{\Delta}$ to $A$ and $+\vec{\Delta}$ to $B$. Entity $B$ skips `pushEntities()`. Both entities separate.
- **Tick 1 (odd):** Entity $B$ executes `pushEntities()`, queries broadphase, finds $A$, and invokes `push(A)`. This imparts $-\vec{\Delta}$ to $B$ and $+\vec{\Delta}$ to $A$. Entity $A$ skips `pushEntities()`. Both entities separate.
- **Outcome:** The pair experiences separation impulses on **$100\%$ of ticks**, while spatial query overhead is halved by **$50\%$**.
- **Empirical Evidence:** In Phase 7.10.6 Test 2, overlapping cows separated to $1.668\text{ m}$ within 30 ticks (threshold $> 0.4\text{ m}$).

---

## 4. Fast-Path Boundaries & Compatibility Protection

The throttler guarantees vanilla 20 Hz behavior across all gameplay-critical interactions:

| Predicate | Purpose | Latency / Invariant |
|:---|:---|:---:|
| `hasNearbyAlivePlayer(x, y, z, 6.0)` | Player pushing mobs | 0-tick delay (immediate 20 Hz) |
| `hurtTime > 0` | Combat knockback / arrow hits | 0-tick delay |
| `isOnFire()` | Fire damage & panic fleeing | 0-tick delay |
| `horizontalDistanceSqr() > 0.04` | Walking, falling, explosions | 0-tick delay ($> 0.20\text{ blocks/tick}$) |
| `isPassenger() \|\| isVehicle()` | Boats, minecarts, saddles | 0-tick delay |
| `mob.isLeashed()` | Leash tension & pathfinding | 0-tick delay |
| `catch (Throwable t)` | Fail-open fallback | Defaults to vanilla 20 Hz on error |
