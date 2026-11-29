package net.celestiald.dontstarve.world;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.entity.Beefalo;
import net.celestiald.dontstarve.entity.PigKing;
import net.celestiald.dontstarve.init.DSAttachments;
import net.celestiald.dontstarve.init.DSEntities;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Places the island's wildlife: the beefalo herds (room BeefalowPlain) and the Pig King (room PigKingdom).
 * Entities cannot be created while a chunk is generated, so (like {@link GroundFlint}) the first time an
 * islands chunk is loaded it is queued and, on the next server tick, the sites of
 * {@link IslandChunkGenerator#wildlife} in it are populated. Each chunk is marked so it is done once.
 * Pig houses are blocks and are placed by the generator itself (their pigs come with the block).
 */
public final class IslandWildlife {

    private static final Queue<ChunkPos> PENDING = new ConcurrentLinkedQueue<>();

    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof Level level && !level.isClientSide()
                && level.dimension().equals(DSRefs.ISLANDS)
                && !event.getChunk().getData(DSAttachments.WILDLIFE_SPAWNED.get())) {
            PENDING.add(event.getChunk().getPos());
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel islands = event.getServer().getLevel(DSRefs.ISLANDS);
        if (islands == null) {
            PENDING.clear();
            return;
        }
        for (ChunkPos pos = PENDING.poll(); pos != null; pos = PENDING.poll()) {
            LevelChunk chunk = islands.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null || chunk.getData(DSAttachments.WILDLIFE_SPAWNED.get())) {
                continue;
            }
            chunk.setData(DSAttachments.WILDLIFE_SPAWNED.get(), true);
            for (IslandChunkGenerator.WildlifeSite site : IslandChunkGenerator.wildlife(pos)) {
                spawn(islands, site);
            }
        }
    }

    private static void spawn(ServerLevel level, IslandChunkGenerator.WildlifeSite site) {
        double x = site.pos().getX() + 0.5;
        double z = site.pos().getZ() + 0.5;
        float yaw = level.random.nextFloat() * 360.0F;
        if (site.pigKing()) {
            PigKing king = DSEntities.PIGKING.get().create(level);
            if (king != null) {
                king.moveTo(x, site.pos().getY(), z, yaw, 0.0F);
                level.addFreshEntity(king);
            }
        } else {
            Beefalo beefalo = DSEntities.BEEFALO.get().create(level);
            if (beefalo != null) {
                beefalo.moveTo(x, site.pos().getY(), z, yaw, 0.0F);
                beefalo.finalizeSpawn(level, level.getCurrentDifficultyAt(site.pos()), MobSpawnType.STRUCTURE, null);
                level.addFreshEntity(beefalo);
            }
        }
    }

    private IslandWildlife() {
    }
}
