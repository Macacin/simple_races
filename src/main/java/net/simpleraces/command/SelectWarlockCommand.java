package net.simpleraces.command;

import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.simpleraces.procedures.SelectedWarlockProcedure;

@EventBusSubscriber
public final class SelectWarlockCommand {
    private SelectWarlockCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("selectwarlock")
                .requires(source -> source.hasPermission(2))
                .executes(context -> {
                    var player = context.getSource().getPlayerOrException();
                    SelectedWarlockProcedure.execute(player);
                    context.getSource().sendSuccess(() -> Component.literal("Warlock race selected"), false);
                    return 1;
                }));
    }
}
