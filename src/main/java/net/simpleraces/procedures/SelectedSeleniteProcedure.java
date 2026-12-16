package net.simpleraces.procedures;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.procedures.race.SeleniteRaceMechanics;

public final class SelectedSeleniteProcedure {
    private SelectedSeleniteProcedure() {}

    public static void execute(Entity entity) {
        if (!(entity instanceof Player player)) return;
        player.closeContainer();
        var vars = SimpleracesModVariables.getPlayerVariables(player);
        if (vars.selected) {
            if (!player.level().isClientSide()) {
                player.displayClientMessage(
                        Component.translatable("message.simpleraces.class_previously_set").withStyle(ChatFormatting.DARK_RED), true);
            }
            return;
        }
        vars.selectRace("selenite");
        vars.syncPlayerVariables(player);
        double maxHp = SimpleRPGRacesConfiguration.SELENITE_MAX_HEALTH.get();
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(maxHp);
        }
        player.setHealth((float) maxHp);
        SeleniteRaceMechanics.refreshAttributes(player, true);
        if (!player.level().isClientSide()) {
            player.displayClientMessage(
                    Component.translatable("message.simpleraces.race_selected.selenite").withStyle(ChatFormatting.GOLD), true);
        }
    }
}
