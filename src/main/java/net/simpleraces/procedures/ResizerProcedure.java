package net.simpleraces.procedures;

import net.minecraft.world.entity.player.Player;
import net.simpleraces.compat.PehkuiCompat;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.entity.WerewolfState;

import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;

import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import net.minecraft.world.entity.Entity;

import javax.annotation.Nullable;

@EventBusSubscriber
public class ResizerProcedure {
	@SubscribeEvent
	public static void onPlayerTick(PlayerTickEvent.Post event) {
		execute(event, event.getEntity());
	}

	public static void execute(Entity entity) {
		execute(null, entity);
	}

	private static void execute(@Nullable Event event, Entity entity) {
		if (entity == null)
			return;
		SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(entity);
		if (vars.orc && SimpleRPGRacesConfiguration.ORC_RESIZE.get()) {
			PehkuiCompat.setScales(entity, 1.2F, 1.1F);
		} else if (vars.elf && SimpleRPGRacesConfiguration.ELF_RESIZE.get()) {
			PehkuiCompat.setScales(entity, 1.0F, 0.9F);
		} else if (vars.dwarf && SimpleRPGRacesConfiguration.DWARF_RESIZE.get()) {
			PehkuiCompat.setScales(entity, 0.8F, 0.8F);
		} else if (vars.mechari && SimpleRPGRacesConfiguration.MECHARI_RESIZE.get()) {
			PehkuiCompat.setScales(entity, 0.85F, 0.85F);
		} else if (vars.selenite && SimpleRPGRacesConfiguration.SELENITE_RESIZE.get()) {
			PehkuiCompat.setScales(entity, 0.90F, 0.90F);
		} else if (vars.cyclops && SimpleRPGRacesConfiguration.CYCLOPS_RESIZE.get()) {
			// 1.80 * 1.10 = 1.98 blocks tall: visibly giant while still passing standard 2-block doorways.
			PehkuiCompat.setScales(entity, 1.10F, 1.12F);
		} else if (vars.fairy){
			PehkuiCompat.setScales(entity, 0.5F, 0.5F);
		} else if (vars.aracha){
			PehkuiCompat.setScales(entity, 0.75F, 0.75F);
		} else if (vars.werewolf){
			if(isWerewolfBeastForm(entity)){
				PehkuiCompat.setScales(entity, 1.25F, 1.2F);
			} else {
				PehkuiCompat.setScales(entity, 1.0F, 1.0F);
			}
		} else {
			// Restore a scale left by an earlier race/configuration. PehkuiCompat
			// remembers the last values we supplied, so this is not written every tick.
			PehkuiCompat.setScales(entity, 1.0F, 1.0F);
		}
	}

	private static boolean isWerewolfBeastForm(Entity entity) {
		if (!(entity instanceof Player player)) {
			return false;
		}

		if (entity.level().isClientSide()) {
			return player.hasEffect(ModEffects.BEAST_FORM);
		}

		return WerewolfState.isBeast(player);
	}
}





