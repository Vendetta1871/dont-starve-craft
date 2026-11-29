package net.celestiald.dontstarve.critter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.entity.DSBird;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.init.DSItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The bird spawner (DST components/birdspawner.lua): every player gets a bird landing near them
 * every BIRD_SPAWN_DELAY 5-15 DS s (the first one after 0-10 s) as long as it is not night and
 * fewer than BIRD_SPAWN_MAX 4 birds are within 64 blocks. The bird appears 6-12 blocks away
 * (GetSpawnPoint: a fan of 12 tries at a random bearing), 15 blocks up, and glides down; if seeds
 * lie within 15 blocks it lands on them and eats one. The species follows the ground
 * (BIRD_TYPES): the island meadow stands for the GRASS tile, where only Redbirds (robin) live,
 * and any other ground is crow country; in winter the Redbird is a Snowbird (robin_winter).
 * Rain, the lunar hail and the other bird types are not ported.
 */
public final class BirdSpawner {

    /** TUNING.BIRD_SPAWN_MAX. */
    public static final int MAX_BIRDS = 4;
    /** TUNING.BIRD_SPAWN_DELAY, DS seconds. */
    private static final double MIN_DELAY = 5;
    private static final double MAX_DELAY = 15;
    private static final double BAIT_RANGE = 15;
    /** birdspawner DANGER_RANGE: no bait where a threat stands this close. */
    private static final double DANGER_RANGE = 8;

    /** Test switch (/ds critter spawners): no natural bird or butterfly spawns. Not saved. */
    public static boolean paused;

    /** Birds the timer spawned since the last reset (tests: /ds critter spawned). */
    public static int spawned;

    private static final Map<UUID, Integer> TIMERS = new HashMap<>();

    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel islands = event.getServer().getLevel(DSRefs.ISLANDS);
        if (islands == null || paused) {
            return;
        }
        boolean canSpawn = !Critters.isNight(islands);
        for (ServerPlayer player : islands.players()) {
            if (player.isSpectator()) {
                continue;
            }
            if (!canSpawn) {
                TIMERS.remove(player.getUUID());
                continue;
            }
            int left = TIMERS.computeIfAbsent(player.getUUID(),
                    id -> Critters.randomTicks(islands.getRandom(), 0, MAX_DELAY - MIN_DELAY)) - 1;
            if (left <= 0) {
                if (countBirds(islands, player) < MAX_BIRDS) {
                    if (spawnFor(islands, player, null) != null) {
                        spawned++;
                    }
                }
                left = Critters.randomTicks(islands.getRandom(), MIN_DELAY, MAX_DELAY);
            }
            TIMERS.put(player.getUUID(), left);
        }
    }

    private static int countBirds(ServerLevel level, ServerPlayer player) {
        return level.getEntitiesOfClass(DSBird.class, player.getBoundingBox().inflate(64),
                b -> b.distanceToSqr(player) <= 64 * 64).size();
    }

    /**
     * SpawnBirdForPlayer without the count and the timer: a bird glides in near {@code player}.
     * {@code species} forces the bird type; null picks it from the ground. Returns the bird or null
     * when no spot was found.
     */
    @Nullable
    public static DSBird spawnFor(ServerLevel level, ServerPlayer player, @Nullable EntityType<? extends DSBird> species) {
        RandomSource random = level.getRandom();
        double theta = random.nextDouble() * Math.PI * 2;
        double radius = 6 + random.nextDouble() * 6;
        for (int i = 0; i < 12; i++) {
            double angle = theta + i * Math.PI * 2 / 12;
            int x = Mth.floor(player.getX() + Math.cos(angle) * radius);
            int z = Mth.floor(player.getZ() + Math.sin(angle) * radius);
            if (!level.hasChunk(x >> 4, z >> 4)) {
                continue;
            }
            BlockPos stand = Critters.surface(level, x, z);
            BlockState ground = level.getBlockState(stand.below());
            if (ground.isAir() || !ground.getFluidState().isEmpty() || !level.getBlockState(stand).isAir()) {
                continue;
            }
            return spawnAt(level, stand, ground, species);
        }
        return null;
    }

    /** SpawnBird: the species of the ground, bait under it when there is any, 15 blocks above the stand. */
    public static DSBird spawnAt(ServerLevel level, BlockPos stand, BlockState ground,
                                 @Nullable EntityType<? extends DSBird> species) {
        double x = stand.getX() + 0.5;
        double z = stand.getZ() + 0.5;
        double groundY = stand.getY();
        ItemEntity bait = findBait(level, x, groundY, z);
        if (bait != null) {
            x = bait.getX();
            z = bait.getZ();
            groundY = bait.getY();
        }
        EntityType<? extends DSBird> type = species != null ? species : pick(level, ground, level.getRandom());
        DSBird bird = type.create(level);
        bird.moveTo(x, groundY + DSBird.SPAWN_HEIGHT, z, 0.0F, 0.0F);
        bird.finalizeSpawn(level, level.getCurrentDifficultyAt(stand), MobSpawnType.EVENT, null);
        bird.glideIn(groundY, bait);
        level.addFreshEntity(bird);
        return bird;
    }

    /** birdspawner PickBird: BIRD_TYPES by tile, robin becomes robin_winter in winter. */
    private static EntityType<? extends DSBird> pick(ServerLevel level, BlockState ground, RandomSource random) {
        boolean grass = ground.is(Blocks.GRASS_BLOCK);
        if (!grass) {
            return DSEntities.CROW.get();
        }
        return Critters.isWinter(level) ? DSEntities.ROBIN_WINTER.get() : DSEntities.ROBIN.get();
    }

    /** Seeds on the ground within 15 blocks that no threat stands near (eater:CanEat and bait). */
    @Nullable
    private static ItemEntity findBait(ServerLevel level, double x, double y, double z) {
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class,
                Critters.around(new net.minecraft.world.phys.Vec3(x, y, z), BAIT_RANGE),
                e -> e.getItem().is(DSItems.SEEDS.get()) && e.onGround());
        for (ItemEntity item : items) {
            boolean danger = !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    item.getBoundingBox().inflate(DANGER_RANGE), Critters::isThreat).isEmpty();
            if (!danger) {
                return item;
            }
        }
        return null;
    }

    private BirdSpawner() {
    }
}
