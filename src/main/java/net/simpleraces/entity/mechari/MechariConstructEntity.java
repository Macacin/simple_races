package net.simpleraces.entity.mechari;

import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Shared server-side contract for short-lived Mechari constructs.
 *
 * <p>The item/network layer can discover either construct, verify ownership,
 * issue a module command, or recall it without depending on the concrete AI.</p>
 */
public interface MechariConstructEntity extends OwnableEntity {
    @Override
    @Nullable
    UUID getOwnerUUID();

    default boolean isOwnedBy(Player player) {
        UUID owner = getOwnerUUID();
        return owner != null && owner.equals(player.getUUID());
    }

    /**
     * Issues a construct-specific command. Implementations must reject callers
     * other than their owner.
     */
    void command(Player commander, int tier, String module);

    /** Starts the construct's return animation and eventual removal. */
    void recall();
}
