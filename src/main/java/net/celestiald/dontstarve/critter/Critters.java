package net.celestiald.dontstarve.critter;

import java.util.List;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.clock.DSClock;
import net.celestiald.dontstarve.clock.RunClock;
import net.celestiald.dontstarve.init.DSBlocks;
import net.celestiald.dontstarve.survive.DSStats;
import net.celestiald.dontstarve.survive.GhostState;
import net.celestiald.dontstarve.survive.Survival;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Shared helpers of the small wildlife (rabbits, birds, butterflies): the world state they
 * react to (TheWorld.state.isday / isnight / iswinter on the islands) and DST's "scarytoprey"
 * threats. DS seconds are scaled to the Minecraft day (x2.5) by {@link DSScale}.
 */
public final class Critters {

    /** tuning.lua BEARDLING_SANITY: a player at or below 40 % sanity sees (and kills) beardlings. */
    public static final float BEARDLING_SANITY = 0.4F;
    /** How far (blocks) a server-side rabbit looks for a crazy observer to show its beardling look. */
    public static final double BEARDLING_VIEW_RANGE = 32.0;

    /** DS "isday": the run clock on the islands, vanilla elsewhere. */
    public static boolean isDay(Level level) {
        return RunClock.isDay(level);
    }

    /** DS "isnight" (not dusk): the night phase of the run clock; vanilla night elsewhere. */
    public static boolean isNight(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return RunClock.state(level.getServer()).phase() == DSClock.Phase.NIGHT;
        }
        return level.isNight();
    }

    /** DS "iswinter" on the islands; false elsewhere. */
    public static boolean isWinter(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return RunClock.state(level.getServer()).day().season() == DSClock.Season.WINTER;
        }
        return false;
    }

    /** TheWorld.state.cycles: completed days of the run (0 outside the islands). */
    public static int cycles(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return RunClock.state(level.getServer()).day().cycles();
        }
        return 0;
    }

    /** The "scarytoprey" tag: living players (not ghosts or spectators) and the mod's monsters. */
    public static boolean isThreat(LivingEntity entity) {
        if (entity instanceof Player player) {
            return !player.isSpectator() && !GhostState.isGhost(player) && player.isAlive();
        }
        return entity instanceof Monster && entity.isAlive();
    }

    /** The nearest threat within {@code range} blocks of {@code mob}, or null. */
    @Nullable
    public static LivingEntity nearestThreat(Mob mob, double range) {
        List<LivingEntity> near = mob.level().getEntitiesOfClass(LivingEntity.class,
                mob.getBoundingBox().inflate(range), e -> e != mob && isThreat(e) && e.distanceToSqr(mob) <= range * range);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : near) {
            double d = e.distanceToSqr(mob);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    /** sanity:GetPercentNetworked of a player in 0..1. */
    public static float sanityPercent(Player player) {
        return Survival.stats(player).sanity() / DSStats.MAX_SANITY;
    }

    /** rabbit.lua IsCrazyGuy: a player at or below BEARDLING_SANITY. */
    public static boolean isCrazy(@Nullable Entity who) {
        return who instanceof Player player && sanityPercent(player) <= BEARDLING_SANITY;
    }

    /** DS seconds between two bounds, as a random number of ticks. */
    public static int randomTicks(RandomSource random, double minDs, double maxDs) {
        return DSScale.ticks(minDs + random.nextDouble() * (maxDs - minDs));
    }

    /** The first motion-free block position above the ground column (where a flower or a hole stands). */
    public static BlockPos surface(Level level, int x, int z) {
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
    }

    /** Positions of flower blocks within {@code radius} blocks (square) of {@code center}, nearest first not guaranteed. */
    public static List<BlockPos> flowersAround(Level level, BlockPos center, int radius) {
        List<BlockPos> flowers = new java.util.ArrayList<>();
        for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
            for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    continue;
                }
                BlockPos pos = surface(level, x, z);
                if (level.getBlockState(pos).is(DSBlocks.FLOWER.get())) {
                    flowers.add(pos);
                }
            }
        }
        return flowers;
    }

    public static boolean isFlower(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(DSBlocks.FLOWER.get());
    }

    /** An axis-aligned box of {@code radius} blocks around a point. */
    public static AABB around(net.minecraft.world.phys.Vec3 center, double radius) {
        return new AABB(center, center).inflate(radius);
    }

    private Critters() {
    }
}
