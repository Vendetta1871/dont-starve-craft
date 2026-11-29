package net.celestiald.dontstarve.hive;

import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.fire.DSBurnable;
import net.celestiald.dontstarve.fire.DSFire;
import net.celestiald.dontstarve.fire.DSPropagator;
import net.celestiald.dontstarve.init.DSBlockEntities;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.init.DSItems;
import net.celestiald.dontstarve.item.DSToolItem;
import net.celestiald.dontstarve.survive.GhostState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;

/**
 * The wild Beehive (DST "beehive", prefabs/beehive.lua) and the Killer Bee Hive ("wasphive",
 * prefabs/wasphive.lua). Neither is workable: they have health (200 and 250) and die of hits, dropping
 * 3 honey and a honeycomb.
 *
 * The beehive keeps BEEHIVE_BEES 5 bees (7 in spring) and BEEHIVE_EMERGENCY_BEES 8 within
 * BEEHIVE_EMERGENCY_RADIUS 20, regrows one every BEEHIVE_REGEN_TIME 30 s and lets one out per
 * BEEHIVE_RELEASE_TIME day_time/6 = 50 s by day outside winter. Any hit, or a hit on one of its bees,
 * calls all of them out as killer bees on the attacker; a fire releases them as plain bees.
 * The wasphive never spawns on a timer: it holds WASPHIVE_WASPS 5 killer bees (regen 20 s, emergency
 * 8 within 25) and sends them all after a player that comes within 10 (playerprox 10 / 13).
 */
public class BeeHiveBlock extends Block implements EntityBlock, DSBurnable {

    private static final int BEEHIVE_BEES = 5;
    private static final int BEEHIVE_EMERGENCY_BEES = 8;
    private static final int BEEHIVE_EMERGENCY_RADIUS = 20;
    private static final int WASPHIVE_WASPS = 5;
    private static final int WASPHIVE_EMERGENCY_WASPS = 8;
    private static final int WASPHIVE_EMERGENCY_RADIUS = 25;
    private static final int PLAYERPROX_NEAR = 10;
    private static final int PLAYERPROX_FAR = 13;
    private static final float HIT_PROGRESS = 0.1F;
    private static final double UNARMED_DAMAGE = 10;

    private final boolean killerHive;

    public BeeHiveBlock(Properties properties, boolean killerHive) {
        super(properties);
        this.killerHive = killerHive;
    }

    public boolean isKillerHive() {
        return killerHive;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BeeHiveBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null
                : (lvl, pos, st, be) -> ((BeeHiveBlockEntity) be).serverTick((ServerLevel) lvl, pos);
    }

    // ---- combat ----

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return HIT_PROGRESS;
    }

    /** A completed swing is a hit on the hive (it has health, it is not worked). */
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean willHarvest, FluidState fluid) {
        if (player.isCreative()) {
            return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof BeeHiveBlockEntity hive) {
            ItemStack weapon = player.getMainHandItem();
            if (weapon.getItem() instanceof DSToolItem tool) {
                tool.postHurtEnemy(weapon, player, player);
            }
            double damage = Math.max(UNARMED_DAMAGE, player.getAttributeValue(Attributes.ATTACK_DAMAGE) / DSScale.STAT);
            hive.hit(server, pos, player, damage);
        }
        return false;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            DSFire.forget(level, pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    // ---- burnable: MakeLargeBurnable (burn time 30); large propagator, the wasphive's is medium ----

    @Override
    public float burnTime(BlockState state) {
        return 30.0F;
    }

    @Override
    public DSPropagator propagator(BlockState state) {
        return killerHive ? DSPropagator.MEDIUM : DSPropagator.LARGE;
    }

    /** MakeLargeBurnable: fx level 4. */
    @Override
    public int fxLevel(BlockState state) {
        return 4;
    }

    /** OnIgnite: the hive lets out everybody (the wasphive as killer bees). */
    @Override
    public void onIgnite(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof BeeHiveBlockEntity hive) {
            hive.spawner.releaseAll(level, pos, null, null);
        }
    }

    @Override
    public void onBurnt(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof BeeHiveBlockEntity hive) {
            hive.spawner.inside = 0;
            hive.spawner.emergencyInside = 0;
        }
        DSBurnable.defaultBurnt(level, pos);
    }

    public static class BeeHiveBlockEntity extends BlockEntity implements HiveHome {

        final ChildSpawner spawner;
        private final boolean killer;
        private boolean configured;
        private float health;
        private boolean playerNear;
        /** Season of the last configuration (SeasonalSpawnChanges); -1 before the first. */
        private int seasonOrdinal = -1;

        @SuppressWarnings("unchecked")
        public BeeHiveBlockEntity(BlockPos pos, BlockState state) {
            super(DSBlockEntities.BEEHIVE.get(), pos, state);
            this.killer = state.getBlock() instanceof BeeHiveBlock hive && hive.killerHive;
            this.spawner = new ChildSpawner(
                    () -> killer ? DSEntities.KILLERBEE.get() : DSEntities.BEE.get(),
                    () -> killer ? DSEntities.KILLERBEE.get() : DSEntities.BEE.get());
            spawner.flying = true;
        }

        public boolean isKillerHive() {
            return killer;
        }

        public float health() {
            return health;
        }

        public int inside() {
            return spawner.inside;
        }

        public int emergencyInside() {
            return spawner.emergencyInside;
        }

        @Override
        public int childrenInside() {
            return spawner.inside;
        }

        /** The release type of "killerbee" overrides. */
        public static net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> killerType() {
            return DSEntities.KILLERBEE.get();
        }

        /** SeasonalSpawnChanges (beehive); the wasphive has fixed values. */
        private void configure(ServerLevel level, BlockPos pos) {
            if (killer) {
                spawner.setPeriods(DSScale.ticks(20), DSScale.ticks(20));
                spawner.setMaxChildren(level, pos, WASPHIVE_WASPS);
                spawner.setMaxEmergencyChildren(level, pos, WASPHIVE_EMERGENCY_WASPS);
                spawner.emergencyRadius = WASPHIVE_EMERGENCY_RADIUS;
                health = 250;
            } else {
                boolean spring = HiveTime.isSpring(level);
                double mod = spring ? HiveTime.SPRING_COMBAT_MOD : 1.0;
                spawner.setPeriods((int) (DSScale.ticks(30) / mod), (int) (DSScale.ticks(300.0 / 6) / mod));
                spawner.setMaxChildren(level, pos, spring ? (int) Math.ceil(BEEHIVE_BEES * mod) : BEEHIVE_BEES);
                spawner.setMaxEmergencyChildren(level, pos, BEEHIVE_EMERGENCY_BEES);
                spawner.emergencyRadius = BEEHIVE_EMERGENCY_RADIUS;
                health = 200;
            }
            configured = true;
            seasonOrdinal = HiveTime.season(level).ordinal();
            setChanged();
        }

        /** combat:GetAttacked: every hit calls the bees out as killer bees; the last one kills the hive. */
        public void hit(ServerLevel level, BlockPos pos, @Nullable LivingEntity attacker, double damage) {
            health -= (float) damage;
            setChanged();
            if (health <= 0) {
                kill(level, pos);
                return;
            }
            level.playSound(null, pos, SoundEvents.BEEHIVE_WORK, SoundSource.BLOCKS, 1.0F, 0.6F);
            spawner.releaseAll(level, pos, attacker, killerType());
        }

        /** OnKilled: LOOT honey x3, honeycomb. */
        public void kill(ServerLevel level, BlockPos pos) {
            Block.popResource(level, pos, new ItemStack(DSItems.HONEY.get(), 3));
            Block.popResource(level, pos, new ItemStack(DSItems.HONEYCOMB.get()));
            level.removeBlock(pos, false);
        }

        @Override
        public boolean takeIn(ServerLevel level, HiveChild child) {
            if (DSFire.isBurning(level, getBlockPos())) {
                return false;
            }
            spawner.takeIn(child.isEmergencyChild());
            setChanged();
            return true;
        }

        /** beecommon.OnAttacked: ReleaseAllChildren(attacker, "killerbee"). */
        @Override
        public void childAttacked(ServerLevel level, @Nullable LivingEntity attacker) {
            spawner.releaseAll(level, getBlockPos(), attacker, killerType());
        }

        private void serverTick(ServerLevel level, BlockPos pos) {
            if (!configured || (!killer && seasonOrdinal != HiveTime.season(level).ordinal())) {
                configure(level, pos);
            }
            if (killer) {
                wasphiveProx(level, pos);
            } else if (HiveTime.isDay(level) && !HiveTime.isWinter(level)) {
                spawner.startSpawning();
            } else {
                spawner.stopSpawning();
            }
            spawner.tick(level, pos);
        }

        /** playerprox (10, 13): alive players coming near set all wasps on them. */
        private void wasphiveProx(ServerLevel level, BlockPos pos) {
            if (level.getGameTime() % 5 != 0) {
                return;
            }
            Player nearest = null;
            double nearestDist = Double.MAX_VALUE;
            double far = Double.MAX_VALUE;
            for (Player p : level.getEntitiesOfClass(Player.class, new AABB(pos).inflate(PLAYERPROX_FAR),
                    p -> p.isAlive() && !p.isSpectator() && !GhostState.isGhost(p))) {
                double dist = p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                far = Math.min(far, dist);
                if (dist <= PLAYERPROX_NEAR * PLAYERPROX_NEAR && dist < nearestDist) {
                    nearestDist = dist;
                    nearest = p;
                }
            }
            if (nearest != null && !playerNear) {
                playerNear = true;
                spawner.releaseAll(level, pos, nearest, killerType());
            } else if (playerNear && far > PLAYERPROX_FAR * PLAYERPROX_FAR) {
                playerNear = false;
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            spawner.save(tag);
            tag.putBoolean("Configured", configured);
            tag.putFloat("Health", health);
            tag.putBoolean("PlayerNear", playerNear);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            spawner.load(tag);
            configured = tag.getBoolean("Configured");
            health = tag.getFloat("Health");
            playerNear = tag.getBoolean("PlayerNear");
            spawner.emergencyRadius = killer ? WASPHIVE_EMERGENCY_RADIUS : BEEHIVE_EMERGENCY_RADIUS;
            spawner.setPeriods(killer ? DSScale.ticks(20) : DSScale.ticks(30),
                    killer ? DSScale.ticks(20) : DSScale.ticks(300.0 / 6));
        }
    }
}
