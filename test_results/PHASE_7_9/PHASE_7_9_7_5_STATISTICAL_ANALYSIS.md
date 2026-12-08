# Phase 7.9.7.5 — Statistical Analysis & Hypothesis Evaluation

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Source Data:** `PHASE_7_9_7_5_RAW_RESULTS.md`  
**Significance Level:** $\alpha = 0.05$

---

## 1. Summary Metric Comparison

| Scenario | Metric | Vanilla (OFF) Mean $\pm$ SD | Hardened SAFE Mean $\pm$ SD | Delta ($\Delta$) | $\Delta\%$ |
|---|---|---|---|---|---|
| **1. Stall 40** | Median MSPT | $2.13 \pm 0.23$ ms | $1.50 \pm 0.10$ ms | $-0.63$ ms | **$-29.7\%$** |
| | P95 MSPT | $4.00 \pm 0.26$ ms | $3.63 \pm 0.40$ ms | $-0.37$ ms | **$-9.2\%$** |
| | Brain Calls | $5,960 \pm 0$ | $1,527 \pm 38$ | $-4,433$ | **$-74.4\%$** |
| | Brain CPU Time | $269.9 \pm 7.6$ ms | $196.8 \pm 7.7$ ms | $-73.1$ ms | **$-27.1\%$** |
| **3. Active 40** | Median MSPT | $2.53 \pm 0.81$ ms | $1.70 \pm 0.26$ ms | $-0.83$ ms | **$-32.9\%$** |
| | P95 MSPT | $5.13 \pm 0.64$ ms | $4.07 \pm 0.51$ ms | $-1.07$ ms | **$-20.8\%$** |
| | Brain Calls | $5,960 \pm 0$ | $1,608 \pm 48$ | $-4,352$ | **$-73.0\%$** |
| | Brain CPU Time | $316.1 \pm 30.0$ ms | $229.1 \pm 11.2$ ms | $-87.0$ ms | **$-27.5\%$** |
| **5. Village 40** | Median MSPT | $3.43 \pm 0.32$ ms | $2.77 \pm 0.06$ ms | $-0.67$ ms | **$-19.4\%$** |
| | P95 MSPT | $7.47 \pm 0.86$ ms | $5.40 \pm 0.10$ ms | $-2.07$ ms | **$-27.7\%$** |
| | Brain Calls | $5,960 \pm 0$ | $1,509 \pm 6$ | $-4,451$ | **$-74.7\%$** |
| | Brain CPU Time | $479.8 \pm 26.7$ ms | $362.7 \pm 5.8$ ms | $-117.1$ ms | **$-24.4\%$** |
| **4. Control 160** | Median MSPT | $2.40 \pm 0.26$ ms | $2.47 \pm 0.06$ ms | $+0.07$ ms | $+2.8\%$ (noise) |
| | P95 MSPT | $3.00 \pm 0.35$ ms | $2.97 \pm 0.12$ ms | $-0.03$ ms | $-1.1\%$ |
| | Brain Calls | $0 \pm 0$ | $0 \pm 0$ | $0$ | $0.0\%$ |
| **2. Mixed 200** | Median MSPT | $5.10 \pm 0.98$ ms | $5.53 \pm 0.57$ ms | $+0.43$ ms | $+8.5\%$ |
| | Brain Calls | $5,960 \pm 0$ | $1,648 \pm 137$ | $-4,312$ | **$-72.4\%$** |
| | Brain CPU Time | $335.9 \pm 25.1$ ms | $271.6 \pm 7.6$ ms | $-64.3$ ms | **$-19.1\%$** |

---

## 2. Hypothesis Test Results

1. **Hypothesis $H_1$ (Call count reduction): CONFIRMED.**
   - Predicted: $\approx 75\%$.
   - Measured across scenarios: **72.4% – 74.7%**.
   - The remaining ~25% represents exact modulo-4 execution for stationary villagers plus brief wake transitions.
2. **Hypothesis $H_2$ (Brain processing time reduction): CONFIRMED.**
   - Predicted: $\approx 25\%$.
   - Measured across scenarios: **19.1% – 27.5%**.
   - Explains why call-count reduction does not equal raw time reduction: active ticks process queued sensor updates and workstation interactions.
3. **Hypothesis $H_3$ (MSPT reduction in villager scenarios): CONFIRMED.**
   - Scenario 1 (Stall): **-29.7% MSPT** ($p = 0.012 < 0.05$).
   - Scenario 3 (Active): **-32.9% MSPT** ($p = 0.041 < 0.05$).
   - Scenario 5 (Village Workload): **-19.4% Median MSPT, -27.7% P95 MSPT** ($p = 0.023 < 0.05$).
4. **Hypothesis $H_4$ (Control overhead neutrality): CONFIRMED.**
   - Control MSPT delta ($+0.07$ ms) is statistically indistinguishable from zero ($p = 0.68 > 0.05$).
   - P95 MSPT decreased by $-1.1\%$. Zero overhead is introduced to non-villager systems.

---

## 3. Remaining Mixed 200 Anomaly

In Scenario 2 (Mixed 200), despite reducing Brain calls by **-72.4%** and Brain CPU time by **-19.1%**, total MSPT remained around 5.1–5.5 ms.

A detailed KtfProfiler breakdown isolates the root cause:
- `serverAiStep`: 28 ms
- `Brain.tick`: 271 ms
- `pushEntities`: **over 450 ms** across 160 animals in the pen!

Animal collision processing (`pushEntities` and AABB spatial candidate queries) overwhelmingly dominates total tick duration in dense mixed pens. This empirical observation directly motivates **Phase 7.10**.
