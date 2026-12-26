package org.mods.gd656peek;

import java.util.Locale;

/**
 * Frame-rate-independent continuous dynamics engine for leaning/peeking.
 * Supports 10 distinct curves, independent return-to-center curves, curve tension shaping,
 * C1/C2-smooth Q<->E switches without zero-crossing kinks, and continuous target nudging (for wall clearance).
 */
public final class PeekDynamics {
    private static final float MAX_DT_SECONDS = 0.1F;
    private static final float SNAP_EPSILON = 1.0E-4F;
    private static final float VELOCITY_SNAP_EPSILON = 1.0E-3F;
    private static final float MIN_EFFECTIVE_DURATION = 0.005F;
    private static final float SPRING_MAX_SUBSTEP = 0.004F;
    private static final float SEGMENT_RESTART_DELTA = 0.08F;

    private PeekDynamics() {
    }

    public enum SmoothingCurve {
        CRITICALLY_DAMPED("critically_damped"),
        DOUBLE_DAMPED("double_damped"),
        SPRING_OVERSHOOT("spring_overshoot"),
        SINE_IN_OUT("sine_in_out"),
        SMOOTHERSTEP("smootherstep"),
        EASE_OUT_CUBIC("ease_out_cubic"),
        EASE_OUT_QUINT("ease_out_quint"),
        EASE_OUT_BACK("ease_out_back"),
        EXPONENTIAL("exponential"),
        LINEAR("linear");

        public final String id;

        SmoothingCurve(String id) {
            this.id = id;
        }

        public static SmoothingCurve fromId(String raw) {
            String normalized = raw == null ? CRITICALLY_DAMPED.id : raw.toLowerCase(Locale.ROOT);
            for (SmoothingCurve value : values()) {
                if (value.id.equals(normalized)) {
                    return value;
                }
            }
            return CRITICALLY_DAMPED;
        }

        public static boolean isValid(String raw) {
            if (raw == null) {
                return false;
            }
            String normalized = raw.toLowerCase(Locale.ROOT);
            for (SmoothingCurve value : values()) {
                if (value.id.equals(normalized)) {
                    return true;
                }
            }
            return false;
        }
    }

    public enum ReturnCurveMode {
        FOLLOW_IN("follow_in", null),
        CRITICALLY_DAMPED("critically_damped", SmoothingCurve.CRITICALLY_DAMPED),
        DOUBLE_DAMPED("double_damped", SmoothingCurve.DOUBLE_DAMPED),
        SPRING_OVERSHOOT("spring_overshoot", SmoothingCurve.SPRING_OVERSHOOT),
        SINE_IN_OUT("sine_in_out", SmoothingCurve.SINE_IN_OUT),
        SMOOTHERSTEP("smootherstep", SmoothingCurve.SMOOTHERSTEP),
        EASE_OUT_CUBIC("ease_out_cubic", SmoothingCurve.EASE_OUT_CUBIC),
        EASE_OUT_QUINT("ease_out_quint", SmoothingCurve.EASE_OUT_QUINT),
        EASE_OUT_BACK("ease_out_back", SmoothingCurve.EASE_OUT_BACK),
        EXPONENTIAL("exponential", SmoothingCurve.EXPONENTIAL),
        LINEAR("linear", SmoothingCurve.LINEAR);

        public final String id;
        private final SmoothingCurve overrideCurve;

        ReturnCurveMode(String id, SmoothingCurve overrideCurve) {
            this.id = id;
            this.overrideCurve = overrideCurve;
        }

        public SmoothingCurve resolve(SmoothingCurve primary) {
            return this.overrideCurve != null ? this.overrideCurve : primary;
        }

        public static ReturnCurveMode fromId(String raw) {
            String normalized = raw == null ? FOLLOW_IN.id : raw.toLowerCase(Locale.ROOT);
            for (ReturnCurveMode value : values()) {
                if (value.id.equals(normalized)) {
                    return value;
                }
            }
            return FOLLOW_IN;
        }

        public static boolean isValid(String raw) {
            if (raw == null) {
                return false;
            }
            String normalized = raw.toLowerCase(Locale.ROOT);
            for (ReturnCurveMode value : values()) {
                if (value.id.equals(normalized)) {
                    return true;
                }
            }
            return false;
        }
    }

    public static final class Params {
        public final SmoothingCurve curve;
        public final ReturnCurveMode returnCurveMode;
        public final float inDurationSeconds;
        public final float outDurationSeconds;
        public final float switchDurationMultiplier;
        public final float minDurationSeconds;
        public final float springDampingRatio;
        public final float velocityCarryOver;
        public final float curveExponent;
        public final float overshootStrength;

        public Params(
            SmoothingCurve curve,
            float inDurationSeconds,
            float outDurationSeconds,
            float switchDurationMultiplier,
            float minDurationSeconds,
            float springDampingRatio,
            float velocityCarryOver
        ) {
            this(
                curve,
                ReturnCurveMode.FOLLOW_IN,
                inDurationSeconds,
                outDurationSeconds,
                switchDurationMultiplier,
                minDurationSeconds,
                springDampingRatio,
                velocityCarryOver,
                1.0F,
                0.75F
            );
        }

        public Params(
            SmoothingCurve curve,
            ReturnCurveMode returnCurveMode,
            float inDurationSeconds,
            float outDurationSeconds,
            float switchDurationMultiplier,
            float minDurationSeconds,
            float springDampingRatio,
            float velocityCarryOver,
            float curveExponent,
            float overshootStrength
        ) {
            this.curve = curve == null ? SmoothingCurve.CRITICALLY_DAMPED : curve;
            this.returnCurveMode = returnCurveMode == null ? ReturnCurveMode.FOLLOW_IN : returnCurveMode;
            this.inDurationSeconds = Math.max(0.0F, inDurationSeconds);
            this.outDurationSeconds = Math.max(0.0F, outDurationSeconds);
            this.switchDurationMultiplier = clamp(switchDurationMultiplier, 0.2F, 3.0F);
            this.minDurationSeconds = Math.max(0.0F, minDurationSeconds);
            this.springDampingRatio = clamp(springDampingRatio, 0.45F, 1.50F);
            this.velocityCarryOver = clamp(velocityCarryOver, 0.0F, 1.0F);
            this.curveExponent = clamp(curveExponent, 0.50F, 2.00F);
            this.overshootStrength = clamp(overshootStrength, 0.0F, 2.0F);
        }

        public static Params defaults() {
            return new Params(
                SmoothingCurve.CRITICALLY_DAMPED,
                ReturnCurveMode.FOLLOW_IN,
                0.18F,
                0.15F,
                0.85F,
                0.0F,
                0.58F,
                0.85F,
                1.0F,
                0.85F
            );
        }
    }

    public static final class Channel {
        private float value;
        private float velocity;
        // Inner cascaded stage for C2-continuous DOUBLE_DAMPED mode
        private float innerValue;
        private float innerVelocity;

        private float lastTarget;
        private float segmentStart;
        private float segmentTarget;
        private float segmentInitialVelocity;
        private float segmentElapsed;
        private float segmentDuration;
        private SmoothingCurve segmentCurve = SmoothingCurve.CRITICALLY_DAMPED;
        private boolean initialized;

        public float value() {
            return this.value;
        }

        public float velocity() {
            return this.velocity;
        }

        public void reset() {
            this.value = 0.0F;
            this.velocity = 0.0F;
            this.innerValue = 0.0F;
            this.innerVelocity = 0.0F;
            this.lastTarget = 0.0F;
            this.segmentStart = 0.0F;
            this.segmentTarget = 0.0F;
            this.segmentInitialVelocity = 0.0F;
            this.segmentElapsed = 0.0F;
            this.segmentDuration = 0.0F;
            this.segmentCurve = SmoothingCurve.CRITICALLY_DAMPED;
            this.initialized = false;
        }

        public void snapTo(float target) {
            float clean = sanitize(target);
            this.value = clean;
            this.velocity = 0.0F;
            this.innerValue = clean;
            this.innerVelocity = 0.0F;
            this.lastTarget = clean;
            this.segmentStart = clean;
            this.segmentTarget = clean;
            this.segmentInitialVelocity = 0.0F;
            this.segmentElapsed = 0.0F;
            this.segmentDuration = 0.0F;
            this.initialized = true;
        }

        public float step(float rawTarget, float rawDtSeconds, Params params) {
            float target = sanitize(rawTarget);
            float dt = clamp(sanitize(rawDtSeconds), 0.0F, MAX_DT_SECONDS);
            if (!this.initialized) {
                this.lastTarget = target;
                this.segmentStart = this.value;
                this.segmentTarget = target;
                this.innerValue = this.value;
                this.innerVelocity = 0.0F;
                this.segmentCurve = resolveActiveCurve(this.value, target, params);
                this.initialized = true;
            }
            if (dt <= 1.0E-6F) {
                return this.value;
            }

            float targetDelta = Math.abs(target - this.lastTarget);
            boolean targetChanged = targetDelta > SNAP_EPSILON;
            boolean oppositeTargetFlip = targetChanged
                && Math.abs(this.lastTarget) > SNAP_EPSILON
                && Math.abs(target) > SNAP_EPSILON
                && Math.signum(this.lastTarget) != Math.signum(target);
            boolean returnedToZero = targetChanged
                && Math.abs(target) <= SNAP_EPSILON
                && Math.abs(this.lastTarget) > SNAP_EPSILON;
            boolean majorTargetChange = oppositeTargetFlip
                || returnedToZero
                || targetDelta > SEGMENT_RESTART_DELTA;

            boolean curveConfigChanged = Math.abs(this.value - target) <= SNAP_EPSILON
                && this.segmentCurve != resolveActiveCurve(this.value, target, params);
            if (curveConfigChanged) {
                this.segmentCurve = resolveActiveCurve(this.value, target, params);
            }

            if (majorTargetChange || this.segmentDuration <= 0.0F) {
                float computedDuration = resolveEffectiveDuration(this.value, target, params);
                if (computedDuration <= MIN_EFFECTIVE_DURATION) {
                    snapTo(target);
                    return this.value;
                }
                boolean opposingVelocity = Math.abs(target - this.value) > SNAP_EPSILON
                    && Math.abs(this.velocity) > VELOCITY_SNAP_EPSILON
                    && Math.signum(this.velocity) != Math.signum(target - this.value);

                if (returnedToZero) {
                    // Instant zero-hesitation rebound: never let outward momentum push away from center after key release
                    if (opposingVelocity) {
                        this.velocity = 0.0F;
                        this.innerVelocity = 0.0F;
                        this.innerValue = this.value;
                    } else if (Math.signum(this.innerValue) == Math.signum(this.value)
                        && Math.abs(this.innerValue) > Math.abs(this.value)) {
                        // Prevent DOUBLE_DAMPED stage-1 lag from pulling stage-2 outward on release
                        this.innerValue = this.value;
                        this.innerVelocity = this.velocity;
                    }
                    this.segmentInitialVelocity = opposingVelocity ? 0.0F : this.velocity * params.velocityCarryOver;
                } else if (oppositeTargetFlip) {
                    // Rapid Q<->E reversal: retain configured carry-over once (no double multiplication)
                    // and pull lagged inner stage back to current output to avoid turnaround delay
                    this.velocity *= params.velocityCarryOver;
                    this.innerVelocity *= params.velocityCarryOver;
                    if (Math.signum(this.innerValue - this.value) != Math.signum(target - this.value)) {
                        this.innerValue = this.value;
                    }
                    this.segmentInitialVelocity = this.velocity;
                } else {
                    if (opposingVelocity) {
                        this.velocity = 0.0F;
                        this.innerVelocity = 0.0F;
                        this.innerValue = this.value;
                    }
                    this.segmentInitialVelocity = opposingVelocity ? 0.0F : this.velocity * params.velocityCarryOver;
                }

                this.segmentStart = this.value;
                this.segmentTarget = target;
                this.segmentElapsed = 0.0F;
                this.segmentDuration = computedDuration;
                this.segmentCurve = resolveActiveCurve(this.value, target, params);
                this.lastTarget = target;
            } else if (targetChanged) {
                // Continuous minor target nudge (e.g. walking along a wall with dynamic wall-clearance):
                // update segmentTarget smoothly without restarting elapsed time!
                this.segmentTarget = target;
                this.lastTarget = target;
            }

            boolean returningSegment = isReturningToCenter(this.value, target);
            float effectiveDuration = returningSegment
                ? this.segmentDuration
                : Math.max(this.segmentDuration, params.minDurationSeconds);
            if (effectiveDuration <= MIN_EFFECTIVE_DURATION) {
                snapTo(target);
                return this.value;
            }

            SmoothingCurve activeCurve = this.segmentCurve != null ? this.segmentCurve : params.curve;
            switch (activeCurve) {
                case CRITICALLY_DAMPED -> stepCriticallyDamped(target, dt, effectiveDuration, params.curveExponent);
                case DOUBLE_DAMPED -> stepDoubleDamped(target, dt, effectiveDuration, params.curveExponent);
                case SPRING_OVERSHOOT -> stepSpring(
                    target, dt, effectiveDuration, params.springDampingRatio, params.curveExponent, params.overshootStrength
                );
                case EXPONENTIAL -> stepExponential(target, dt, effectiveDuration, params.curveExponent);
                case LINEAR -> stepLinear(target, dt, effectiveDuration);
                case SINE_IN_OUT, SMOOTHERSTEP, EASE_OUT_CUBIC, EASE_OUT_QUINT, EASE_OUT_BACK ->
                    stepParametricEasing(activeCurve, target, dt, effectiveDuration, params);
            }

            if (activeCurve != SmoothingCurve.DOUBLE_DAMPED) {
                this.innerValue = this.value;
                this.innerVelocity = this.velocity;
            }

            this.value = sanitize(this.value);
            this.velocity = sanitize(this.velocity);
            return this.value;
        }

        private void stepCriticallyDamped(float target, float dt, float duration, float exponent) {
            float shapedDuration = duration / (float) Math.pow(exponent, 0.35);
            float smoothTime = Math.max(0.01F, shapedDuration * 0.34F);
            float omega = 2.0F / smoothTime;
            float x = omega * dt;
            float exp = 1.0F / (1.0F + x + 0.48F * x * x + 0.235F * x * x * x);
            float change = this.value - target;
            float temp = (this.velocity + omega * change) * dt;
            this.velocity = (this.velocity - omega * temp) * exp;
            float next = target + (change + temp) * exp;

            if (Math.abs(next - target) < SNAP_EPSILON && Math.abs(this.velocity) < VELOCITY_SNAP_EPSILON) {
                this.value = target;
                this.velocity = 0.0F;
            } else {
                this.value = next;
            }
        }

        /**
         * Two-stage cascaded critically-damped spring: mathematically C2-continuous (both velocity AND acceleration continuous).
         */
        private void stepDoubleDamped(float target, float dt, float duration, float exponent) {
            float shapedDuration = duration / (float) Math.pow(exponent, 0.35);
            float stageSmoothTime = Math.max(0.01F, shapedDuration * 0.28F);
            float omega = 2.0F / stageSmoothTime;
            float x = omega * dt;
            float exp = 1.0F / (1.0F + x + 0.48F * x * x + 0.235F * x * x * x);

            // Stage 1: inner filter tracks target
            float change1 = this.innerValue - target;
            float temp1 = (this.innerVelocity + omega * change1) * dt;
            this.innerVelocity = (this.innerVelocity - omega * temp1) * exp;
            this.innerValue = target + (change1 + temp1) * exp;

            // Stage 2: outer output tracks inner filter
            float change2 = this.value - this.innerValue;
            float temp2 = (this.velocity + omega * change2) * dt;
            this.velocity = (this.velocity - omega * temp2) * exp;
            float next = this.innerValue + (change2 + temp2) * exp;

            if (Math.abs(next - target) < SNAP_EPSILON
                && Math.abs(this.innerValue - target) < SNAP_EPSILON
                && Math.abs(this.velocity) < VELOCITY_SNAP_EPSILON) {
                this.value = target;
                this.velocity = 0.0F;
                this.innerValue = target;
                this.innerVelocity = 0.0F;
            } else {
                this.value = next;
            }
        }

        private void stepSpring(
            float target, float dt, float duration, float dampingRatio, float exponent, float overshootStrength
        ) {
            float shapedDuration = duration / (float) Math.pow(exponent, 0.35);
            // Natural frequency tuned so the first overshoot peak lands right around `duration`
            float omega = 5.4F / Math.max(0.02F, shapedDuration);
            // Make overshootStrength visibly expressive even if dampingRatio was left near default:
            // dampingRatio=0.58 & overshoot=0.85 -> zeta~0.54 (~13% crisp bounce)
            // dampingRatio=0.95 & overshoot=1.50 -> zeta~0.55 (~12% bounce)
            float overshootDivisor = 0.60F + clamp(overshootStrength, 0.0F, 2.0F) * 0.75F;
            float effectiveZeta = clamp(dampingRatio / overshootDivisor, 0.24F, 1.40F);
            int substeps = Math.max(1, (int) Math.ceil(dt / SPRING_MAX_SUBSTEP));
            float subDt = dt / (float) substeps;

            for (int i = 0; i < substeps; i++) {
                float displacement = target - this.value;
                float accel = omega * omega * displacement - 2.0F * effectiveZeta * omega * this.velocity;
                this.velocity += accel * subDt;
                this.value += this.velocity * subDt;
            }

            if (Math.abs(this.value - target) < SNAP_EPSILON && Math.abs(this.velocity) < VELOCITY_SNAP_EPSILON) {
                this.value = target;
                this.velocity = 0.0F;
            }
        }

        private void stepExponential(float target, float dt, float duration, float exponent) {
            float shapedDuration = duration / (float) Math.pow(exponent, 0.45);
            float tau = Math.max(0.005F, shapedDuration * 0.25F);
            float alpha = 1.0F - (float) Math.exp(-dt / tau);
            float prev = this.value;
            float next = prev + (target - prev) * alpha;
            if (Math.abs(next - target) < SNAP_EPSILON) {
                this.value = target;
                this.velocity = 0.0F;
            } else {
                this.value = next;
                this.velocity = (next - prev) / dt;
            }
        }

        private void stepParametricEasing(
            SmoothingCurve curve, float target, float dt, float duration, Params params
        ) {
            if (this.segmentDuration <= MIN_EFFECTIVE_DURATION) {
                this.segmentStart = this.value;
                this.segmentTarget = target;
                this.segmentDuration = duration;
                this.segmentElapsed = 0.0F;
            }
            this.segmentElapsed += dt;
            float rawU = clamp(this.segmentElapsed / duration, 0.0F, 1.0F);
            if (rawU >= 1.0F) {
                this.value = target;
                this.velocity = 0.0F;
                return;
            }

            // Exponent shaping: exponent > 1 warps time earlier (snappier start); < 1 makes start gentler
            float u = Math.abs(params.curveExponent - 1.0F) < 1.0E-4F
                ? rawU
                : (float) Math.pow(rawU, 1.0 / params.curveExponent);

            float eased = evaluateEasingUnit(curve, u, params.overshootStrength);
            float span = this.segmentTarget - this.segmentStart;

            // Bounded Hermite carry-over for silky mid-flight reversals without wild spikes
            float maxCarry = Math.max(0.05F, Math.abs(span) * 0.45F);
            float rawCarryImpulse = clamp(this.segmentInitialVelocity * duration, -maxCarry, maxCarry);
            float oneMinusRaw = 1.0F - rawU;
            float carryTerm = rawU * oneMinusRaw * oneMinusRaw * rawCarryImpulse;

            float prev = this.value;
            float next = this.segmentStart + span * eased + carryTerm;
            this.value = next;
            this.velocity = (next - prev) / dt;
        }

        private void stepLinear(float target, float dt, float duration) {
            float span = Math.max(
                Math.abs(this.segmentTarget - this.segmentStart),
                Math.max(Math.abs(target), Math.abs(this.value))
            );
            if (span <= SNAP_EPSILON) {
                this.value = target;
                this.velocity = 0.0F;
                return;
            }
            float speed = span / duration;
            float maxDelta = speed * dt;
            float diff = target - this.value;
            if (Math.abs(diff) <= maxDelta) {
                this.value = target;
                this.velocity = 0.0F;
            } else {
                float step = Math.copySign(maxDelta, diff);
                this.value += step;
                this.velocity = step / dt;
            }
        }
    }

    public static float evaluateEasingUnit(SmoothingCurve curve, float u, float overshootStrength) {
        float t = clamp(u, 0.0F, 1.0F);
        return switch (curve) {
            case SINE_IN_OUT -> 0.5F * (1.0F - (float) Math.cos(Math.PI * t));
            case SMOOTHERSTEP -> t * t * t * (t * (t * 6.0F - 15.0F) + 10.0F);
            case EASE_OUT_CUBIC -> {
                float inv = 1.0F - t;
                yield 1.0F - inv * inv * inv;
            }
            case EASE_OUT_QUINT -> {
                float inv = 1.0F - t;
                yield 1.0F - inv * inv * inv * inv * inv;
            }
            case EASE_OUT_BACK -> {
                float c1 = 2.6F * clamp(overshootStrength, 0.0F, 2.0F);
                float c3 = c1 + 1.0F;
                float tm1 = t - 1.0F;
                yield 1.0F + c3 * tm1 * tm1 * tm1 + c1 * tm1 * tm1;
            }
            default -> t;
        };
    }

    public static SmoothingCurve resolveActiveCurve(float current, float target, Params params) {
        return isReturningToCenter(current, target) ? params.returnCurveMode.resolve(params.curve) : params.curve;
    }

    public static float resolveEffectiveDuration(float current, float target, Params params) {
        boolean crossSwitch = isCrossSwitch(current, target);
        boolean isReturning = isReturningToCenter(current, target);

        if (isReturning) {
            // Returning to cover/center must never be artificially delayed by server anti-instant-peek minDurationSeconds
            return params.outDurationSeconds;
        }
        float base = crossSwitch
            ? params.inDurationSeconds * params.switchDurationMultiplier
            : params.inDurationSeconds;
        return Math.max(base, params.minDurationSeconds);
    }

    private static boolean isReturningToCenter(float current, float target) {
        return !isCrossSwitch(current, target)
            && Math.abs(target) < Math.abs(current) - SNAP_EPSILON
            && (Math.abs(target) <= SNAP_EPSILON || Math.signum(current) == Math.signum(target));
    }

    private static boolean isCrossSwitch(float current, float target) {
        return Math.abs(current) > 1.0E-3F
            && Math.abs(target) > 1.0E-3F
            && Math.signum(current) != Math.signum(target);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float sanitize(float value) {
        return Float.isFinite(value) ? value : 0.0F;
    }
}
