package net.celestiald.dontstarve.hive;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;

/**
 * A creature owned by a childspawner (components/childspawner.lua): it remembers the block of its
 * home (the homeseeker component) and whether it is an "emergency" child, which goes back into
 * the emergency stock instead of the normal one (TakeInChild).
 */
public interface HiveChild {

    @Nullable
    BlockPos hiveHome();

    void setHiveHome(@Nullable BlockPos home, boolean emergency);

    boolean isEmergencyChild();
}
