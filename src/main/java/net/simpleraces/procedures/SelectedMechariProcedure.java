package net.simpleraces.procedures;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.mechari.item.MechariInnateItemService;
import net.simpleraces.procedures.race.MechariRaceMechanics;

public final class SelectedMechariProcedure {
    private SelectedMechariProcedure() {
    }

    public static void execute(Entity entity) {
        if (!(entity instanceof Player player)) return;
        player.closeContainer();

        var vars = SimpleracesModVariables.getPlayerVariables(player);
        if (vars.selected) {
            if (!player.level().isClientSide()) {
                player.displayClientMessage(Component.translatable("message.simpleraces.class_previously_set")
                        .withStyle(ChatFormatting.DARK_RED), true);
            }
            return;
        }

        vars.selectRace("mechari");
        vars.mechariUpgradeTier = 0;
        vars.mechariInstalledModules = 0;
        vars.mechariUpgradeCooldownUntil = 0L;

        AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) maxHealth.setBaseValue(MechariRaceMechanics.BASE_MAX_HEALTH);
        player.setHealth((float) MechariRaceMechanics.BASE_MAX_HEALTH);
        MechariRaceMechanics.applyTick(player);
        vars.syncPlayerVariables(player);

        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            MechariInnateItemService.reconcile(serverPlayer);
            player.displayClientMessage(Component.translatable("message.simpleraces.race_selected.mechari")
                    .withStyle(ChatFormatting.GOLD), true);
        }
    }
}
