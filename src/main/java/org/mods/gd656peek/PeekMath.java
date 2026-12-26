package org.mods.gd656peek;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public final class PeekMath {
    private PeekMath() {
    }

    public static Vec3 getForwardVector(float yaw) {
        double yawRad = Math.toRadians((double)yaw);
        return new Vec3(-Math.sin(yawRad), 0.0, Math.cos(yawRad));
    }

    public static Vec3 getOffsetBasisVector(float yaw) {
        double yawRad = Math.toRadians((double)yaw);
        return new Vec3(Math.cos(yawRad), 0.0, Math.sin(yawRad));
    }

    public static float normalizedOffset(float offset, double maxOffset) {
        return maxOffset <= 1.0E-4 ? 0.0F : Mth.clamp((float)((double)offset / maxOffset), -1.0F, 1.0F);
    }
}
