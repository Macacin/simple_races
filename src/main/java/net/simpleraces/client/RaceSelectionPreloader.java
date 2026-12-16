package net.simpleraces.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.simpleraces.SimpleracesMod;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

@EventBusSubscriber(modid = SimpleracesMod.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RaceSelectionPreloader {
    private static final String[] RACES = {
            "dwarf", "elf", "orc", "merfolk", "dragon", "fairy",
            "halfdead", "serpentin", "werewolf", "arachna", "gargoyle", "human", "warlock", "mechari",
            "selenite", "cyclops"
    };

    private static final ResourceLocation[] STANDALONE_TEXTURES = {
            texture("screens/start.png"),
            texture("screens/start_1.png"),
            texture("screens/garg_stances.png")
    };

    private static final ResourceLocation[] ENTITY_TEXTURES = {
            texture("entities/2024_10_07_dwarf-22808312.png"),
            texture("entities/2024_10_18_legolas-22827741.png"),
            texture("entities/2024_10_07_orc-22808309.png"),
            texture("entities/2023_10_18_kuno-thalassian-22053605.png"),
            texture("entities/2024_09_02_fantasy-mc-dragonborn--red---fixed-for-3d-pixels--22745241.png"),
            texture("entities/fairy.png"),
            texture("entities/halfdead.png"),
            texture("entities/serpentin.png"),
            texture("entities/werewolf.png"),
            texture("entities/arachna.png"),
            texture("entities/gargoyle.png"),
            texture("entities/human.png"),
            texture("entities/warlock.png"),
            texture("entities/mechari.png"),
            texture("entities/selenite.png"),
            texture("entities/cyclops.png"),
            texture("entities/selenite_star.png"),
            texture("screens/race_icons.png"),
            texture("screens/ui/widgets.png"),
            texture("screens/ui/grid_frame_ru.png"),
            texture("screens/ui/grid_frame_eng.png"),
            texture("screens/ui/grid_archive_ru.png"),
            texture("screens/ui/grid_archive_eng.png"),
            texture("screens/ui/detail_wing_ru.png"),
            texture("screens/ui/detail_wing_eng.png"),
            texture("screens/ui/detail_plaque.png"),
            texture("screens/ui/detail_frame.png"),
            texture("screens/ui/race_scenery.png"),
            texture("screens/ui/filigree.png"),
            texture("screens/ui/confirm_modal_ru.png"),
            texture("screens/ui/confirm_modal_eng.png"),
            texture("screens/ui/ponder_frame.png"),
            texture("screens/ui/detail_controls.png")
    };

    private static final ResourceLocation[] RACE_SKIN_TEXTURES = {
            ENTITY_TEXTURES[0], ENTITY_TEXTURES[1], ENTITY_TEXTURES[2], ENTITY_TEXTURES[3],
            ENTITY_TEXTURES[4], ENTITY_TEXTURES[5], ENTITY_TEXTURES[6], ENTITY_TEXTURES[7],
            ENTITY_TEXTURES[8], ENTITY_TEXTURES[9], ENTITY_TEXTURES[10], ENTITY_TEXTURES[11],
            ENTITY_TEXTURES[12], ENTITY_TEXTURES[13], ENTITY_TEXTURES[14], ENTITY_TEXTURES[15],
            ENTITY_TEXTURES[16]
    };

    private static final Map<String, ResourceLocation> SKIN_BY_UI_NAME = Map.ofEntries(
            Map.entry("dwarf", ENTITY_TEXTURES[0]),
            Map.entry("elf", ENTITY_TEXTURES[1]),
            Map.entry("orc", ENTITY_TEXTURES[2]),
            Map.entry("merfolk", ENTITY_TEXTURES[3]),
            Map.entry("dragon", ENTITY_TEXTURES[4]),
            Map.entry("fairy", ENTITY_TEXTURES[5]),
            Map.entry("halfdead", ENTITY_TEXTURES[6]),
            Map.entry("serpentin", ENTITY_TEXTURES[7]),
            Map.entry("werewolf", ENTITY_TEXTURES[8]),
            Map.entry("arachna", ENTITY_TEXTURES[9]),
            Map.entry("gargoyle", ENTITY_TEXTURES[10]),
            Map.entry("human", ENTITY_TEXTURES[11]),
            Map.entry("warlock", ENTITY_TEXTURES[12]),
            Map.entry("mechari", ENTITY_TEXTURES[13]),
            Map.entry("selenite", ENTITY_TEXTURES[14]),
            Map.entry("cyclops", ENTITY_TEXTURES[15])
    );

    private static final ResourceLocation[] CORE_COMMON_UI_TEXTURES = {
            texture("screens/race_icons.png"),
            texture("screens/ui/widgets.png"),
            texture("screens/ui/detail_controls.png"),
            texture("screens/ui/detail_plaque.png"),
            texture("screens/ui/detail_frame.png"),
            texture("screens/ui/race_scenery.png"),
            texture("screens/ui/filigree.png"),
            texture("screens/ui/ponder_frame.png")
    };

    private static final List<ResourceLocation> MANIFEST_TEXTURES = buildManifestTextures();

    private static final Object LOCK = new Object();
    private static final Set<ResourceLocation> LOADED_IN_EPOCH = new HashSet<>();
    private static final Set<ResourceLocation> QUEUED_IN_EPOCH = new HashSet<>();
    private static final Deque<ResourceLocation> PENDING_QUEUE = new ArrayDeque<>();
    private static volatile boolean hasPending = false;
    private static long reloadEpoch = 0L;

    private RaceSelectionPreloader() {
    }

    private static List<ResourceLocation> buildManifestTextures() {
        List<ResourceLocation> list = new ArrayList<>(STANDALONE_TEXTURES.length + RACES.length * 2 + ENTITY_TEXTURES.length);
        for (ResourceLocation loc : STANDALONE_TEXTURES) {
            list.add(loc);
        }
        for (String race : RACES) {
            list.add(texture("screens/ru/" + race + ".png"));
            list.add(texture("screens/eng/" + race + ".png"));
        }
        for (ResourceLocation loc : ENTITY_TEXTURES) {
            list.add(loc);
        }
        return List.copyOf(list);
    }

    @SubscribeEvent
    public static void registerReloadListener(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new ResourceManagerReloadListener() {
            @Override
            public void onResourceManagerReload(ResourceManager resourceManager) {
                preloadRaceSelectionManifest(resourceManager);
            }
        });
    }

    private static void preloadRaceSelectionManifest(ResourceManager resourceManager) {
        long start = System.nanoTime();
        resetForReload();
        Minecraft.getInstance().execute(net.simpleraces.client.gui.RaceSkillPreviewRenderer::clearCache);

        int present = 0;
        for (ResourceLocation loc : MANIFEST_TEXTURES) {
            if (resourceManager.getResource(loc).isPresent()) {
                present++;
            }
        }

        SimpleracesMod.LOGGER.info(
                "[SR-RACE-LOAD] preloaded race selection textures manifest ({}/{} present, decode deferred) in {} ms",
                present, MANIFEST_TEXTURES.size(), (System.nanoTime() - start) / 1_000_000.0);
    }

    public static void beginScreenPreload(String localeFolder, @Nullable String initialRaceUiName) {
        List<ResourceLocation> immediate = planScreenPreload(localeFolder, initialRaceUiName);
        if (immediate.isEmpty()) {
            return;
        }
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        for (ResourceLocation texture : immediate) {
            preload(textureManager, texture);
        }
    }

    public static void stepScreenPreload(int maxPerFrame) {
        if (maxPerFrame <= 0 || !hasPending) {
            return;
        }
        List<ResourceLocation> batch = pollPendingBatch(maxPerFrame);
        if (batch.isEmpty()) {
            return;
        }
        TextureManager textureManager = Minecraft.getInstance().getTextureManager();
        for (ResourceLocation texture : batch) {
            preload(textureManager, texture);
        }
    }

    static long resetForReload() {
        synchronized (LOCK) {
            reloadEpoch++;
            LOADED_IN_EPOCH.clear();
            QUEUED_IN_EPOCH.clear();
            PENDING_QUEUE.clear();
            hasPending = false;
            return reloadEpoch;
        }
    }

    static List<ResourceLocation> planScreenPreload(String localeFolder, @Nullable String initialRaceUiName) {
        String loc = "ru".equals(localeFolder) ? "ru" : "eng";
        List<ResourceLocation> immediateCandidates = new ArrayList<>(14);
        for (ResourceLocation core : CORE_COMMON_UI_TEXTURES) {
            immediateCandidates.add(core);
        }
        immediateCandidates.add(texture("screens/ui/grid_frame_" + loc + ".png"));
        immediateCandidates.add(texture("screens/ui/detail_wing_" + loc + ".png"));
        immediateCandidates.add(texture("screens/ui/confirm_modal_" + loc + ".png"));

        if (initialRaceUiName != null && !initialRaceUiName.isEmpty()) {
            immediateCandidates.add(texture("screens/" + loc + "/" + initialRaceUiName + ".png"));
            ResourceLocation skin = SKIN_BY_UI_NAME.get(initialRaceUiName);
            if (skin != null) {
                immediateCandidates.add(skin);
            }
            if ("selenite".equals(initialRaceUiName)) {
                immediateCandidates.add(ENTITY_TEXTURES[16]);
            }
        }

        List<ResourceLocation> queuedCandidates = new ArrayList<>(RACES.length + RACE_SKIN_TEXTURES.length);
        for (String race : RACES) {
            queuedCandidates.add(texture("screens/" + loc + "/" + race + ".png"));
        }
        for (ResourceLocation skin : RACE_SKIN_TEXTURES) {
            queuedCandidates.add(skin);
        }

        synchronized (LOCK) {
            List<ResourceLocation> immediateToLoad = new ArrayList<>(immediateCandidates.size());
            for (ResourceLocation tex : immediateCandidates) {
                if (LOADED_IN_EPOCH.add(tex)) {
                    QUEUED_IN_EPOCH.remove(tex);
                    immediateToLoad.add(tex);
                }
            }
            for (ResourceLocation tex : queuedCandidates) {
                if (!LOADED_IN_EPOCH.contains(tex) && QUEUED_IN_EPOCH.add(tex)) {
                    PENDING_QUEUE.addLast(tex);
                }
            }
            hasPending = !PENDING_QUEUE.isEmpty();
            return immediateToLoad;
        }
    }

    static int drainPending(int maxPerFrame, Consumer<ResourceLocation> loader) {
        List<ResourceLocation> batch = pollPendingBatch(maxPerFrame);
        for (ResourceLocation tex : batch) {
            loader.accept(tex);
        }
        return batch.size();
    }

    private static List<ResourceLocation> pollPendingBatch(int maxPerFrame) {
        if (maxPerFrame <= 0) {
            return List.of();
        }
        synchronized (LOCK) {
            if (PENDING_QUEUE.isEmpty()) {
                hasPending = false;
                return List.of();
            }
            List<ResourceLocation> batch = new ArrayList<>(Math.min(maxPerFrame, PENDING_QUEUE.size()));
            while (batch.size() < maxPerFrame && !PENDING_QUEUE.isEmpty()) {
                ResourceLocation next = PENDING_QUEUE.pollFirst();
                QUEUED_IN_EPOCH.remove(next);
                if (LOADED_IN_EPOCH.add(next)) {
                    batch.add(next);
                }
            }
            hasPending = !PENDING_QUEUE.isEmpty();
            return batch;
        }
    }

    static int getPendingCount() {
        synchronized (LOCK) {
            return PENDING_QUEUE.size();
        }
    }

    static int getLoadedCount() {
        synchronized (LOCK) {
            return LOADED_IN_EPOCH.size();
        }
    }

    static long getReloadEpoch() {
        synchronized (LOCK) {
            return reloadEpoch;
        }
    }

    static List<ResourceLocation> getManifestTextures() {
        return MANIFEST_TEXTURES;
    }

    private static void preload(TextureManager textureManager, ResourceLocation texture) {
        textureManager.getTexture(texture);
    }

    private static ResourceLocation texture(String path) {
        return ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "textures/" + path);
    }
}
