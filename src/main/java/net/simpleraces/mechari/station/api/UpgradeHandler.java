package net.simpleraces.mechari.station.api;

import net.minecraft.server.level.ServerPlayer;

@FunctionalInterface
public interface UpgradeHandler {
    /**
     * Applies or rejects an upgrade. This is called on the logical server after
     * the recipe and sequence have been validated but before ingredients are consumed.
     */
    UpgradeResult apply(ServerPlayer player, String upgradeId);
}
