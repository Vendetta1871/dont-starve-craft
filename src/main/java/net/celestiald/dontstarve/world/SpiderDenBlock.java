package net.celestiald.dontstarve.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.entity.DSSpider;
import net.celestiald.dontstarve.entity.SpiderQueen;
import net.celestiald.dontstarve.fire.DSBurnable;
import net.celestiald.dontstarve.fire.DSFire;
import net.celestiald.dontstarve.fire.DSPropagator;
import net.celestiald.dontstarve.hive.ChildSpawner;
import net.celestiald.dontstarve.hive.HiveHome;
import net.celestiald.dontstarve.hive.HiveChild;
import net.celestiald.dontstarve.hive.HiveTime;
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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Spider Den (DST "spiderden", "spiderden_2", "spiderden_3", prefabs/spiderden.lua): one block whose
 * {@link #STAGE} is the growable stage. A childspawner that holds SPIDERDEN_SPIDERS {3, 6, 9}
 * spiders and an emergency stock of SPIDERDEN_EMERGENCY_WARRIORS {0, 4, 8} spider warriors,
 * regrows one every SPIDERDEN_REGEN_TIME 90 s and lets them out one per SPIDERDEN_RELEASE_TIME 5 s
 * only when it is not day (spiderden.lua:526-545, 736-754). At dawn its spiders walk home and are
 * stored again. It is not workable: it has SPIDERDEN_HEALTH {250, 500, 1000} and dies of hits. Every
 * hit sends out defenders (up to 2/4/6, the first SPIDERDEN_WARRIORS {0, 1, 3} of them warriors) and
 * a warrior per player nearby as emergency children. Walking on its creep (radius 5/9/9) slows
 * players to 60 % and sends investigators (SpiderCreep). It grows to the next stage after
 * SPIDERDEN_GROW_TIME {8, 8 days, then 20 days for the queen} x (1 + random); the large den bursts
 * into a Spider Queen and falls back to stage 1 (or disappears when four dens or queens are near).
 * Loot: silk 2/4/6, plus a spidereggsack at stage 3. DS seconds are scaled to the Minecraft day (x2.5).
 */
public class SpiderDenBlock extends Block implements EntityBlock, DSBurnable {

    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 1, 3);

    /** TUNING.SPIDERDEN_*, indexed by stage - 1. */
    private static final int[] SPIDERS = {3, 6, 9};
    private static final int[] WARRIORS = {0, 1, 3};
    private static final int[] EMERGENCY_WARRIORS = {0, 4, 8};
    private static final int[] EMERGENCY_RADIUS = {10, 15, 20};
    private static final int[] HEALTH = {250, 500, 1000};
    private static final int[] CREEP_RADIUS = {5, 9, 9};
    /** SpawnDefenders max_release_per_stage, SpawnInvestigators max_release_per_stage. */
    private static final int[] RELEASE_ON_HIT = {2, 4, 6};
    private static final int[] RELEASE_INVESTIGATORS = {1, 2, 3};
    /** day_time 300 DS s: SPIDERDEN_GROW_TIME {8, 8, 20} days. */
    private static final double[] GROW_TIME = {8 * 300, 8 * 300, 20 * 300};
    private static final int REGEN_TICKS = DSScale.ticks(90);
    private static final int RELEASE_TICKS = DSScale.ticks(5);
    private static final int QUEEN_CAP = 4;
    private static final double QUEEN_RANGE_CHECK = 60;
    /** Hit time of the mining bar: one swing per half second. */
    private static final float HIT_PROGRESS = 0.1F;

    /** DS unarmed damage (TUNING.UNARMED_DAMAGE). */
    private static final double UNARMED_DAMAGE = 10;

    private static final VoxelShape[] SHAPES = {
            box(3.0, 0.0, 3.0, 13.0, 11.0, 13.0),
            box(1.0, 0.0, 1.0, 15.0, 14.0, 15.0),
            box(0.0, 0.0, 0.0, 16.0, 16.0, 16.0)};

    public SpiderDenBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(STAGE, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STAGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(STAGE) - 1];
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SpiderDenBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                  BlockEntityType<T> type) {
        return level.isClientSide ? null
                : (lvl, pos, st, be) -> ((SpiderDenBlockEntity) be).serverTick((ServerLevel) lvl, pos, st);
    }

    // ---- combat: the den has health and dies of hits (it is not workable) ----

    /** A hit takes one swing of the mining bar (the den is attacked, not worked). */
    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return HIT_PROGRESS;
    }

    /** A completed swing is an attack: damage, defenders; the den only goes when its health runs out. */
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean willHarvest, FluidState fluid) {
        if (player.isCreative()) {
            return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof SpiderDenBlockEntity den) {
            ItemStack weapon = player.getMainHandItem();
            if (weapon.getItem() instanceof DSToolItem tool) {
                tool.postHurtEnemy(weapon, player, player);
            }
            double damage = Math.max(UNARMED_DAMAGE, player.getAttributeValue(Attributes.ATTACK_DAMAGE) / DSScale.STAT);
            den.hit(server, pos, player, damage);
        }
        return false;
    }

    /** DST OnKilled: a destroyed den releases all its children. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock())) {
            if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof SpiderDenBlockEntity den) {
                den.spawner.releaseAll(server, pos, null, null);
            }
            DSFire.forget(level, pos);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    // ---- burnable: MakeMediumBurnable + MakeMediumPropagator (burn time 20, 30 for the large den) ----

    @Override
    public float burnTime(BlockState state) {
        return state.getValue(STAGE) == 3 ? 30.0F : 20.0F;
    }

    @Override
    public DSPropagator propagator(BlockState state) {
        return DSPropagator.MEDIUM;
    }

    /** SetFXLevel: 3, and 4 for the large den. */
    @Override
    public int fxLevel(BlockState state) {
        return state.getValue(STAGE) == 3 ? 4 : 3;
    }

    /** OnIgnite: a burning den sends out its defenders. */
    @Override
    public void onIgnite(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof SpiderDenBlockEntity den) {
            den.spawnDefenders(level, null);
        }
    }

    /** DefaultBurntFn: the den is gone; what was inside burns with it. */
    @Override
    public void onBurnt(ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockEntity(pos) instanceof SpiderDenBlockEntity den) {
            den.spawner.inside = 0;
            den.spawner.emergencyInside = 0;
        }
        DSBurnable.defaultBurnt(level, pos);
    }

    // ---- registry of loaded dens (for SummonFriends and the creep) ----

    private static final Set<SpiderDenBlockEntity> DENS = Collections.newSetFromMap(new IdentityHashMap<>());

    /** The loaded dens of a level. */
    public static List<SpiderDenBlockEntity> dens(Level level) {
        List<SpiderDenBlockEntity> list = new ArrayList<>();
        for (SpiderDenBlockEntity den : DENS) {
            if (den.getLevel() == level) {
                list.add(den);
            }
        }
        return list;
    }

    /** GetClosestInstWithTag("spiderden", inst, radius). */
    @Nullable
    public static SpiderDenBlockEntity nearestDen(ServerLevel level, BlockPos pos, double radius) {
        SpiderDenBlockEntity best = null;
        double bestDist = radius * radius;
        for (SpiderDenBlockEntity den : dens(level)) {
            double dist = den.getBlockPos().distSqr(pos);
            if (dist <= bestDist) {
                bestDist = dist;
                best = den;
            }
        }
        return best;
    }

    public static class SpiderDenBlockEntity extends BlockEntity implements HiveHome {

        final ChildSpawner spawner = new ChildSpawner(() -> DSEntities.SPIDER.get(), () -> DSEntities.SPIDER_WARRIOR.get());
        private boolean configured;
        /** Health in DS points (SPIDERDEN_HEALTH of the stage). */
        private float health;
        private int growTimer;

        public SpiderDenBlockEntity(BlockPos pos, BlockState state) {
            super(DSBlockEntities.SPIDER_DEN.get(), pos, state);
            spawner.setPeriods(REGEN_TICKS, RELEASE_TICKS);
            spawner.onSpawned = (level, child) -> { };
        }

        public int stage() {
            return getBlockState().getValue(STAGE);
        }

        public int inside() {
            return spawner.inside;
        }

        public int emergencyInside() {
            return spawner.emergencyInside;
        }

        public float health() {
            return health;
        }

        public int growTicks() {
            return growTimer;
        }

        public int creepRadius() {
            return CREEP_RADIUS[stage() - 1];
        }

        @Override
        public int childrenInside() {
            return spawner.inside;
        }

        @Override
        public void onLoad() {
            super.onLoad();
            if (level instanceof ServerLevel) {
                DENS.add(this);
            }
        }

        @Override
        public void setRemoved() {
            DENS.remove(this);
            super.setRemoved();
        }

        // ---- stages ----

        /** SetStage: spider count, emergency stock, radius and health of the stage; the stock refills. */
        private void applyStage(ServerLevel level, BlockPos pos, int stage) {
            spawner.setMaxChildren(level, pos, (int) Math.floor(HiveTime.springCombatMod(level, SPIDERS[stage - 1])));
            spawner.setMaxEmergencyChildren(level, pos, EMERGENCY_WARRIORS[stage - 1]);
            spawner.emergencyRadius = EMERGENCY_RADIUS[stage - 1];
            health = HEALTH[stage - 1];
            growTimer = DSScale.ticks(GROW_TIME[stage - 1] * (1.0 + level.random.nextDouble()));
            configured = true;
            setChanged();
        }

        /** Growable:DoGrowth: the next stage; the large den tries to make a queen. */
        public void grow(ServerLevel level, BlockPos pos, boolean force) {
            int stage = stage();
            if (stage < 3) {
                level.setBlock(pos, getBlockState().setValue(STAGE, stage + 1), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.6F);
                applyStage(level, pos, stage + 1);
            } else {
                attemptMakeQueen(level, pos, force);
            }
        }

        /** AttemptMakeQueen: nobody near and the den waits a minute or two more; else the queen bursts out. */
        public boolean attemptMakeQueen(ServerLevel level, BlockPos pos, boolean force) {
            if (!force && level.getEntitiesOfClass(Player.class, new AABB(pos).inflate(30),
                    p -> p.isAlive() && !p.isSpectator() && p.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= 900).isEmpty()) {
                growTimer = DSScale.ticks(60 + level.random.nextDouble() * 60);
                return false;
            }
            int near = 0;
            for (SpiderDenBlockEntity den : dens(level)) {
                if (den.getBlockPos().distSqr(pos) <= QUEEN_RANGE_CHECK * QUEEN_RANGE_CHECK) {
                    near++;
                }
            }
            near += level.getEntitiesOfClass(SpiderQueen.class, new AABB(pos).inflate(QUEEN_RANGE_CHECK)).size();
            SpiderQueen queen = DSEntities.SPIDER_QUEEN.get().create(level);
            if (queen != null) {
                BlockPos spot = queenSpot(level, pos, queen);
                queen.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
                queen.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), net.minecraft.world.entity.MobSpawnType.MOB_SUMMONED, null);
                level.addFreshEntity(queen);
                level.playSound(null, pos, SoundEvents.SPIDER_HURT, SoundSource.HOSTILE, 2.0F, 0.4F);
            }
            if (near < QUEEN_CAP) {
                // the large den falls back to a small one (growable:SetStage(1))
                level.setBlock(pos, getBlockState().setValue(STAGE, 1), Block.UPDATE_ALL);
                applyStage(level, pos, 1);
            } else {
                spawner.inside = 0;
                spawner.emergencyInside = 0;
                level.removeBlock(pos, false);
            }
            return true;
        }

        /** A floor spot where the queen's whole (3.6 wide) hitbox fits, so she does not suffocate in a wall. */
        private static BlockPos queenSpot(ServerLevel level, BlockPos den, SpiderQueen queen) {
            for (int attempt = 0; attempt < 48; attempt++) {
                double angle = level.random.nextDouble() * Math.PI * 2;
                double dist = 2.0 + level.random.nextDouble() * 3.0;
                BlockPos spot = BlockPos.containing(den.getX() + Math.cos(angle) * dist, den.getY(), den.getZ() + Math.sin(angle) * dist);
                if (level.getBlockState(spot).getCollisionShape(level, spot).isEmpty()
                        && level.getBlockState(spot.above()).getCollisionShape(level, spot.above()).isEmpty()
                        && level.getBlockState(spot.below()).isSolidRender(level, spot.below())
                        && level.noCollision(queen.getType().getDimensions().makeBoundingBox(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5))) {
                    return spot;
                }
            }
            return den.above();
        }

        // ---- combat ----

        /** combat:GetAttacked of the den: health goes down, defenders come out, at 0 it is killed. */
        public void hit(ServerLevel level, BlockPos pos, @Nullable LivingEntity attacker, double damage) {
            health -= (float) damage;
            setChanged();
            level.playSound(null, pos, SoundEvents.SPIDER_HURT, SoundSource.BLOCKS, 0.8F, 0.5F);
            if (health <= 0) {
                kill(level, pos, attacker);
            } else {
                spawnDefenders(level, attacker);
            }
        }

        /** OnKilled: all the children come out, the LOOT_DATA of the stage drops, the den is gone. */
        public void kill(ServerLevel level, BlockPos pos, @Nullable LivingEntity attacker) {
            int stage = stage();
            spawner.releaseAll(level, pos, null, null);
            Block.popResource(level, pos, new ItemStack(DSItems.SILK.get(), stage * 2));
            if (stage == 3) {
                Block.popResource(level, pos, new ItemStack(DSItems.SPIDEREGGSACK.get()));
            }
            level.removeBlock(pos, false);
        }

        /** SpawnDefenders: up to 2/4/6 spiders, the first warriors, and an emergency warrior per player. */
        public void spawnDefenders(ServerLevel level, @Nullable LivingEntity attacker) {
            BlockPos pos = getBlockPos();
            int stage = stage();
            level.playSound(null, pos, SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 0.8F, 0.7F);
            int release = Math.min(RELEASE_ON_HIT[stage - 1], spawner.inside);
            int warriors = Math.min(release, WARRIORS[stage - 1]);
            release = (int) Math.floor(HiveTime.springCombatMod(level, release));
            warriors = (int) Math.floor(HiveTime.springCombatMod(level, warriors));
            warriors -= countOutsideWarriors(level, pos);
            for (int k = 1; k <= release; k++) {
                EntityType<? extends Mob> type = k <= warriors ? DSEntities.SPIDER_WARRIOR.get() : DSEntities.SPIDER.get();
                blank(spawner.spawnChild(level, pos, attacker, type, false), level, attacker);
            }
            blank(spawner.trySpawnEmergencyChild(level, pos, attacker), level, attacker);
        }

        private static int countOutsideWarriors(ServerLevel level, BlockPos pos) {
            int count = 0;
            for (Mob mob : ChildSpawner.children(level, pos, false)) {
                if (mob instanceof net.celestiald.dontstarve.entity.SpiderWarrior) {
                    count++;
                }
            }
            return count;
        }

        /** combat:BlankOutAttacks(1.5 + random * 2): fresh defenders hold their first bites. */
        private static void blank(@Nullable Mob mob, ServerLevel level, @Nullable LivingEntity attacker) {
            if (mob instanceof DSSpider spider && attacker != null) {
                spider.blankOutAttacks((int) Math.round((1.5 + level.random.nextDouble() * 2) * 20));
            }
        }

        /** SpawnInvestigators (creepactivate): up to 1/2/3 spiders go and look at the intruder. */
        public void creepActivate(ServerLevel level, Player intruder) {
            BlockPos pos = getBlockPos();
            int release = Math.min(RELEASE_INVESTIGATORS[stage() - 1], spawner.inside);
            release = (int) Math.floor(HiveTime.springCombatMod(level, release));
            int investigators = 0;
            for (Mob mob : ChildSpawner.children(level, pos, false)) {
                if (mob instanceof DSSpider spider && spider.isInvestigating()) {
                    investigators++;
                }
            }
            for (int i = 0; i < release - investigators; i++) {
                Mob child = spawner.spawnChild(level, pos, null, null, false);
                if (child instanceof DSSpider spider) {
                    spider.investigate(intruder.position());
                }
            }
        }

        /** Releases every spider inside (test command; the den is "attacked" without damage). */
        public int releaseAll(ServerLevel level) {
            return spawner.releaseAll(level, getBlockPos(), null, null);
        }

        // ---- HiveHome ----

        @Override
        public boolean takeIn(ServerLevel level, HiveChild child) {
            if (DSFire.isBurning(level, getBlockPos())) {
                return false;
            }
            spawner.takeIn(child.isEmergencyChild());
            setChanged();
            return true;
        }

        @Override
        public void childAttacked(ServerLevel level, @Nullable LivingEntity attacker) {
            spawnDefenders(level, attacker);
        }

        // ---- time ----

        private void serverTick(ServerLevel level, BlockPos pos, BlockState state) {
            if (!configured) {
                applyStage(level, pos, state.getValue(STAGE));
            }
            if (--growTimer <= 0) {
                grow(level, pos, false);
                return;
            }
            // StartSpawning / StopSpawning by the clock (OnIsCaveDay)
            if (HiveTime.isDay(level)) {
                spawner.stopSpawning();
            } else {
                spawner.startSpawning();
            }
            spawner.tick(level, pos);
        }

        /** Fast-forwards {@code ticks} of growth time (test command). */
        public void advance(ServerLevel level, BlockPos pos, int ticks) {
            growTimer -= ticks;
            if (growTimer <= 0) {
                grow(level, pos, true);
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            spawner.save(tag);
            tag.putFloat("Health", health);
            tag.putInt("GrowTimer", growTimer);
            tag.putBoolean("Configured", configured);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            spawner.load(tag);
            configured = tag.getBoolean("Configured");
            health = tag.getFloat("Health");
            growTimer = tag.getInt("GrowTimer");
            spawner.emergencyRadius = EMERGENCY_RADIUS[Math.max(0, Math.min(2, getBlockState().getValue(STAGE) - 1))];
        }
    }

    /** Ghosts do not trigger the creep (locomotor:SetTriggersCreep(false) of the ghost). */
    public static boolean triggersCreep(Player player) {
        return player.isAlive() && !player.isSpectator() && !GhostState.isGhost(player);
    }
}
