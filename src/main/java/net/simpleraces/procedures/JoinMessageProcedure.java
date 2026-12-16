package net.simpleraces.procedures;

import net.minecraft.world.entity.Entity;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.server.level.ServerPlayer;
import net.simpleraces.compat.AlwaysOnHubCompat;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.network.SimpleracesModVariables;

import javax.annotation.Nullable;

@EventBusSubscriber
public class JoinMessageProcedure {
	@SubscribeEvent(priority = EventPriority.LOWEST)
	public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
		execute(event, event.getEntity());
	}

	public static void execute(Entity entity) {
		execute(null, entity);
	}

	private static void execute(@Nullable Event event, Entity entity) {
		if (entity == null)
			return;
		SimpleracesModVariables.PlayerVariables variables = SimpleracesModVariables.getPlayerVariables(entity);
		if (entity instanceof ServerPlayer player
				&& AlwaysOnHubCompat.backendRole(player) == AlwaysOnHubCompat.BackendRole.GAMEPLAY) {
			// The hub already presented the first-time choice. RaceSelectionManager
			// silently imports it before gameplay (or opens the normal screen if no
			// handoff is available), so this login hint would be a duplicate.
			return;
		}
		if (!entity.level().isClientSide()
				&& SimpleRPGRacesConfiguration.JOIN_MESSAGE.get()
				&& !variables.selected) {
			entity.sendSystemMessage(Component.literal(SimpleRPGRacesConfiguration.JOIN_MESSAGE_TEXT.get()));
		}
	}
}





