package org.mods.gd656peek;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PeekFeelPresetTest {

    @Test
    void allBuiltInPresetsConvergeAndHaveDistinctMotionSignatures() {
        // Measure early response at t = 0.08s and peak overshoot for every built-in preset
        float r6sAt80ms = sampleAt(PeekFeelPreset.R6S_QUICK_PEEK, 0.08F);
        float heavyAt80ms = sampleAt(PeekFeelPreset.HEAVY_MILSIM, 0.08F);
        float cinemaAt80ms = sampleAt(PeekFeelPreset.CINEMA_SILKY, 0.08F);

        assertTrue(r6sAt80ms > 0.90F, "R6S Quick-Peek should snap almost full lean by 80ms, got " + r6sAt80ms);
        assertTrue(heavyAt80ms < 0.25F, "Heavy MilSim should feel visibly weighted at 80ms, got " + heavyAt80ms);
        assertTrue(r6sAt80ms - heavyAt80ms > 0.65F, "R6S vs Heavy MilSim must have unmistakable contrast");
        assertTrue(cinemaAt80ms > heavyAt80ms && cinemaAt80ms < r6sAt80ms, "Cinema Silky should sit smoothly between Heavy and R6S");

        float springPeak = samplePeak(PeekFeelPreset.SPRING_WHIP);
        float arenaPeak = samplePeak(PeekFeelPreset.ARENA_BREAKOUT);
        float pubgPeak = samplePeak(PeekFeelPreset.PUBG_STEADY);

        assertTrue(springPeak > 1.20F, "Spring Whip must have vivid physics overshoot, got " + springPeak);
        assertTrue(arenaPeak > 1.08F && arenaPeak < springPeak, "Arena Breakout should have crisp tactical overshoot smaller than Spring Whip, got " + arenaPeak);
        assertEquals(1.0F, pubgPeak, 0.01F, "PUBG Steady must have zero overshoot");

        // Angle contrast check
        assertTrue(PeekFeelPreset.SPRING_WHIP.leanAngle > PeekFeelPreset.PUBG_STEADY.leanAngle + 5.0);
    }

    @Test
    void applyToClientConfigSetsAllFieldsAndCustomLeavesThemIntact() {
        PeekFeelPreset.R6S_QUICK_PEEK.applyToClientConfig();
        assertEquals(PeekDynamics.SmoothingCurve.EASE_OUT_QUINT, Config.smoothingCurve);
        assertEquals(0.10, Config.peekInDurationSeconds, 1.0E-6);
        assertEquals(16.0, Config.leanAngle, 1.0E-6);

        // Switching to CUSTOM and calling applyToClientConfig must NOT clobber current custom values
        Config.leanAngle = 12.5;
        PeekFeelPreset.CUSTOM.applyToClientConfig();
        assertEquals(12.5, Config.leanAngle, 1.0E-6);
    }

    private static float sampleAt(PeekFeelPreset preset, float targetTimeSeconds) {
        PeekDynamics.Channel ch = new PeekDynamics.Channel();
        PeekDynamics.Params params = preset.toDynamicsParams(0.05F);
        float dt = 1.0F / 200.0F;
        int steps = Math.round(targetTimeSeconds / dt);
        for (int i = 0; i < steps; i++) {
            ch.step(1.0F, dt, params);
        }
        return ch.value();
    }

    private static float samplePeak(PeekFeelPreset preset) {
        PeekDynamics.Channel ch = new PeekDynamics.Channel();
        PeekDynamics.Params params = preset.toDynamicsParams(0.05F);
        float dt = 1.0F / 200.0F;
        float peak = 0.0F;
        for (int i = 0; i < 200; i++) {
            peak = Math.max(peak, ch.step(1.0F, dt, params));
        }
        return peak;
    }
}
