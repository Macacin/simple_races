package net.simpleraces.procedures;

import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.compat.PehkuiCompat;
import net.simpleraces.procedures.race.RaceStateCleanup;

import net.minecraft.world.level.GameType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;

public class DeselectProcedure {
	public static void execute(Entity entity) {
		execute(entity, false);
	}

	public static void execute(Entity entity, boolean bypassRestrictions) {
		if (entity == null)
			return;
		boolean creative = entity instanceof ServerPlayer serverPlayer
				&& serverPlayer.gameMode.getGameModeForPlayer() == GameType.CREATIVE;
		if (bypassRestrictions || creative || SimpleRPGRacesConfiguration.DESELECT.get()) {
			if (entity instanceof Player player && !player.level().isClientSide()) {
				RaceStateCleanup.reset(player);
			}
			PehkuiCompat.setScales(entity, 1.0F, 1.0F);
			if (entity instanceof Player _player && !_player.level().isClientSide()) {
				_player.displayClientMessage(Component.translatable("message.simpleraces.class_reset"), false);
			}
		}
	}
}




