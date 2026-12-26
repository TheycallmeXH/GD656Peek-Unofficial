package org.mods.gd656peek.client.config;

import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;

/**
 * Zero-hard-dependency reflection bridge for Cloth Config.
 */
public final class ClothConfigBridge {
    private static final String FACTORY_CLASS = "org.mods.gd656peek.client.config.ClothConfigScreenFactory";

    private ClothConfigBridge() {
    }

    public static boolean isClothConfigLoaded() {
        try {
            ModList modList = ModList.get();
            return modList != null && modList.isLoaded("cloth_config");
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void registerConfigScreenIfPresent() {
        if (!isClothConfigLoaded()) {
            return;
        }
        ModLoadingContext.get().registerExtensionPoint(
            ConfigScreenHandler.ConfigScreenFactory.class,
            () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> createScreen(parent))
        );
    }

    public static void openConfigScreen(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        if (!isClothConfigLoaded()) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.translatable("gd656peek.message.cloth_config_missing"), false);
            }
            return;
        }
        Screen screen = createScreen(parent);
        if (screen != null) {
            mc.setScreen(screen);
        }
    }

    public static Screen createScreen(Screen parent) {
        if (!isClothConfigLoaded()) {
            return parent;
        }
        try {
            Class<?> factory = Class.forName(FACTORY_CLASS);
            Method method = factory.getMethod("create", Screen.class);
            Object result = method.invoke(null, parent);
            return result instanceof Screen screen ? screen : parent;
        } catch (Throwable ignored) {
            return parent;
        }
    }
}
