package net.celestiald.dontstarve.critter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.entity.DSButterfly;
import net.celestiald.dontstarve.init.DSEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The butterfly spawner (DST components/butterflyspawner.lua): by day and outside winter every
 * player gets a butterfly every 10-20 DS s (the first after 0.3-10.3 s) when fewer than
 * MAX_BUTTERFLIES 4 are within 64 blocks. It appears on a random flower within 25 blocks of the
 * player that is more than 6 blocks away, has already pollinated that flower and goes on from there.
 */
public final class ButterflySpawner {

    /** TUNING.MAX_BUTTERFLIES. */
    public static final int MAX_BUTTERFLIES = 4;
    private static final int FLOWER_RADIUS = 25;
    /** GetSpawnPoint mindistance 36 is a squared distance: 6 blocks. */
    private static final double MIN_DISTANCE = 6;

    /** Butterflies the timer spawned since the last reset (tests: /ds critter spawned). */
    public static int spawned;

    private static final Map<UUID, Integer> TIMERS = new HashMap<>();

    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel islands = event.getServer().getLevel(DSRefs.ISLANDS);
        if (islands == null || BirdSpawner.paused) {
            return;
        }
        boolean active = Critters.isDay(islands) && !Critters.isWinter(islands);
        for (ServerPlayer player : islands.players()) {
            if (player.isSpectator()) {
                continue;
            }
            if (!active) {
                TIMERS.remove(player.getUUID());
                continue;
            }
            int left = TIMERS.computeIfAbsent(player.getUUID(),
                    id -> Critters.randomTicks(islands.getRandom(), 0.3, 10.3)) - 1;
            if (left <= 0) {
                if (countButterflies(islands, player) < MAX_BUTTERFLIES) {
                    if (spawnFor(islands, player, false) != null) {
                        spawned++;
                    }
                }
                left = Critters.randomTicks(islands.getRandom(), 10, 20);
            }
            TIMERS.put(player.getUUID(), left);
        }
    }

    private static int countButterflies(ServerLevel level, ServerPlayer player) {
        return level.getEntitiesOfClass(DSButterfly.class, player.getBoundingBox().inflate(64),
                b -> b.distanceToSqr(player) <= 64 * 64).size();
    }

    /** SpawnButterflyForPlayer; {@code anyDistance} also takes flowers closer than 6 blocks (tests). */
    @Nullable
    public static DSButterfly spawnFor(ServerLevel level, ServerPlayer player, boolean anyDistance) {
        List<BlockPos> flowers = new ArrayList<>();
        for (BlockPos pos : Critters.flowersAround(level, player.blockPosition(), FLOWER_RADIUS)) {
            double d = player.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            if (d <= FLOWER_RADIUS * FLOWER_RADIUS && (anyDistance || d > MIN_DISTANCE * MIN_DISTANCE)) {
                flowers.add(pos);
            }
        }
        if (flowers.isEmpty()) {
            return null;
        }
        BlockPos flower = flowers.get(level.getRandom().nextInt(flowers.size()));
        DSButterfly butterfly = DSEntities.BUTTERFLY.get().create(level);
        butterfly.moveTo(flower.getX() + 0.5, flower.getY() + 0.5, flower.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
        butterfly.finalizeSpawn(level, level.getCurrentDifficultyAt(flower), MobSpawnType.EVENT, null);
        butterfly.pollinate(flower);
        level.addFreshEntity(butterfly);
        return butterfly;
    }

    private ButterflySpawner() {
    }
}
