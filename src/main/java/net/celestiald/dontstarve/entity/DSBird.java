package net.celestiald.dontstarve.entity;

import java.util.List;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.critter.Critters;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.init.DSItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The small birds (DST prefabs "crow", "robin" = Redbird, "robin_winter" = Snowbird,
 * prefabs/birds.lua, brains/birdbrain.lua, stategraphs/SGbird.lua). One class, three entity
 * types; the vanilla chicken model with tinted skins is the placeholder art.
 *
 * <ul>
 *   <li>Health BIRD_HEALTH 25. A bird spawns 15 blocks above the ground and glides down at
 *       10-20 blocks/s (glide state), then lands.</li>
 *   <li>Landed it idles 1-2 s at a time and then (SGbird idle ontimeout) idles again 50 %,
 *       turns around 10 %, pecks 10 %, hops 10 % (5 blocks/s for 8 frames), flies away 10 %
 *       or caws 10 %. A pecking bird that was lured by a seed eats it with 30 % each peck.</li>
 *   <li>It flies away when a player or monster is within BIRD_SEE_THREAT_DISTANCE 5, at
 *       night, when burning, and when a bird nearby was attacked (up to 5 within 30). Taking
 *       off (vertical 15-20 blocks/s, or diagonal) it leaves a seed with BIRD_LEAVINGS_CHANCE
 *       0.2 (periodicspawner) and is gone after 2 s.</li>
 *   <li>In the air it cannot be hit or targeted (notarget, NOCLICK). Birds are not saved.</li>
 *   <li>Loot: one of the species feather and smallmeat, equal weights (AddRandomLoot, numrandomloot 1).</li>
 * </ul>
 */
public class DSBird extends PathfinderMob {

    public enum State { FLY_IN, LANDED, TAKEOFF, FLY_AWAY }

    private enum Act { IDLE, PECK, HOP, CAW }

    private static final EntityDataAccessor<Boolean> AIRBORNE =
            SynchedEntityData.defineId(DSBird.class, EntityDataSerializers.BOOLEAN);

    /** TUNING.BIRD_SEE_THREAT_DISTANCE. */
    private static final double SEE_THREAT_DISTANCE = 5;
    /** birds.lua OnAttacked: FindEntities radius 30, at most 5 friends (the loop stops after the sixth). */
    private static final double ALERT_RADIUS = 30;
    private static final int ALERT_MAX = 6;
    /** TUNING.BIRD_LEAVINGS_CHANCE. */
    private static final double LEAVINGS_CHANCE = 0.2;
    /** SGbird flyaway: the bird is removed 2 s after it starts to climb. */
    private static final int FLY_AWAY_TICKS = 40;
    /** The height birds spawn above the ground (birdspawner SpawnBird: spawnpoint.y = 15). */
    public static final double SPAWN_HEIGHT = 15;

    /** Test switch (/ds critter calm): landed birds do not fly away on their own. Not saved. */
    public static boolean calm;

    private State state = State.LANDED;
    private Act act = Act.IDLE;
    private int actTicks = 20;
    private int stateTicks;
    private double landY;
    private boolean startled;
    private Vec3 climb = Vec3.ZERO;
    private double glideSpeed;
    /** A seed on the ground the bird was lured by (birdspawner: bufferedaction EAT). */
    @Nullable
    private ItemEntity bait;

    public DSBird(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(25))
                .add(Attributes.MOVEMENT_SPEED, 0.2);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(AIRBORNE, false);
    }

    /** Wings out: gliding in or flying away. */
    public boolean isAirborne() {
        return entityData.get(AIRBORNE);
    }

    public State state() {
        return state;
    }

    public boolean isWinterSpecies() {
        return getType() == DSEntities.ROBIN_WINTER.get();
    }

    /** The glide state: starts {@link #SPAWN_HEIGHT} blocks above {@code ground} (the bird's own position). */
    public void glideIn(double groundY, @Nullable ItemEntity bait) {
        landY = groundY;
        this.bait = bait;
        state = State.FLY_IN;
        stateTicks = 0;
        setAirborne(true);
        setYRot(random.nextBoolean() ? 90.0F : -90.0F);
        yBodyRot = getYRot();
        yHeadRot = getYRot();
        glideSpeed = (10 + random.nextDouble() * 10) / 20.0;
        setDeltaMovement(0, -glideSpeed, 0);
    }

    private void setAirborne(boolean airborne) {
        entityData.set(AIRBORNE, airborne);
        noPhysics = airborne;
        setNoGravity(airborne);
    }

    /** The "gohome" event of birdbrain: fly away at the next chance. */
    public void startle() {
        startled = true;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return true;
    }

    /** birdspawner StartTrackingFn: target.persists = false. */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean isPickable() {
        return state == State.LANDED && super.isPickable();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return (state != State.LANDED && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
                || super.isInvulnerableTo(source);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            List<DSBird> near = level().getEntitiesOfClass(DSBird.class, getBoundingBox().inflate(ALERT_RADIUS),
                    b -> b != this && b.isAlive() && b.distanceToSqr(this) <= ALERT_RADIUS * ALERT_RADIUS);
            for (int i = 0; i < Math.min(near.size(), ALERT_MAX); i++) {
                near.get(i).startle();
            }
        }
        return hurt;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        switch (state) {
            case FLY_IN -> glide();
            case LANDED -> landed();
            case TAKEOFF -> {
                if (--stateTicks <= 0) {
                    takeOff();
                }
            }
            case FLY_AWAY -> flyAway();
        }
    }

    // --- SGbird glide: down at 10-20 blocks/s, slowing near the ground, then land ---

    private void glide() {
        double speed = glideSpeed;
        if (getY() <= landY + 2.0) {
            speed = Math.min(speed, 0.2);
        }
        if (getY() - speed <= landY + 0.05 || stateTicks++ > 200) {
            setPos(getX(), landY, getZ());
            setDeltaMovement(Vec3.ZERO);
            land();
        } else {
            setDeltaMovement(0, -speed, 0);
        }
    }

    private void land() {
        state = State.LANDED;
        setAirborne(false);
        act = Act.IDLE;
        actTicks = 20 + random.nextInt(20);
        playSound(SoundEvents.CHICKEN_STEP, 0.4F, 1.4F);
    }

    // --- landed: the SGbird idle/peck/hop/caw loop and the birdbrain ShouldFlyAway ---

    private void landed() {
        if (tickCount % 5 == 0 && shouldFlyAway()) {
            startTakeOff();
            return;
        }
        if (act == Act.HOP) {
            if (actTicks-- > 0) {
                Vec3 dir = Vec3.directionFromRotation(0, getYRot());
                setDeltaMovement(dir.x * 0.25, getDeltaMovement().y, dir.z * 0.25);
            } else {
                setAct(Act.IDLE, 20 + random.nextInt(20));
            }
            return;
        }
        if (--actTicks > 0) {
            return;
        }
        switch (act) {
            case PECK -> {
                if (random.nextFloat() < 0.3F) {
                    eatBait();
                    setAct(Act.IDLE, 20 + random.nextInt(20));
                } else {
                    setAct(Act.PECK, 20);
                }
            }
            case CAW -> {
                if (random.nextBoolean()) {
                    setAct(Act.CAW, 20);
                    playSound(getAmbientSound(), 0.8F, 1.3F);
                } else {
                    setAct(Act.IDLE, 20 + random.nextInt(20));
                }
            }
            default -> pickIdleFollowUp();
        }
    }

    private void setAct(Act next, int ticks) {
        act = next;
        actTicks = ticks;
    }

    /** SGbird idle ontimeout. */
    private void pickIdleFollowUp() {
        if (bait != null && bait.isAlive()) {
            setAct(Act.PECK, 20);
            return;
        }
        float r = random.nextFloat();
        if (r < 0.5F) {
            setAct(Act.IDLE, 20 + random.nextInt(20));
        } else if (r < 0.6F) {
            setYRot(getYRot() + 180.0F); // switch
            yBodyRot = getYRot();
            yHeadRot = getYRot();
            setAct(Act.IDLE, 20 + random.nextInt(20));
        } else if (r < 0.7F) {
            setAct(Act.PECK, 20);
        } else if (r < 0.8F) {
            setAct(Act.HOP, 6);
            setDeltaMovement(getDeltaMovement().x, 0.2, getDeltaMovement().z);
        } else if (r < 0.9F) {
            if (calm) {
                setAct(Act.IDLE, 20 + random.nextInt(20));
            } else {
                startTakeOff();
            }
        } else {
            setAct(Act.CAW, 20);
            playSound(getAmbientSound(), 0.8F, 1.3F);
        }
    }

    private void eatBait() {
        if (bait != null && bait.isAlive() && bait.distanceToSqr(this) <= 3.0 * 3.0) {
            ItemStack stack = bait.getItem();
            stack.shrink(1);
            if (stack.isEmpty()) {
                bait.discard();
            } else {
                bait.setItem(stack);
            }
            playSound(SoundEvents.GENERIC_EAT, 0.3F, 1.6F);
        }
        bait = null;
    }

    /** birdbrain ShouldFlyAway: night, burning, startled, or a player or monster within the see distance. */
    private boolean shouldFlyAway() {
        return startled || Critters.isNight(level()) || isOnFire()
                || Critters.nearestThreat(this, SEE_THREAT_DISTANCE) != null;
    }

    // --- SGbird flyaway ---

    private void startTakeOff() {
        state = State.TAKEOFF;
        stateTicks = 2 + random.nextInt(4);
        startled = false;
        playSound(SoundEvents.CHICKEN_AMBIENT, 0.6F, 1.6F);
        if (random.nextDouble() <= LEAVINGS_CHANCE) {
            leaveSeed();
        }
    }

    private void takeOff() {
        state = State.FLY_AWAY;
        stateTicks = 0;
        setAirborne(true);
        double vertical = (15 + random.nextDouble() * 5) / 20.0;
        if (random.nextBoolean()) {
            climb = new Vec3((random.nextDouble() * 4 - 2) / 20.0, vertical, (random.nextDouble() * 4 - 2) / 20.0);
        } else {
            Vec3 dir = Vec3.directionFromRotation(0, getYRot());
            double forward = (8 + random.nextDouble() * 8) / 20.0;
            climb = new Vec3(dir.x * forward, vertical, dir.z * forward);
        }
    }

    private void flyAway() {
        setDeltaMovement(climb);
        if (++stateTicks >= FLY_AWAY_TICKS) {
            discard();
        }
    }

    // --- periodicspawner: SpawnPrefabChooser and TrySpawn ---

    /** birds.lua SpawnPrefabChooser reduced to the island: the run's day count stands for player age. */
    @Nullable
    private ItemStack chooseLeaving() {
        if (Critters.isWinter(level())) {
            return null; // ChooseSeeds: not in winter
        }
        int cycles = Critters.cycles(level());
        if (cycles <= 3) {
            return new ItemStack(DSItems.SEEDS.get());
        }
        int autumn = 20;
        int year = autumn + 15;
        if (cycles <= autumn) {
            return new ItemStack(DSItems.SEEDS.get());
        }
        double chance = cycles <= year ? 0.8 : 0.6; // BIRD_DROP_SEEDS_CHANCE_ONEYEAR / PASTONEYEAR
        return random.nextDouble() <= chance ? new ItemStack(DSItems.SEEDS.get()) : null;
    }

    /** SetDensityInRange(20, 2) and SetMinimumSpacing(8): no leaving within 8 blocks, at most one more within 20. */
    private void leaveSeed() {
        ItemStack stack = chooseLeaving();
        if (stack == null) {
            return;
        }
        List<ItemEntity> same = level().getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(20),
                e -> e.getItem().is(stack.getItem()) && e.distanceToSqr(this) <= 20 * 20);
        int count = 0;
        for (ItemEntity e : same) {
            if (e.distanceToSqr(this) < 8 * 8 || ++count >= 2) {
                return;
            }
        }
        if (level() instanceof ServerLevel server) {
            ItemEntity item = new ItemEntity(server, getX(), getY(), getZ(), stack);
            item.setDefaultPickUpDelay();
            server.addFreshEntity(item);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.CHICKEN_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.CHICKEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.CHICKEN_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }

    /** Birds do not move on goals; kept so the type works with spawn eggs and /summon (lands where it stands). */
    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (state == State.LANDED) {
            landY = getY();
        }
    }
}
