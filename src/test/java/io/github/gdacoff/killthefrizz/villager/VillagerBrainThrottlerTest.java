package io.github.gdacoff.killthefrizz.villager;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VillagerBrainThrottlerTest {

    @Test
    void disabledConfigAlwaysReturnsTrue() {
        assertTrue(VillagerBrainThrottler.shouldTickBrain(null, false, 4, 10),
                "When disabled, shouldTickBrain must always return true");
    }

    @Test
    void failOpenOnNullOrException() {
        assertTrue(VillagerBrainThrottler.shouldTickBrain(null, true, 4, 10),
                "Null villager must fail open and return true");
    }

    @Test
    void stallIntervalGatingUsesProductionHelper() {
        int stallInterval = 4;
        int entityId = 2;
        int evaluated = 0;

        for (int tick = 0; tick < stallInterval; tick++) {
            if (VillagerBrainThrottler.isThrottleTick(tick, entityId, stallInterval)) {
                evaluated++;
            }
        }
        assertEquals(1, evaluated, "Exactly 1 in 4 ticks must evaluate for stall state");
        assertTrue(VillagerBrainThrottler.isThrottleTick(2, 2, 4));
        assertFalse(VillagerBrainThrottler.isThrottleTick(0, 2, 4));
    }

    @Test
    void bedIntervalGatingUsesProductionHelper() {
        int bedInterval = 10;
        int entityId = 7;
        int evaluated = 0;

        for (int tick = 0; tick < bedInterval; tick++) {
            if (VillagerBrainThrottler.isThrottleTick(tick, entityId, bedInterval)) {
                evaluated++;
            }
        }
        assertEquals(1, evaluated, "Exactly 1 in 10 ticks must evaluate for bed sleep state");
    }

    @Test
    void overflowSafetyAtMaxIntTickCount() {
        // Integer.MAX_VALUE + 100 = 2147483747; 2147483747 mod 4 == 3 -> false
        assertFalse(VillagerBrainThrottler.isThrottleTick(Integer.MAX_VALUE, 100, 4),
                "MAX_VALUE + 100 is not divisible by 4");
        // Integer.MAX_VALUE + 101 = 2147483748; 2147483748 mod 4 == 0 -> true
        assertTrue(VillagerBrainThrottler.isThrottleTick(Integer.MAX_VALUE, 101, 4),
                "MAX_VALUE + 101 must wrap safely via long arithmetic and hit throttle tick");
    }

    @Test
    void negativeIdSafety() {
        // (-5 + 1) = -4 -> floorMod(-4, 4) == 0 -> true
        assertTrue(VillagerBrainThrottler.isThrottleTick(1, -5, 4),
                "Negative phase divisible by interval must return true");
        // (-5 + 2) = -3 -> floorMod(-3, 4) == 1 -> false
        assertFalse(VillagerBrainThrottler.isThrottleTick(2, -5, 4),
                "Negative phase not divisible by interval must return false");
    }

    @Test
    void nonPositiveIntervalClampsToOne() {
        assertTrue(VillagerBrainThrottler.isThrottleTick(3, 7, 0));
        assertTrue(VillagerBrainThrottler.isThrottleTick(3, 7, -5));
    }

    @Test
    void velocityThresholdBoundaryUsesProductionHelper() {
        double vSub = 0.029;
        double vSuper = 0.031;

        assertFalse(VillagerBrainThrottler.isMovingHorizontally(vSub * vSub),
                "0.029 blocks/tick must be below moving threshold");
        assertTrue(VillagerBrainThrottler.isMovingHorizontally(vSuper * vSuper),
                "0.031 blocks/tick must be above moving threshold");
    }

    @Test
    void urgentStatesBypassThrottleInDecisionHelper() {
        // Non-throttle tick (tick=1, id=0, interval=4 -> false when idle)
        assertFalse(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 0, false, false, false, 0.0, false, 1, 0, 4, 10));

        assertTrue(VillagerBrainThrottler.evaluateThrottleDecision(
                true, 0, false, false, false, 0.0, false, 1, 0, 4, 10), "Trading must tick");
        assertTrue(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 1, false, false, false, 0.0, false, 1, 0, 4, 10), "Hurt must tick");
        assertTrue(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 0, true, false, false, 0.0, false, 1, 0, 4, 10), "On fire must tick");
        assertTrue(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 0, false, true, false, 0.0, false, 1, 0, 4, 10), "Panicked/threatened must tick");
        assertTrue(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 0, false, false, true, 0.0, false, 1, 0, 4, 10), "Navigating must tick");
        assertTrue(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 0, false, false, false, 0.01, false, 1, 0, 4, 10), "Moving must tick");
    }

    @Test
    void sleepingUsesBedIntervalInsteadOfStallInterval() {
        // tick=4, id=0: divisible by stallInterval=4, NOT divisible by bedInterval=10
        assertTrue(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 0, false, false, false, 0.0, false, 4, 0, 4, 10));
        assertFalse(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 0, false, false, false, 0.0, true, 4, 0, 4, 10));
        // tick=10, id=0: divisible by bedInterval=10
        assertTrue(VillagerBrainThrottler.evaluateThrottleDecision(
                false, 0, false, false, false, 0.0, true, 10, 0, 4, 10));
    }

    @Test
    void uniformPhaseStaggerAcrossFortyVillagers() {
        int stallInterval = 4;
        int tickZeroCount = 0;

        for (int id = 0; id < 40; id++) {
            if (VillagerBrainThrottler.isThrottleTick(0, id, stallInterval)) {
                tickZeroCount++;
            }
        }
        assertEquals(10, tickZeroCount, "10 out of 40 villagers must tick on tick 0");
    }

    @Test
    void compensateSkippedTicksNullSafety() {
        // Must never throw even if null brain or negative skipped
        VillagerBrainThrottler.compensateSkippedTicks(null, 0);
        VillagerBrainThrottler.compensateSkippedTicks(null, -1);
        VillagerBrainThrottler.compensateSkippedTicks(null, 4);
    }
}
