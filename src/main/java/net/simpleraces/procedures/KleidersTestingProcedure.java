package net.simpleraces.procedures;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.network.SimpleracesModVariables;

import java.util.HashMap;
import java.util.Map;

@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = SimpleracesMod.MODID, value = Dist.CLIENT)
public final class KleidersTestingProcedure {
    private static boolean kleidersAvailable = detectKleidersApi();
    private static boolean failureLogged;

    private KleidersTestingProcedure() {
    }

    @SubscribeEvent
    public static void onEventTriggered(RenderLivingEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player) || !kleidersAvailable) {
            return;
        }

        try {
            // All direct API references live in a separate nested class. The JVM never
            // loads that class when Kleiders is absent or was rejected by NeoForge.
            KleidersRenderer.render(event, player);
        } catch (LinkageError | RuntimeException error) {
            kleidersAvailable = false;
            if (!failureLogged) {
                failureLogged = true;
                SimpleracesMod.LOGGER.warn(
                        "Kleiders renderer integration was disabled because its API is unavailable or incompatible",
                        error);
            }
        }
    }

    /** Kept for compatibility with older generated callers; rendering requires an event. */
    public static void execute(Entity entity) {
    }

    private static boolean detectKleidersApi() {
        try {
            ClassLoader loader = KleidersTestingProcedure.class.getClassLoader();
            Class.forName("com.kleiders.kleidersplayerrenderer.KleidersSkinRenderer", false, loader);
            Class.forName("com.kleiders.kleidersplayerrenderer.KleidersIgnoreCancel", false, loader);
            return true;
        } catch (ClassNotFoundException | LinkageError ignored) {
            return false;
        }
    }

    /** Loaded only after {@link #detectKleidersApi()} confirms the optional API exists. */
    private static final class KleidersRenderer {
        private static final ResourceLocation EMPTY_TEXTURE = ResourceLocation.parse(
                "kleiders_custom_renderer:textures/entities/empty.png");
        private static final ResourceLocation ORC_TEXTURE = ResourceLocation.parse(
                "simpleraces:textures/entities/tusks.png");
        private static final ResourceLocation ELF_TEXTURE = ResourceLocation.parse(
                "simpleraces:textures/entities/elf_ears.png");
        private static final ResourceLocation MERFOLK_TEXTURE = ResourceLocation.parse(
                "simpleraces:textures/entities/merfolk.png");
        private static final ResourceLocation WEREWOLF_TEXTURE = ResourceLocation.parse(
                "simpleraces:textures/entities/werewolf.png");

        // Constructing a KleidersSkinRenderer bakes a whole player model and its layers (and lets
        // EMF re-parse its animations), so renderers are built once and reused like vanilla ones.
        private static final Map<RendererKey, com.kleiders.kleidersplayerrenderer.KleidersSkinRenderer> RENDERERS =
                new HashMap<>();
        private static Object rendererGeneration;

        private record RendererKey(boolean slim, ResourceLocation texture) {
        }

        private KleidersRenderer() {
        }

        private static void render(RenderLivingEvent.Pre event, AbstractClientPlayer player) {
            if (!(event.getRenderer() instanceof PlayerRenderer)
                    || event.getRenderer() instanceof com.kleiders.kleidersplayerrenderer.KleidersIgnoreCancel) {
                return;
            }

            renderWith(renderer(player.getSkin().model() == PlayerSkin.Model.SLIM, EMPTY_TEXTURE), event, player);

            SimpleracesModVariables.PlayerVariables vars =
                    SimpleracesModVariables.getPlayerVariables(player);
            ResourceLocation overlayTexture = null;
            boolean replaceVanillaPlayer = false;

            if (vars.orc && SimpleRPGRacesConfiguration.ORC_TUSKS.get()) {
                overlayTexture = ORC_TEXTURE;
            } else if (vars.elf && SimpleRPGRacesConfiguration.ELF_EARS.get()) {
                overlayTexture = ELF_TEXTURE;
            } else if (vars.merfolk && player.isInWater()
                    && SimpleRPGRacesConfiguration.MERFOLK_FORM.get()) {
                overlayTexture = MERFOLK_TEXTURE;
            } else if (vars.werewolf && player.hasEffect(ModEffects.BEAST_FORM)) {
                overlayTexture = WEREWOLF_TEXTURE;
                replaceVanillaPlayer = true;
            }

            if (overlayTexture == null) {
                return;
            }
            if (replaceVanillaPlayer) {
                event.setCanceled(true);
            }
            renderWith(renderer(false, overlayTexture), event, player);
        }

        private static com.kleiders.kleidersplayerrenderer.KleidersSkinRenderer renderer(
                boolean slim,
                ResourceLocation texture) {
            EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
            // The dispatcher rebuilds its player renderer map on every resource reload, which
            // also invalidates the models baked into the cached renderers.
            Object generation = dispatcher.getSkinMap();
            if (generation != rendererGeneration) {
                RENDERERS.clear();
                rendererGeneration = generation;
            }
            return RENDERERS.computeIfAbsent(new RendererKey(slim, texture), key -> create(dispatcher, key));
        }

        private static com.kleiders.kleidersplayerrenderer.KleidersSkinRenderer create(
                EntityRenderDispatcher dispatcher,
                RendererKey key) {
            Minecraft minecraft = Minecraft.getInstance();
            EntityRendererProvider.Context context = new EntityRendererProvider.Context(
                    dispatcher,
                    minecraft.getItemRenderer(),
                    minecraft.getBlockRenderer(),
                    dispatcher.getItemInHandRenderer(),
                    minecraft.getResourceManager(),
                    minecraft.getEntityModels(),
                    minecraft.font);
            com.kleiders.kleidersplayerrenderer.KleidersSkinRenderer renderer =
                    new com.kleiders.kleidersplayerrenderer.KleidersSkinRenderer(context, key.slim(), key.texture());
            if (key.texture().equals(EMPTY_TEXTURE)) {
                renderer.clearLayers();
            }
            return renderer;
        }

        private static void renderWith(
                com.kleiders.kleidersplayerrenderer.KleidersSkinRenderer renderer,
                RenderLivingEvent.Pre event,
                AbstractClientPlayer player) {
            renderer.render(
                    player,
                    player.getYRot(),
                    event.getPartialTick(),
                    event.getPoseStack(),
                    event.getMultiBufferSource(),
                    event.getPackedLight());
        }
    }
}
