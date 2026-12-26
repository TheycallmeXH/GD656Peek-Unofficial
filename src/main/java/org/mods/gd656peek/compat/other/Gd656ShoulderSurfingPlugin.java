package org.mods.gd656peek.compat.other;

import com.github.exopandora.shouldersurfing.api.client.IShoulderSurfing;
import com.github.exopandora.shouldersurfing.api.client.ShoulderSurfing;
import com.github.exopandora.shouldersurfing.api.client.event.ComputeTargetCameraOffsetEvent;
import com.github.exopandora.shouldersurfing.api.event.IEventBus;
import com.github.exopandora.shouldersurfing.api.plugin.IShoulderSurfingPlugin;
import net.minecraft.world.phys.Vec3;
import org.mods.gd656peek.Config;
import org.mods.gd656peek.client.PeekHandler;

/**
 * Optional ShoulderSurfing Reloaded 5.x plugin entrypoint (discovered via shouldersurfing_plugin.json).
 * Never loaded by the JVM unless ShoulderSurfing is installed.
 * Adds PUBG-style smooth outward camera offset compensation (and optional temporary shoulder swap)
 * directly inside ShoulderSurfing's wall-safe target offset pipeline.
 */
public final class Gd656ShoulderSurfingPlugin implements IShoulderSurfingPlugin {
    @Override
    public void register(IEventBus bus) {
        bus.register(this::onComputeTargetCameraOffset);
    }

    private void onComputeTargetCameraOffset(ComputeTargetCameraOffsetEvent event) {
        if (!Config.shoulderSurfingSyncEnabled) {
            return;
        }
        IShoulderSurfing instance = ShoulderSurfing.getInstance();
        if (instance == null || !instance.isShoulderSurfing() || instance.isTemporaryFirstPerson()) {
            return;
        }
        float visualFactor = PeekHandler.getVisualLeanFactor();
        if (Math.abs(visualFactor) <= 1.0E-4F) {
            return;
        }
        Vec3 current = event.getResult();
        double adjustedX = ExternalModCompat.computeShoulderSurfingTargetOffsetX(
            current.x,
            visualFactor,
            Config.shoulderSurfingExtraOffset,
            Config.shoulderSurfingReturnMode
        );
        if (Math.abs(adjustedX - current.x) > 1.0E-5) {
            event.setResult(new Vec3(adjustedX, current.y, current.z));
        }
    }
}
