package org.mods.gd656peek.client.keybinding;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
    modid = "gd656peek",
    bus = Bus.MOD,
    value = {Dist.CLIENT}
)
public class KeyBindings {
    public static final KeyMapping PEEK_LEFT = new KeyMapping(
        "key.gd656peek.peek_left", InputConstants.KEY_Q, "category.gd656peek.peek"
    );
    public static final KeyMapping PEEK_RIGHT = new KeyMapping(
        "key.gd656peek.peek_right", InputConstants.KEY_E, "category.gd656peek.peek"
    );
    public static final KeyMapping OPEN_CONFIG = new KeyMapping(
        "key.gd656peek.open_config", InputConstants.UNKNOWN.getValue(), "category.gd656peek.peek"
    );

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(PEEK_LEFT);
        event.register(PEEK_RIGHT);
        event.register(OPEN_CONFIG);
    }
}
