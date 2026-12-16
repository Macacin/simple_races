package net.simpleraces.procedures;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.simpleraces.entity.WerewolfState;
import net.simpleraces.network.SimpleracesModVariables;

public class SelectedWerewolfProcedure {
	public static void execute(Entity entity) {
		if (entity == null)
			return;
		if (entity instanceof Player _player)
			_player.closeContainer();
		if (!SimpleracesModVariables.getPlayerVariables((entity)).selected) {
			SimpleracesModVariables.updatePlayerVariables(entity, capability -> capability.selectRace("werewolf"));
			if (entity instanceof Player player) {
				AttributeInstance maxHealth = player.getAttribute(Attributes.MAX_HEALTH);
				if (maxHealth != null) {
					maxHealth.setBaseValue(20.0D);
					player.setHealth((float) maxHealth.getValue());
				}
				WerewolfState.clearForm(player);
			}

			if (entity instanceof Player _player && !_player.level().isClientSide())
				_player.displayClientMessage(Component.translatable("message.simpleraces.race_selected.werewolf").withStyle(ChatFormatting.YELLOW), true);
		} else {
			if (entity instanceof Player _player && !_player.level().isClientSide())
				_player.displayClientMessage(Component.translatable("message.simpleraces.class_previously_set").withStyle(ChatFormatting.DARK_RED), true);
		}
	}
}





