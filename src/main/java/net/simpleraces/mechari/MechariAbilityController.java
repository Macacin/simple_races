package net.simpleraces.mechari;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.entity.mechari.ClockworkMouseEntity;
import net.simpleraces.entity.mechari.MechariConstructEntity;
import net.simpleraces.entity.mechari.MechariFamiliarService;
import net.simpleraces.entity.mechari.SwiftOrnithopterEntity;
import net.simpleraces.mechari.item.MechariInnateItemService;
import net.simpleraces.network.SimpleracesModVariables;

/** Server-authoritative entry point for using the physical First Mechanism. */
public final class MechariAbilityController {
    private MechariAbilityController() {
    }

    public static void handle(ServerPlayer player, ItemStack mechanism, boolean alternate) {
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        if (!vars.mechari || !vars.selected || player.isSpectator()
                || !MechariInnateItemService.canUse(player, mechanism)) {
            return;
        }

        MechariConstructEntity active = MechariInnateItemService.findActiveConstruct(player);
        if (active != null) {
            if (alternate) {
                active.recall();
                long now = player.level().getGameTime();
                long returnCooldown = MechariModule.has(vars, MechariModule.RECOVERY_SPOOL) ? 40L : 120L;
                vars.mechariUpgradeCooldownUntil = Math.min(
                        vars.mechariUpgradeCooldownUntil, now + returnCooldown);
                vars.syncPlayerVariables(player);
                MechariInnateItemService.refreshVisualState(player);
                player.displayClientMessage(Component.translatable("message.simpleraces.mechari.recalled")
                        .withStyle(ChatFormatting.GOLD), true);
                return;
            }

            commandActive(player, vars, active);
            MechariInnateItemService.refreshVisualState(player);
            return;
        }

        long now = player.level().getGameTime();
        long remaining = vars.mechariUpgradeCooldownUntil - now;
        if (remaining > 0L) {
            MechariInnateItemService.refreshVisualState(player);
            player.displayClientMessage(Component.translatable("message.simpleraces.mechari.cooldown",
                    (int) Math.ceil(remaining / 20.0D)).withStyle(ChatFormatting.RED), true);
            return;
        }

        Entity spawned;
        if (alternate) {
            if (vars.mechariUpgradeTier < 2) {
                player.displayClientMessage(Component.translatable("message.simpleraces.mechari.strizh_locked")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            spawned = MechariFamiliarService.spawnSwift(player, vars.mechariUpgradeTier);
        } else {
            spawned = MechariFamiliarService.spawnMouse(player, vars.mechariUpgradeTier);
        }

        if (spawned == null) {
            player.displayClientMessage(Component.translatable("message.simpleraces.mechari.spawn_failed")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }

        vars.mechariUpgradeCooldownUntil = now + cooldownTicks(vars.mechariUpgradeTier);
        vars.syncPlayerVariables(player);
        MechariInnateItemService.refreshVisualState(player);
        player.level().playSound(null, player.blockPosition(),
                alternate ? SimpleracesMod.MECHARI_STRIZH.get() : SimpleracesMod.MECHARI_DEPLOY.get(),
                SoundSource.PLAYERS, 0.78F, alternate ? 1.08F : 0.96F);
        player.displayClientMessage(Component.translatable(alternate
                        ? "message.simpleraces.mechari.strizh_deployed"
                        : "message.simpleraces.mechari.mouse_deployed")
                .withStyle(ChatFormatting.GOLD), true);
    }

    private static void commandActive(ServerPlayer player, SimpleracesModVariables.PlayerVariables vars,
                                      MechariConstructEntity active) {
        if (active instanceof ClockworkMouseEntity) {
            if (vars.mechariUpgradeTier < 1) {
                player.displayClientMessage(Component.translatable("message.simpleraces.mechari.net_locked")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            active.command(player, vars.mechariUpgradeTier, "spring_net");
            player.level().playSound(null, ((Entity) active).blockPosition(), SimpleracesMod.MECHARI_NET.get(),
                    SoundSource.PLAYERS, 0.8F, 1.0F);
            return;
        }

        if (active instanceof SwiftOrnithopterEntity) {
            if (vars.mechariUpgradeTier < 3) {
                player.displayClientMessage(Component.translatable("message.simpleraces.mechari.dive_locked")
                        .withStyle(ChatFormatting.RED), true);
                return;
            }
            active.command(player, vars.mechariUpgradeTier, "dive");
            player.level().playSound(null, ((Entity) active).blockPosition(), SimpleracesMod.MECHARI_DIVE.get(),
                    SoundSource.PLAYERS, 0.9F, 1.05F);
        }
    }

    private static long cooldownTicks(int tier) {
        if (tier >= 4) {
            return 440L;
        }
        if (tier >= 3) {
            return 520L;
        }
        return 600L;
    }
}
