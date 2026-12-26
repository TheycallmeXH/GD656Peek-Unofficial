package org.mods.gd656peek;

import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.IExtensionPoint.DisplayTest;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig.Type;
import org.mods.gd656peek.network.PeekNetworking;
import org.slf4j.Logger;

@Mod("gd656peek")
public class Gd656peek {
    public static final String MODID = "gd656peek";
    private static final Logger LOGGER = LogUtils.getLogger();

    public Gd656peek() {
        ModLoadingContext.get()
            .registerExtensionPoint(
                DisplayTest.class,
                () -> new DisplayTest(
                        Gd656peek::getNetworkCompatibilityVersion,
                        (remoteVersionString, isServer) -> getNetworkCompatibilityVersion().equals(remoteVersionString)
                    )
            );
        ModLoadingContext.get().registerConfig(Type.CLIENT, Config.SPEC);
        ModLoadingContext.get().registerConfig(Type.COMMON, ServerConfig.SPEC, "gd656peek-server.toml");
        PeekNetworking.register();
        LOGGER.info("GD656Peek initialized");
    }

    private static String getNetworkCompatibilityVersion() {
        return "gd656peek+net." + PeekNetworking.getProtocolVersion();
    }
}
