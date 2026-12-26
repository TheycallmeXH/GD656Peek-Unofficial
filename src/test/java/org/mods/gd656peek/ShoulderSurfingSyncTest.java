package org.mods.gd656peek;

import org.junit.jupiter.api.Test;
import org.mods.gd656peek.compat.other.ExternalModCompat;

import static org.junit.jupiter.api.Assertions.*;

class ShoulderSurfingSyncTest {

    @Test
    void detectsWhenShoulderNeedsSwapForPeekDirection() {
        // ShoulderSurfing convention: offsetX < 0 is Right Shoulder, offsetX > 0 is Left Shoulder
        // Peek convention: +1 = Right Peek (E), -1 = Left Peek (Q)
        assertFalse(ExternalModCompat.shouldSwapShoulder(-0.75, 1), "Already on right shoulder for right peek");
        assertTrue(ExternalModCompat.shouldSwapShoulder(-0.75, -1), "Right shoulder must swap for left peek");
        assertFalse(ExternalModCompat.shouldSwapShoulder(0.75, -1), "Already on left shoulder for left peek");
        assertTrue(ExternalModCompat.shouldSwapShoulder(0.75, 1), "Left shoulder must swap for right peek");
        assertFalse(ExternalModCompat.shouldSwapShoulder(0.0, 1), "Centered camera should not spam swap");
        assertFalse(ExternalModCompat.shouldSwapShoulder(-0.75, 0), "No peek -> no swap");
    }

    @Test
    void keepSwappedModeAppliesExtraOutwardCompensationInCorrectDirection() {
        // Right shoulder (-0.75) + right peek (+1.0) + extra 0.45 -> -1.20 (further right)
        double rightPeek = ExternalModCompat.computeShoulderSurfingTargetOffsetX(
            -0.75, 1.0F, 0.45, Config.ShoulderSurfingReturnMode.KEEP_SWAPPED_SHOULDER
        );
        assertEquals(-1.20, rightPeek, 1.0E-5);

        // Left shoulder (+0.75) + left peek (-1.0) + extra 0.45 -> +1.20 (further left)
        double leftPeek = ExternalModCompat.computeShoulderSurfingTargetOffsetX(
            0.75, -1.0F, 0.45, Config.ShoulderSurfingReturnMode.KEEP_SWAPPED_SHOULDER
        );
        assertEquals(1.20, leftPeek, 1.0E-5);

        // Partial wall-limited lean (+0.5) -> proportional outward shift (-0.75 - 0.225 = -0.975)
        double partial = ExternalModCompat.computeShoulderSurfingTargetOffsetX(
            -0.75, 0.5F, 0.45, Config.ShoulderSurfingReturnMode.KEEP_SWAPPED_SHOULDER
        );
        assertEquals(-0.975, partial, 1.0E-5);

        // Released (0.0) -> cleanly returns to base shoulder (-0.75)
        double released = ExternalModCompat.computeShoulderSurfingTargetOffsetX(
            -0.75, 0.0F, 0.45, Config.ShoulderSurfingReturnMode.KEEP_SWAPPED_SHOULDER
        );
        assertEquals(-0.75, released, 1.0E-5);
    }

    @Test
    void returnToOriginalModeSmoothlyGlidesAcrossShouldersAndBack() {
        // Starting on right shoulder (-0.75), peeking full left (-1.0) -> +1.20 (left shoulder + 0.45 outward)
        double fullLeft = ExternalModCompat.computeShoulderSurfingTargetOffsetX(
            -0.75, -1.0F, 0.45, Config.ShoulderSurfingReturnMode.RETURN_TO_ORIGINAL_SHOULDER
        );
        assertEquals(1.20, fullLeft, 1.0E-5);

        // Halfway through returning (-0.5) -> smoothly halfway between -0.75 and +1.20 = +0.225
        double halfway = ExternalModCompat.computeShoulderSurfingTargetOffsetX(
            -0.75, -0.5F, 0.45, Config.ShoulderSurfingReturnMode.RETURN_TO_ORIGINAL_SHOULDER
        );
        assertEquals(0.225, halfway, 1.0E-5);

        // Fully released (0.0) -> back to exact original right shoulder (-0.75)
        double back = ExternalModCompat.computeShoulderSurfingTargetOffsetX(
            -0.75, 0.0F, 0.45, Config.ShoulderSurfingReturnMode.RETURN_TO_ORIGINAL_SHOULDER
        );
        assertEquals(-0.75, back, 1.0E-5);
    }
}
