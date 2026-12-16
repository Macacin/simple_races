package net.simpleraces.procedures;

import net.simpleraces.network.RaceSelectionManager;

import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;

public class OpenSelectOnKeyPressedProcedure {
	public static void execute(LevelAccessor world, double x, double y, double z, Entity entity) {
		if (entity == null)
			return;
		if (entity instanceof ServerPlayer player)
			RaceSelectionManager.requestOptional(player, "keybind");
	}
}





