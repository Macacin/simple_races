package net.simpleraces.client;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.client.renderer.FirstMechanismItemRenderer;
import net.simpleraces.mechari.item.MechariInnateItemService;
import net.simpleraces.mechari.station.MechariStationRegistries;

/** Registers the compact GUI and detailed world models used by the First Mechanism. */
@EventBusSubscriber(modid = SimpleracesMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FirstMechanismClientRendering {
    private static final int STATE_COUNT = 4;
    private static final String[] MODEL_SUFFIXES = {
            "ready", "cooldown", "mouse_deployed", "swift_deployed",
            "t1_ready", "t1_cooldown", "t1_mouse_deployed", "t1_swift_deployed",
            "t2_ready", "t2_cooldown", "t2_mouse_deployed", "t2_swift_deployed",
            "t3_ready", "t3_cooldown", "t3_mouse_deployed", "t3_swift_deployed",
            "t4_ready", "t4_cooldown", "t4_mouse_deployed", "t4_swift_deployed"
    };

    private static final ModelResourceLocation[] GUI_MODELS = createModels(false);
    private static final ModelResourceLocation[] DETAIL_MODELS = createModels(true);

    private FirstMechanismClientRendering() {
    }

    @SubscribeEvent
    public static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        for (ModelResourceLocation model : GUI_MODELS) {
            event.register(model);
        }
        for (ModelResourceLocation model : DETAIL_MODELS) {
            event.register(model);
        }
    }

    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private FirstMechanismItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new FirstMechanismItemRenderer();
                }
                return renderer;
            }
        }, MechariStationRegistries.FIRST_MECHANISM.get());
    }

    @SubscribeEvent
    public static void registerItemDecorations(RegisterItemDecorationsEvent event) {
        event.register(MechariStationRegistries.FIRST_MECHANISM.get(), new FirstMechanismCooldownDecorator());
    }

    public static ModelResourceLocation modelFor(ItemStack stack, ItemDisplayContext displayContext) {
        int tier = Math.max(0, Math.min(4, MechariInnateItemService.getTier(stack)));
        int state = Math.max(0, Math.min(STATE_COUNT - 1,
                MechariInnateItemService.getVisualState(stack).customModelData()));
        int index = tier * STATE_COUNT + state;
        return displayContext == ItemDisplayContext.GUI ? GUI_MODELS[index] : DETAIL_MODELS[index];
    }

    private static ModelResourceLocation[] createModels(boolean detailed) {
        ModelResourceLocation[] models = new ModelResourceLocation[MODEL_SUFFIXES.length];
        String prefix = detailed ? "item/first_mechanism_detail_" : "item/first_mechanism_";
        for (int index = 0; index < MODEL_SUFFIXES.length; index++) {
            models[index] = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(
                    SimpleracesMod.MODID,
                    prefix + MODEL_SUFFIXES[index]
            ));
        }
        return models;
    }
}
