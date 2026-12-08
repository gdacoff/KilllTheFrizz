# Phase 7.10.7 — Controlled Performance Statistical Analysis

**Project:** KilllTheFrizz  
**Minecraft:** 1.21.1 | **NeoForge:** 21.1.265 | **Java:** 21  
**Dataset Artifact:** `results/phase_7_10_7_benchmark_data.json`  
**Sample Size:** $N = 5$ interleaved repetitions per mode (OFF vs. SAFE) per workload (distinct from earlier Phase 7.9.6 runs where $N = 3$)  
**Statistical Methods:** Welch's unequal-variances $t$-test (two-tailed), Welch–Satterthwaite degrees of freedom, Cohen's $d$ effect size (pooled SD).  
**Mod Scope Note:** Active default optimizations evaluated here (`SleepingEntities`, `VillagerBrainThrottler`, `CollisionThrottler`) are server-side; the codebase also includes disabled-by-default experimental client-side rendering mixins (`culling/`, `adaptive/`) and Squeezer memory utilities (`squeezer/`).  

---

## 1. Statistical Aggregation Tables ($N = 5$ per Mode)

### Workload 1: Dense Enclosure (250 Cows in a 5x5 Pen)

| Metric | OFF Mean $\pm$ SD | SAFE Mean $\pm$ SD | Delta | Delta (%) | Welch's $t$ | df | $p$-value | Cohen's $d$ |
|:---|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| **`pushEntities` Calls** | $29,174 \pm 10,322$ | $13,191 \pm 3,961$ | **-15,983** | **-54.8%** | $3.23$ | 5.2 | $p = 0.022$ | **2.04** (Very Large) |
| **`pushEntities` Time (ms)** | $48.84 \pm 1.96$ | $24.60 \pm 3.88$ | **-24.24 ms** | **-49.6%** | $12.47$ | 5.9 | **$p < 0.0001$** ($p = 0.00002$) | **7.88** (Massive) |
| **Median MSPT (ms)** | $3.20 \pm 1.42$ | $3.24 \pm 1.53$ | $+0.04\text{ ms}$ | $+1.2\%$ | $-0.04$ | 8.0 | $p = 0.966$ | $-0.03$ (Negligible) |
| **P95 MSPT (ms)** | $3.84 \pm 1.55$ | $3.62 \pm 1.61$ | $-0.22\text{ ms}$ | $-5.7\%$ | $0.22$ | 8.0 | $p = 0.832$ | $0.14$ (Small) |
| **Max MSPT (ms)** | $8.16 \pm 2.27$ | $5.46 \pm 2.13$ | **-2.70 ms** | **-33.1%** | $1.94$ | 8.0 | $p = 0.088$ | **1.22** (Large, $p > 0.05$) |

---

### Workload 2: Mixed Population (40 Villagers + 160 Animals)

| Metric | OFF Mean $\pm$ SD | SAFE Mean $\pm$ SD | Delta | Delta (%) | Welch's $t$ | df | $p$-value | Cohen's $d$ |
|:---|:---:|:---:|:---:|:---:|:---:|:---:|:---:|:---:|
| **`pushEntities` Calls** | $25,926 \pm 3,417$ | $11,046 \pm 1,874$ | **-14,880** | **-57.4%** | $8.54$ | 6.2 | **$p = 0.0001$** | **5.40** (Massive) |
| **`pushEntities` Time (ms)** | $36.39 \pm 6.64$ | $15.07 \pm 4.66$ | **-21.32 ms** | **-58.6%** | $5.87$ | 7.2 | **$p = 0.0006$** | **3.71** (Massive) |
| **Median MSPT (ms)** | $6.00 \pm 0.98$ | $5.04 \pm 1.05$ | **-0.96 ms** | **-16.0%** | $1.49$ | 8.0 | $p = 0.174$ | **0.94** (Large, $p > 0.05$) |
| **P95 MSPT (ms)** | $8.92 \pm 1.19$ | $7.70 \pm 1.47$ | **-1.22 ms** | **-13.7%** | $1.44$ | 7.7 | $p = 0.189$ | **0.91** (Large, $p > 0.05$) |
| **Max MSPT (ms)** | $18.04 \pm 6.32$ | $25.84 \pm 30.16$ | $+7.80\text{ ms}$ | $+43.2\%$ | $-0.57$ | 4.4 | $p = 0.598$ | $-0.36$ (Outlier in Rep 4) |

---

## 2. Statistical Inference, Power Limitations & Verification

### 2.1 Direct Bottleneck Hypothesis ($H_1$)
* **Hypothesis:** Distributing spatial broadphase queries over time via `CollisionThrottler` reduces `pushEntities` execution time by $\ge 40\%$ at $p < 0.01$.
* **Empirical Evidence ($N = 5$ per mode):**
  - Workload 1: **$49.6\%$** reduction, $t = 12.47$, $p = 0.00002$ ($< 0.0001$), Cohen's $d = 7.88$.
  - Workload 2: **$58.6\%$** reduction, $t = 5.87$, $p = 0.0006$ ($< 0.001$), Cohen's $d = 3.71$.
* **Conclusion:** $H_1$ is **CONFIRMED** ($p < 0.001$ across both workloads).

### 2.2 Whole-Server MSPT Impact
* In pure-livestock dense enclosures (Workload 1), AI processing is lightweight and total tick budget is small ($\approx 3.2\text{ ms}$), so halving push duration primarily correlates with lower peak tail latency (Max MSPT $-33.1\%$, $d = 1.22$, $p = 0.088 > 0.05$ — not statistically significant at $\alpha = 0.05$).
* In complex mixed populations (Workload 2, where `VillagerBrainThrottler` and `CollisionThrottler` operate together), Median MSPT improved by **$16.0\%$** ($-0.96\text{ ms}$, $d = 0.94$) and P95 MSPT by **$13.7\%$** ($-1.22\text{ ms}$, $d = 0.91$). However, at $N = 5$, **$p = 0.174$ and $p = 0.189$ ($> 0.05$)**; therefore, whole-server MSPT gains in Workload 2 are **statistically inconclusive at $\alpha = 0.05$** despite large observed effect sizes.

### 2.3 Statistical Power & Multiple-Testing Caution
* **Small-Sample Power Limitation ($N = 5$):** With only 5 independent repetitions per configuration (and $N = 3$ in earlier Phase 7.9.6 evaluations), two-sample Welch $t$-tests have low statistical power to detect moderate or even nominally large effects ($d \approx 0.9$) when between-run server variance is present (e.g., cramming deaths during warmup or background world autosaves). Non-significant $p$-values on MSPT ($p = 0.088$ to $p = 0.832$) should neither be misreported as statistically proven gains nor interpreted as proof of zero effect.
* **Multiple-Testing Caution:** Ten hypothesis tests are presented across two workloads and five metrics without formal family-wise error rate (Bonferroni) or FDR adjustment. Applying a conservative Bonferroni threshold ($\alpha_{\text{adj}} = 0.05 / 10 = 0.005$), the primary `pushEntities` execution-time reductions in both workloads ($p = 0.00002$ and $p = 0.0006$) and Workload 2 call count ($p = 0.0001$) remain significant, whereas Workload 1 call count ($p = 0.022$, inflated in SD by `maxEntityCramming` herd stabilization differences between reps 1–2 and 3–5) exceeds $\alpha_{\text{adj}}$.

### 2.4 Non-Regression of Latency & Scope of Behavioral Verification
* Within automated server telemetry, throttler guard overhead did not produce any measurable increase in baseline median tick latency, and static bytecode inspection confirms 0 bytes/tick of direct heap allocation in `shouldPushEntities`.
* Note that statistical benchmarks measure server timing only; gameplay behavior parity is evaluated via static code analysis and automated server checks (see `PHASE_7_10_6_REGRESSION_MATRIX.md`), as manual interactive client testing was not executed.
