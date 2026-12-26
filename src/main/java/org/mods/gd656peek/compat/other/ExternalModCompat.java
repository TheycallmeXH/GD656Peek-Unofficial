package org.mods.gd656peek.compat.other;

import java.lang.reflect.Method;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.ModList;

/**
 * Zero-hard-dependency compatibility bridge for ShoulderSurfing Reloaded and VentureCraft Gliders.
 */
public final class ExternalModCompat {
    private static boolean shoulderInit;
    private static Method shoulderGetInstanceMethod;
    private static Method shoulderIsSurfingMethod;
    private static Method shoulderIsTempFirstPersonMethod;

    private static boolean glidersInit;
    private static Method glidersIsGlidingMethod;

    private ExternalModCompat() {
    }

    public static boolean isShoulderSurfingThirdPerson() {
        ensureShoulderSurfing();
        if (shoulderGetInstanceMethod == null || shoulderIsSurfingMethod == null) {
            return false;
        }
        try {
            Object instance = shoulderGetInstanceMethod.invoke(null);
            if (instance == null) {
                return false;
            }
            boolean surfing = Boolean.TRUE.equals(shoulderIsSurfingMethod.invoke(instance));
            if (!surfing) {
                return false;
            }
            if (shoulderIsTempFirstPersonMethod != null
                && Boolean.TRUE.equals(shoulderIsTempFirstPersonMethod.invoke(instance))) {
                return false;
            }
            return true;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    public static boolean isGlidingWithGlider(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        ensureGliders();
        if (glidersIsGlidingMethod == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(glidersIsGlidingMethod.invoke(null, entity));
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private static void ensureShoulderSurfing() {
        if (shoulderInit) {
            return;
        }
        shoulderInit = true;
        if (!isModLoaded("shouldersurfing")) {
            return;
        }
        try {
            Class<?> apiClass = Class.forName("com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing");
            Class<?> ifaceClass = Class.forName("com.github.exopandora.shouldersurfing.api.client.IShoulderSurfing");
            shoulderGetInstanceMethod = apiClass.getMethod("getInstance");
            shoulderIsSurfingMethod = ifaceClass.getMethod("isShoulderSurfing");
            try {
                shoulderIsTempFirstPersonMethod = ifaceClass.getMethod("isTemporaryFirstPerson");
            } catch (NoSuchMethodException ignored) {
                shoulderIsTempFirstPersonMethod = null;
            }
        } catch (ReflectiveOperationException ignored) {
            shoulderGetInstanceMethod = null;
            shoulderIsSurfingMethod = null;
        }
    }

    private static void ensureGliders() {
        if (glidersInit) {
            return;
        }
        glidersInit = true;
        if (!isModLoaded("vc_gliders") && !isModLoaded("gliders")) {
            return;
        }
        try {
            Class<?> utilClass = Class.forName("net.venturecraft.gliders.util.GliderUtil");
            glidersIsGlidingMethod = utilClass.getMethod("isGlidingWithActiveGlider", LivingEntity.class);
        } catch (ReflectiveOperationException ignored) {
            glidersIsGlidingMethod = null;
        }
    }

    private static boolean isModLoaded(String modId) {
        try {
            ModList modList = ModList.get();
            return modList != null && modList.isLoaded(modId);
        } catch (Throwable ignored) {
            return false;
        }
    }
}
