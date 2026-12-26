package org.mods.gd656peek;

import java.util.Locale;

/**
 * Curated, high-contrast FPS lean feel presets so players can switch between distinct
 * tactile profiles in one click without hand-tuning 10+ curve parameters.
 */
public enum PeekFeelPreset {
    ARENA_BREAKOUT(
        "arena_breakout",
        PeekDynamics.SmoothingCurve.EASE_OUT_BACK,
        PeekDynamics.ReturnCurveMode.CRITICALLY_DAMPED,
        0.22,
        0.18,
        0.90,
        0.95,
        1.15,
        0.62,
        0.85,
        15.0,
        0.82,
        0.045
    ),
    R6S_QUICK_PEEK(
        "r6s_quick_peek",
        PeekDynamics.SmoothingCurve.EASE_OUT_QUINT,
        PeekDynamics.ReturnCurveMode.EASE_OUT_QUINT,
        0.10,
        0.09,
        0.70,
        1.35,
        0.0,
        1.00,
        0.60,
        16.0,
        0.90,
        0.015
    ),
    SPRING_WHIP(
        "spring_whip",
        PeekDynamics.SmoothingCurve.SPRING_OVERSHOOT,
        PeekDynamics.ReturnCurveMode.SPRING_OVERSHOOT,
        0.24,
        0.20,
        0.85,
        1.05,
        1.35,
        0.46,
        1.00,
        18.0,
        0.85,
        0.050
    ),
    CINEMA_SILKY(
        "cinema_silky",
        PeekDynamics.SmoothingCurve.DOUBLE_DAMPED,
        PeekDynamics.ReturnCurveMode.DOUBLE_DAMPED,
        0.28,
        0.24,
        0.95,
        0.80,
        0.0,
        1.00,
        0.95,
        13.5,
        0.80,
        0.035
    ),
    PUBG_STEADY(
        "pubg_steady",
        PeekDynamics.SmoothingCurve.SMOOTHERSTEP,
        PeekDynamics.ReturnCurveMode.SMOOTHERSTEP,
        0.22,
        0.18,
        0.90,
        1.00,
        0.0,
        1.00,
        0.70,
        10.5,
        0.65,
        0.020
    ),
    HEAVY_MILSIM(
        "heavy_milsim",
        PeekDynamics.SmoothingCurve.SINE_IN_OUT,
        PeekDynamics.ReturnCurveMode.SINE_IN_OUT,
        0.38,
        0.34,
        1.15,
        0.72,
        0.0,
        1.00,
        0.75,
        14.0,
        0.75,
        0.070
    ),
    CUSTOM(
        "custom",
        null,
        null,
        0.0,
        0.0,
        0.0,
        0.0,
        0.0,
        0.0,
        0.0,
        0.0,
        0.0,
        0.0
    );

    public final String id;
    public final PeekDynamics.SmoothingCurve curve;
    public final PeekDynamics.ReturnCurveMode returnCurve;
    public final double inDurationSeconds;
    public final double outDurationSeconds;
    public final double switchDurationMultiplier;
    public final double curveExponent;
    public final double overshootStrength;
    public final double springDampingRatio;
    public final double velocityCarryOver;
    public final double leanAngle;
    public final double adsRollMultiplier;
    public final double cameraArcDropAmount;

    PeekFeelPreset(
        String id,
        PeekDynamics.SmoothingCurve curve,
        PeekDynamics.ReturnCurveMode returnCurve,
        double inDurationSeconds,
        double outDurationSeconds,
        double switchDurationMultiplier,
        double curveExponent,
        double overshootStrength,
        double springDampingRatio,
        double velocityCarryOver,
        double leanAngle,
        double adsRollMultiplier,
        double cameraArcDropAmount
    ) {
        this.id = id;
        this.curve = curve;
        this.returnCurve = returnCurve;
        this.inDurationSeconds = inDurationSeconds;
        this.outDurationSeconds = outDurationSeconds;
        this.switchDurationMultiplier = switchDurationMultiplier;
        this.curveExponent = curveExponent;
        this.overshootStrength = overshootStrength;
        this.springDampingRatio = springDampingRatio;
        this.velocityCarryOver = velocityCarryOver;
        this.leanAngle = leanAngle;
        this.adsRollMultiplier = adsRollMultiplier;
        this.cameraArcDropAmount = cameraArcDropAmount;
    }

    public boolean isBuiltIn() {
        return this != CUSTOM;
    }

    public void applyToClientConfig() {
        if (!isBuiltIn()) {
            return;
        }
        Config.smoothingCurve = this.curve;
        Config.returnSmoothingCurve = this.returnCurve;
        Config.peekInDurationSeconds = this.inDurationSeconds;
        Config.peekOutDurationSeconds = this.outDurationSeconds;
        Config.peekSwitchDurationMultiplier = this.switchDurationMultiplier;
        Config.curveExponent = this.curveExponent;
        Config.curveOvershootStrength = this.overshootStrength;
        Config.springDampingRatio = this.springDampingRatio;
        Config.velocityCarryOver = this.velocityCarryOver;
        Config.leanAngle = this.leanAngle;
        Config.adsRollMultiplier = this.adsRollMultiplier;
        Config.cameraArcDropAmount = this.cameraArcDropAmount;
    }

    public PeekDynamics.Params toDynamicsParams(float serverMinDuration) {
        if (!isBuiltIn()) {
            return Config.buildDynamicsParams(serverMinDuration);
        }
        return new PeekDynamics.Params(
            this.curve,
            this.returnCurve,
            (float) this.inDurationSeconds,
            (float) this.outDurationSeconds,
            (float) this.switchDurationMultiplier,
            Math.max(0.0F, serverMinDuration),
            (float) this.springDampingRatio,
            (float) this.velocityCarryOver,
            (float) this.curveExponent,
            (float) this.overshootStrength
        );
    }

    public static PeekFeelPreset fromId(String raw) {
        String normalized = raw == null ? ARENA_BREAKOUT.id : raw.toLowerCase(Locale.ROOT);
        for (PeekFeelPreset value : values()) {
            if (value.id.equals(normalized)) {
                return value;
            }
        }
        return ARENA_BREAKOUT;
    }

    public static boolean isValid(String raw) {
        if (raw == null) {
            return false;
        }
        String normalized = raw.toLowerCase(Locale.ROOT);
        for (PeekFeelPreset value : values()) {
            if (value.id.equals(normalized)) {
                return true;
            }
        }
        return false;
    }
}
