package net.celestiald.dontstarve.entity;

import net.celestiald.dontstarve.trade.Tradable;
import net.celestiald.dontstarve.world.WorldPhase;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Pig King (DST "pigking", prefabs/pigking.lua): the fat ruler of the pig village, an indestructible
 * trader. Anything with a goldvalue (meat, pig skin, ...) is swapped for that many gold nuggets: after the
 * 2/3 s coin-toss animation the nuggets are launched out of him (ontradeforgold). Items with no goldvalue are
 * refused (unimpressed). He falls asleep at night (OnIsNight). The pig token wrestling minigame is not ported.
 * Our own mob; the villager model is a placeholder.
 */
public class PigKing extends PathfinderMob {

    private static final EntityDataAccessor<Boolean> DATA_SLEEPING = SynchedEntityData.defineId(PigKing.class, EntityDataSerializers.BOOLEAN);
    /** cointoss then ontradeforgold after 2/3 s. */
    private static final int TOSS_TICKS = 13;

    private int tossTicks = -1;
    private int tossGold;
    private Vec3 tossFrom = Vec3.ZERO;

    public PigKing(EntityType<? extends PigKing> type, Level level) {
        super(type, level);
        setNoAi(true);
        setInvulnerable(true);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.SCALE, 2.4)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SLEEPING, false);
    }

    public boolean isSleeping() {
        return entityData.get(DATA_SLEEPING);
    }

    /** Saved data resets the constructor's flags (summon NBT), so the rules are enforced here: indestructible, mindless. */
    @Override
    public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
        return !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean isNoAi() {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (level().isClientSide) {
            return InteractionResult.SUCCESS;
        }
        return trade(player, held) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    /** Trader:AcceptGift with AcceptTest goldvalue > 0: one item is taken, the gold follows after the toss. */
    public boolean trade(Player giver, ItemStack stack) {
        int gold = Tradable.goldValue(stack);
        if (gold <= 0 || tossTicks >= 0) {
            level().playSound(null, blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.NEUTRAL, 1.0F, 0.6F); // unimpressed
            return false;
        }
        if (!giver.getAbilities().instabuild) {
            stack.shrink(1);
        }
        tossGold = gold;
        tossTicks = TOSS_TICKS;
        tossFrom = giver.position();
        level().playSound(null, blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 0.6F);
        return true;
    }

    public int tossGoldPending() {
        return tossTicks >= 0 ? tossGold : 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            if (tossTicks >= 0 && --tossTicks < 0) {
                launchGold(server);
            }
            if (tickCount % 20 == 0) {
                entityData.set(DATA_SLEEPING, WorldPhase.isNight(server)); // OnIsNight
            }
        }
    }

    /** launchitem: speed 2..6, up 8..10 DS units/s, at an angle of 180 - giver angle +- 30 degrees. */
    private void launchGold(ServerLevel level) {
        double away = Math.atan2(getZ() - tossFrom.z, getX() - tossFrom.x);
        for (int i = 0; i < tossGold; i++) {
            ItemEntity nug = new ItemEntity(level, getX(), getY() + 3.5, getZ(), new ItemStack(goldNugget()));
            double angle = away + Math.toRadians(level.random.nextDouble() * 60.0 - 30.0);
            double speed = (level.random.nextDouble() * 4.0 + 2.0) / 20.0;
            nug.setDeltaMovement(speed * Math.cos(angle) * 2.0, 0.2 + level.random.nextDouble() * 0.1, speed * Math.sin(angle) * 2.0);
            nug.setDefaultPickUpDelay();
            level.addFreshEntity(nug);
        }
        level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.0F, 1.0F);
        tossGold = 0;
    }

    /** DST goldnugget is the vanilla gold nugget (DSRecipes SAME_AS_VANILLA). */
    private static Item goldNugget() {
        return Items.GOLD_NUGGET;
    }

}
