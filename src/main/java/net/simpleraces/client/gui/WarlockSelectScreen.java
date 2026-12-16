package net.simpleraces.client.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.simpleraces.world.inventory.WarlockSelectMenu;

@OnlyIn(Dist.CLIENT)
public class WarlockSelectScreen extends RaceSelectScreen<WarlockSelectMenu> {
    public WarlockSelectScreen(WarlockSelectMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, Component.literal("warlock"));
    }
}
