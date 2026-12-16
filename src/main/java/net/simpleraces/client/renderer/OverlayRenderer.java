package net.simpleraces.client.renderer;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.simpleraces.client.CyclopsClientHandler;
import net.simpleraces.client.SyncVars;
import net.simpleraces.client.settings.ClientVisualSettings;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.effect.ModEffects;
import net.simpleraces.network.SimpleracesModVariables;
import net.simpleraces.procedures.race.WarlockRaceMechanics;

import java.util.Objects;

@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = "simpleraces", value = Dist.CLIENT)
public class OverlayRenderer {
    private static final ResourceLocation SELENITE_BAR_TEXTURE = ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/screens/selenite_bar.png");
    private static final ResourceLocation CYCLOPS_FOCUS_TEXTURE = ResourceLocation.fromNamespaceAndPath("simpleraces", "textures/screens/cyclops_focus.png");
    private static final ResourceLocation POWDER_SNOW_OUTLINE_TEXTURE = ResourceLocation.withDefaultNamespace("textures/misc/powder_snow_outline.png");
    private static final Component WARLOCK_HARVEST_READY = Component.translatable("message.simpleraces.warlock.harvest_ready");
    private static final AnimatedScreenEffect ELF_NATURE_EFFECT = new AnimatedScreenEffect("elf", "f_", 13, 23, 12);
    private static final AnimatedScreenEffect ORC_SLEEP_EFFECT = new AnimatedScreenEffect("orc", "z_", 15, 25, 8);
    private static final AnimatedScreenEffect WEREWOLF_BEAST_EFFECT = new AnimatedScreenEffect("werewolf_beast", "v_", 10, 23, 11);
    private static final AnimatedScreenEffect GARGOYLE_PARRY_EFFECT = new AnimatedScreenEffect("gargoyle_parry", "p_", 8, 23, 7);
    private static final AnimatedScreenEffect GARGOYLE_PETRIFICATION_EFFECT = new AnimatedScreenEffect("gargoyle_petrification", "g_", 11, 25, 10);
    private static final AnimatedScreenEffect DWARF_UNDERGROUND_EFFECT = new AnimatedScreenEffect("dwarf_underground", "d_", 11, 25, 10);
    private static final AnimatedScreenEffect DRAGON_OVERHEAT_EFFECT = new AnimatedScreenEffect("dragon_overheat", "f_", 4, 23, 4);
    private static final AnimatedScreenEffect WARLOCK_SOULS_EFFECT = new AnimatedScreenEffect("warlock_runes", "frame_", 24, 71, 24, 2);

    // Optimized: Cache rendering state to skip unnecessary checks
    private static boolean lastAmbientEffectsEnabled = true;
    private static int lastRenderTick = -1;

    @SubscribeEvent
    public static void onRenderBackgroundEffects(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui) {
            stopAndReleaseAllAnimatedEffects();
            return;
        }

        // Optimized: Cache ambient effects setting to avoid frequent checks
        boolean ambientEnabled = ClientVisualSettings.isAmbientRaceEffectsEnabled();
        if (!ambientEnabled) {
            if (lastAmbientEffectsEnabled) {
                stopAndReleaseAllAnimatedEffects();
                lastAmbientEffectsEnabled = false;
            }
            return;
        }
        lastAmbientEffectsEnabled = ambientEnabled;

        GuiGraphics gui = event.getGuiGraphics();
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        // Draw every frame: the animations advance by tick deltas, so extra frames within a tick only repeat the
        // current frame. Returning early on repeated ticks left the borders blank on most frames (strobing).
        int currentTick = player.tickCount;

        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);

        renderAnimatedEffect(gui, width, height, currentTick, ELF_NATURE_EFFECT, SyncVars.elfNatureEffectActive);
        renderAnimatedEffect(gui, width, height, currentTick, ORC_SLEEP_EFFECT, SyncVars.orcSleepEffectActive);
        renderAnimatedEffect(gui, width, height, currentTick, DWARF_UNDERGROUND_EFFECT,
                vars.dwarf && player.hasEffect(ModEffects.UNDERGROUND));
        renderAnimatedEffect(gui, width, height, currentTick, DRAGON_OVERHEAT_EFFECT,
                vars.dragon && SyncVars.overheated);
        renderAnimatedEffect(gui, width, height, currentTick, WEREWOLF_BEAST_EFFECT,
                vars.werewolf && SyncVars.werewolf);
        renderAnimatedEffect(gui, width, height, currentTick, GARGOYLE_PETRIFICATION_EFFECT,
                vars.gargoyle && SyncVars.gargoylePetrification > 0);
        renderAnimatedEffect(gui, width, height, currentTick, GARGOYLE_PARRY_EFFECT,
                vars.gargoyle && SyncVars.gargoyleStance == 4);
        renderAnimatedEffect(gui, width, height, currentTick, WARLOCK_SOULS_EFFECT,
                vars.warlock && vars.warlockSouls >= WarlockRaceMechanics.MAX_SOULS);
        renderDragonWaterExposure(gui, width, height, vars.dragon);
    }

	@SubscribeEvent
	public static void onRenderOverlay(RenderGuiLayerEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.options.hideGui) return;
        ResourceLocation overlayId = event.getName();
        if (!("minecraft".equals(overlayId.getNamespace()) && "hotbar".equals(overlayId.getPath()))) {
            return;
        }
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        GuiGraphics gui = event.getGuiGraphics();
        int x = (gui.guiWidth() - 99) / 2;
        int y = gui.guiHeight() - 84;
        if (vars.dragon) {
            RaceMeters.dragon(gui, x, y);
        } else if (vars.fairy) {
            RaceMeters.fairy(gui, x, y);
        } else if (vars.elf) {
            RaceMeters.elf(gui, x, y, vars.spiritCooldowns);
        } else if (vars.gargoyle) {
            RaceMeters.gargoyle(gui);
        } else if (vars.warlock) {
            int souls = Math.clamp(vars.warlockSouls, 0, WarlockRaceMechanics.MAX_SOULS);
            boolean harvest = souls == WarlockRaceMechanics.MAX_SOULS;
            long deadline = harvest ? vars.warlockHarvestDeadline : vars.warlockSoulExpiresAt;
            RaceMeters.warlock(gui, x, y, souls, deadline - player.level().getGameTime());
            if (harvest) {
                gui.drawCenteredString(mc.font, WARLOCK_HARVEST_READY, x + 49, y - 14, 0xFFFFD582);
            }
        } else if (vars.selenite) {
            renderSeleniteStarHud(gui, player);
        } else if (vars.cyclops) {
            renderCyclopsFocusReticle(gui, mc, player);
        }
    }

    private static void renderSeleniteStarHud(GuiGraphics gui, LocalPlayer player) {
        // Same frame and baseline as the dragon heat and elf spirit bars.
        int x = (gui.guiWidth() - 99) / 2;
        int y = gui.guiHeight() - 84;
        RaceMeters.scrolls(gui, RaceMeters.Trim.SELENITE, x, y, 99);
        gui.blit(SELENITE_BAR_TEXTURE, x, y, 0, 0, 99, 19, 128, 64);

        int active = SyncVars.seleniteActiveStars;
        // The fourth-star mutation can exceed the configured number of slots by one.
        int slots = Math.clamp(Math.max(SimpleRPGRacesConfiguration.SELENITE_MAX_STARS.get(), active), 1, 9);
        int step = Math.min(19, 72 / Math.max(1, slots - 1));
        int first = x + 45 - step * (slots - 1) / 2;
        boolean near = SyncVars.seleniteNearStar;
        for (int i = 0; i < slots; i++) {
            int u = i >= active ? 0 : near ? 20 : 10;
            gui.blit(SELENITE_BAR_TEXTURE, first + i * step, y + 2, u, 32, 9, 9, 128, 64);
        }

        int fill = Math.round(87 * SyncVars.seleniteProgress(player.tickCount));
        if (fill > 0) {
            gui.blit(SELENITE_BAR_TEXTURE, x + 6, y + 13, 0, near ? 25 : 20, fill, 4, 128, 64);
        }
        if (fill > 2 && fill < 86) {
            gui.blit(SELENITE_BAR_TEXTURE, x + 3 + fill, y + 12, near ? 38 : 32, 32, 5, 5, 128, 64);
        }
    }

    private static void renderCyclopsFocusReticle(GuiGraphics gui, Minecraft mc, LocalPlayer player) {
        boolean focused = SyncVars.cyclopsFocused;
        if (!focused && SyncVars.cyclopsFocusTicks == 0 && !CyclopsClientHandler.isAimingCrossbow()) return;

        float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        float progress = SyncVars.cyclopsProgress(player.tickCount, partial);
        boolean locked = focused && SyncVars.cyclopsLockedTargetId >= 0;
        // Each row is a complete eye. The two halves meet only when the server confirms focus.
        int x = gui.guiWidth() / 2 - 30;
        int y = gui.guiHeight() / 2 - 19;
        RaceMeters.scrolls(gui, RaceMeters.Trim.CYCLOPS, x, y + 11, 61);
        if (focused) {
            gui.blit(CYCLOPS_FOCUS_TEXTURE, x, y, 0, locked ? 84 : 42, 61, 39, 64, 128);
            if (locked) {
                int inset = (int) Math.round(Math.sin((player.tickCount + partial) * 0.28F));
                gui.blit(CYCLOPS_FOCUS_TEXTURE, x + 10 + inset, y + 17, 0, 123, 5, 5, 64, 128);
                gui.blit(CYCLOPS_FOCUS_TEXTURE, x + 46 - inset, y + 17, 6, 123, 5, 5, 64, 128);
            }
            return;
        }
        gui.blit(CYCLOPS_FOCUS_TEXTURE, x, y, 0, 0, 61, 39, 64, 128);
        int fill = Math.round(progress * 30);
        if (fill > 0) {
            gui.blit(CYCLOPS_FOCUS_TEXTURE, x, y, 0, 42, fill, 39, 64, 128);
            gui.blit(CYCLOPS_FOCUS_TEXTURE, x + 61 - fill, y, 61 - fill, 42, fill, 39, 64, 128);
        }
    }

    private static void renderAnimatedEffect(GuiGraphics gui, int width, int height, int currentTick, AnimatedScreenEffect effect, boolean active) {
        effect.update(active, currentTick);
        ResourceLocation frameTexture = effect.getCurrentFrameTexture();
        if (frameTexture == null) {
            return;
        }

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        gui.blit(frameTexture, 0, 0, 0, 0, width, height, width, height);
        RenderSystem.disableBlend();
    }

    private static void renderDragonWaterExposure(GuiGraphics gui, int width, int height, boolean isDragon) {
        if (!isDragon || SyncVars.dragonWaterExposureTicks <= 0) {
            return;
        }

        float exposure = Math.max(0.0F, Math.min(1.0F,
                SyncVars.dragonWaterExposureTicks / (float) SyncVars.maxDragonWaterExposureTicks));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, exposure);
        gui.blit(POWDER_SNOW_OUTLINE_TEXTURE, 0, 0, 0, 0, width, height, width, height);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    private static void stopAndReleaseAllAnimatedEffects() {
        ELF_NATURE_EFFECT.stopAndRelease();
        ORC_SLEEP_EFFECT.stopAndRelease();
        WEREWOLF_BEAST_EFFECT.stopAndRelease();
        GARGOYLE_PARRY_EFFECT.stopAndRelease();
        GARGOYLE_PETRIFICATION_EFFECT.stopAndRelease();
        DWARF_UNDERGROUND_EFFECT.stopAndRelease();
        DRAGON_OVERHEAT_EFFECT.stopAndRelease();
        WARLOCK_SOULS_EFFECT.stopAndRelease();
    }

    private enum EffectPhase {
        NONE,
        IN,
        LOOP,
        OUT
    }

    private static final class AnimatedScreenEffect {
        private static final int DEFAULT_TICKS_PER_FRAME = 5;

        private final int inFrameCount;
        private final int loopFrameCount;
        private final int outFrameCount;
        private final int ticksPerFrame;
        private final ResourceLocation[] frames;
        private EffectPhase phase = EffectPhase.NONE;
        private int phaseTick = 0;
        private int lastTick = Integer.MIN_VALUE;
        private ResourceLocation retainedFrameTexture;

        private AnimatedScreenEffect(String raceFolder, String framePrefix, int inFrameCount, int loopFrameCount, int outFrameCount) {
            this(raceFolder, framePrefix, inFrameCount, loopFrameCount, outFrameCount, DEFAULT_TICKS_PER_FRAME);
        }

        private AnimatedScreenEffect(String raceFolder, String framePrefix, int inFrameCount, int loopFrameCount,
                                     int outFrameCount, int ticksPerFrame) {
            this.inFrameCount = inFrameCount;
            this.loopFrameCount = loopFrameCount;
            this.outFrameCount = outFrameCount;
            this.ticksPerFrame = Math.max(1, ticksPerFrame);
            int totalFrames = Math.max(0, inFrameCount) + Math.max(0, loopFrameCount) + Math.max(0, outFrameCount);
            this.frames = new ResourceLocation[totalFrames];
            for (int i = 0; i < totalFrames; i++) {
                String folder = i < inFrameCount ? "in" : (i < inFrameCount + loopFrameCount ? "loop" : "out");
                this.frames[i] = ResourceLocation.fromNamespaceAndPath("simpleraces",
                        "textures/effects/" + raceFolder + "/" + folder + "/"
                                + framePrefix + String.format("%05d", i + 1) + ".png");
            }
        }

        private void update(boolean active, int currentTick) {
            if (lastTick == Integer.MIN_VALUE) {
                lastTick = currentTick;
            }

            int deltaTicks = Math.max(0, currentTick - lastTick);
            lastTick = currentTick;

            if (active) {
                if (phase == EffectPhase.NONE || phase == EffectPhase.OUT) {
                    phase = EffectPhase.IN;
                    phaseTick = 0;
                }
            } else if (phase == EffectPhase.IN || phase == EffectPhase.LOOP) {
                phase = EffectPhase.OUT;
                phaseTick = 0;
            }

            if (phase == EffectPhase.NONE) {
                return;
            }

            phaseTick += deltaTicks;
            while (true) {
                int maxTicks = getPhaseFrameCount() * ticksPerFrame;
                if (maxTicks <= 0 || phaseTick < maxTicks) {
                    return;
                }

                if (phase == EffectPhase.IN) {
                    if (active) {
                        phase = EffectPhase.LOOP;
                        phaseTick = 0;
                    } else {
                        phase = EffectPhase.OUT;
                        phaseTick = 0;
                    }
                } else if (phase == EffectPhase.LOOP) {
                    phaseTick %= maxTicks;
                    return;
                } else if (phase == EffectPhase.OUT) {
                    phase = EffectPhase.NONE;
                    phaseTick = 0;
                    return;
                } else {
                    return;
                }
            }
        }

        private ResourceLocation getCurrentFrameTexture() {
            if (phase == EffectPhase.NONE) {
                releaseRetainedFrame();
                return null;
            }

            int frameIndex = Math.min(getPhaseFrameCount() - 1, Math.max(0, phaseTick / ticksPerFrame));
            int absoluteFrameNumber;
            if (phase == EffectPhase.IN) {
                absoluteFrameNumber = frameIndex + 1;
            } else if (phase == EffectPhase.LOOP) {
                absoluteFrameNumber = inFrameCount + frameIndex + 1;
            } else {
                absoluteFrameNumber = inFrameCount + loopFrameCount + frameIndex + 1;
            }

            int arrayIndex = absoluteFrameNumber - 1;
            if (arrayIndex < 0 || arrayIndex >= frames.length) {
                return null;
            }
            ResourceLocation currentFrame = frames[arrayIndex];
            if (!Objects.equals(retainedFrameTexture, currentFrame)) {
                // The previous frame was submitted during an earlier GUI render. Releasing it
                // here keeps only the currently displayed full-screen texture resident instead
                // of retaining every frame ever visited by the animation.
                releaseRetainedFrame();
                retainedFrameTexture = currentFrame;
            }
            return currentFrame;
        }

        private void stopAndRelease() {
            phase = EffectPhase.NONE;
            phaseTick = 0;
            lastTick = Integer.MIN_VALUE;
            releaseRetainedFrame();
        }

        private void releaseRetainedFrame() {
            if (retainedFrameTexture == null) {
                return;
            }
            Minecraft.getInstance().getTextureManager().release(retainedFrameTexture);
            retainedFrameTexture = null;
        }

        private int getPhaseFrameCount() {
            return switch (phase) {
                case IN -> inFrameCount;
                case LOOP -> loopFrameCount;
                case OUT -> outFrameCount;
                default -> 0;
            };
        }
    }
}





