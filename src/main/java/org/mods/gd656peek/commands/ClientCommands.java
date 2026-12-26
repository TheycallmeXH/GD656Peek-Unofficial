package org.mods.gd656peek.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.mods.gd656peek.Config;

@EventBusSubscriber(
    modid = "gd656peek",
    bus = Bus.FORGE,
    value = {Dist.CLIENT}
)
public final class ClientCommands {
    private ClientCommands() {
    }

    @SubscribeEvent
    public static void registerCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
            (LiteralArgumentBuilder)Commands.literal("gdp")
                .then(
                    Commands.literal("clientreload")
                        .executes(
                            context -> {
                                boolean reloaded = Config.reloadFromDisk();
                                if (reloaded) {
                                    ((CommandSourceStack)context.getSource())
                                        .sendSystemMessage(Component.literal("[GD656Peek] 客户端配置已重载"));
                                    return 1;
                                } else {
                                    ((CommandSourceStack)context.getSource())
                                        .sendSystemMessage(Component.literal("[GD656Peek] 客户端配置重载失败"));
                                    return 0;
                                }
                            }
                        )
                )
        );
    }
}
