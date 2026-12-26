package org.mods.gd656peek.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.mods.gd656peek.client.config.ClothConfigBridge;

@EventBusSubscriber(
    modid = "gd656peek",
    bus = Bus.MOD,
    value = {Dist.CLIENT}
)
public final class ClientBootstrap {
    private ClientBootstrap() {
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            PlayerAnimatorBridge.initializeIfPresent();
            ClothConfigBridge.registerConfigScreenIfPresent();
        });
    }
}
