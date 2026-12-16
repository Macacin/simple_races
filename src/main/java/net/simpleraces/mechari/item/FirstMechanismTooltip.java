package net.simpleraces.mechari.item;

import net.minecraft.world.inventory.tooltip.TooltipComponent;

/**
 * Immutable, server-mirrored data rendered by the First Mechanism tooltip.
 *
 * <p>No player or world state is queried by the client tooltip. The values in
 * this component are copied exclusively from the mechanism's synced item
 * components.</p>
 */
public record FirstMechanismTooltip(
        int tier,
        int moduleMask,
        MechariInnateItemService.VisualState visualState,
        int cooldownSeconds,
        int cooldownTotalSeconds,
        boolean preview,
        boolean bound
) implements TooltipComponent {
}
