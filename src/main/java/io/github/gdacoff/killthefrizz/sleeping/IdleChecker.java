package io.github.gdacoff.killthefrizz.sleeping;

import io.github.gdacoff.killthefrizz.config.EffectiveServer;
import io.github.gdacoff.killthefrizz.config.KtfConfig;
import io.github.gdacoff.killthefrizz.stats.KtfStats;
import io.github.gdacoff.killthefrizz.util.KtfLogger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Determines whether a mob is idle enough to skip AI evaluation, and tracks
 * temporary "force awake" timers triggered by external events (damage, block changes).
 *
 * <p>Checks are ordered cheapest-first so that the common case (mob near a player)
 * bails out in a handful of nanoseconds.</p>
 */
public final class IdleChecker {

    private static final Map<UUID, Long> WAKE_TIMERS = new ConcurrentHashMap<>();

    private IdleChecker() {
    }

    public static boolean shouldSleep(Mob mob) {
        return shouldSleep(mob, false);
    }

    public static boolean shouldSleep(Mob mob, boolean wasSleeping) {
        try {
            // 1. Global kill switches (cheapest possible).
            if (!KtfConfig.getEffectiveCommon().enabled()) {
                KtfStats.recordRejection(RejectionReason.DISABLED);
                return false;
            }
            if (KtfConfig.isAutoDisabled()) {
                KtfStats.recordRejection(RejectionReason.AUTO_DISABLED);
                return false;
            }
            EffectiveServer serverCfg = KtfConfig.getEffectiveServer();
            if (!serverCfg.sleepingEnabled()) {
                KtfStats.recordRejection(RejectionReason.SLEEPING_DISABLED);
                return false;
            }

            // 1b. Awake entity hot path early exit (Phase 7.7.1).
            // Awake mobs only evaluate sleep eligibility once every 16 ticks.
            // On intermediate ticks, skip all wake/sleep checks and return false immediately (remain awake).
            if (shouldSkipAwakeHotPath(wasSleeping, mob.tickCount, mob.getId())) {
                return false;
            }

            // 2. Cheap per-tick wake-up checks (must run every tick, no delay).
            RejectionReason cheapRejection = evaluateCheapWakeChecks(
                    isForceAwake(mob),
                    mob.hurtTime,
                    mob.isOnFire(),
                    mob.getTarget() != null,
                    mob.onGround(),
                    mob.isFallFlying(),
                    mob.isInWater() || mob.isInLava(),
                    mob.getDeltaMovement().horizontalDistanceSqr(),
                    serverCfg.maxIdleVelocitySqr(),
                    mob.isPassenger() || mob.isVehicle() || mob.isLeashed(),
                    !mob.getActiveEffects().isEmpty(),
                    !mob.getNavigation().isDone(),
                    mob.tickCount,
                    mob.getId(),
                    serverCfg.heartbeatTicks());
            if (cheapRejection != null) {
                KtfStats.recordRejection(cheapRejection);
                return false;
            }

            // 3. Staggered re-eval interval check.
            int interval = 20;
            boolean isEvalTick = Math.floorMod((long) mob.tickCount + mob.getId(), (long) interval) == 0;
            if (wasSleeping && !isEvalTick) {
                KtfStats.CURRENT_TICK_SLEEPING.incrementAndGet();
                return true;
            }

            // 4. Expensive evaluation (runs on !wasSleeping or isEvalTick).
            int radius = serverCfg.sleepRadius();
            if (mob.level().hasNearbyAlivePlayer(mob.getX(), mob.getY(), mob.getZ(), radius)) {
                KtfStats.recordRejection(RejectionReason.PLAYER_NEARBY);
                return false;
            }
            if (serverCfg.skipTamedAndLeashed() && mob instanceof TamableAnimal t && t.isTame()) {
                KtfStats.recordRejection(RejectionReason.TAMED);
                return false;
            }
            if (mob instanceof Animal a && a.isInLove()) {
                KtfStats.recordRejection(RejectionReason.IN_LOVE);
                return false;
            }
            if (serverCfg.skipBabies() && mob.isBaby()) {
                KtfStats.recordRejection(RejectionReason.BABY);
                return false;
            }

            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
            if (id == null) {
                KtfStats.recordRejection(RejectionReason.BLACKLISTED);
                return false;
            }
            String idStr = id.toString();
            if (serverCfg.entityWhitelistMode()) {
                if (!serverCfg.entityWhitelistSet().contains(idStr)) {
                    KtfStats.recordRejection(RejectionReason.BLACKLISTED);
                    return false;
                }
            } else {
                if (!id.getNamespace().equals("minecraft") || serverCfg.entityBlacklistSet().contains(idStr)) {
                    KtfStats.recordRejection(RejectionReason.BLACKLISTED);
                    return false;
                }
            }

            KtfStats.CURRENT_TICK_SLEEPING.incrementAndGet();
            return true;
        } catch (Exception t) {
            KtfLogger.errorRateLimited("idle_checker_err", "Error in IdleChecker: " + t.getMessage());
            return false;
        }
    }

    static boolean shouldSkipAwakeHotPath(boolean wasSleeping, int tickCount, int entityId) {
        return !wasSleeping && !isAwakeEvalTick(tickCount, entityId);
    }

    static RejectionReason evaluateCheapWakeChecks(
            boolean forceAwake,
            int hurtTime,
            boolean onFire,
            boolean hasTarget,
            boolean onGround,
            boolean fallFlying,
            boolean inFluid,
            double horizontalVelocitySqr,
            double maxIdleVelocitySqr,
            boolean passengerOrVehicleOrLeashed,
            boolean hasActiveEffects,
            boolean navigating,
            int tickCount,
            int entityId,
            int heartbeatTicks) {
        if (forceAwake) {
            return RejectionReason.FORCE_AWAKE;
        }
        if (hurtTime > 0 || onFire) {
            return RejectionReason.BURNING_OR_HURT_OR_EFFECTS;
        }
        if (hasTarget) {
            return RejectionReason.HAS_TARGET;
        }
        if (!onGround || fallFlying) {
            return RejectionReason.NOT_ON_GROUND;
        }
        if (inFluid) {
            return RejectionReason.IN_FLUID;
        }
        if (horizontalVelocitySqr > maxIdleVelocitySqr) {
            return RejectionReason.VELOCITY;
        }
        if (passengerOrVehicleOrLeashed) {
            return RejectionReason.PASSENGER_OR_LEASHED;
        }
        if (hasActiveEffects) {
            return RejectionReason.BURNING_OR_HURT_OR_EFFECTS;
        }
        if (navigating) {
            return RejectionReason.NAVIGATING;
        }
        if (heartbeatTicks > 0 && Math.floorMod((long) tickCount + entityId, (long) heartbeatTicks) == 0) {
            return RejectionReason.HEARTBEAT;
        }
        return null;
    }

    /**
     * Returns true when the given mob should perform a full sleep-eligibility
     * evaluation on this tick. Awake mobs are evaluated once every 16 ticks,
     * staggered by entity id to spread load across ticks.
     */
    public static boolean isAwakeEvalTick(int tickCount, int entityId) {
        return ((tickCount + entityId) & 15) == 0;
    }

    public static void wakeUp(UUID uuid, long gameTime, int ticks) {
        if (uuid != null) {
            WAKE_TIMERS.put(uuid, gameTime + ticks);
        }
    }

    public static boolean isForceAwake(UUID uuid, long currentGameTime) {
        Long until = WAKE_TIMERS.get(uuid);
        if (until == null) {
            return false;
        }
        if (currentGameTime >= until) {
            WAKE_TIMERS.remove(uuid);
            return false;
        }
        return true;
    }

    public static void wakeUp(Mob mob, int ticks) {
        if (mob != null) {
            wakeUp(mob.getUUID(), mob.level().getGameTime(), ticks);
        }
    }

    public static boolean isForceAwake(Mob mob) {
        if (mob == null) {
            return false;
        }
        return isForceAwake(mob.getUUID(), mob.level().getGameTime());
    }
}
