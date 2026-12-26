package org.mods.gd656peek.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent.Stage;
import net.minecraftforge.client.event.RenderPlayerEvent.Pre;
import net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.mods.gd656peek.Config;
import org.mods.gd656peek.PeekDynamics;
import org.mods.gd656peek.PeekHitboxGeometry;
import org.mods.gd656peek.PeekMath;
import org.mods.gd656peek.PeekRestrictions;
import org.mods.gd656peek.ServerConfig;
import org.mods.gd656peek.client.config.ClothConfigBridge;
import org.mods.gd656peek.client.keybinding.KeyBindings;
import org.mods.gd656peek.compat.other.ExternalModCompat;
import org.mods.gd656peek.compat.parcool.ParCoolCompat;
import org.mods.gd656peek.compat.tacz.TaczCompat;
import org.mods.gd656peek.network.PeekNetworking;

@EventBusSubscriber(
    modid = "gd656peek",
    value = {Dist.CLIENT}
)
public final class PeekHandler {
    private static final float TICK_DURATION_SECONDS = 0.05F;
    private static final double AUTO_PEEK_SHOULDER_OFFSET = 0.42;
    private static final double AUTO_PEEK_MIN_FACE_ALIGNMENT = 0.45;
    private static final double CAMERA_WALL_NEAR_MARGIN = 0.18;
    private static final int[][] OBB_EDGE_INDICES = new int[][]{
        {0, 1}, {1, 2}, {2, 3}, {3, 0}, {4, 5}, {5, 6}, {6, 7}, {7, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}
    };

    private static final PeekInputController INPUT_CONTROLLER = new PeekInputController();
    private static final WallSafeOffsetController OFFSET_CONTROLLER = new WallSafeOffsetController();

    // Tick-layer dynamics (physical offset + network sync)
    private static final PeekDynamics.Channel TICK_FACTOR_CHANNEL = new PeekDynamics.Channel();
    private static final PeekDynamics.Channel TICK_OFFSET_CHANNEL = new PeekDynamics.Channel();
    private static float prevTickFactor = 0.0F;
    private static float prevTickOffset = 0.0F;

    // Frame-rate-independent visual dynamics (camera roll + horizontal offset + arc drop)
    private static final PeekDynamics.Channel VISUAL_FACTOR_CHANNEL = new PeekDynamics.Channel();
    private static long lastFrameNanos = 0L;
    private static long lastStepStampNanos = 0L;

    // Target state
    private static int targetDirection = 0;
    private static float targetLeanScale = 0.0F;
    private static float targetLeanFactor = 0.0F;
    private static float targetAngleDeg = 0.0F;
    private static float targetLateralOffset = 0.0F;
    private static boolean targetAutomatic = false;
    private static PeekRestrictions.PeekPosture lastPosture = PeekRestrictions.PeekPosture.STANDING;

    // Auto-peek state
    private static int autoPeekDirection = 0;
    private static int autoPeekCandidateDirection = 0;
    private static int autoPeekCandidateTicks = 0;
    private static int autoPeekReleaseTicks = 0;

    // Network dedup state
    private static float lastSentAngleDeg = Float.NaN;
    private static float lastSentScale = Float.NaN;
    private static int lastSentDirection = Integer.MIN_VALUE;
    private static boolean lastSentAutomatic = false;
    private static int clientTicks = 0;

    // Synced server rules snapshot
    private static ServerConfig.Snapshot serverSnapshot = ServerConfig.Snapshot.defaults();
    private static Object lastClientLevel = null;

    // Smooth remote players
    private static final Map<UUID, RemotePeekState> REMOTE_STATES = new ConcurrentHashMap<>();

    private PeekHandler() {
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut evt) {
        reset();
        REMOTE_STATES.clear();
        serverSnapshot = ServerConfig.Snapshot.defaults();
        lastSentAngleDeg = Float.NaN;
        lastSentScale = Float.NaN;
        lastSentDirection = Integer.MIN_VALUE;
        lastSentAutomatic = false;
        lastClientLevel = null;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent evt) {
        if (evt.phase != Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        clientTicks++;

        while (KeyBindings.OPEN_CONFIG.consumeClick()) {
            ClothConfigBridge.openConfigScreen(mc.screen);
        }

        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive()) {
            targetDirection = 0;
            targetLeanScale = 0.0F;
            targetLeanFactor = 0.0F;
            targetAngleDeg = 0.0F;
            targetLateralOffset = 0.0F;
            targetAutomatic = false;
            sendPeekStateIfNeeded();
            reset();
            lastClientLevel = null;
            return;
        }

        if (mc.level != lastClientLevel) {
            reset();
            REMOTE_STATES.clear();
            lastClientLevel = mc.level;
        }

        prevTickFactor = TICK_FACTOR_CHANNEL.value();
        prevTickOffset = TICK_OFFSET_CHANNEL.value();
        INPUT_CONTROLLER.tickCooldown();

        updateDesiredPeekState(mc, player);

        PeekDynamics.Params params = Config.buildDynamicsParams(serverSnapshot.peekDurationSeconds);
        TICK_FACTOR_CHANNEL.step(targetLeanFactor, TICK_DURATION_SECONDS, params);
        float desiredOffset = TICK_OFFSET_CHANNEL.step(targetLateralOffset, TICK_DURATION_SECONDS, params);

        if (serverSnapshot.keepFeetStationary) {
            // Feet remain 100% planted; smoothly undo any legacy offset if player just toggled this setting
            if (OFFSET_CONTROLLER.appliedVector().lengthSqr() > 1.0E-6) {
                applyLocalLateralOffset(player, 0.0F);
            }
        } else {
            applyLocalLateralOffset(player, desiredOffset);
        }
        sendPeekStateIfNeeded();
        tickRemoteStates();
        pruneRemoteStates();
    }

    private static void updateDesiredPeekState(Minecraft mc, LocalPlayer player) {
        PeekRestrictions.PlayerStateSnapshot state = PeekRestrictions.PlayerStateSnapshot.capture(player);
        lastPosture = PeekRestrictions.resolvePosture(state);
        PeekRestrictions.Rules rules = serverSnapshot.toRules();
        PeekRestrictions.AccessDecision decision = PeekRestrictions.evaluate(state, rules);

        // GUI screen guard: never accept new keys or auto-peek while a menu/refit screen is open
        if (mc.screen != null) {
            if (Config.resetPeekOnGuiOpen) {
                INPUT_CONTROLLER.clearDirectionalState();
                clearAutoPeekState();
                applyEffectiveTargetState(player, 0, false, PeekRestrictions.AccessDecision.BLOCKED, lastPosture);
            }
            return;
        }

        if (decision == PeekRestrictions.AccessDecision.BLOCKED) {
            INPUT_CONTROLLER.clearDirectionalState();
            clearAutoPeekState();
            applyEffectiveTargetState(player, 0, false, decision, lastPosture);
            return;
        }

        long nowMs = System.currentTimeMillis();
        int cooldownTicks = secondsToTicks(serverSnapshot.peekIntervalSeconds);
        int manualDirection = INPUT_CONTROLLER.update(
            isPeekKeyDown(mc, KeyBindings.PEEK_LEFT),
            isPeekKeyDown(mc, KeyBindings.PEEK_RIGHT),
            nowMs,
            serverSnapshot.keyPeekEnabled,
            Config.peekInputMode,
            Config.holdOverlapPriority,
            Config.dualPeekResets,
            Config.inputBufferMs,
            cooldownTicks,
            serverSnapshot.bypassCooldownOnDirectionSwitch
        );

        int automaticDirection = resolveAutoPeekDirection(player, state, manualDirection == 0);
        int desiredDirection = manualDirection != 0 ? manualDirection : automaticDirection;
        boolean automatic = manualDirection == 0 && automaticDirection != 0;

        // Tactical sprint cancel when entering a peek
        if (desiredDirection != 0
            && state.isSprintingEffective()
            && serverSnapshot.sprintPeekBehavior == PeekRestrictions.SprintPeekBehavior.CANCEL_SPRINT) {
            player.setSprinting(false);
        }

        applyEffectiveTargetState(player, desiredDirection, automatic, decision, lastPosture);

        // PUBG-style ShoulderSurfing shoulder auto-swap when peeking left/right in 3rd-person
        if (Config.shoulderSurfingSyncEnabled
            && Config.shoulderSurfingReturnMode == Config.ShoulderSurfingReturnMode.KEEP_SWAPPED_SHOULDER
            && targetDirection != 0
            && ExternalModCompat.isShoulderSurfingThirdPerson()) {
            double currentOffsetX = ExternalModCompat.getShoulderSurfingOffsetX();
            if (ExternalModCompat.shouldSwapShoulder(currentOffsetX, targetDirection)) {
                ExternalModCompat.swapShoulderSurfingShoulder();
            }
        }
    }

    private static void applyEffectiveTargetState(
        LocalPlayer player,
        int desiredDirection,
        boolean automatic,
        PeekRestrictions.AccessDecision decision,
        PeekRestrictions.PeekPosture posture
    ) {
        if (desiredDirection == 0) {
            targetDirection = 0;
            targetLeanScale = 0.0F;
            targetLeanFactor = 0.0F;
            targetAngleDeg = 0.0F;
            targetLateralOffset = 0.0F;
            targetAutomatic = false;
            return;
        }

        float fullOffset = decision == PeekRestrictions.AccessDecision.VISUAL_ONLY
            ? 0.0F
            : ServerConfig.offsetForDirection(
                desiredDirection,
                posture,
                serverSnapshot.playerLateralOffset,
                serverSnapshot.crouchOffsetMultiplier,
                serverSnapshot.proneOffsetMultiplier
            );

        float wallScale = 1.0F;
        if (Config.wallClearanceLimitEnabled && player != null) {
            Vec3 anchorEye = player.getEyePosition().subtract(OFFSET_CONTROLLER.appliedVector());
            wallScale = WallClearanceLimiter.computeClearanceFactor(
                anchorEye,
                player.getYRot(),
                desiredDirection,
                posture,
                Math.abs(fullOffset),
                Config.wallClearanceMargin,
                Config.wallClearanceHeadSwingReach,
                Config.wallClearanceMinThreshold,
                (start, dir, maxDist) -> {
                    HitResult hit = clip(player, start, dir, maxDist);
                    return hit.getType() == Type.MISS ? maxDist : start.distanceTo(hit.getLocation());
                }
            );
        }

        if (wallScale <= 1.0E-4F) {
            // Completely flush against wall: cannot lean into the wall
            targetDirection = 0;
            targetLeanScale = 0.0F;
            targetLeanFactor = 0.0F;
            targetAngleDeg = 0.0F;
            targetLateralOffset = 0.0F;
            targetAutomatic = false;
            return;
        }

        targetDirection = desiredDirection;
        targetLeanScale = wallScale;
        targetLeanFactor = desiredDirection * wallScale;
        targetAutomatic = automatic;

        float postureRollMult = postureRollMultiplier(posture);
        float baseAngle = (float) Config.leanAngle * postureRollMult * wallScale;
        targetAngleDeg = desiredDirection < 0 ? -baseAngle : baseAngle;
        targetLateralOffset = fullOffset * wallScale;
    }

    private static int resolveAutoPeekDirection(
        LocalPlayer player,
        PeekRestrictions.PlayerStateSnapshot state,
        boolean allowAutoPeek
    ) {
        if (!Config.autoPeekEnabled
            || !allowAutoPeek
            || state.passenger
            || state.flying
            || state.isSwimmingInWater()
            || state.isBlockingParkourAction()) {
            clearAutoPeekState();
            return 0;
        }

        if (Config.suppressAutoPeekWhenGunTucked && TaczCompat.isTaczAdditionsGunTucked()) {
            clearAutoPeekState();
            return 0;
        }

        if (!isAutoPeekInputAllowed(player, state)) {
            clearAutoPeekState();
            return 0;
        }

        double detectDistance = Config.autoPeekDetectDistance;
        double clearSightDistance = detectDistance + 0.90;
        Vec3 forward = PeekMath.getForwardVector(player.getYRot());
        Vec3 left = PeekMath.getOffsetBasisVector(player.getYRot());
        Vec3 right = left.scale(-1.0);
        Vec3 sampleEye = player.getEyePosition().subtract(OFFSET_CONTROLLER.appliedVector());

        // Check if cover is directly in front of center eye/chest
        BlockHitResult centerHit = clipBlock(player, sampleEye.add(0.0, -0.35, 0.0), forward, detectDistance);
        if (centerHit == null) {
            centerHit = clipBlock(player, sampleEye.add(0.0, -0.10, 0.0), forward, detectDistance);
        }

        // Check lateral sightlines (wide shoulder probes looking past the cover edge)
        boolean leftBlockedNear = isBlocked(player, sampleEye.add(left.scale(AUTO_PEEK_SHOULDER_OFFSET)), forward, detectDistance)
            || isBlocked(player, sampleEye.add(left.scale(AUTO_PEEK_SHOULDER_OFFSET)).add(0.0, -0.35, 0.0), forward, detectDistance);
        boolean rightBlockedNear = isBlocked(player, sampleEye.add(right.scale(AUTO_PEEK_SHOULDER_OFFSET)), forward, detectDistance)
            || isBlocked(player, sampleEye.add(right.scale(AUTO_PEEK_SHOULDER_OFFSET)).add(0.0, -0.35, 0.0), forward, detectDistance);

        boolean leftClearFar = !isBlocked(player, sampleEye.add(left.scale(AUTO_PEEK_SHOULDER_OFFSET + 0.12)), forward, clearSightDistance);
        boolean rightClearFar = !isBlocked(player, sampleEye.add(right.scale(AUTO_PEEK_SHOULDER_OFFSET + 0.12)), forward, clearSightDistance);

        if (centerHit == null) {
            if (autoPeekDirection == 1 && leftBlockedNear && rightClearFar) {
                return confirmAutoPeekCandidate(1);
            }
            if (autoPeekDirection == -1 && rightBlockedNear && leftClearFar) {
                return confirmAutoPeekCandidate(-1);
            }
            clearAutoPeekState();
            return 0;
        }

        if (getFaceAlignment(forward, centerHit.getDirection()) < AUTO_PEEK_MIN_FACE_ALIGNMENT) {
            clearAutoPeekState();
            return 0;
        }

        int candidate = 0;
        if (!rightBlockedNear && rightClearFar && leftBlockedNear) {
            candidate = 1;
        } else if (!leftBlockedNear && leftClearFar && rightBlockedNear) {
            candidate = -1;
        } else if (rightClearFar && !leftClearFar) {
            candidate = 1;
        } else if (leftClearFar && !rightClearFar) {
            candidate = -1;
        }

        return confirmAutoPeekCandidate(candidate);
    }

    private static boolean isPeekKeyDown(Minecraft mc, KeyMapping mapping) {
        if (mapping == null || mapping.isUnbound()) {
            return false;
        }
        if (mapping.isDown()) {
            return true;
        }
        // Fallback direct GLFW check when no modifier is configured so holding Shift/C/Ctrl
        // (or amecsapi / modifier conflicts) never swallows Q/E while crouching!
        if (mc.screen == null
            && mapping.getKeyModifier() == KeyModifier.NONE
            && mapping.getKey().getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(mc.getWindow().getWindow(), mapping.getKey().getValue());
        }
        return false;
    }

    private static boolean isAutoPeekInputAllowed(LocalPlayer player, PeekRestrictions.PlayerStateSnapshot state) {
        if (state.isLandProne()) {
            return Config.autoPeekAllowProne
                || (Config.autoPeekRequireAim && isAimReadyForAutoPeek(player));
        }
        boolean crouchingAllowed = Config.autoPeekAllowCrouch && state.crouching;
        boolean aimingAllowed = Config.autoPeekRequireAim && isAimReadyForAutoPeek(player);
        boolean standingAllowed = Config.autoPeekAllowStanding && !state.crouching;
        return standingAllowed || crouchingAllowed || aimingAllowed;
    }

    private static boolean isAimReadyForAutoPeek(LocalPlayer player) {
        if (TaczCompat.isClientAiming(player) || player.isUsingItem()) {
            return true;
        }
        return TaczCompat.getClientAimingProgress(player, 1.0F) >= (float) Config.autoPeekAimThreshold;
    }

    private static boolean isBlocked(LocalPlayer player, Vec3 start, Vec3 direction, double distance) {
        return clip(player, start, direction, distance).getType() != Type.MISS;
    }

    private static HitResult clip(LocalPlayer player, Vec3 start, Vec3 direction, double distance) {
        return player.level()
            .clip(new ClipContext(start, start.add(direction.scale(distance)), Block.COLLIDER, Fluid.NONE, player));
    }

    private static BlockHitResult clipBlock(LocalPlayer player, Vec3 start, Vec3 direction, double distance) {
        if (clip(player, start, direction, distance) instanceof BlockHitResult blockHit
            && blockHit.getType() != Type.MISS) {
            return blockHit;
        }
        return null;
    }

    private static double getFaceAlignment(Vec3 forward, Direction hitFace) {
        Vec3 faceNormal = Vec3.atLowerCornerOf(hitFace.getNormal());
        return faceNormal.dot(forward.scale(-1.0));
    }

    private static int confirmAutoPeekCandidate(int candidate) {
        int confirmTicks = Math.max(1, Mth.ceil(Config.autoPeekConfirmMs / 50.0F));
        int releaseTicks = Math.max(1, Mth.ceil(Config.autoPeekReleaseMs / 50.0F));

        if (candidate == 0) {
            autoPeekCandidateDirection = 0;
            autoPeekCandidateTicks = 0;
            if (autoPeekDirection != 0) {
                autoPeekReleaseTicks++;
                if (autoPeekReleaseTicks >= releaseTicks) {
                    autoPeekDirection = 0;
                }
            }
            return autoPeekDirection;
        }

        autoPeekReleaseTicks = 0;
        if (candidate != autoPeekCandidateDirection) {
            autoPeekCandidateDirection = candidate;
            autoPeekCandidateTicks = 1;
            return autoPeekDirection == candidate ? autoPeekDirection : 0;
        }
        autoPeekCandidateTicks++;
        if (autoPeekCandidateTicks >= confirmTicks) {
            autoPeekDirection = candidate;
        }
        return autoPeekDirection;
    }

    private static void clearAutoPeekState() {
        autoPeekDirection = 0;
        autoPeekCandidateDirection = 0;
        autoPeekCandidateTicks = 0;
        autoPeekReleaseTicks = 0;
    }

    private static void applyLocalLateralOffset(LocalPlayer player, float desiredOffset) {
        OFFSET_CONTROLLER.applyTick(
            desiredOffset,
            player.getYRot(),
            Config.wallSafeDisplacementMode,
            (dx, dz) -> {
                double beforeX = player.getX();
                double beforeZ = player.getZ();
                boolean wasOnGround = player.onGround();
                player.move(MoverType.SELF, new Vec3(dx, 0.0, dz));
                player.setOnGround(wasOnGround);
                return new Vec3(player.getX() - beforeX, 0.0, player.getZ() - beforeZ);
            }
        );
    }

    private static void reset() {
        INPUT_CONTROLLER.reset();
        OFFSET_CONTROLLER.reset();
        TICK_FACTOR_CHANNEL.reset();
        TICK_OFFSET_CHANNEL.reset();
        VISUAL_FACTOR_CHANNEL.reset();
        prevTickFactor = 0.0F;
        prevTickOffset = 0.0F;
        lastFrameNanos = 0L;
        lastStepStampNanos = 0L;
        targetDirection = 0;
        targetLeanScale = 0.0F;
        targetLeanFactor = 0.0F;
        targetAngleDeg = 0.0F;
        targetLateralOffset = 0.0F;
        targetAutomatic = false;
        clearAutoPeekState();
    }

    private static void sendPeekStateIfNeeded() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) {
            return;
        }
        if (shouldSendState()) {
            PeekNetworking.sendPeekInput(targetAngleDeg, targetDirection, targetAutomatic, targetLeanScale);
            lastSentAngleDeg = targetAngleDeg;
            lastSentScale = targetLeanScale;
            lastSentDirection = targetDirection;
            lastSentAutomatic = targetAutomatic;
        }
    }

    private static boolean shouldSendState() {
        if (Float.isNaN(lastSentAngleDeg) || Float.isNaN(lastSentScale) || lastSentDirection == Integer.MIN_VALUE) {
            return true;
        }
        if (Math.abs(lastSentAngleDeg - targetAngleDeg) > 0.05F) {
            return true;
        }
        if (Math.abs(lastSentScale - targetLeanScale) > 0.03F) {
            return true;
        }
        return lastSentDirection != targetDirection
            || lastSentAutomatic != targetAutomatic
            || clientTicks % 10 == 0;
    }

    private static void tickRemoteStates() {
        if (REMOTE_STATES.isEmpty()) {
            return;
        }
        PeekDynamics.Params remoteParams = new PeekDynamics.Params(
            PeekDynamics.SmoothingCurve.CRITICALLY_DAMPED,
            0.12F,
            0.12F,
            0.85F,
            0.0F,
            0.95F,
            0.85F
        );
        for (RemotePeekState state : REMOTE_STATES.values()) {
            state.prevAngleDeg = state.angleChannel.value();
            state.prevLateralOffset = state.offsetChannel.value();
            state.angleChannel.step(state.targetAngleDeg, TICK_DURATION_SECONDS, remoteParams);
            state.offsetChannel.step(state.targetLateralOffset, TICK_DURATION_SECONDS, remoteParams);
        }
    }

    private static void pruneRemoteStates() {
        if (!REMOTE_STATES.isEmpty() && clientTicks % 40 == 0) {
            long now = System.currentTimeMillis();
            REMOTE_STATES.entrySet().removeIf(entry -> now - entry.getValue().lastUpdateMs > 4000L);
        }
    }

    private static float stepVisualLeanFactor(float partialTick) {
        if (!Config.frameRateIndependentVisual) {
            return Mth.lerp(partialTick, prevTickFactor, TICK_FACTOR_CHANNEL.value());
        }
        long now = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            lastFrameNanos = now;
            lastStepStampNanos = now;
            return VISUAL_FACTOR_CHANNEL.value();
        }
        // Guard against stepping twice within the same render frame (Camera.setup + ComputeCameraAngles)
        if (lastStepStampNanos != 0L && (now - lastStepStampNanos) < 200_000L) {
            return VISUAL_FACTOR_CHANNEL.value();
        }
        float dt = lastFrameNanos == 0L ? 0.0F : (float) ((now - lastFrameNanos) * 1.0E-9);
        lastFrameNanos = now;
        lastStepStampNanos = now;
        PeekDynamics.Params params = Config.buildDynamicsParams(serverSnapshot.peekDurationSeconds);
        return VISUAL_FACTOR_CHANNEL.step(targetLeanFactor, dt, params);
    }

    public static float getVisualLeanFactor() {
        return Config.frameRateIndependentVisual
            ? VISUAL_FACTOR_CHANNEL.value()
            : TICK_FACTOR_CHANNEL.value();
    }

    /**
     * Computes the high-refresh first-person camera offset (horizontal lateral lean + subtle arc drop)
     * in CameraMixin.setup. When keepFeetStationary is true, both horizontal camera motion AND roll
     * are driven by VISUAL_FACTOR_CHANNEL at full monitor refresh rate with visual wall-clip protection.
     */
    public static Vec3 computeFirstPersonCameraShift(
        BlockGetter level, Entity entity, Vec3 cameraPos, float partialTick
    ) {
        float visualFactor = stepVisualLeanFactor(partialTick);
        if (Math.abs(visualFactor) <= 1.0E-4F) {
            return Vec3.ZERO;
        }

        double arcDrop = Config.cameraArcDropAmount > 1.0E-4
            ? Config.cameraArcDropAmount * visualFactor * visualFactor
            : 0.0;

        if (!serverSnapshot.keepFeetStationary || !(entity instanceof Player player)) {
            return arcDrop > 1.0E-5 ? new Vec3(0.0, -arcDrop, 0.0) : Vec3.ZERO;
        }

        float maxPostureOffset = Math.abs(
            ServerConfig.offsetForDirection(
                1,
                lastPosture,
                serverSnapshot.playerLateralOffset,
                serverSnapshot.crouchOffsetMultiplier,
                serverSnapshot.proneOffsetMultiplier
            )
        );
        if (maxPostureOffset <= 1.0E-4F) {
            return arcDrop > 1.0E-5 ? new Vec3(0.0, -arcDrop, 0.0) : Vec3.ZERO;
        }

        float yaw = Mth.lerp(partialTick, player.yRotO, player.getYRot());
        // PeekMath basis points LEFT; visualFactor > 0 is Right -> negate visualFactor
        Vec3 lateralBasis = PeekMath.getOffsetBasisVector(yaw).normalize();
        double signedDistance = -(double) visualFactor * maxPostureOffset;
        Vec3 desiredShift = lateralBasis.scale(signedDistance);

        // Built-in camera wall-clip protection so camera never clips inside a wall block
        double desiredLen = Math.abs(signedDistance);
        Vec3 safeShift = desiredShift;
        if (level != null && desiredLen > 1.0E-4) {
            Vec3 probeDir = desiredShift.scale(1.0 / desiredLen);
            Vec3 probeEnd = cameraPos.add(probeDir.scale(desiredLen + CAMERA_WALL_NEAR_MARGIN));
            HitResult hit = level.clip(new ClipContext(cameraPos, probeEnd, Block.VISUAL, Fluid.NONE, entity));
            if (hit.getType() != Type.MISS) {
                double hitDist = cameraPos.distanceTo(hit.getLocation());
                double allowed = Math.max(0.0, hitDist - CAMERA_WALL_NEAR_MARGIN);
                if (allowed < desiredLen) {
                    safeShift = probeDir.scale(allowed);
                }
            }
        }

        return new Vec3(safeShift.x, -arcDrop, safeShift.z);
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ComputeCameraAngles evt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }

        float partial = (float) evt.getPartialTick();
        float visualFactor = stepVisualLeanFactor(partial);
        if (Math.abs(visualFactor) <= 1.0E-4F) {
            return;
        }

        boolean firstPerson = mc.options.getCameraType().isFirstPerson()
            && !ExternalModCompat.isShoulderSurfingThirdPerson();
        float postureMult = postureRollMultiplier(lastPosture);

        float rollDeg;
        if (firstPerson) {
            float adsProgress = TaczCompat.getClientAimingProgress(player, partial);
            float adsMult = Mth.lerp(adsProgress, 1.0F, (float) Config.adsRollMultiplier);
            float tiltGunMult = TaczCompat.isTaczTweaksTiltGunActive(player)
                ? (float) Config.taczTweaksTiltGunRollMultiplier
                : 1.0F;
            rollDeg = visualFactor * (float) Config.leanAngle * postureMult * adsMult * tiltGunMult;
        } else {
            if (!Config.thirdPersonCameraRollEnabled) {
                return;
            }
            rollDeg = visualFactor * (float) Config.thirdPersonLeanAngle * postureMult;
        }

        evt.setRoll(evt.getRoll() + rollDeg);
    }

    @SubscribeEvent
    public static void onRenderPlayerPre(Pre evt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        Player target = evt.getEntity();
        if (mc.options.getCameraType().isFirstPerson()
            && !ExternalModCompat.isShoulderSurfingThirdPerson()
            && target == mc.player) {
            return;
        }
        if (ParCoolCompat.isPlayingBlockingAnimation(target)) {
            return;
        }
        if (serverSnapshot.betterPeekModelEnabled && PlayerAnimatorBridge.shouldSuppressLegacyTransform(target)) {
            return;
        }

        float partial = evt.getPartialTick();
        float interpolatedAngle = getRenderAngleForPlayer(target, partial);
        if (Math.abs(interpolatedAngle) <= 0.05F) {
            return;
        }

        float bodyYaw = Mth.lerp(partial, target.yBodyRotO, target.yBodyRot);
        PoseStack pose = evt.getPoseStack();
        pose.mulPose(Axis.YP.rotationDegrees(-bodyYaw));
        pose.mulPose(Axis.ZP.rotationDegrees(interpolatedAngle));
        float maxAbs = (float) Math.max(1.0, Config.thirdPersonLeanAngle);
        float ratio = Mth.clamp(interpolatedAngle / maxAbs, -1.5F, 1.5F);
        float shift = PeekRestrictions.resolvePosture(target) == PeekRestrictions.PeekPosture.PRONE
            ? 0.05F * ratio
            : 0.15F * ratio;
        pose.translate(shift, 0.0F, 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(bodyYaw));
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null
            || !serverSnapshot.betterPeekModelEnabled
            || !mc.getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            return;
        }

        float partialTick = event.getPartialTick();
        PoseStack poseStack = event.getPoseStack();
        Vec3 cameraPos = event.getCamera().getPosition();
        BufferSource bufferSource = mc.renderBuffers().bufferSource();
        VertexConsumer lineBuffer = bufferSource.getBuffer(RenderType.lines());
        poseStack.pushPose();
        poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);

        for (Player player : mc.level.players()) {
            renderPeekDebugHitboxes(poseStack, lineBuffer, player, partialTick);
        }

        poseStack.popPose();
        bufferSource.endBatch(RenderType.lines());
    }

    private static void renderPeekDebugHitboxes(
        PoseStack poseStack, VertexConsumer buffer, Player player, float partialTick
    ) {
        if (player == null || !player.isAlive()) {
            return;
        }
        float renderAngle = getRenderAngleForPlayer(player, partialTick);
        float renderOffset = getRenderOffsetForPlayer(player, partialTick);
        if (!PeekHitboxGeometry.hasActiveHitboxes(renderAngle, renderOffset)) {
            return;
        }
        PeekHitboxGeometry.HitboxSet hitboxSet = PeekHitboxGeometry.build(player, renderAngle, renderOffset);
        // Green: lower body (non-headshot)
        LevelRenderer.renderLineBox(poseStack, buffer, hitboxSet.lowerBody(), 0.35F, 1.0F, 0.35F, 1.0F);
        // Cyan: torso OBB (non-headshot when preciseHeadHitboxEnabled)
        renderOrientedBox(poseStack, buffer, hitboxSet.torso(), 0.35F, 0.75F, 1.0F, 1.0F);
        // Crimson: head OBB (headshot)
        renderOrientedBox(poseStack, buffer, hitboxSet.head(), 1.0F, 0.30F, 0.30F, 1.0F);
    }

    private static void renderOrientedBox(
        PoseStack poseStack,
        VertexConsumer buffer,
        PeekHitboxGeometry.OrientedBox box,
        float red,
        float green,
        float blue,
        float alpha
    ) {
        Vec3[] corners = getCorners(box);
        for (int[] edge : OBB_EDGE_INDICES) {
            renderLineSegment(poseStack, buffer, corners[edge[0]], corners[edge[1]], red, green, blue, alpha);
        }
    }

    private static Vec3[] getCorners(PeekHitboxGeometry.OrientedBox box) {
        Vec3 right = box.axisRight().scale(box.halfRight());
        Vec3 up = box.axisUp().scale(box.halfUp());
        Vec3 forward = box.axisForward().scale(box.halfForward());
        Vec3 center = box.center();
        return new Vec3[]{
            center.subtract(right).subtract(up).subtract(forward),
            center.add(right).subtract(up).subtract(forward),
            center.add(right).add(up).subtract(forward),
            center.subtract(right).add(up).subtract(forward),
            center.subtract(right).subtract(up).add(forward),
            center.add(right).subtract(up).add(forward),
            center.add(right).add(up).add(forward),
            center.subtract(right).add(up).add(forward)
        };
    }

    private static void renderLineSegment(
        PoseStack poseStack,
        VertexConsumer buffer,
        Vec3 start,
        Vec3 end,
        float red,
        float green,
        float blue,
        float alpha
    ) {
        Vec3 normal = end.subtract(start).normalize();
        Matrix4f poseMatrix = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        int redInt = Math.round(red * 255.0F);
        int greenInt = Math.round(green * 255.0F);
        int blueInt = Math.round(blue * 255.0F);
        int alphaInt = Math.round(alpha * 255.0F);
        buffer.vertex(poseMatrix, (float) start.x, (float) start.y, (float) start.z)
            .color(redInt, greenInt, blueInt, alphaInt)
            .normal(normalMatrix, (float) normal.x, (float) normal.y, (float) normal.z)
            .endVertex();
        buffer.vertex(poseMatrix, (float) end.x, (float) end.y, (float) end.z)
            .color(redInt, greenInt, blueInt, alphaInt)
            .normal(normalMatrix, (float) normal.x, (float) normal.y, (float) normal.z)
            .endVertex();
    }

    public static void updateRemotePeekState(UUID playerId, float angleDeg, float lateralOffset) {
        RemotePeekState state = REMOTE_STATES.computeIfAbsent(playerId, ignored -> new RemotePeekState());
        state.targetAngleDeg = angleDeg;
        state.targetLateralOffset = lateralOffset;
        state.lastUpdateMs = System.currentTimeMillis();
    }

    public static void updateServerConfigSnapshot(ServerConfig.Snapshot snapshot) {
        serverSnapshot = snapshot == null ? ServerConfig.Snapshot.defaults() : snapshot;
        if (serverSnapshot.peekIntervalSeconds <= 0.0F) {
            INPUT_CONTROLLER.clearCooldown();
        }
        if (!serverSnapshot.keyPeekEnabled) {
            INPUT_CONTROLLER.clearDirectionalState();
        }
    }

    public static ServerConfig.Snapshot getServerSnapshot() {
        return serverSnapshot;
    }

    public static boolean isBetterPeekModelEnabled() {
        return serverSnapshot.betterPeekModelEnabled;
    }

    public static float getServerPlayerLateralOffset() {
        return serverSnapshot.playerLateralOffset;
    }

    public static float getRenderAngleForPlayer(Player player, float partialTick) {
        if (player == null) {
            return 0.0F;
        }
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player) {
            float factor = Config.frameRateIndependentVisual
                ? VISUAL_FACTOR_CHANNEL.value()
                : Mth.lerp(partialTick, prevTickFactor, TICK_FACTOR_CHANNEL.value());
            return factor * (float) Config.thirdPersonLeanAngle * postureRollMultiplier(lastPosture);
        }
        RemotePeekState state = REMOTE_STATES.get(player.getUUID());
        return state == null ? 0.0F : Mth.lerp(partialTick, state.prevAngleDeg, state.angleChannel.value());
    }

    public static float getRenderOffsetForPlayer(Player player, float partialTick) {
        if (player == null) {
            return 0.0F;
        }
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player) {
            return Mth.lerp(partialTick, prevTickOffset, TICK_OFFSET_CHANNEL.value());
        }
        RemotePeekState state = REMOTE_STATES.get(player.getUUID());
        return state == null ? 0.0F : Mth.lerp(partialTick, state.prevLateralOffset, state.offsetChannel.value());
    }

    private static float postureRollMultiplier(PeekRestrictions.PeekPosture posture) {
        return switch (posture) {
            case CROUCHING -> (float) Config.crouchRollMultiplier;
            case PRONE -> (float) Config.proneRollMultiplier;
            case STANDING -> 1.0F;
        };
    }

    private static int secondsToTicks(float seconds) {
        return seconds <= 0.0F ? 0 : Math.max(1, Mth.ceil(seconds / TICK_DURATION_SECONDS));
    }

    private static final class RemotePeekState {
        private float targetAngleDeg;
        private float targetLateralOffset;
        private float prevAngleDeg;
        private float prevLateralOffset;
        private final PeekDynamics.Channel angleChannel = new PeekDynamics.Channel();
        private final PeekDynamics.Channel offsetChannel = new PeekDynamics.Channel();
        private long lastUpdateMs;
    }
}
