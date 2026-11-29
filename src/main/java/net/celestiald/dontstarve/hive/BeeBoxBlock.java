package net.celestiald.dontstarve.hive;

import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.entity.DSBee;
import net.celestiald.dontstarve.fire.DSBurnable;
import net.celestiald.dontstarve.fire.DSFire;
import net.celestiald.dontstarve.fire.DSPropagator;
import net.celestiald.dontstarve.init.DSBlockEntities;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.init.DSItems;
import net.celestiald.dontstarve.work.DSAction;
import net.celestiald.dontstarve.work.DSWork;
import net.celestiald.dontstarve.work.DSWorkable;
import net.celestiald.dontstarve.world.FlowerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The Bee Box (DST "beebox", prefabs/beebox.lua): a player-made hive with BEEBOX_BEES 4 bees that go out
 * by day outside winter (one per BEEBOX_RELEASE_TIME 37.5 s, regrown every BEEBOX_REGEN_TIME 120 s).
 * A bee that comes home full of pollen adds a honey (harvestable:Grow, up to 6). While the box is
 * far from every player (asleep) it makes one honey per BEEBOX_HONEY_TIME day_time 300 s as long as
 * it has bees, there is a flower within 30 and it is not winter ({@link BeeBoxBlockEntity#sleepGrow}).
 * Harvest by hand: all honey comes out and the bees are released on the harvester (not in winter).
 * {@link #HONEY} is the look of the honey levels (>= 6, >= 3, >= 1, none; 3..0). HAMMER 4 hits; medium
 * burnable, large propagator; a burnt box is a wreck (DefaultBurntStructureFn).
 */
public class BeeBoxBlock extends Block implements EntityBlock, DSBurnable, DSWorkable {

    /** beebox.lua levels: honey3 for 6, honey2 for 3+, honey1 for 1+, bees_loop for none. */
    public static final IntegerProperty HONEY = IntegerProperty.create("honey", 0, 3);
    public static final BooleanProperty BURNT = BooleanProperty.create("burnt");

    public static final int MAX_HONEY = 6;
    private static final int BEES = 4;
    private static final int FLOWER_TEST_RADIUS = 30;
    /** TUNING.BEEBOX_HONEY_TIME day_time. */
    private static final int HONEY_TICKS = DSScale.ticks(300);

    public BeeBoxBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HONEY, 0).setValue(BURNT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HONEY, BURNT);
    }

    /** The honey level look for a produce count. */
    public static int level(int produce) {
        return produce >= 6 ? 3 : produce >= 3 ? 2 : produce >= 1 ? 1 : 0;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BeeBoxBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null
                : (lvl, pos, st, be) -> ((BeeBoxBlockEntity) be).serverTick((ServerLevel) lvl, pos, st);
    }

    /** An empty hand harvests the honey (harvestable:Harvest by the picker). */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (state.getValue(BURNT) || !(level.getBlockEntity(pos) instanceof BeeBoxBlockEntity box) || box.honey() <= 0) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            box.harvest(server, pos, player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!newState.is(this)) {
            DSWork.forget(state, level, pos, newState);
            DSFire.forget(level, pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    // ---- burnable ----

    /** MakeMediumBurnable default burn time. */
    @Override
    public float burnTime(BlockState state) {
        return 20.0F;
    }

    @Override
    public DSPropagator propagator(BlockState state) {
        return DSPropagator.LARGE;
    }

    /** MakeMediumBurnable: fx level 3. */
    @Override
    public int fxLevel(BlockState state) {
        return 3;
    }

    @Override
    public boolean canLight(BlockState state) {
        return !state.getValue(BURNT);
    }

    /** onignite: the bees come out and spawning stops. */
    @Override
    public void onIgnite(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof BeeBoxBlockEntity box) {
            box.spawner.releaseAll(level, pos, null, null);
            box.spawner.stopSpawning();
        }
    }

    /** DefaultBurntStructureFn: a wreck with one hammer hit left. */
    @Override
    public void onBurnt(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state.setValue(BURNT, true), Block.UPDATE_ALL);
        DSWork.setWorkLeft(level, pos, 1);
    }

    // ---- workable: HAMMER, SetWorkLeft(4) ----

    @Override
    public DSAction workAction(BlockState state) {
        return DSAction.HAMMER;
    }

    @Override
    public int maxWork(BlockState state, Level level, BlockPos pos) {
        return 4;
    }

    /** onhammered: extinguish, Harvest (the bees come out), DropLoot (the recipe, a quarter when burnt). */
    @Override
    public void onWorkFinished(ServerLevel level, BlockPos pos, BlockState state, @Nullable ServerPlayer worker) {
        DSFire.extinguish(level, pos);
        if (level.getBlockEntity(pos) instanceof BeeBoxBlockEntity box && !state.getValue(BURNT)) {
            box.harvest(level, pos, null);
        }
        DSWork.dropRecipeLoot(level, pos, this, state.getValue(BURNT));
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

    public static class BeeBoxBlockEntity extends BlockEntity implements HiveHome {

        final ChildSpawner spawner = new ChildSpawner(() -> DSEntities.BEE.get(), null);
        private boolean configured;
        /** harvestable.produce. */
        private int honey;
        /** Progress of the sleep growth towards the next honey, in ticks. */
        private int sleepProgress;
        /** Game time the box last ticked; the time since then it was asleep. */
        private long lastTick = -1;
        private long pendingAway;
        private int seasonOrdinal = -1;

        public BeeBoxBlockEntity(BlockPos pos, BlockState state) {
            super(DSBlockEntities.BEEBOX.get(), pos, state);
            spawner.flying = true;
        }

        public int honey() {
            return honey;
        }

        public int inside() {
            return spawner.inside;
        }

        public int sleepProgress() {
            return sleepProgress;
        }

        @Override
        public int childrenInside() {
            return spawner.inside;
        }

        /** SeasonalSpawnChanges(beebox). */
        private void configure(ServerLevel level, BlockPos pos) {
            boolean spring = HiveTime.isSpring(level);
            double mod = spring ? HiveTime.SPRING_COMBAT_MOD : 1.0;
            spawner.setPeriods((int) (DSScale.ticks(120) / mod), (int) (DSScale.ticks(37.5) / mod));
            spawner.setMaxChildren(level, pos, spring ? (int) Math.ceil(BEES * mod) : BEES);
            configured = true;
            seasonOrdinal = HiveTime.season(level).ordinal();
            setChanged();
        }

        private void setHoney(ServerLevel level, BlockPos pos, int value) {
            honey = Math.max(0, Math.min(MAX_HONEY, value));
            BlockState state = getBlockState();
            if (state.getValue(HONEY) != level(honey)) {
                level.setBlock(pos, state.setValue(HONEY, level(honey)), Block.UPDATE_ALL);
            }
            setChanged();
        }

        // ---- harvest ----

        /** harvestable:Harvest + onharvest: the honey goes to the picker, the bees come out on them. */
        public int harvest(ServerLevel level, BlockPos pos, @Nullable Player picker) {
            int produce = honey;
            if (produce <= 0) {
                if (picker == null) {
                    releaseOnHarvest(level, pos, null);
                }
                return 0;
            }
            sleepProgress = 0;
            setHoney(level, pos, 0);
            ItemStack stack = new ItemStack(DSItems.HONEY.get(), produce);
            if (picker != null) {
                if (!picker.getInventory().add(stack)) {
                    picker.drop(stack, false);
                }
            } else {
                Block.popResource(level, pos, stack);
            }
            releaseOnHarvest(level, pos, picker);
            return produce;
        }

        private void releaseOnHarvest(ServerLevel level, BlockPos pos, @Nullable Player picker) {
            if (!getBlockState().getValue(BURNT) && !HiveTime.isWinter(level)) {
                spawner.releaseAll(level, pos, picker, null);
            }
        }

        // ---- HiveHome ----

        /** childgoinghome: a bee that comes back full of pollen makes honey. */
        @Override
        public boolean takeIn(ServerLevel level, HiveChild child) {
            if (DSFire.isBurning(level, getBlockPos()) || getBlockState().getValue(BURNT)) {
                return false;
            }
            spawner.takeIn(child.isEmergencyChild());
            if (child instanceof DSBee bee && bee.hasCollectedEnough() && honey < MAX_HONEY) {
                setHoney(level, getBlockPos(), honey + 1);
            }
            setChanged();
            return true;
        }

        @Override
        public void childAttacked(ServerLevel level, @Nullable LivingEntity attacker) {
            spawner.releaseAll(level, getBlockPos(), attacker, DSEntities.KILLERBEE.get());
        }

        // ---- sleep growth (TryStartSleepGrowing) ----

        /** CanStartGrowing: alive box with bees, not winter and a flower within 30. */
        public boolean canStartGrowing(ServerLevel level, BlockPos pos) {
            return !getBlockState().getValue(BURNT) && !HiveTime.isWinter(level) && spawner.inside > 0
                    && flowerNear(level, pos);
        }

        private static boolean flowerNear(ServerLevel level, BlockPos pos) {
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int dx = -FLOWER_TEST_RADIUS; dx <= FLOWER_TEST_RADIUS; dx++) {
                for (int dz = -FLOWER_TEST_RADIUS; dz <= FLOWER_TEST_RADIUS; dz++) {
                    if (dx * dx + dz * dz > FLOWER_TEST_RADIUS * FLOWER_TEST_RADIUS) {
                        continue;
                    }
                    for (int dy = -4; dy <= 4; dy++) {
                        cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                        if (level.isLoaded(cursor) && level.getBlockState(cursor).getBlock() instanceof FlowerBlock) {
                            return true;
                        }
                    }
                }
            }
            return false;
        }

        /** The honey that the box made while nobody was near: one per BEEBOX_HONEY_TIME. Returns honey added. */
        public int sleepGrow(ServerLevel level, BlockPos pos, long ticks) {
            if (honey >= MAX_HONEY || !canStartGrowing(level, pos)) {
                return 0;
            }
            int before = honey;
            long progress = sleepProgress + ticks;
            while (progress >= HONEY_TICKS && honey < MAX_HONEY) {
                progress -= HONEY_TICKS;
                setHoney(level, pos, honey + 1);
            }
            sleepProgress = honey >= MAX_HONEY ? 0 : (int) progress;
            setChanged();
            return honey - before;
        }

        // ---- time ----

        private void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
            long now = level.getGameTime();
            if (lastTick >= 0 && now - lastTick > 200) {
                pendingAway = now - lastTick;
            }
            lastTick = now;
            if (pendingAway > 0) {
                long away = pendingAway;
                pendingAway = 0;
                sleepGrow(level, pos, away);
            }
            if (!configured || seasonOrdinal != HiveTime.season(level).ordinal()) {
                configure(level, pos);
            }
            if (state.getValue(BURNT)) {
                spawner.stopSpawning();
                return;
            }
            if (HiveTime.isDay(level) && !HiveTime.isWinter(level)) {
                spawner.startSpawning();
            } else {
                spawner.stopSpawning();
            }
            spawner.tick(level, pos);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            spawner.save(tag);
            tag.putBoolean("Configured", configured);
            tag.putInt("Honey", honey);
            tag.putInt("SleepProgress", sleepProgress);
            tag.putLong("LastTick", lastTick);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            spawner.load(tag);
            configured = tag.getBoolean("Configured");
            honey = tag.getInt("Honey");
            sleepProgress = tag.getInt("SleepProgress");
            lastTick = tag.contains("LastTick") ? tag.getLong("LastTick") : -1;
            spawner.setPeriods(DSScale.ticks(120), DSScale.ticks(37.5));
        }
    }
}
