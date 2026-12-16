package net.simpleraces.mechari.station.api;

import net.minecraft.network.chat.Component;

import java.util.Objects;

public record UpgradeResult(boolean applied, Component message) {
    public UpgradeResult {
        Objects.requireNonNull(message, "message");
    }

    public static UpgradeResult success() {
        return success(Component.translatable("message.simpleraces.mechari_upgrade_applied"));
    }

    public static UpgradeResult success(Component message) {
        return new UpgradeResult(true, message);
    }

    public static UpgradeResult rejected(Component message) {
        return new UpgradeResult(false, message);
    }
}
