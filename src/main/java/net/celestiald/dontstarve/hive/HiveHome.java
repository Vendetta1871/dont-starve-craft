package net.celestiald.dontstarve.hive;

import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

/** The block entity side of a childspawner home that its children can walk into. */
public interface HiveHome {

    /** childspawner:GoHome: the child enters the home; false when the home refuses it (burning, destroyed). */
    boolean takeIn(ServerLevel level, HiveChild child);

    /** beecommon.OnAttacked: an attacked bee calls the whole hive out as killer bees. */
    void childAttacked(ServerLevel level, @Nullable LivingEntity attacker);

    /** childreninside of the normal stock. */
    int childrenInside();
}
