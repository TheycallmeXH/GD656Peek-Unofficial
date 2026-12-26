package org.mods.gd656peek.compat.parcool;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

/**
 * Zero-hard-dependency compatibility bridge for ParCool.
 * Classifies active ParCool actions into Crawl (prone), FastRun (sprint), and blocking high-mobility parkour actions.
 */
public final class ParCoolCompat {
    private static final Set<String> BLOCKING_ACTION_NAMES = Set.of(
        "Slide",
        "Dive",
        "Roll",
        "Dodge",
        "HorizontalWallRun",
        "VerticalWallRun",
        "WallSlide",
        "ClingToCliff",
        "ClimbUp",
        "ClimbPoles",
        "HangDown",
        "Vault",
        "CatLeap",
        "Flipping",
        "SkyDive",
        "FastSwim",
        "BreakfallReady",
        "JumpFromBar",
        "QuickTurn"
    );

    private static boolean initialized;
    private static boolean available;
    private static Method parkourabilityGetMethod;
    private static Method parkourabilityGetListMethod;
    private static Method actionIsDoingMethod;
    private static Method animationGetMethod;
    private static Method animationHasAnimatorMethod;

    private ParCoolCompat() {
    }

    public enum ParCoolActionBehavior {
        AUTO_PAUSE("auto_pause"),
        VISUAL_ONLY("visual_only"),
        IGNORE("ignore");

        public final String id;

        ParCoolActionBehavior(String id) {
            this.id = id;
        }

        public static ParCoolActionBehavior fromId(String raw) {
            String normalized = raw == null ? AUTO_PAUSE.id : raw.toLowerCase(Locale.ROOT);
            for (ParCoolActionBehavior value : values()) {
                if (value.id.equals(normalized)) {
                    return value;
                }
            }
            return AUTO_PAUSE;
        }

        public static boolean isValid(String raw) {
            if (raw == null) {
                return false;
            }
            String normalized = raw.toLowerCase(Locale.ROOT);
            for (ParCoolActionBehavior value : values()) {
                if (value.id.equals(normalized)) {
                    return true;
                }
            }
            return false;
        }
    }

    public enum ActionCategory {
        NONE,
        CRAWL,
        FAST_RUN,
        BLOCKING_PARKOUR
    }

    public static final class Snapshot {
        public static final Snapshot EMPTY = new Snapshot(false, false, false);

        public final boolean crawling;
        public final boolean fastRunning;
        public final boolean blockingAction;

        public Snapshot(boolean crawling, boolean fastRunning, boolean blockingAction) {
            this.crawling = crawling;
            this.fastRunning = fastRunning;
            this.blockingAction = blockingAction;
        }
    }

    public static ActionCategory classifyActionSimpleName(String simpleName) {
        if (simpleName == null || simpleName.isEmpty()) {
            return ActionCategory.NONE;
        }
        if ("Crawl".equals(simpleName)) {
            return ActionCategory.CRAWL;
        }
        if ("FastRun".equals(simpleName)) {
            return ActionCategory.FAST_RUN;
        }
        if (BLOCKING_ACTION_NAMES.contains(simpleName)) {
            return ActionCategory.BLOCKING_PARKOUR;
        }
        return ActionCategory.NONE;
    }

    public static Snapshot inspect(Player player) {
        if (player == null || !ensureInitialized()) {
            return Snapshot.EMPTY;
        }
        try {
            Object parkourability = parkourabilityGetMethod.invoke(null, player);
            if (parkourability == null) {
                return Snapshot.EMPTY;
            }
            Object rawList = parkourabilityGetListMethod.invoke(parkourability);
            if (!(rawList instanceof List<?> actions)) {
                return Snapshot.EMPTY;
            }
            boolean crawling = false;
            boolean fastRunning = false;
            boolean blocking = false;
            for (Object action : actions) {
                if (action == null) {
                    continue;
                }
                if (Boolean.TRUE.equals(actionIsDoingMethod.invoke(action))) {
                    ActionCategory category = classifyActionSimpleName(action.getClass().getSimpleName());
                    if (category == ActionCategory.CRAWL) {
                        crawling = true;
                    } else if (category == ActionCategory.FAST_RUN) {
                        fastRunning = true;
                    } else if (category == ActionCategory.BLOCKING_PARKOUR) {
                        blocking = true;
                    }
                }
            }
            if (!crawling && !fastRunning && !blocking) {
                return Snapshot.EMPTY;
            }
            return new Snapshot(crawling, fastRunning, blocking);
        } catch (ReflectiveOperationException ignored) {
            return Snapshot.EMPTY;
        }
    }

    public static boolean isPlayingBlockingAnimation(Player player) {
        if (player == null || !ensureInitialized()) {
            return false;
        }
        Snapshot snapshot = inspect(player);
        if (snapshot.blockingAction) {
            return true;
        }
        if (animationGetMethod == null || animationHasAnimatorMethod == null) {
            return false;
        }
        try {
            Object animation = animationGetMethod.invoke(null, player);
            if (animation == null) {
                return false;
            }
            boolean hasAnimator = Boolean.TRUE.equals(animationHasAnimatorMethod.invoke(animation));
            // Allow our own crawl/prone pose when ParCool is strictly crawling (not tumbling/sliding/wall-running)
            return hasAnimator && !snapshot.crawling && !snapshot.fastRunning;
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }

    private static boolean ensureInitialized() {
        if (initialized) {
            return available;
        }
        initialized = true;
        if (!isModLoaded("parcool")) {
            available = false;
            return false;
        }
        try {
            Class<?> parkourabilityClass = Class.forName("com.alrex.parcool.common.capability.Parkourability");
            Class<?> actionClass = Class.forName("com.alrex.parcool.common.action.Action");
            parkourabilityGetMethod = parkourabilityClass.getMethod("get", Player.class);
            parkourabilityGetListMethod = parkourabilityClass.getMethod("getList");
            actionIsDoingMethod = actionClass.getMethod("isDoing");
            try {
                Class<?> animClass = Class.forName("com.alrex.parcool.common.capability.Animation");
                animationGetMethod = animClass.getMethod("get", Player.class);
                animationHasAnimatorMethod = animClass.getMethod("hasAnimator");
            } catch (ReflectiveOperationException ignored) {
                animationGetMethod = null;
                animationHasAnimatorMethod = null;
            }
            available = true;
        } catch (ReflectiveOperationException ignored) {
            available = false;
        }
        return available;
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
