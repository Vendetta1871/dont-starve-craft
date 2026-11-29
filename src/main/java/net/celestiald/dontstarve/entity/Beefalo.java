package net.celestiald.dontstarve.entity;

import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.herd.HerdData;
import net.celestiald.dontstarve.init.DSItems;
import net.celestiald.dontstarve.item.DSToolItem;
import net.celestiald.dontstarve.survive.GhostState;
import net.celestiald.dontstarve.work.DSAction;
import net.celestiald.dontstarve.world.WorldPhase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Beefalo (DST "beefalo", prefabs/beefalo.lua, brains/beefalobrain.lua): a neutral herd animal. Our own
 * mob; the cow model and skins are placeholders until DS art exists.
 *
 * <ul>
 *   <li>BEEFALO_HEALTH 1000 and BEEFALO_DAMAGE 34 scale by the player's health ratio (x2/15); it runs at
 *       BEEFALO_RUN_SPEED 7 and wanders at BEEFALO_WALK_SPEED 1 b/s; health regenerates by
 *       BEEFALO_HEALTH_REGEN every 10 s (a full heal in 3 days).</li>
 *   <li>It only attacks while its herd is in mood (mating season: red, retarget range BEEFALO_TARGET_DIST 5);
 *       otherwise it fights back when hit and shares the target with up to 5 beefalo within 30
 *       (beefalo.lua OnAttacked). It gives up a chase after 6 s, and a mood chase when it is
 *       BEEFALO_CHASE_DIST 30 from its herd (KeepTarget).</li>
 *   <li>It wanders around its herd (20 blocks by day, 5 at night), sleeps at night unless it is
 *       fighting, and wakes at dawn or when hurt.</li>
 *   <li>Every 40 to 100 DS s it drops manure (periodicspawner: not within 8 of other manure, at most 2 within 20).</li>
 *   <li>The beard (components/beard.lua) holds BEEFALO_BEARD_BITS 3 wool; a Razor shaves a sleeping
 *       beefalo (ACTIONS.SHAVE, beefalo.lua CanShaveTest), it drops all the wool and grows it back
 *       BEEFALO_HAIR_GROWTH_DAYS 3 days later.</li>
 *   <li>Loot: 4 meat, 3 beefalo wool, a horn 33 % (data/dontstarve/loot_table/entities/beefalo.json).</li>
 * </ul>
 * Domestication, saddles, riding, the beefalo bell and the horn instrument are not ported.
 */
public class Beefalo extends PathfinderMob {

    public static final int BEARD_BITS = 3;
    public static final int HAIR_GROWTH_DAYS = 3;
    /** herdmember.lua: a herdless member founds a herd after 8.1 s. */
    public static final int HERD_INIT_TICKS = 162;
    private static final double RUN_SPEED = 7.0;
    private static final double WALK_SPEED = 1.0;
    private static final double TARGET_DIST = 5.0;
    private static final double CHASE_DIST = 30.0;
    private static final int MAX_CHASE_TICKS = 6 * 20;
    private static final int SLEEP_TEST_PERIOD = 4 * 20;
    private static final int REGEN_PERIOD = 10 * 20;

    private static final EntityDataAccessor<Boolean> DATA_MOOD = SynchedEntityData.defineId(Beefalo.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SLEEPING = SynchedEntityData.defineId(Beefalo.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_WOOL = SynchedEntityData.defineId(Beefalo.class, EntityDataSerializers.INT);

    private int herdId;
    @Nullable
    private Vec3 herdAnchor;
    private int woolDays = BEARD_BITS + 1;
    private int lastCycle = Integer.MIN_VALUE;
    private boolean hairPending;
    private int herdInitTicks = HERD_INIT_TICKS;
    private int poopTicks = -1;

    public Beefalo(EntityType<? extends Beefalo> type, Level level) {
        super(type, level);
        xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(1000))
                .add(Attributes.ATTACK_DAMAGE, DSScale.stat(34))
                .add(Attributes.MOVEMENT_SPEED, DSScale.mobSpeed(RUN_SPEED))
                .add(Attributes.FOLLOW_RANGE, CHASE_DIST)
                .add(Attributes.SCALE, 1.4)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOOD, false);
        builder.define(DATA_SLEEPING, false);
        builder.define(DATA_WOOL, BEARD_BITS);
    }

    // ---- state ----

    public boolean isInMood() {
        return entityData.get(DATA_MOOD);
    }

    public boolean isSleeping() {
        return entityData.get(DATA_SLEEPING);
    }

    /** beard.bits: the wool it carries. */
    public int wool() {
        return entityData.get(DATA_WOOL);
    }

    public int herdId() {
        return herdId;
    }

    public void setHerd(int id, Vec3 pos) {
        this.herdId = id;
        this.herdAnchor = pos;
        this.herdInitTicks = -1;
    }

    public void setHerdAnchor(Vec3 pos) {
        this.herdAnchor = pos;
    }

    public void setMood(boolean mood) {
        if (isInMood() != mood) {
            entityData.set(DATA_MOOD, mood);
        }
    }

    public boolean isBaby() {
        return false;
    }

    /** Baby beefalo have no beard. */
    protected boolean hasBeard() {
        return true;
    }

    // ---- brain ----

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new BeefaloAttackGoal(this));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 4.0F) {
            @Override
            public boolean canUse() {
                return !isSleeping() && super.canUse();
            }
        });
        goalSelector.addGoal(6, new AnchoredWanderGoal(this, () -> herdAnchor,
                () -> WorldPhase.isNight(level()) ? 5.0 : 20.0, this::wanderSpeed,
                () -> !isSleeping() && getTarget() == null));
    }

    /** BEEFALO_WALK_SPEED against the run speed the movement attribute stands for. */
    protected double wanderSpeed() {
        return DSScale.speedModifier(WALK_SPEED, RUN_SPEED);
    }

    /** beefalobrain ChaseAndAttack(MAX_CHASE_TIME 6): the combat period is the combat default of 4 s. */
    private static final class BeefaloAttackGoal extends MeleeAttackGoal {
        private final Beefalo beefalo;
        private int chased;

        BeefaloAttackGoal(Beefalo beefalo) {
            super(beefalo, 1.0, true);
            this.beefalo = beefalo;
        }

        @Override
        public boolean canUse() {
            return !beefalo.isSleeping() && super.canUse();
        }

        @Override
        public void start() {
            super.start();
            chased = 0;
        }

        @Override
        public void tick() {
            super.tick();
            if (++chased > MAX_CHASE_TICKS) {
                beefalo.setTarget(null); // combat:GiveUp
            }
        }

        @Override
        protected int getAttackInterval() {
            return adjustedTickDelay(80);
        }
    }

    /** beefalo.lua Retarget (every second): while in mood, the nearest creature within 5 blocks. */
    @Nullable
    private LivingEntity moodTarget() {
        LivingEntity best = null;
        double bestDist = TARGET_DIST * TARGET_DIST;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(TARGET_DIST), x ->
                x != this && x.isAlive() && !(x instanceof Beefalo) && !(x instanceof PigKing)
                        && (!(x instanceof Player p) || !GhostState.isGhost(p) && !p.isCreative() && !p.isSpectator()))) {
            double d = distanceToSqr(e);
            if (d < bestDist) {
                best = e;
                bestDist = d;
            }
        }
        return best;
    }

    /** beefalo.lua KeepTarget: a mood chase ends when the beefalo is more than BEEFALO_CHASE_DIST from the herd. */
    private boolean keepTarget() {
        return !(herdAnchor != null && isInMood()
                && position().distanceToSqr(herdAnchor.x, getY(), herdAnchor.z) > CHASE_DIST * CHASE_DIST);
    }

    // ---- ticking ----

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            serverTick(server);
        }
    }

    private void serverTick(ServerLevel level) {
        if (herdInitTicks > 0 && --herdInitTicks == 0) {
            HerdData data = HerdData.get(level);
            if (herdId == 0 || data.herd(herdId) == null) {
                herdId = data.createHerd(level, this).id;
            }
            herdInitTicks = -1;
        }
        if (herdInitTicks < 0 && herdId != 0 && tickCount % 200 == 0 && HerdData.get(level).herd(herdId) == null) {
            herdId = 0; // the herd is gone: found a new one
            herdInitTicks = 100;
        }
        if (tickCount % REGEN_PERIOD == 0 && isAlive()) {
            heal(DSScale.stat((500.0 * 2) / (480.0 * 3) * 10.0)); // BEEFALO_HEALTH_REGEN per period
        }
        if (tickCount % SLEEP_TEST_PERIOD == 0) {
            sleeperTest(level);
        }
        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || !keepTarget())) {
            setTarget(null);
        } else if (target == null && isInMood() && !isBaby() && !isSleeping() && tickCount % 20 == 0) {
            setTarget(moodTarget());
        }
        if (tickCount % 20 == 0) {
            beardTick(level);
            poopTick(level);
        }
    }

    /** sleeper.lua DefaultSleepTest/DefaultWakeTest: asleep at night, awake in a fight, on fire or by day. */
    private void sleeperTest(ServerLevel level) {
        boolean wake = getTarget() != null || isOnFire() || !WorldPhase.isNight(level);
        if (isSleeping()) {
            if (wake) {
                wakeUp();
            }
        } else if (!wake && WorldPhase.isNight(level)) {
            fallAsleep();
        }
    }

    public void fallAsleep() {
        entityData.set(DATA_SLEEPING, true);
        getNavigation().stop();
    }

    public void wakeUp() {
        entityData.set(DATA_SLEEPING, false);
    }

    /** beard.lua OnDayComplete and the day-3 callback (beefalo.lua OnHairGrowth): the wool regrows once the beefalo is awake. */
    private void beardTick(ServerLevel level) {
        if (!hasBeard()) {
            return;
        }
        int cycle = WorldPhase.cycles(level);
        if (lastCycle == Integer.MIN_VALUE) {
            lastCycle = cycle;
        } else if (cycle != lastCycle) {
            for (int i = 0; i < cycle - lastCycle; i++) {
                woolDays++;
                if (woolDays == HAIR_GROWTH_DAYS && wool() == 0) {
                    hairPending = true;
                }
            }
            lastCycle = cycle;
        }
        if (hairPending && !isSleeping()) { // SGBeefalo hair_growth_pop
            hairPending = false;
            entityData.set(DATA_WOOL, BEARD_BITS);
        }
    }

    /** periodicspawner (40..100 DS s): manure unless within 8 of other manure or 2 lie within 20. */
    private void poopTick(ServerLevel level) {
        if (poopTicks < 0) {
            poopTicks = nextPoopDelay();
        }
        poopTicks -= 20;
        if (poopTicks > 0) {
            return;
        }
        poopTicks = nextPoopDelay();
        if (!isAlive()) {
            return;
        }
        int near = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(20.0),
                i -> i.getItem().is(DSItems.POOP.get()))) {
            if (item.distanceToSqr(this) < 8.0 * 8.0 || ++near >= 2) {
                return;
            }
        }
        dropPoop();
    }

    private int nextPoopDelay() {
        return DSScale.ticks(40.0 + random.nextDouble() * 60.0);
    }

    /** beefalo.lua PoopOnSpawned: a block behind the beefalo. */
    public ItemEntity dropPoop() {
        Vec3 back = Vec3.directionFromRotation(0.0F, getYRot()).scale(-1.0 - getBbWidth() * 0.5);
        ItemEntity poop = new ItemEntity(level(), getX() + back.x, getY() + 0.5, getZ() + back.z, new ItemStack(DSItems.POOP.get()));
        poop.setUnlimitedLifetime();
        poop.setDefaultPickUpDelay();
        level().addFreshEntity(poop);
        return poop;
    }

    // ---- combat ----

    /** beefalo.lua OnAttacked: fight back and share the target with up to 5 beefalo within 30 blocks; waking up. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            wakeUp();
            if (source.getEntity() instanceof LivingEntity attacker && attacker != this && onAttackedBy(attacker)) {
                setTarget(attacker);
                int shared = 0;
                for (Beefalo other : level().getEntitiesOfClass(Beefalo.class, getBoundingBox().inflate(30.0),
                        b -> b != this && b.isAlive() && b.getTarget() == null)) {
                    if (shared++ >= 5) {
                        break;
                    }
                    other.setTarget(attacker);
                    other.wakeUp();
                }
            }
        }
        return hurt;
    }

    /** Babies never fight back (they have no damage). */
    protected boolean onAttackedBy(LivingEntity attacker) {
        return true;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && !(target instanceof Beefalo) && !(target instanceof Player p && GhostState.isGhost(p));
    }

    // ---- shaving ----

    /** ACTIONS.SHAVE on a beefalo: a Razor, only while it sleeps (beefalo.lua CanShaveTest), only with wool. */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (DSToolItem.canDo(held, DSAction.SHAVE)) {
            if (!level().isClientSide) {
                shave(player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player, hand);
    }

    /** beard:Shave; returns whether any wool came off. */
    public boolean shave(@Nullable Player shaver) {
        if (!hasBeard() || !isAlive() || wool() == 0 || !isSleeping()) {
            if (shaver != null && isAlive() && hasBeard()) {
                shaver.displayClientMessage(Component.translatable(wool() == 0
                        ? "message.dontstarve.beefalo_nowool" : "message.dontstarve.beefalo_awake"), true);
            }
            return false;
        }
        int bits = wool();
        entityData.set(DATA_WOOL, 0);
        woolDays = 0;
        hairPending = false;
        for (int i = 0; i < bits; i++) {
            ItemEntity wool = spawnAtLocation(new ItemStack(DSItems.BEEFALOWOOL.get()), 1.5F);
            if (wool != null) {
                wool.setDeltaMovement((random.nextDouble() - 0.5) * 0.3, 0.3 + random.nextDouble() * 0.2, (random.nextDouble() - 0.5) * 0.3);
            }
        }
        return true;
    }

    // ---- misc ----

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
        if (!isSleeping()) {
            super.push(x, y, z);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isSleeping() ? null : SoundEvents.COW_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.COW_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.COW_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Herd", herdId);
        tag.putInt("Wool", wool());
        tag.putInt("WoolDays", woolDays);
        tag.putBoolean("HairPending", hairPending);
        tag.putBoolean("Sleeping", isSleeping());
        tag.putInt("PoopTicks", poopTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        herdId = tag.getInt("Herd");
        herdInitTicks = herdId == 0 ? HERD_INIT_TICKS : 100; // a saved herd id is checked soon after loading
        if (tag.contains("Wool")) {
            entityData.set(DATA_WOOL, tag.getInt("Wool"));
        }
        woolDays = tag.contains("WoolDays") ? tag.getInt("WoolDays") : BEARD_BITS + 1;
        hairPending = tag.getBoolean("HairPending");
        entityData.set(DATA_SLEEPING, tag.getBoolean("Sleeping"));
        poopTicks = tag.contains("PoopTicks") ? tag.getInt("PoopTicks") : -1;
    }
}
