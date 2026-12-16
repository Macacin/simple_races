package net.simpleraces;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.simpleraces.data.WerewolfForbiddenItems;
import net.simpleraces.compat.WeightModCompat;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SyncHeatPacket;
import net.simpleraces.network.SyncWerewolfPacket;
import net.simpleraces.network.WerewolfSelectButtonMessage;
import net.simpleraces.mechari.MechariUpgradeService;
import net.simpleraces.mechari.station.MechariStationBootstrap;
import net.simpleraces.mechari.station.api.MechariUpgradeResultApi;
import net.simpleraces.mechari.station.api.UpgradeResult;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.LogManager;

import net.simpleraces.init.SimpleracesModTabs;
import net.simpleraces.init.SimpleracesModMenus;
import net.simpleraces.init.SimpleracesModItems;
import net.simpleraces.init.SimpleracesModEntities;
import net.simpleraces.init.SimpleracesModConfigs;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.util.thread.SidedThreadGroups;
import net.neoforged.fml.common.Mod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.List;
import java.util.Collection;
import java.util.ArrayList;
import java.util.AbstractMap;

@Mod("simpleraces")
public class SimpleracesMod {
	public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, SimpleracesMod.MODID);

	public static final Logger LOGGER = LogManager.getLogger(SimpleracesMod.class);
	public static final String MODID = "simpleraces";

	public static final DeferredHolder<SoundEvent, SoundEvent> DRAGON_OVERHEAT = SOUNDS.register("dragon_overheat", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "dragon_overheat")));
	public static final DeferredHolder<SoundEvent, SoundEvent> FAIRY_RECOVER = SOUNDS.register("fairy_recover", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "fairy_recover")));
	public static final DeferredHolder<SoundEvent, SoundEvent> ORC_ROAR = SOUNDS.register("orc_roar", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "orc_roar")));
	public static final DeferredHolder<SoundEvent, SoundEvent> ELF_DODGE = SOUNDS.register("elf_dodge", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "elf_dodge")));
	public static final DeferredHolder<SoundEvent, SoundEvent> ORC_RAGE = SOUNDS.register("orc_rage", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "orc_rage")));
	public static final DeferredHolder<SoundEvent, SoundEvent> ORC_EXHAUSTION = SOUNDS.register("orc_exhaustion", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "orc_exhaustion")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_STONEGUARD_ENTER = SOUNDS.register("gargoyle_stoneguard_enter", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_stoneguard_enter")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_TALON_ENTER = SOUNDS.register("gargoyle_talon_enter", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_talon_enter")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_SPIREWING_ENTER = SOUNDS.register("gargoyle_spirewing_enter", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_spirewing_enter")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_GROTESQUE_ENTER = SOUNDS.register("gargoyle_grotesque_enter", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_grotesque_enter")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_PARRY = SOUNDS.register("gargoyle_parry", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_parry")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_PETRIFY_STAGE_1 = SOUNDS.register("gargoyle_petrify_stage_1", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_petrify_stage_1")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_PETRIFY_STAGE_2 = SOUNDS.register("gargoyle_petrify_stage_2", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_petrify_stage_2")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_TALON_CORRECT = SOUNDS.register("gargoyle_talon_correct", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_talon_correct")));
	public static final DeferredHolder<SoundEvent, SoundEvent> GARGOYLE_TALON_WRONG = SOUNDS.register("gargoyle_talon_wrong", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "gargoyle_talon_wrong")));
	public static final DeferredHolder<SoundEvent, SoundEvent> WARLOCK_WHISPERS = SOUNDS.register("warlock_whispers", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "warlock_whispers")));
	public static final DeferredHolder<SoundEvent, SoundEvent> MECHARI_DEPLOY = SOUNDS.register("mechari_deploy", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "mechari_deploy")));
	public static final DeferredHolder<SoundEvent, SoundEvent> MECHARI_MOUSE = SOUNDS.register("mechari_mouse", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "mechari_mouse")));
	public static final DeferredHolder<SoundEvent, SoundEvent> MECHARI_NET = SOUNDS.register("mechari_net", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "mechari_net")));
	public static final DeferredHolder<SoundEvent, SoundEvent> MECHARI_STRIZH = SOUNDS.register("mechari_strizh", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "mechari_strizh")));
	public static final DeferredHolder<SoundEvent, SoundEvent> MECHARI_DIVE = SOUNDS.register("mechari_dive", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "mechari_dive")));
	public static final DeferredHolder<SoundEvent, SoundEvent> MECHARI_STATION_CLICK = SOUNDS.register("mechari_station_click", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "mechari_station_click")));
	public static final DeferredHolder<SoundEvent, SoundEvent> MECHARI_STATION_SUCCESS = SOUNDS.register("mechari_station_success", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MODID, "mechari_station_success")));

	public SimpleracesMod(IEventBus bus, ModContainer modContainer) {
		// Optimized: Defer non-critical initializations
		NeoForge.EVENT_BUS.register(this);

		// Critical: Load forbidden items early
		WerewolfForbiddenItems.load();

		// Optimized: Defer compatibility registration
		bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(WeightModCompat::register));

		SimpleracesModConfigs.register(modContainer);
		bus.addListener(SimpleracesModConfigs::onConfigLoading);

		SimpleracesModItems.REGISTRY.register(bus);
		SimpleracesModEntities.REGISTRY.register(bus);
		MechariStationBootstrap.register(bus);

		// Optimized: Defer API installation
		bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() ->
			MechariUpgradeResultApi.install((player, upgradeId) -> {
				MechariUpgradeService.Result result = MechariUpgradeService.apply(player, upgradeId);
				if (result == MechariUpgradeService.Result.SUCCESS) {
					return UpgradeResult.success(net.minecraft.network.chat.Component.translatable(
							"message.simpleraces.mechari.upgrade_installed",
							net.minecraft.network.chat.Component.translatable("upgrade.simpleraces.mechari." + upgradeId)));
				}
				return UpgradeResult.rejected(net.minecraft.network.chat.Component.translatable(
						"message.simpleraces.mechari.upgrade_failed." + result.translationSuffix()));
			})
		));

		SimpleracesModTabs.REGISTRY.register(bus);
		SimpleracesModMenus.REGISTRY.register(bus);

		ModEffects.register(bus);
		ModMessages.register(bus);
		SOUNDS.register(bus);
	}

	// Start of user code block mod methods
	// End of user code block mod methods

	private static final Collection<AbstractMap.SimpleEntry<Runnable, Integer>> workQueue = new ConcurrentLinkedQueue<>();

	public static void queueServerWork(int tick, Runnable action) {
		if (Thread.currentThread().getThreadGroup() == SidedThreadGroups.SERVER)
			workQueue.add(new AbstractMap.SimpleEntry<>(action, tick));
	}

	@SubscribeEvent
	public void tick(ServerTickEvent.Post event) {
		if (workQueue.isEmpty()) {
			return;
		}
		List<AbstractMap.SimpleEntry<Runnable, Integer>> actions = new ArrayList<>();
		workQueue.forEach(work -> {
			work.setValue(work.getValue() - 1);
			if (work.getValue() == 0)
				actions.add(work);
		});
		actions.forEach(e -> e.getKey().run());
		workQueue.removeAll(actions);
	}
}





