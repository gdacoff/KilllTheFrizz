package io.github.gdacoff.killthefrizz.sleeping;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Phase 7.7.1 — Awake entity hot path optimization.
 *
 * <p>Awake mobs only evaluate sleep eligibility once every 16 ticks; on
 * intermediate ticks {@link IdleChecker#shouldSkipAwakeHotPath} returns {@code true}
 * so {@link IdleChecker#shouldSleep} returns {@code false} immediately.</p>
 */
class AwakeHotPathOptimizationTest {

    private static final int INTERVAL = 16;

    @Test
    void awakeMobSkipsEvaluationOnIntermediateTicks() {
        int entityId = 0;
        int evalCount = 0;
        int skipCount = 0;
        for (int tick = 0; tick < INTERVAL; tick++) {
            if (IdleChecker.isAwakeEvalTick(tick, entityId)) {
                evalCount++;
            }
            if (IdleChecker.shouldSkipAwakeHotPath(false, tick, entityId)) {
                skipCount++;
            }
        }
        assertEquals(1, evalCount, "Exactly 1 out of 16 ticks should be an eval tick");
        assertEquals(15, skipCount, "15 out of 16 ticks should take the awake hot-path early exit");
    }

    @Test
    void awakeMobEvaluatesOn16thTick() {
        assertTrue(IdleChecker.isAwakeEvalTick(0, 0), "tick 0 / id 0 should evaluate");
        assertTrue(IdleChecker.isAwakeEvalTick(16, 0), "tick 16 / id 0 should evaluate");
        assertTrue(IdleChecker.isAwakeEvalTick(15, 1), "tick 15 / id 1 (sum 16) should evaluate");
        assertTrue(IdleChecker.isAwakeEvalTick(32, 0), "tick 32 / id 0 should evaluate");

        assertFalse(IdleChecker.isAwakeEvalTick(1, 0), "tick 1 / id 0 should not evaluate");
        assertFalse(IdleChecker.isAwakeEvalTick(15, 0), "tick 15 / id 0 should not evaluate");
        assertFalse(IdleChecker.isAwakeEvalTick(17, 0), "tick 17 / id 0 should not evaluate");
    }

    @Test
    void sleepingMobCheckedEveryTick() {
        int entityId = 3;
        for (int tick = 0; tick < 64; tick++) {
            assertFalse(IdleChecker.shouldSkipAwakeHotPath(true, tick, entityId),
                    "Sleeping mobs must never take the awake early exit (tick " + tick + ")");
        }
    }

    @Test
    void awakeMobEarlyExitPreventsFullEvalOnNonEvalTicks() {
        int entityId = 7;
        for (int tick = 0; tick < 64; tick++) {
            boolean evalTick = IdleChecker.isAwakeEvalTick(tick, entityId);
            boolean earlyExit = IdleChecker.shouldSkipAwakeHotPath(false, tick, entityId);
            assertEquals(!evalTick, earlyExit,
                    "Awake mob must early-exit iff tick is not an eval tick (tick " + tick + ")");
        }
    }

    @Test
    void wokenMobStaysAwakeUntilNextEvalTick() {
        int entityId = 5;
        int tick = 0;
        while (IdleChecker.shouldSkipAwakeHotPath(false, tick, entityId)) {
            tick++;
        }
        assertTrue(IdleChecker.isAwakeEvalTick(tick, entityId));

        int nextEval = tick + INTERVAL;
        for (int t = tick + 1; t < nextEval; t++) {
            assertTrue(IdleChecker.shouldSkipAwakeHotPath(false, t, entityId),
                    "Woken mob must skip sleep evaluation until next eval tick (tick " + t + ")");
        }
        assertFalse(IdleChecker.shouldSkipAwakeHotPath(false, nextEval, entityId),
                "Next eval tick should allow evaluation after 16 ticks");
    }

    @Test
    void damageWakesSleepingMobImmediatelyViaProductionHelper() {
        assertEquals(RejectionReason.BURNING_OR_HURT_OR_EFFECTS,
                IdleChecker.evaluateCheapWakeChecks(
                        false, 1, false, false, true, false, false,
                        0.0, 0.0001, false, false, false, 1, 2, 40),
                "hurtTime > 0 must immediately reject sleep");
    }

    @Test
    void navigationBlocksSleepViaProductionHelper() {
        assertEquals(RejectionReason.NAVIGATING,
                IdleChecker.evaluateCheapWakeChecks(
                        false, 0, false, false, true, false, false,
                        0.0, 0.0001, false, false, true, 1, 4, 40),
                "Active navigation must immediately reject sleep");
    }

    @Test
    void externalImpulsePreventsSleepViaProductionHelper() {
        assertEquals(RejectionReason.VELOCITY,
                IdleChecker.evaluateCheapWakeChecks(
                        false, 0, false, false, true, false, false,
                        0.5, 0.0001, false, false, false, 1, 6, 40),
                "Velocity exceeding maxIdleVelocitySqr must reject sleep");
    }

    @Test
    void idleMobPassesAllCheapWakeChecks() {
        assertNull(IdleChecker.evaluateCheapWakeChecks(
                        false, 0, false, false, true, false, false,
                        0.0, 0.0001, false, false, false, 1, 6, 40),
                "Idle mob with no wake conditions must pass cheap wake checks");
    }

    @Test
    void entityIdsDistributedEvenlyAcross16Phases() {
        int[] counts = new int[INTERVAL];
        for (int id = 0; id < 256; id++) {
            int phase = id & 15;
            counts[phase]++;
        }
        for (int phase = 0; phase < INTERVAL; phase++) {
            assertEquals(16, counts[phase],
                    "Phase " + phase + " should have exactly 16 ids in 0..255");
        }

        Set<Integer> evalTicks = new HashSet<>();
        for (int id = 0; id < 16; id++) {
            for (int tick = 0; tick < INTERVAL; tick++) {
                if (IdleChecker.isAwakeEvalTick(tick, id)) {
                    evalTicks.add(tick);
                }
            }
        }
        assertEquals(INTERVAL, evalTicks.size(),
                "Across 16 entity ids, all 16 ticks should be eval ticks for some id");
    }

    @Test
    void chunkReloadStateSafety() {
        assertTrue(IdleChecker.isAwakeEvalTick(-16, 0), "-16 + 0 should be an eval tick");
        assertTrue(IdleChecker.isAwakeEvalTick(-1, 1), "-1 + 1 should be an eval tick");
        assertFalse(IdleChecker.isAwakeEvalTick(-1, 0), "-1 + 0 should not be an eval tick");
        assertTrue(IdleChecker.isAwakeEvalTick(0, 0), "0 + 0 should be an eval tick");
        assertTrue(IdleChecker.isAwakeEvalTick(Integer.MAX_VALUE, 1),
                "MAX_VALUE + 1 should be an eval tick (low nibble wraps to 0)");
        assertFalse(IdleChecker.isAwakeEvalTick(Integer.MAX_VALUE, 0),
                "MAX_VALUE + 0 should not be an eval tick");
        assertTrue(IdleChecker.isAwakeEvalTick(Integer.MIN_VALUE, 0),
                "MIN_VALUE + 0 should be an eval tick");
    }
}
