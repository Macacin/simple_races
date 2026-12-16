
/*
 *    MCreator note: This file will be REGENERATED on each build.
 */
package net.simpleraces.init;


import net.simpleraces.client.model.ClockworkMouseModel;
import net.simpleraces.client.model.SwiftOrnithopterModel;
import net.simpleraces.client.renderer.*;

import net.neoforged.fml.common.Mod;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.api.distmarker.Dist;

@EventBusSubscriber(bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class SimpleracesModEntityRenderers {
	@SubscribeEvent
	public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
		event.registerEntityRenderer(SimpleracesModEntities.DWARF_MODEL.get(), DwarfModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.ELF_MODEL.get(), ElfModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.ORC_MODEL.get(), OrcModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.DRAGON_MODEL.get(), DragonModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.MERFOLK_MODEL.get(), MerfolkModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.FAIRY_MODEL.get(), FairyModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.SERPENTIN_MODEL.get(), SerpentinModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.WEREWOLF_MODEL.get(), WerewolfModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.HALFDEAD_MODEL.get(), HalfdeadModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.ARACHA_MODEL.get(), ArachaModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.GARGOYLE_MODEL.get(), GargoyleModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.HUMAN_MODEL.get(), HumanModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.WARLOCK_MODEL.get(), WarlockModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.MECHARI_MODEL.get(), MechariModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.SELENITE_MODEL.get(), SeleniteModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.CYCLOPS_MODEL.get(), CyclopsModelRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.SELENITE_STAR.get(), SeleniteStarRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.CLOCKWORK_MOUSE.get(), ClockworkMouseRenderer::new);
		event.registerEntityRenderer(SimpleracesModEntities.SWIFT_ORNITHOPTER.get(), SwiftOrnithopterRenderer::new);
	}

	@SubscribeEvent
	public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
		event.registerLayerDefinition(ClockworkMouseModel.LAYER_LOCATION, ClockworkMouseModel::createBodyLayer);
		event.registerLayerDefinition(SwiftOrnithopterModel.LAYER_LOCATION, SwiftOrnithopterModel::createBodyLayer);
	}
}





