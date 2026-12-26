package org.mods.gd656peek;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PeekDynamicsTest {

    @Test
    void allTenCurvesConvergeToTargetAndReturnToZero() {
        assertEquals(10, PeekDynamics.SmoothingCurve.values().length, "Expected 10 smoothing curves");
        for (PeekDynamics.SmoothingCurve curve : PeekDynamics.SmoothingCurve.values()) {
            PeekDynamics.Channel ch = new PeekDynamics.Channel();
            PeekDynamics.Params params = new PeekDynamics.Params(
                curve,
                PeekDynamics.ReturnCurveMode.FOLLOW_IN,
                0.18F,
                0.15F,
                0.85F,
                0.0F,
                0.85F,
                0.85F,
                1.0F,
                0.75F
            );
            for (int i = 0; i < 140; i++) {
                ch.step(1.0F, 1.0F / 120.0F, params);
            }
            assertEquals(1.0F, ch.value(), 0.02F, "Curve did not converge to +1: " + curve);

            for (int i = 0; i < 140; i++) {
                ch.step(0.0F, 1.0F / 120.0F, params);
            }
            assertEquals(0.0F, ch.value(), 0.02F, "Curve did not return to 0: " + curve);
        }
    }

    @Test
    void criticallyDampedIsFrameRateIndependent() {
        PeekDynamics.Params params = PeekDynamics.Params.defaults();
        PeekDynamics.Channel ch60 = new PeekDynamics.Channel();
        PeekDynamics.Channel ch240 = new PeekDynamics.Channel();

        for (int i = 0; i < 12; i++) {
            ch60.step(1.0F, 0.01F, params);
        }
        for (int i = 0; i < 48; i++) {
            ch240.step(1.0F, 0.0025F, params);
        }

        assertEquals(ch60.value(), ch240.value(), 0.02F, "60Hz and 240Hz curves should match closely");
    }

    @Test
    void rapidLeftToRightSwitchHasSmoothZeroCrossingForCriticallyAndDoubleDamped() {
        for (PeekDynamics.SmoothingCurve curve : new PeekDynamics.SmoothingCurve[]{
            PeekDynamics.SmoothingCurve.CRITICALLY_DAMPED,
            PeekDynamics.SmoothingCurve.DOUBLE_DAMPED
        }) {
            PeekDynamics.Channel ch = new PeekDynamics.Channel();
            PeekDynamics.Params params = new PeekDynamics.Params(
                curve,
                PeekDynamics.ReturnCurveMode.FOLLOW_IN,
                0.18F,
                0.15F,
                0.85F,
                0.0F,
                0.95F,
                0.85F,
                1.0F,
                0.75F
            );
            ch.snapTo(-1.0F);

            float dt = 1.0F / 120.0F;
            float prevDelta = 0.0F;
            float maxDeltaChange = 0.0F;
            float prevVal = ch.value();
            boolean crossedZero = false;
            float zeroCrossRatio = 1.0F;

            for (int i = 0; i < 90; i++) {
                float next = ch.step(1.0F, dt, params);
                float delta = next - prevVal;
                if (prevVal <= 0.0F && next >= 0.0F) {
                    crossedZero = true;
                    zeroCrossRatio = prevDelta > 1.0E-5F ? delta / prevDelta : 1.0F;
                }
                if (i > 2) {
                    maxDeltaChange = Math.max(maxDeltaChange, Math.abs(delta - prevDelta));
                }
                prevDelta = delta;
                prevVal = next;
            }

            assertTrue(crossedZero, "Should cross zero for " + curve);
            assertTrue(
                zeroCrossRatio >= 0.75F && zeroCrossRatio <= 1.25F,
                "Expected C1/C2-smooth velocity across zero for " + curve + ", got ratio " + zeroCrossRatio
            );
            assertTrue(maxDeltaChange < 0.04F, "Expected bounded acceleration for " + curve + ", got " + maxDeltaChange);
            assertEquals(1.0F, ch.value(), 0.03F);
        }
    }

    @Test
    void easeOutBackOvershootsAndSettlesAtTarget() {
        PeekDynamics.Channel ch = new PeekDynamics.Channel();
        PeekDynamics.Params params = new PeekDynamics.Params(
            PeekDynamics.SmoothingCurve.EASE_OUT_BACK,
            PeekDynamics.ReturnCurveMode.FOLLOW_IN,
            0.18F,
            0.15F,
            0.85F,
            0.0F,
            0.95F,
            0.85F,
            1.0F,
            1.0F
        );
        float peak = 0.0F;
        for (int i = 0; i < 40; i++) {
            float val = ch.step(1.0F, 1.0F / 120.0F, params);
            peak = Math.max(peak, val);
        }
        assertTrue(peak > 1.08F && peak < 1.35F, "EASE_OUT_BACK should produce visible controlled overshoot, got " + peak);
        assertEquals(1.0F, ch.value(), 0.01F);

        // SPRING_OVERSHOOT should also visibly overshoot with default 0.58 damping & 0.85 overshoot
        PeekDynamics.Channel springCh = new PeekDynamics.Channel();
        PeekDynamics.Params springParams = new PeekDynamics.Params(
            PeekDynamics.SmoothingCurve.SPRING_OVERSHOOT,
            PeekDynamics.ReturnCurveMode.FOLLOW_IN,
            0.22F,
            0.15F,
            0.85F,
            0.0F,
            0.58F,
            0.85F,
            1.0F,
            0.85F
        );
        float springPeak = 0.0F;
        for (int i = 0; i < 120; i++) {
            springPeak = Math.max(springPeak, springCh.step(1.0F, 1.0F / 120.0F, springParams));
        }
        assertTrue(springPeak > 1.08F && springPeak < 1.35F, "SPRING_OVERSHOOT should produce visible tactical bounce, got " + springPeak);
        assertEquals(1.0F, springCh.value(), 0.02F);
    }

    @Test
    void independentReturnCurveAndExponentShapingWork() {
        PeekDynamics.Params asymmetric = new PeekDynamics.Params(
            PeekDynamics.SmoothingCurve.EASE_OUT_BACK,
            PeekDynamics.ReturnCurveMode.DOUBLE_DAMPED,
            0.18F,
            0.15F,
            0.85F,
            0.0F,
            0.95F,
            0.85F,
            1.0F,
            0.8F
        );
        assertEquals(PeekDynamics.SmoothingCurve.EASE_OUT_BACK, PeekDynamics.resolveActiveCurve(0.0F, 1.0F, asymmetric));
        assertEquals(PeekDynamics.SmoothingCurve.DOUBLE_DAMPED, PeekDynamics.resolveActiveCurve(1.0F, 0.0F, asymmetric));

        // Exponent > 1 should reach higher progress earlier than exponent < 1
        PeekDynamics.Channel fast = new PeekDynamics.Channel();
        PeekDynamics.Channel gentle = new PeekDynamics.Channel();
        PeekDynamics.Params fastP = new PeekDynamics.Params(
            PeekDynamics.SmoothingCurve.SINE_IN_OUT, PeekDynamics.ReturnCurveMode.FOLLOW_IN,
            0.20F, 0.20F, 1.0F, 0.0F, 0.95F, 0.85F, 1.6F, 0.75F
        );
        PeekDynamics.Params gentleP = new PeekDynamics.Params(
            PeekDynamics.SmoothingCurve.SINE_IN_OUT, PeekDynamics.ReturnCurveMode.FOLLOW_IN,
            0.20F, 0.20F, 1.0F, 0.0F, 0.95F, 0.85F, 0.65F, 0.75F
        );
        for (int i = 0; i < 8; i++) {
            fast.step(1.0F, 0.01F, fastP);
            gentle.step(1.0F, 0.01F, gentleP);
        }
        assertTrue(fast.value() > gentle.value() + 0.15F, "Higher exponent should accelerate faster early");
    }

    @Test
    void continuousWallClearanceNudgesDoNotStallEasingCurves() {
        PeekDynamics.Channel ch = new PeekDynamics.Channel();
        PeekDynamics.Params params = new PeekDynamics.Params(
            PeekDynamics.SmoothingCurve.SMOOTHERSTEP,
            PeekDynamics.ReturnCurveMode.FOLLOW_IN,
            0.18F,
            0.15F,
            0.85F,
            0.0F,
            0.95F,
            0.85F,
            1.0F,
            0.75F
        );
        // Simulate walking toward a wall: target gently nudges 1.00 -> 0.50 in small 0.02 increments
        float target = 1.0F;
        for (int i = 0; i < 25; i++) {
            target = Math.max(0.50F, target - 0.02F);
            ch.step(target, 0.01F, params);
        }
        assertEquals(0.50F, ch.value(), 0.05F, "Easing curve must smoothly track continuous wall clearance nudges without stalling");
    }

    @Test
    void midFlightReleaseReboundsImmediatelyWithoutOutwardHesitation() {
        for (PeekDynamics.SmoothingCurve curve : new PeekDynamics.SmoothingCurve[]{
            PeekDynamics.SmoothingCurve.EASE_OUT_BACK,
            PeekDynamics.SmoothingCurve.SPRING_OVERSHOOT,
            PeekDynamics.SmoothingCurve.DOUBLE_DAMPED,
            PeekDynamics.SmoothingCurve.CRITICALLY_DAMPED,
            PeekDynamics.SmoothingCurve.SINE_IN_OUT
        }) {
            PeekDynamics.Channel ch = new PeekDynamics.Channel();
            PeekDynamics.Params params = new PeekDynamics.Params(
                curve,
                PeekDynamics.ReturnCurveMode.FOLLOW_IN,
                0.22F,
                0.15F,
                0.85F,
                0.0F,
                0.55F,
                0.90F,
                1.0F,
                1.15F
            );
            // Lean outward halfway so outward velocity is near peak
            float dt = 1.0F / 120.0F;
            for (int i = 0; i < 10; i++) {
                ch.step(1.0F, dt, params);
            }
            float atRelease = ch.value();
            assertTrue(atRelease > 0.15F, "Expected meaningful outward lean before release for " + curve);

            // Immediately release key (target = 0.0): must NEVER bulge further outward on the very next frames!
            float firstReturnStep = ch.step(0.0F, dt, params);
            assertTrue(
                firstReturnStep <= atRelease + 1.0E-4F,
                "Curve " + curve + " bulged outward after release: " + atRelease + " -> " + firstReturnStep
            );
            float secondReturnStep = ch.step(0.0F, dt, params);
            assertTrue(
                secondReturnStep < atRelease,
                "Curve " + curve + " hesitated instead of returning immediately: " + atRelease + " -> " + secondReturnStep
            );
        }
    }

    @Test
    void returnDurationIsNotArtificiallyDelayedByServerMinDuration() {
        // Simulates an old gd656peek-server.toml with peekDurationSeconds = 0.25 while user chooses fast R6S preset (out = 0.09s)
        PeekDynamics.Params r6sWithLegacyServerMin = PeekFeelPreset.R6S_QUICK_PEEK.toDynamicsParams(0.25F);
        assertEquals(0.25F, PeekDynamics.resolveEffectiveDuration(0.0F, 1.0F, r6sWithLegacyServerMin), 1.0E-4F);
        assertEquals(0.09F, PeekDynamics.resolveEffectiveDuration(1.0F, 0.0F, r6sWithLegacyServerMin), 1.0E-4F);

        PeekDynamics.Channel ch = new PeekDynamics.Channel();
        ch.snapTo(1.0F);
        // After 0.095s of returning, R6S return should have essentially finished instead of being dragged out to 0.25s
        for (int i = 0; i < 12; i++) {
            ch.step(0.0F, 1.0F / 120.0F, r6sWithLegacyServerMin);
        }
        assertTrue(ch.value() < 0.05F, "Return to center should finish in ~0.09s even with serverMinDuration=0.25s, got " + ch.value());
    }

    @Test
    void handlesLagSpikesAndNonFiniteInputsSafely() {
        PeekDynamics.Channel ch = new PeekDynamics.Channel();
        PeekDynamics.Params params = new PeekDynamics.Params(
            PeekDynamics.SmoothingCurve.SPRING_OVERSHOOT, 0.18F, 0.15F, 0.85F, 0.0F, 0.65F, 0.85F
        );
        float val = ch.step(1.0F, 2.5F, params);
        assertTrue(Float.isFinite(val));
        assertTrue(Math.abs(val) < 2.0F);

        float afterNan = ch.step(Float.NaN, Float.NaN, params);
        assertTrue(Float.isFinite(afterNan));
    }
}
