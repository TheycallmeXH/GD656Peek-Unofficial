package org.mods.gd656peek.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.mods.gd656peek.ServerConfig;
import org.mods.gd656peek.server.PeekServerRuntime;

@EventBusSubscriber(
    modid = "gd656peek",
    bus = Bus.FORGE
)
public final class ModCommands {
    private ModCommands() {
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
            (LiteralArgumentBuilder)Commands.literal("gdp")
                .then(
                    ((LiteralArgumentBuilder)Commands.literal("serverreload")
                            .requires(source -> source.hasPermission(2)))
                        .executes(
                            context -> {
                                boolean reloaded = ServerConfig.reloadFromDisk(
                                    ((CommandSourceStack)context.getSource()).getServer()
                                );
                                if (reloaded) {
                                    PeekServerRuntime.handleServerConfigReload(
                                        ((CommandSourceStack)context.getSource()).getServer()
                                    );
                                    ((CommandSourceStack)context.getSource())
                                        .sendSystemMessage(Component.literal("[GD656Peek] 服务端配置已重载"));
                                    return 1;
                                } else {
                                    ((CommandSourceStack)context.getSource())
                                        .sendSystemMessage(Component.literal("[GD656Peek] 服务端配置重载失败"));
                                    return 0;
                                }
                            }
                        )
                )
        );
    }
}
