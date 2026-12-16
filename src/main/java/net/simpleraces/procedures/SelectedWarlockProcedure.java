package net.simpleraces.procedures;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.procedures.race.WarlockRaceMechanics;

public final class SelectedWarlockProcedure {
    private SelectedWarlockProcedure() {}

    public static void execute(Entity entity) {
        if (!(entity instanceof Player player)) return;
        player.closeContainer();
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        if (vars.selected) {
            if (!player.level().isClientSide()) player.displayClientMessage(
                    Component.translatable("message.simpleraces.class_previously_set").withStyle(ChatFormatting.DARK_RED), true);
            return;
        }
        vars.selectRace("warlock");
        vars.syncPlayerVariables(player);
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) health.setBaseValue(16.0);
        player.setHealth(16.0f);
        WarlockRaceMechanics.refreshAttributes(player, true);
        if (!player.level().isClientSide()) player.displayClientMessage(
                Component.translatable("message.simpleraces.race_selected.warlock").withStyle(ChatFormatting.DARK_PURPLE), true);
    }
}
