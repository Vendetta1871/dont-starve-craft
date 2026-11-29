package net.celestiald.dontstarve.entity;

import java.util.EnumSet;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * DST behaviours/wander.lua: walk in short legs in random directions, pausing in between, never
 * leaving {@code radius} blocks around the anchor (a leg that would end outside points back at it).
 * Without an anchor the mob roams around where it stands.
 */
public class AnchoredWanderGoal extends Goal {

    private final PathfinderMob mob;
    private final Supplier<Vec3> anchor;
    private final DoubleSupplier radius;
    private final DoubleSupplier speed;
    private final BooleanSupplier enabled;
    private long nextTime;

    public AnchoredWanderGoal(PathfinderMob mob, Supplier<Vec3> anchor, DoubleSupplier radius, DoubleSupplier speedModifier,
                              BooleanSupplier enabled) {
        this.mob = mob;
        this.anchor = anchor;
        this.radius = radius;
        this.speed = speedModifier;
        this.enabled = enabled;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (!enabled.getAsBoolean() || mob.level().getGameTime() < nextTime) {
            return false;
        }
        Vec3 target = pickTarget();
        if (target == null) {
            nextTime = mob.level().getGameTime() + 20;
            return false;
        }
        return mob.getNavigation().moveTo(target.x, target.y, target.z, speed.getAsDouble());
    }

    @Nullable
    private Vec3 pickTarget() {
        Vec3 from = anchor.get();
        double limit = radius.getAsDouble();
        Vec3 here = mob.position();
        double angle;
        double leg = 4.0 + mob.getRandom().nextDouble() * 6.0;
        if (from != null && from.distanceToSqr(here.x, from.y, here.z) > limit * limit) {
            angle = Math.atan2(from.z - here.z, from.x - here.x) + (mob.getRandom().nextDouble() - 0.5) * 0.8;
        } else {
            angle = mob.getRandom().nextDouble() * Math.PI * 2.0;
        }
        double x = here.x + Math.cos(angle) * leg;
        double z = here.z + Math.sin(angle) * leg;
        if (from != null && from.distanceToSqr(x, from.y, z) > limit * limit) {
            // the leg would leave the circle: clamp it to the rim
            double dx = x - from.x;
            double dz = z - from.z;
            double len = Math.sqrt(dx * dx + dz * dz);
            x = from.x + dx / len * limit;
            z = from.z + dz / len * limit;
        }
        int y = mob.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
        if (Math.abs(y - mob.getY()) > 6) {
            return null;
        }
        return new Vec3(x, y, z);
    }

    @Override
    public boolean canContinueToUse() {
        return enabled.getAsBoolean() && !mob.getNavigation().isDone();
    }

    @Override
    public void stop() {
        mob.getNavigation().stop();
        nextTime = mob.level().getGameTime() + 20 + mob.getRandom().nextInt(60);
    }
}
