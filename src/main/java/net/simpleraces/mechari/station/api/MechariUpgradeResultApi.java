package net.simpleraces.mechari.station.api;

import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Narrow bridge between the self-contained station and the authoritative
 * Mechari state owned by the race implementation.
 */
public final class MechariUpgradeResultApi {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final UpgradeHandler NOT_CONNECTED = (player, upgradeId) -> UpgradeResult.rejected(
            Component.translatable("message.simpleraces.mechari_upgrade_not_connected")
    );
    private static final AtomicReference<UpgradeHandler> HANDLER = new AtomicReference<>(NOT_CONNECTED);

    private MechariUpgradeResultApi() {
    }

    public static void install(UpgradeHandler handler) {
        HANDLER.set(Objects.requireNonNull(handler, "handler"));
    }

    public static UpgradeResult apply(ServerPlayer player, String upgradeId) {
        if (player.level().isClientSide()) {
            return UpgradeResult.rejected(Component.translatable("message.simpleraces.mechari_upgrade_server_only"));
        }

        try {
            return Objects.requireNonNull(
                    HANDLER.get().apply(player, upgradeId),
                    "The Mechari upgrade handler returned null"
            );
        } catch (RuntimeException exception) {
            LOGGER.error("Mechari upgrade callback failed for {} and upgrade {}", player.getGameProfile().getName(), upgradeId, exception);
            return UpgradeResult.rejected(Component.translatable("message.simpleraces.mechari_upgrade_failed"));
        }
    }
}
