package net.celestiald.dontstarve.world;

import java.util.UUID;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.critter.Critters;
import net.celestiald.dontstarve.entity.DSRabbit;
import net.celestiald.dontstarve.init.DSBlockEntities;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.work.DSAction;
import net.celestiald.dontstarve.work.DSWork;
import net.celestiald.dontstarve.work.DSWorkable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Rabbit Hole (DST "rabbithole", prefabs/rabbithole.lua): a spawner (components/spawner.lua)
 * that keeps one persistent rabbit. Shown as a flat decal, walkable.
 *
 * <ul>
 *   <li>A new hole creates its rabbit at once (Configure with start delay 0) and, when
 *       that rabbit is inside and it is day, lets it out after {@code math.random(60, 180)} DS s
 *       (startspawning). From dusk on the hole only queues: a due release is postponed by
 *       {@code math.random(60, 120)} DS s (stopspawning, SetQueueSpawning).</li>
 *   <li>A rabbit that comes home is taken back in; at day the next outing is scheduled
 *       (onoccupied). A dead rabbit is replaced after RABBIT_RESPAWN_TIME = day_time * 4 =
 *       1200 DS s.</li>
 *   <li>DIG with a shovel, one hit (workable 1): the hole is removed and an occupant is
 *       dropped as a rabbit (dig_up).</li>
 * </ul>
 * Not ported: spring flooding (the islands have no spring), haunting, the carrot offering
 * of the rabbit king, regrowth manager registration.
 */
public class RabbitHoleBlock extends Block implements EntityBlock, DSWorkable {

    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);
    /** TUNING.RABBIT_RESPAWN_TIME = day_time * 4 (rabbithole.lua Configure), DS seconds. */
    public static final double RESPAWN_DS = 300 * 4;

    public RabbitHoleBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RabbitHoleBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null
                : (lvl, pos, st, be) -> ((RabbitHoleBlockEntity) be).tick((ServerLevel) lvl, pos);
    }

    @Override
    public DSAction workAction(BlockState state) {
        return DSAction.DIG;
    }

    @Override
    public int maxWork(BlockState state, Level level, BlockPos pos) {
        return 1;
    }

    /** rabbithole.lua dig_up: an occupant is dropped as a rabbit, then the hole is gone. */
    @Override
    public void onWorkFinished(ServerLevel level, BlockPos pos, BlockState state, @Nullable ServerPlayer worker) {
        if (level.getBlockEntity(pos) instanceof RabbitHoleBlockEntity hole && hole.state == Occupancy.INSIDE) {
            DSRabbit rabbit = hole.createRabbit(level, pos, null);
            if (rabbit != null) {
                level.addFreshEntity(rabbit);
            }
        }
        level.destroyBlock(pos, false, worker);
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return DSWork.destroyProgress(state, player, level, pos);
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean willHarvest, FluidState fluid) {
        return DSWork.onDestroyedByPlayer(state, level, pos, player)
                && super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        DSWork.forget(state, level, pos, newState);
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    /** spawner:GoHome for a rabbit that reached its hole; false when the hole is gone or the rabbit is not its child. */
    public static boolean takeBack(Level level, BlockPos pos, DSRabbit rabbit) {
        if (level.getBlockEntity(pos) instanceof RabbitHoleBlockEntity hole && hole.state == Occupancy.OUTSIDE
                && rabbit.getUUID().equals(hole.child)) {
            hole.state = Occupancy.INSIDE;
            hole.child = null;
            hole.onOccupied(level);
            hole.setChanged();
            return true;
        }
        return false;
    }

    /** spawner:OnChildKilled: the next rabbit comes after RABBIT_RESPAWN_TIME. */
    public static void childKilled(Level level, BlockPos pos, DSRabbit rabbit) {
        if (level.getBlockEntity(pos) instanceof RabbitHoleBlockEntity hole && hole.state == Occupancy.OUTSIDE
                && rabbit.getUUID().equals(hole.child)) {
            hole.state = Occupancy.NONE;
            hole.child = null;
            hole.timer = DSScale.ticks(RESPAWN_DS);
            hole.setChanged();
        }
    }

    /** Where the hole's rabbit is: no rabbit yet (waiting to be created), inside, or out in the world. */
    public enum Occupancy { NONE, INSIDE, OUTSIDE }

    public static class RabbitHoleBlockEntity extends BlockEntity {

        Occupancy state = Occupancy.NONE;
        /** Ticks until the spawner fires; -1 = no spawn pending (0 = fire on the next tick). */
        int timer = 0;
        /** spawner.queue_spawn: a due release is postponed instead of letting the rabbit out. */
        boolean queued;
        @Nullable
        UUID child;
        /** The day state seen last tick: 1 day, 0 not day, -1 unknown. */
        int lastDay = -1;

        public RabbitHoleBlockEntity(BlockPos pos, BlockState blockState) {
            super(DSBlockEntities.RABBIT_HOLE.get(), pos, blockState);
        }

        public Occupancy occupancy() {
            return state;
        }

        public int timer() {
            return timer;
        }

        public boolean queued() {
            return queued;
        }

        void tick(ServerLevel level, BlockPos pos) {
            int day = Critters.isDay(level) ? 1 : 0;
            if (day != lastDay) {
                lastDay = day;
                onIsDay(level, day == 1);
            }
            if (timer == 0) {
                timer = -1;
                fire(level, pos);
            } else if (timer > 0) {
                timer--;
            }
        }

        /** rabbithole.lua OnIsDay (no spring on the islands). */
        private void onIsDay(Level level, boolean day) {
            if (day && state == Occupancy.INSIDE) {
                startSpawning(level.getRandom());
            } else {
                queued = true;
            }
            setChanged();
        }

        /** rabbithole.lua startspawning: queue off; a release in math.random(60, 180) DS s unless one is pending. */
        private void startSpawning(RandomSource random) {
            queued = false;
            if (timer < 0) {
                timer = Critters.randomTicks(random, 60, 180);
            }
        }

        /** rabbithole.lua onoccupied: by day the next outing is scheduled. */
        void onOccupied(Level level) {
            if (Critters.isDay(level)) {
                startSpawning(level.getRandom());
            }
        }

        /** spawner:ReleaseChild: create a missing rabbit inside, then let it out unless the spawn is queued. */
        private void fire(ServerLevel level, BlockPos pos) {
            if (state == Occupancy.NONE) {
                state = Occupancy.INSIDE;
                timer = -1; // GoHome of the new rabbit cancels the spawn scheduled by onoccupied
                onOccupied(level);
                timer = -1;
            }
            if (state == Occupancy.INSIDE) {
                if (queued) {
                    timer = Critters.randomTicks(level.getRandom(), 60, 120);
                } else {
                    release(level, pos);
                }
            }
            setChanged();
        }

        /** Lets the rabbit out now (spawner:ReleaseChild past the queue); false when nobody is inside. */
        public boolean release(ServerLevel level, BlockPos pos) {
            if (state != Occupancy.INSIDE) {
                return false;
            }
            DSRabbit rabbit = createRabbit(level, pos, pos);
            if (rabbit == null) {
                return false;
            }
            level.addFreshEntity(rabbit);
            state = Occupancy.OUTSIDE;
            child = rabbit.getUUID();
            setChanged();
            return true;
        }

        /** Test hook: fire the spawner on the next tick. */
        public void fireNow() {
            timer = 0;
            setChanged();
        }

        @Nullable
        DSRabbit createRabbit(ServerLevel level, BlockPos pos, @Nullable BlockPos home) {
            BlockPos spot = findSpawnSpot(level, pos, level.getRandom());
            DSRabbit rabbit = DSEntities.RABBIT.get().create(level);
            if (rabbit == null) {
                return null;
            }
            rabbit.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.getRandom().nextFloat() * 360.0F, 0.0F);
            rabbit.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.SPAWNER, null);
            if (home != null) {
                rabbit.setHome(home.immutable());
            }
            return rabbit;
        }

        /** Spawner:ReleaseChild offset: a free spot next to the hole (the hole itself when none). */
        private static BlockPos findSpawnSpot(ServerLevel level, BlockPos hole, RandomSource random) {
            for (int attempt = 0; attempt < 12; attempt++) {
                BlockPos candidate = hole.offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
                if (!candidate.equals(hole)
                        && level.getBlockState(candidate.below()).isSolidRender(level, candidate.below())
                        && level.getBlockState(candidate).getCollisionShape(level, candidate).isEmpty()
                        && level.getBlockState(candidate.above()).getCollisionShape(level, candidate.above()).isEmpty()) {
                    return candidate;
                }
            }
            return hole;
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putInt("State", state.ordinal());
            tag.putInt("Timer", timer);
            tag.putBoolean("Queued", queued);
            if (child != null) {
                tag.putUUID("Child", child);
            }
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            state = tag.contains("State") ? Occupancy.values()[tag.getInt("State")] : Occupancy.NONE;
            timer = tag.contains("Timer") ? tag.getInt("Timer") : 0;
            queued = tag.getBoolean("Queued");
            child = tag.hasUUID("Child") ? tag.getUUID("Child") : null;
        }
    }
}
