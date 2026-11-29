package net.celestiald.dontstarve.world;

import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.clock.RunClock;
import net.celestiald.dontstarve.entity.Pig;
import net.celestiald.dontstarve.fire.DSBurnable;
import net.celestiald.dontstarve.fire.DSFire;
import net.celestiald.dontstarve.fire.DSPropagator;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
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
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;

/**
 * Pig House (DST "pighouse", prefabs/pighouse.lua with components/spawner.lua): shelters one pigman.
 * A new house holds a pig; the pig leaves at the start of the day (1 to 3 s after dawn) and goes back in at
 * night (pigbrain GoHomeAction). While it is inside and no player stands within 10 blocks the house
 * is lit (playerprox 10/13). A pig that dies is replaced after PIGHOUSE_SPAWN_TIME 4 days, a burning house releases
 * its pig, and hammering it (4 hits) lets the pig out and returns half the recipe (onhammered).
 * Medium burnable (20 DS s) with a large propagator, structure burnt form.
 */
public class PigHouseBlock extends Block implements EntityBlock, DSBurnable, DSWorkable {

    public static final BooleanProperty BURNT = BooleanProperty.create("burnt");
    public static final BooleanProperty LIT = BooleanProperty.create("lit");
    /** TUNING.PIGHOUSE_SPAWN_TIME = 4 days. */
    public static final int SPAWN_TIME = DSScale.ticks(4 * 480);

    public PigHouseBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BURNT, false).setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BURNT, LIT);
    }

    // ---- block entity ----

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PigHouseBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide || type != DSBlockEntities.PIG_HOUSE.get()) {
            return null;
        }
        return (l, p, s, be) -> ((PigHouseBlockEntity) be).serverTick((ServerLevel) l, p, s);
    }

    /** spawner:GoHome: the pig enters its house; false when the house cannot take it. */
    public static boolean takeIn(ServerLevel level, BlockPos pos, Pig pig) {
        if (level.getBlockEntity(pos) instanceof PigHouseBlockEntity house && house.accepts(pig)) {
            house.takeIn(level, pos, pig);
            return true;
        }
        return false;
    }

    /** spawner:OnChildKilled: the house starts the replacement timer. */
    public static void childKilled(ServerLevel level, BlockPos pos, UUID child) {
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof PigHouseBlockEntity house) {
            house.childKilled(child);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!newState.is(this)) {
            if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof PigHouseBlockEntity house) {
                house.release(server, pos);
            }
            DSWork.forget(state, level, pos, newState);
            DSFire.forget(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    // ---- burnable (MakeMediumBurnable(inst, nil, nil, true) + MakeLargePropagator) ----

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

    /** pighouse.lua onignite: the pig runs out of the burning house. */
    @Override
    public void onIgnite(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof PigHouseBlockEntity house) {
            house.release(level, pos);
        }
    }

    /** DefaultBurntStructureFn: a charred wreck with one hammer hit left. */
    @Override
    public void onBurnt(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state.setValue(BURNT, true).setValue(LIT, false), Block.UPDATE_ALL);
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

    /** onhammered: put out, release the pig, DropLoot (a quarter of the recipe when burnt). */
    @Override
    public void onWorkFinished(ServerLevel level, BlockPos pos, BlockState state, @Nullable ServerPlayer worker) {
        DSFire.extinguish(level, pos);
        if (level.getBlockEntity(pos) instanceof PigHouseBlockEntity house) {
            house.release(level, pos);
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

    public static class PigHouseBlockEntity extends BlockEntity {

        /** The sheltered pig's saved entity (spawner child record), or null while it is outside. */
        @Nullable
        private CompoundTag occupant;
        /** The pig that belongs to this house (outside or inside). */
        @Nullable
        private UUID child;
        /** Ticks until a new pig comes out after the old one died; -1 none. */
        private int respawn = -1;
        private boolean initialised;
        private boolean wasDay = true;
        /** Ticks until the door opens at the start of the day; -1 none. */
        private int doorTimer = -1;
        private boolean playerNear;

        public PigHouseBlockEntity(BlockPos pos, BlockState state) {
            super(DSBlockEntities.PIG_HOUSE.get(), pos, state);
        }

        public boolean isOccupied() {
            return occupant != null;
        }

        @Nullable
        public UUID child() {
            return child;
        }

        public int respawn() {
            return respawn;
        }

        boolean accepts(Pig pig) {
            return occupant == null && (child == null || child.equals(pig.getUUID()));
        }

        /** spawner:GoHome: the pig is stored in the house. */
        void takeIn(ServerLevel level, BlockPos pos, Pig pig) {
            CompoundTag tag = new CompoundTag();
            pig.save(tag);
            occupant = tag;
            child = pig.getUUID();
            pig.discard();
            level.playSound(null, pos, SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 1.2F);
            setChanged();
        }

        void childKilled(UUID dead) {
            if (dead.equals(child)) {
                child = null;
                occupant = null;
                respawn = SPAWN_TIME;
                setChanged();
            }
        }

        /** Creates a fresh pig inside (oninit / the replacement after the delay). */
        private void spawnChild(ServerLevel level, BlockPos pos) {
            Pig pig = DSEntities.PIGMAN.get().create(level);
            if (pig == null) {
                return;
            }
            pig.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            pig.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.SPAWNER, null);
            CompoundTag tag = new CompoundTag();
            pig.save(tag);
            occupant = tag;
            child = pig.getUUID();
            setChanged();
        }

        /** spawner:ReleaseChild: the pig comes out next to the house. */
        public boolean release(ServerLevel level, BlockPos pos) {
            if (occupant == null) {
                return false;
            }
            Optional<Entity> made = EntityType.create(occupant, level);
            occupant = null;
            setChanged();
            if (made.isEmpty() || !(made.get() instanceof Pig pig)) {
                return false;
            }
            double angle = level.random.nextDouble() * Math.PI * 2.0;
            BlockPos spot = pos;
            for (int i = 0; i < 8; i++) {
                double a = angle + i * Math.PI / 4.0;
                BlockPos c = pos.offset((int) Math.round(Math.cos(a) * 2.0), 0, (int) Math.round(Math.sin(a) * 2.0));
                if (level.getBlockState(c).getCollisionShape(level, c).isEmpty()
                        && level.getBlockState(c.above()).getCollisionShape(level, c.above()).isEmpty()) {
                    spot = c;
                    break;
                }
            }
            pig.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
            pig.setHome(pos.immutable());
            pig.onVacate();
            level.addFreshEntity(pig);
            child = pig.getUUID();
            level.playSound(null, pos, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 0.6F, 1.2F);
            setLit(level, pos, false);
            return true;
        }

        private void setLit(ServerLevel level, BlockPos pos, boolean lit) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof PigHouseBlock && state.getValue(LIT) != lit) {
                level.setBlock(pos, state.setValue(LIT, lit), Block.UPDATE_ALL);
            }
        }

        void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
            if (state.getValue(BURNT)) {
                return;
            }
            boolean day = RunClock.isDay(level);
            if (!initialised) { // oninit + spawncheckday
                initialised = true;
                if (child == null && occupant == null && respawn < 0) {
                    spawnChild(level, pos);
                }
                doorTimer = level.random.nextInt(20);
                wasDay = day;
            }
            if (respawn > 0 && --respawn == 0) {
                respawn = -1;
                spawnChild(level, pos);
                release(level, pos);
            }
            if (day && !wasDay && occupant != null) { // OnStartDay: after 1..3 s
                doorTimer = 20 + level.random.nextInt(40);
            }
            wasDay = day;
            if (doorTimer >= 0 && --doorTimer < 0 && occupant != null && (day || DSFire.isBurning(level, pos))) {
                release(level, pos);
            }
            if (level.getGameTime() % 10 == 0) {
                lights(level, pos, state);
            }
        }

        /** playerprox(10, 13): lit while occupied and no player is near. */
        private void lights(ServerLevel level, BlockPos pos, BlockState state) {
            if (occupant == null) {
                setLit(level, pos, false);
                return;
            }
            Player nearest = level.getNearestPlayer(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 13.0, false);
            double d = nearest == null ? Double.MAX_VALUE : nearest.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            if (d < 10.0 * 10.0) {
                playerNear = true;
            } else if (d > 13.0 * 13.0) {
                playerNear = false;
            }
            setLit(level, pos, !playerNear);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            if (occupant != null) {
                tag.put("Occupant", occupant);
            }
            if (child != null) {
                tag.putUUID("Child", child);
            }
            tag.putInt("Respawn", respawn);
            tag.putBoolean("Initialised", initialised);
            tag.putBoolean("WasDay", wasDay);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            occupant = tag.contains("Occupant") ? tag.getCompound("Occupant") : null;
            child = tag.hasUUID("Child") ? tag.getUUID("Child") : null;
            respawn = tag.contains("Respawn") ? tag.getInt("Respawn") : -1;
            initialised = tag.getBoolean("Initialised");
            wasDay = !tag.contains("WasDay") || tag.getBoolean("WasDay");
        }
    }
}
