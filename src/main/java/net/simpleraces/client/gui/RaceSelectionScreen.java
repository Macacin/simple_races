package net.simpleraces.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.client.RaceSelectionPreloader;
import net.simpleraces.client.gui.preview.PonderController;
import net.simpleraces.init.SimpleracesModEntities;
import net.simpleraces.init.SimpleracesModKeyMappings;
import net.simpleraces.network.CloseRaceSelectionMessage;
import net.simpleraces.network.ModMessages;
import net.simpleraces.network.SelectRacePayload;
import net.simpleraces.network.SetRaceSkinPreferenceMessage;
import net.simpleraces.network.SimpleracesModVariables;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Authentic Gothic pixel-art race hub, cleaned race card + HD gameplay wing,
 * Create Ponder-style interactive HD breakdown modal (scrubbing timeline +
 * automatic stop-frames + step-by-step explanations), profile mode, confirmation
 * dialog, and unified Gothic pixel-art tooltips throughout.
 */
public final class RaceSelectionScreen extends Screen {
    private static final ResourceLocation RACE_ICONS = tex("textures/screens/race_icons.png");
    private static final ResourceLocation WIDGETS = tex("textures/screens/ui/widgets.png");
    private static final ResourceLocation DETAIL_PLAQUE = tex("textures/screens/ui/detail_plaque.png");
    private static final ResourceLocation PONDER_FRAME = tex("textures/screens/ui/ponder_frame.png");
    private static final ResourceLocation DETAIL_CONTROLS = tex("textures/screens/ui/detail_controls.png");
    private static final ResourceLocation ARCHIVE_RU = tex("textures/screens/ui/grid_archive_ru.png");
    private static final ResourceLocation ARCHIVE_ENG = tex("textures/screens/ui/grid_archive_eng.png");
    private static final ResourceLocation GRID_FRAME_RU = tex("textures/screens/ui/grid_frame_ru.png");
    private static final ResourceLocation GRID_FRAME_ENG = tex("textures/screens/ui/grid_frame_eng.png");
    private static final ResourceLocation DETAIL_WING_RU = tex("textures/screens/ui/detail_wing_ru.png");
    private static final ResourceLocation DETAIL_WING_ENG = tex("textures/screens/ui/detail_wing_eng.png");
    private static final ResourceLocation CONFIRM_MODAL_RU = tex("textures/screens/ui/confirm_modal_ru.png");
    private static final ResourceLocation CONFIRM_MODAL_ENG = tex("textures/screens/ui/confirm_modal_eng.png");

    // Exact pixel-art texture dimensions
    private static final int HUB_W = 416;
    private static final int HUB_H = 182;

    private static final int CARD_W = 176;
    private static final int CARD_H = 152;
    private static final int WING_W = 196;
    private static final int DETAIL_W = CARD_W + WING_W; // 372
    private static final int PLAQUE_H = 60;              // Sleek! No wasted bottom row!
    private static final int ACCEPT_W = 176;             // Heroic bottom Accept button centered below the full interface
    private static final int ACCEPT_H = 22;
    private static final int ACCEPT_GAP = 4;

    private static final int ARROW_W = 22;
    private static final int ARROW_H = 36;
    private static final int ARROW_GAP = 6;

    private static final int MODAL_W = 306;
    private static final int MODAL_H = 210;

    // Create Ponder-style breakdown modal: adaptive 16:9 viewport strictly inside the warlock.png inner stone cavity
    private static final int PONDER_PAD_X = 23;          // 17px sculpted wall + 3px stone gap + 3px bezel = zero overlap
    private static final int PONDER_PAD_X_NARROW = 20;   // Keeps 17px warlock.png sculpted side walls intact
    private static final int PONDER_TOP = 49;            // 22px stacked header + 22px ornate top molding + 2px stone + 3px bezel
    private static final int PONDER_BOTTOM = 62;         // 3px bezel + 3px gap + timeline + 14px buttons + 5px stone + 22px bottom rim
    private static final int PONDER_TOP_SLIM = 44;       // compact screens (e.g. 427x240): 19px header + 22px molding + 3px bezel
    private static final int PONDER_BOTTOM_SLIM = 55;    // keeps 2px clean stone gap above bottom ornate border
    private static final int PONDER_MIN_VP_W = 320;
    private static final int PONDER_MIN_VP_H = 180;
    private static final float PONDER_MAX_W_FRACTION = 0.76F;
    private static final float PONDER_MAX_H_FRACTION = 0.70F;
    private static final long PREVIEW_TOOLTIP_DELAY_MS = 900L;

    // Palette matched pixel-for-pixel to original warlock.png
    private static final int COL_GOLD = 0xFFE9C992;
    private static final int COL_GOLD_LO = 0xFFB27D4D;
    private static final int COL_TEXT = 0xFFE2DEEE;
    private static final int COL_LAV = 0xFFCDC9E4;
    private static final int COL_MUTED = 0xFFB1AACA;
    private static final int COL_EMER = 0xFF7AD4A4;
    private static final int COL_CRIM = 0xFFE0767E;
    private static final int COL_PURP = 0xFFC4A6FF;
    private static final int COL_PURP_LO = 0xFF7755B4;
    private static final int COL_STAT_EMPTY = 0xFF55506E;
    private static final int COL_STAT_EMPTY_LO = 0xFF39354C;
    private static final int COL_DARK = 0xFF1C1C2C;

    private static UUID lastOpenedSessionId;

    private enum ViewMode {
        GRID,
        DETAIL
    }

    private final UUID sessionId;
    private final boolean readOnly;
    private final ResourceLocation playerCurrentRace;
    private final List<ResourceLocation> races;

    private ViewMode viewMode;
    private int selectedIndex;
    private int pinnedAbilityIndex = 0;
    private boolean keepRaceSkin;
    private boolean confirmModalOpen;
    private boolean waitingServer;
    private boolean finished;

    // Create Ponder-style breakdown state (playback state lives in RaceSkillPreviewRenderer.ponder())
    private boolean ponderOpen;
    private boolean ponderScrubbing;
    private int ponderMarkerPress = -1;      // stop marker pressed on the timeline (click = jump, drag = scrub)
    private double ponderMarkerPressX;
    private long previewHoverSinceMs = -1L;

    private LivingEntity previewEntity;

    private RaceSelectionScreen(UUID sessionId, boolean readOnly, ResourceLocation initialRace,
                                List<ResourceLocation> races) {
        super(Component.translatable("screen.simpleraces.race_selection"));
        this.sessionId = sessionId;
        this.readOnly = readOnly;
        this.playerCurrentRace = initialRace;
        this.races = RaceCatalog.RACE_ORDER.stream()
                .flatMap(path -> races.stream().filter(id -> id.getPath().equals(path)).limit(1))
                .toList();
        int initialIndex = initialRace == null ? -1 : this.races.indexOf(initialRace);
        this.selectedIndex = Math.max(initialIndex, 0);
        this.viewMode = readOnly ? ViewMode.DETAIL : ViewMode.GRID;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            this.keepRaceSkin = SimpleracesModVariables.getPlayerVariables(mc.player).keepRaceSkin;
        }
    }

    public static RaceSelectionScreen create(UUID sessionId, boolean mandatory, List<ResourceLocation> races) {
        return create(sessionId, mandatory, false, null, races);
    }

    public static RaceSelectionScreen create(UUID sessionId, boolean mandatory, boolean readOnly,
                                             ResourceLocation initialRace, List<ResourceLocation> races) {
        Minecraft minecraft = Minecraft.getInstance();
        if (sessionId.equals(lastOpenedSessionId)) {
            SimpleracesMod.LOGGER.debug("Suppressed duplicate race selection screen on client: sessionId={}", sessionId);
            return null;
        }
        if (minecraft.screen instanceof RaceSelectionScreen) {
            SimpleracesMod.LOGGER.debug("Suppressed duplicate race selection screen on client: another selection is already open");
            return null;
        }
        if (races.isEmpty()) return null;
        lastOpenedSessionId = sessionId;
        return new RaceSelectionScreen(sessionId, readOnly, initialRace, races);
    }

    @Override
    protected void init() {
        String initialUiName = races.isEmpty() ? null : RaceCatalog.get(currentRace().getPath()).uiName();
        RaceSelectionPreloader.beginScreenPreload(localeFolder(), initialUiName);
        if (previewEntity == null && !races.isEmpty()) {
            rebuildPreviewEntity();
        }
    }

    private void selectRace(int index) {
        if (index < 0 || index >= races.size()) return;
        boolean changed = index != selectedIndex;
        selectedIndex = index;
        if (changed) {
            pinnedAbilityIndex = 0;
            rebuildPreviewEntity();
        } else if (previewEntity == null) {
            rebuildPreviewEntity();
        }
    }

    private void rebuildPreviewEntity() {
        clearPreview();
        if (minecraft == null || minecraft.level == null || races.isEmpty()) return;
        RaceCatalog.RaceEntry entry = RaceCatalog.get(currentRace().getPath());
        var type = SimpleracesModEntities.getByName(entry.uiName());
        if (type == null) return;
        var created = type.create(minecraft.level);
        if (created instanceof LivingEntity living) {
            previewEntity = living;
            living.setNoGravity(true);
            living.setInvulnerable(true);
            living.setYRot(180.0F);
            living.yHeadRot = 180.0F;
            living.yBodyRot = 180.0F;
            if (living instanceof Mob mob) mob.setNoAi(true);
        }
    }

    private void toggleSkinPreference() {
        keepRaceSkin = !keepRaceSkin;
        playClick();
        if (minecraft != null && minecraft.player != null) {
            SimpleracesModVariables.getPlayerVariables(minecraft.player).keepRaceSkin = keepRaceSkin;
            ModMessages.INSTANCE.sendToServer(new SetRaceSkinPreferenceMessage(keepRaceSkin));
        }
    }

    private void openPonderModal() {
        ponderOpen = true;
        ponderScrubbing = false;
        ponderMarkerPress = -1;
        RaceSkillPreviewRenderer.closePonder(); // always start the breakdown from the beginning
        RaceSkillPreviewRenderer.ensurePonder(pinnedAbility().previewId());
        playClick();
    }

    /** Closes the ponder modal and releases its video player (decoder tasks, textures). */
    private void closePonderModal(boolean click) {
        ponderOpen = false;
        ponderScrubbing = false;
        ponderMarkerPress = -1;
        RaceSkillPreviewRenderer.closePonder();
        if (click) playClick();
    }

    private void switchPonderAbility(int index) {
        pinnedAbilityIndex = index;
        ponderScrubbing = false;
        ponderMarkerPress = -1;
        RaceSkillPreviewRenderer.ensurePonder(pinnedAbility().previewId());
        playClick();
    }

    /** The ponder state machine once its clip is ready to play, else null. */
    private static PonderController readyPonder() {
        PonderController controller = RaceSkillPreviewRenderer.ponder();
        return controller != null && controller.player().isReady() ? controller : null;
    }

    private void restartPonder() {
        PonderController controller = readyPonder();
        if (controller != null) controller.restart(Util.getMillis());
        playClick();
    }

    private void jumpPonderStop(int delta) {
        PonderController controller = readyPonder();
        if (controller != null) {
            if (delta > 0) controller.next(Util.getMillis());
            else controller.previous(Util.getMillis());
        }
        playClick();
    }

    private void togglePonderPause() {
        PonderController controller = readyPonder();
        if (controller != null) controller.togglePause(Util.getMillis());
        playClick();
    }

    private RaceCatalog.AbilityEntry pinnedAbility() {
        List<RaceCatalog.AbilityEntry> abilities = RaceCatalog.get(currentRace().getPath()).abilities();
        return abilities.get(Math.max(0, Math.min(pinnedAbilityIndex, abilities.size() - 1)));
    }

    private void openConfirmModal() {
        if (readOnly || finished || waitingServer) return;
        if (ponderOpen) closePonderModal(false);
        confirmModalOpen = true;
        playClick();
    }

    private void submitSelection() {
        if (readOnly || finished || waitingServer) return;
        waitingServer = true;
        playClick();
        if (minecraft != null && minecraft.player != null) {
            SimpleracesModVariables.getPlayerVariables(minecraft.player).keepRaceSkin = keepRaceSkin;
        }
        ModMessages.INSTANCE.sendToServer(new SetRaceSkinPreferenceMessage(keepRaceSkin));
        ModMessages.INSTANCE.sendToServer(new SelectRacePayload(currentRace(), sessionId));
    }

    private void selectRandomRace() {
        if (readOnly || finished || waitingServer || races.isEmpty()) return;
        selectRace(ThreadLocalRandom.current().nextInt(races.size()));
        viewMode = ViewMode.DETAIL;
        confirmModalOpen = true;
        playClick();
    }

    public void handleResult(UUID resultSessionId, boolean accepted) {
        if (!sessionId.equals(resultSessionId)) return;
        if (accepted) {
            finished = true;
            if (minecraft != null) minecraft.setScreen(null);
        } else {
            waitingServer = false;
            confirmModalOpen = false;
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // Rendered manually in render() so vanilla blur never washes out crisp pixel art.
    }

    // The original 416px sheet and the two page arrows must fit at large GUI scales.
    // Modal windows already size themselves to the viewport and retain native coordinates.
    private float contentScale() {
        int contentWidth = viewMode == ViewMode.GRID ? HUB_W : DETAIL_W + 2 * (ARROW_W + ARROW_GAP);
        if (width >= contentWidth - 1) return 1.0F;
        return (width - 2.0F) / contentWidth;
    }

    private static int contentCoord(double position, int size, float scale) {
        return (int) Math.floor((position - size * 0.5) / scale + size * 0.5);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        RaceSelectionPreloader.stepScreenPreload(3);
        renderTransparentBackground(g);

        boolean modalActive = confirmModalOpen || ponderOpen;
        float scale = contentScale();
        int effMouseX = modalActive ? -1000 : contentCoord(mouseX, width, scale);
        int effMouseY = modalActive ? -1000 : contentCoord(mouseY, height, scale);
        g.pose().pushPose();
        if (scale < 1.0F) {
            g.pose().translate(width * (1 - scale) / 2, height * (1 - scale) / 2, 0);
            g.pose().scale(scale, scale, 1);
        }

        if (viewMode == ViewMode.GRID) {
            renderHubView(g, effMouseX, effMouseY);
        } else {
            renderDetailView(g, effMouseX, effMouseY);
        }
        g.pose().popPose();

        if (ponderOpen) {
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 400.0F);
            renderPonderModal(g, mouseX, mouseY);
            g.flush();
            g.pose().popPose();
        } else if (confirmModalOpen) {
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 400.0F);
            renderConfirmModal(g, mouseX, mouseY);
            g.flush();
            g.pose().popPose();
        }
    }

    // =========================================================================
    // 1. CLEAN PIXEL-ART RACE HUB ("ВСЕ РАСЫ", 416 x 182)
    // =========================================================================
    private void renderHubView(GuiGraphics g, int mouseX, int mouseY) {
        int gx = hubOriginX();
        int gy = hubOriginY();
        String loc = localeFolder();

        ResourceLocation frameTex = gridFrameTexture(loc);
        blitFull(g, frameTex, gx, gy, HUB_W, HUB_H);
        RaceUi.skyline(g, gx + HUB_W / 2, gy + 26, false);
        RaceLettering.gridScrolls(g, gx, gy, HUB_W);
        RaceLettering.heading(g, font, Component.translatable(readOnly ? "gui.simpleraces.grid.title_browse"
                : "gui.simpleraces.grid.title"), gx + HUB_W / 2, gy + 8, readOnly ? 210 : 300);

        boolean hubCloseHov = false;
        if (readOnly) {
            if (playerCurrentRace != null) {
                int[] mb = hubMyRaceRect();
                boolean hov = isInside(mb, mouseX, mouseY);
                blitWidget(g, 130, hov ? 14 : 0, mb[0], mb[1], 58, 12);
                g.drawCenteredString(font, Component.translatable("gui.simpleraces.btn.my_race"),
                        mb[0] + 29, mb[1] + 2, hov ? COL_GOLD : COL_TEXT);
            }
            int[] cb = hubCloseBtnRect();
            hubCloseHov = isInside(cb, mouseX, mouseY);
            blitWidget(g, hubCloseHov ? 166 : 150, 104, cb[0], cb[1], 14, 12);
        }

        int startX = gx + 17;
        int startY = gy + 46;
        int hoveredIdx = -1;

        for (int i = 0; i < races.size(); i++) {
            int col = i % 4;
            int row = i / 4;
            int cx = startX + col * 96;
            int cy = startY + row * 29;

            RaceCatalog.RaceEntry entry = RaceCatalog.get(races.get(i).getPath());
            boolean hovered = mouseX >= cx && mouseX < cx + 94 && mouseY >= cy && mouseY < cy + 26;
            boolean isCurrent = readOnly && playerCurrentRace != null && playerCurrentRace.equals(races.get(i));
            if (hovered) hoveredIdx = i;

            int tileV = hovered ? 28 : (isCurrent ? 56 : 0);
            blitWidget(g, 0, tileV, cx, cy, 94, 26);

            RaceUi.tileMotif(g, entry.iconIndex(), cx + 60, cy + 14, hovered, isCurrent);
            blitRaceIcon(g, entry.iconIndex(), cx + 4, cy + 6);

            int tx = cx + 20;
            String name = Component.translatable(entry.nameKey()).getString();
            RaceLettering.draw(g, font, RaceLettering.label(name), tx, cy + 5, 71,
                    hovered ? COL_GOLD : COL_TEXT);

            drawMiniDifficultyBar(g, tx, cy + 16, entry.difficulty());

            if (isCurrent) {
                blitWidget(g, 190, 52, cx + 59, cy + 14, 7, 7);
            }
        }

        if (hoveredIdx >= 0) {
            RaceCatalog.RaceEntry h = RaceCatalog.get(races.get(hoveredIdx).getPath());
            renderPixelHubTooltip(g, h, mouseX, mouseY);
        } else if (hubCloseHov) {
            renderPixelTooltip(g, List.of(Component.translatable("gui.simpleraces.btn.close_hint")), mouseX, mouseY);
        }
    }

    // =========================================================================
    // 2. DETAIL & PROFILE VIEW (176x152 + Wing 196x152 + Sleek Plaque 372x60)
    // =========================================================================
    private void renderDetailView(GuiGraphics g, int mouseX, int mouseY) {
        int dx = detailOriginX();
        int dy = detailOriginY();
        String loc = localeFolder();
        RaceCatalog.RaceEntry entry = RaceCatalog.get(currentRace().getPath());
        boolean isOwnRace = readOnly && playerCurrentRace != null && playerCurrentRace.equals(currentRace());

        int[] leftArrow = detailLeftArrowRect();
        int[] rightArrow = detailRightArrowRect();
        boolean leftHov = isInside(leftArrow, mouseX, mouseY);
        boolean rightHov = isInside(rightArrow, mouseX, mouseY);
        RaceLettering.trim(g, leftArrow[0], leftArrow[1], leftHov ? 164 : 140, 48, ARROW_W, ARROW_H);
        RaceLettering.trim(g, rightArrow[0], rightArrow[1], rightHov ? 212 : 188, 48, ARROW_W, ARROW_H);

        RaceUi.portraitFrame(g, dx, dy);
        RaceUi.portraitScene(g, entry.iconIndex(), dx, dy);
        RaceLettering.heading(g, font, Component.translatable(readOnly ? "gui.simpleraces.detail.profile"
                : "screen.simpleraces.race_selection"), dx + CARD_W / 2, dy + 8, 122);
        RaceLettering.detailPanel(g, font, Component.translatable(entry.nameKey()), dx, dy, CARD_W, entry.accentColor());
        drawCompactCardStat(g, 184, entry.atkStat(), dx + 93, dy + 70);
        drawCompactCardStat(g, 196, entry.hpStat(), dx + 93, dy + 82);
        drawCompactCardStat(g, 208, entry.defStat(), dx + 93, dy + 94);
        blitRaceIcon(g, entry.iconIndex(), dx + 139, dy + 110);
        drawMiniDifficultyBar(g, dx + 33, dy + 50, entry.difficulty());

        int[] gridBtn = detailGridBtnRect();
        boolean gridHov = isInside(gridBtn, mouseX, mouseY);
        blitWidget(g, 98, gridHov ? 14 : 0, gridBtn[0], gridBtn[1], 14, 12);

        if (!readOnly) {
            int[] rndBtn = detailRandomBtnRect();
            boolean rndHov = isInside(rndBtn, mouseX, mouseY);
            blitWidget(g, 114, rndHov ? 14 : 0, rndBtn[0], rndBtn[1], 14, 12);
        }

        int[] skinRect = detailSkinToggleRect();
        boolean skinHov = isInside(skinRect, mouseX, mouseY);
        int skinV = skinHov ? (keepRaceSkin ? 42 : 28) : (keepRaceSkin ? 14 : 0);
        blitDetailControls(g, 184, skinV, skinRect[0], skinRect[1], 45, 13);
        int skinColor = skinHov ? COL_GOLD : keepRaceSkin ? 0xFFCEFFE2 : COL_TEXT;
        g.drawCenteredString(font, Component.translatable("gui.simpleraces.detail.skin"),
                skinRect[0] + 28, skinRect[1] + 3, skinColor);

        List<RaceCatalog.AbilityEntry> abilities = entry.abilities();
        int hoveredRune = -1;
        for (int i = 0; i < Math.min(3, abilities.size()); i++) {
            int[] r = detailRuneRect(i);
            boolean hov = isInside(r, mouseX, mouseY);
            if (hov) hoveredRune = i;
            boolean active = (i == pinnedAbilityIndex);
            int stateV = active ? 114 : (hov ? 100 : 86);
            blitWidget(g, i * 24, stateV, r[0], r[1], 22, 13);
        }

        int[] confirmBtn = detailConfirmRect();
        if (!readOnly && !confirmModalOpen) {
            boolean acceptHov = isInside(confirmBtn, mouseX, mouseY) && !waitingServer;
            RaceLettering.action(g, font, confirmBtn, false, acceptHov, waitingServer);
        }

        if (previewEntity != null) {
            int yOffset = switch (entry.id()) {
                case "dwarf" -> 8;
                case "orc" -> 9;
                case "fairy" -> 16;
                case "cyclops" -> -2;
                default -> 4;
            };
            int entScale = switch (entry.id()) {
                case "cyclops" -> 26;
                case "orc" -> 24;
                case "fairy" -> 30;
                default -> 28;
            };
            boolean freezeLook = confirmModalOpen || ponderOpen;
            double lookX = freezeLook ? (dx + 64.0) : mouseX;
            double lookY = freezeLook ? (dy + 76.0) : mouseY;
            // InventoryScreen clips in screen coordinates, outside the GUI pose transform.
            float scale = contentScale();
            float offsetX = width * (1 - scale) / 2;
            float offsetY = height * (1 - scale) / 2;
            g.pose().pushPose();
            g.pose().setIdentity();
            InventoryScreen.renderEntityInInventoryFollowsAngle(
                    g,
                    Math.round(offsetX + (dx + 24) * scale), Math.round(offsetY + (dy + 44 + yOffset) * scale),
                    Math.round(offsetX + (dx + 80) * scale), Math.round(offsetY + (dy + 132 + yOffset) * scale),
                    Math.round(entScale * scale), 0.0F,
                    (float) Math.atan((dx + 52.0 - lookX) / 40.0),
                    (float) Math.atan((dy + 68.0 - lookY) / 40.0),
                    previewEntity);
            g.pose().popPose();
        }

        // --- B. RIGHT WING: Seamless Pixel-Art Clean HD Gameplay Monitor (196 x 152) ---
        int wx = dx + CARD_W;
        ResourceLocation wingTex = detailWingTexture(loc);
        blitFull(g, wingTex, wx, dy, WING_W, CARD_H);
        RaceLettering.heading(g, font, Component.translatable("gui.simpleraces.detail.preview"),
                wx + WING_W / 2, dy + 8, 142);

        boolean closeBtnHov = false;
        if (readOnly) {
            int[] closeBtn = detailCloseBtnRect();
            closeBtnHov = isInside(closeBtn, mouseX, mouseY);
            blitWidget(g, closeBtnHov ? 166 : 150, 104, closeBtn[0], closeBtn[1], 14, 12);
        }

        int activeIdx = hoveredRune >= 0 ? hoveredRune : Math.min(pinnedAbilityIndex, abilities.size() - 1);
        RaceCatalog.AbilityEntry activeAb = abilities.get(Math.max(0, activeIdx));
        int catColor = switch (activeIdx) {
            case 0 -> COL_GOLD;
            case 1 -> COL_EMER;
            default -> COL_CRIM;
        };

        String category = switch (activeIdx) {
            case 0 -> "gui.simpleraces.cat.features";
            case 1 -> "gui.simpleraces.cat.pros";
            default -> "gui.simpleraces.cat.cons";
        };
        RaceLettering.detailPanel(g, font, Component.translatable(category), wx, dy, WING_W, catColor);

        int[] prevRect = detailPreviewRect();
        boolean prevHov = isInside(prevRect, mouseX, mouseY);
        long nowMs = Util.getMillis();
        if (!prevHov) {
            previewHoverSinceMs = -1L;
        } else if (previewHoverSinceMs < 0L) {
            previewHoverSinceMs = nowMs;
        }
        RaceSkillPreviewRenderer.renderCompact(g, font, activeAb.previewId(), prevRect[0], prevRect[1],
                prevRect[2], prevRect[3], prevHov, ponderOpen);

        blitWidget(g, 222, prevHov ? 236 : 220, prevRect[0] + prevRect[2] - 16, prevRect[1] + 2, 14, 12);

        int py = dy + CARD_H + 2;
        blitFull(g, DETAIL_PLAQUE, dx, py, DETAIL_W, PLAQUE_H);

        String glyph = switch (activeIdx) {
            case 0 -> "✦ ";
            case 1 -> "+ ";
            default -> "− ";
        };
        Component titleLine = Component.literal(glyph).append(RaceLettering.label(Component.translatable(activeAb.titleKey()).getString()));

        // Right header slot: in Profile mode on own race shows "★ Ваша раса", else "Shift — подробнее"
        Component rightHdr = (readOnly && isOwnRace)
                ? Component.translatable("gui.simpleraces.readonly.your_race")
                : Component.translatable("gui.simpleraces.detail.hint_shift");
        int rhColor = (readOnly && isOwnRace) ? COL_EMER : COL_MUTED;
        RaceLettering.draw(g, font, titleLine, dx + 18, py + 11, DETAIL_W - 36, catColor);
        if (font.width(titleLine) + font.width(rightHdr) + 44 <= DETAIL_W) {
            g.drawString(font, rightHdr, dx + DETAIL_W - 18 - font.width(rightHdr), py + 11, rhColor, false);
        }

        // Subtle stone hairline separating Ability Title from Description (+6px airy gap!)
        g.fill(dx + 18, py + 22, dx + DETAIL_W - 18, py + 23, 0xFF242334);
        g.fill(dx + 18, py + 22, dx + 74, py + 23, (catColor & 0x00FFFFFF) | 0x66000000);

        Component summary = Component.translatable(activeAb.summaryKey());
        List<FormattedCharSequence> wrapped = font.split(summary, DETAIL_W - 36);
        int linesToDraw = Math.min(3, wrapped.size());
        for (int l = 0; l < linesToDraw; l++) {
            g.drawString(font, wrapped.get(l), dx + 18, py + 25 + l * 10, COL_TEXT, false);
        }

        int[] plaqueDescRect = {dx + 14, py + 10, DETAIL_W - 28, 40};
        int[] diffRect = {dx + 30, dy + 49, 44, 7};
        if (hoveredRune >= 0) {
            String catKey = switch (hoveredRune) {
                case 0 -> "gui.simpleraces.cat.features";
                case 1 -> "gui.simpleraces.cat.pros";
                default -> "gui.simpleraces.cat.cons";
            };
            ChatFormatting catFmt = switch (hoveredRune) {
                case 0 -> ChatFormatting.GOLD;
                case 1 -> ChatFormatting.GREEN;
                default -> ChatFormatting.RED;
            };
            if (Screen.hasShiftDown()) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.translatable(catKey).withStyle(catFmt));
                tip.addAll(buildDetailedAbilityTooltip(abilities.get(hoveredRune)));
                renderPixelTooltip(g, tip, mouseX, mouseY);
            } else {
                renderPixelTooltip(g, List.of(
                        Component.translatable(catKey).withStyle(catFmt),
                        Component.translatable(abilities.get(hoveredRune).titleKey()).withStyle(ChatFormatting.WHITE),
                        Component.translatable("gui.simpleraces.tooltip.hold_shift").withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
            }
        } else if (prevHov) {
            // The monitor shows a subtle in-frame hint right away; the full tooltip only after lingering.
            if (previewHoverSinceMs >= 0L && nowMs - previewHoverSinceMs >= PREVIEW_TOOLTIP_DELAY_MS) {
                renderPixelTooltip(g, List.of(
                        Component.translatable("gui.simpleraces.ponder.open_title").withStyle(ChatFormatting.GOLD),
                        Component.translatable("gui.simpleraces.ponder.open_hint").withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
            }
        } else if (skinHov) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable(keepRaceSkin
                    ? "gui.simpleraces.skin_toggle.state_on"
                    : "gui.simpleraces.skin_toggle.state_off")
                    .withStyle(keepRaceSkin ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            lines.addAll(splitLines(Component.translatable("gui.simpleraces.skin_toggle.tooltip")));
            renderPixelTooltip(g, lines, mouseX, mouseY);
        } else if (closeBtnHov) {
            renderPixelTooltip(g, List.of(Component.translatable("gui.simpleraces.btn.close_hint")), mouseX, mouseY);
        } else if (isInside(plaqueDescRect, mouseX, mouseY) && Screen.hasShiftDown()) {
            renderPixelTooltip(g, buildDetailedAbilityTooltip(activeAb), mouseX, mouseY);
        } else if (leftHov) {
            renderPixelTooltip(g, List.of(Component.translatable("gui.simpleraces.nav.prev")), mouseX, mouseY);
        } else if (rightHov) {
            renderPixelTooltip(g, List.of(Component.translatable("gui.simpleraces.nav.next")), mouseX, mouseY);
        } else if (gridHov) {
            renderPixelTooltip(g, List.of(Component.translatable("gui.simpleraces.btn.all_races")), mouseX, mouseY);
        } else if (!readOnly && isInside(detailRandomBtnRect(), mouseX, mouseY)) {
            renderPixelTooltip(g, splitLines(Component.translatable("gui.simpleraces.random_select.tooltip")), mouseX, mouseY);
        } else if (isInside(diffRect, mouseX, mouseY)) {
            renderPixelTooltip(g, buildDifficultyTooltipLines(entry.uiName()), mouseX, mouseY);
        }
    }

    // =========================================================================
    // 3. CREATE PONDER-STYLE BREAKDOWN MODAL (adaptive 16:9 viewport, Z=+400)
    //    Real-time 30 fps video that freezes on every stop with a spotlight,
    //    focus ring and callout card; numbered timeline, transport controls,
    //    step chips and keyboard shortcuts.
    // =========================================================================
    private void renderPonderModal(GuiGraphics g, int mouseX, int mouseY) {
        // Dim backdrop
        g.fill(0, 0, width, height, 0xCC06050B);

        int px = ponderOriginX();
        int py = ponderOriginY();
        int pw = ponderWidth();
        int ph = ponderHeight();
        RaceCatalog.RaceEntry entry = RaceCatalog.get(currentRace().getPath());
        List<RaceCatalog.AbilityEntry> abilities = entry.abilities();
        int activeIdx = Math.min(pinnedAbilityIndex, abilities.size() - 1);
        RaceCatalog.AbilityEntry activeAb = abilities.get(Math.max(0, activeIdx));
        int catColor = switch (activeIdx) {
            case 0 -> COL_GOLD;
            case 1 -> COL_EMER;
            default -> COL_CRIM;
        };
        boolean slim = ponderSlimRows();
        drawPonderGothicFrame(g, px, py, pw, ph, slim);
        int hs = ponderHeaderShift();
        blitRaceIcon(g, entry.iconIndex(), px + 11, py + 6 - hs);
        Component raceName = RaceLettering.label(Component.translatable(entry.nameKey()).getString());
        String abTitle = stripParenthetical(Component.translatable(activeAb.titleKey()).getString());
        int titleStart = px + 28;
        int titleEnd = px + pw - 108;
        int sepX = titleStart + font.width(raceName) + 5;
        boolean showRaceName = sepX + 8 + font.width(abTitle) <= titleEnd;
        int titleX = showRaceName ? sepX + 8 : titleStart;
        if (showRaceName) {
            g.drawString(font, raceName, titleStart, py + 9 - hs, COL_TEXT);
            g.drawString(font, "·", sepX, py + 9 - hs, COL_MUTED, false);
        }
        int maxTitleW = titleEnd - titleX;
        boolean titleCut = font.width(abTitle) > maxTitleW;
        Component clipHeading = RaceLettering.label(abTitle);
        if (font.width(clipHeading) <= maxTitleW) {
            g.drawString(font, clipHeading, titleX, py + 9 - hs, catColor);
        } else {
            g.drawString(font, titleCut ? ellipsize(abTitle, maxTitleW) : abTitle, titleX, py + 9 - hs, catColor, false);
        }
        int[] titleRect = {titleStart, py + 6 - hs, Math.max(1, titleEnd - titleStart), 14};
        boolean titleHov = titleCut && isInside(titleRect, mouseX, mouseY);

        // Interactive Rune Switcher ([✦] [+] [−]) tucked cleanly in the Gothic header!
        int hoveredPonderRune = -1;
        for (int i = 0; i < Math.min(3, abilities.size()); i++) {
            int[] rr = ponderRuneRect(i);
            boolean hov = isInside(rr, mouseX, mouseY);
            if (hov) hoveredPonderRune = i;
            boolean act = (i == activeIdx);
            blitWidget(g, i * 24, act ? 114 : (hov ? 100 : 86), rr[0], rr[1], 22, 13);
        }

        // Top-right sculpted Gothic [×] Close Ponder button
        int[] closeBtn = ponderCloseBtnRect();
        boolean closeHov = isInside(closeBtn, mouseX, mouseY);
        blitPonderAtlas(g, 198, closeHov ? 16 : 0, closeBtn[0], closeBtn[1], 14, 12);

        // --- VIDEO VIEWPORT WITH RECESSED GOTHIC STONE BEZEL & GOLD CORNER RIVETS ---
        int[] vp = ponderViewportRect();
        drawRecessedVideoBezel(g, vp[0], vp[1], vp[2], vp[3]);
        RaceSkillPreviewRenderer.ensurePonder(activeAb.previewId());
        RaceSkillPreviewRenderer.renderPonderViewport(g, font, vp[0], vp[1], vp[2], vp[3], mouseX, mouseY, catColor, activeIdx);

        PonderController ponder = readyPonder();
        PonderController.Player player = ponder == null ? null : ponder.player();
        int frames = player == null ? 2 : Math.max(2, player.frameCount());

        // --- SCULPTED GOTHIC TIMELINE: recessed groove, gilded progress fill, gemstone stop markers, diamond playhead ---
        int[] tl = ponderTimelineRect();
        int trackY = tl[1] + 4;
        // Recessed stone track groove (5px tall)
        g.fill(tl[0] - 1, trackY - 1, tl[0] + tl[2] + 1, trackY + 6, 0xFF000000);
        g.fill(tl[0], trackY, tl[0] + tl[2], trackY + 5, 0xFF151420);
        g.fill(tl[0], trackY, tl[0] + tl[2], trackY + 1, 0xFF232234);
        g.fill(tl[0], trackY + 4, tl[0] + tl[2], trackY + 5, 0xFF59586F);

        int hoveredStep = -1;
        int[] hoveredStepRect = null;
        if (ponder != null) {
            int frame = ponder.timelineFrame();
            int knobX = ponderTimelineX(frame, frames);
            int fillW = Math.max(1, knobX - tl[0] - 1);
            // Multi-tone gilded progress bar
            g.fill(tl[0] + 1, trackY + 1, tl[0] + 1 + fillW, trackY + 2, 0xFFF2D6AE);
            g.fill(tl[0] + 1, trackY + 2, tl[0] + 1 + fillW, trackY + 3, COL_GOLD);
            g.fill(tl[0] + 1, trackY + 3, tl[0] + 1 + fillW, trackY + 4, COL_GOLD_LO);

            int[] tlHit = ponderTimelineHitRect();
            if (!ponderScrubbing && isInside(tlHit, mouseX, mouseY)) {
                int ghostX = ponderTimelineX(player.nearestKeyframe(ponderFrameAt(mouseX, frames)), frames);
                g.fill(ghostX, trackY - 1, ghostX + 1, trackY + 6, 0xAAFFF5DC);
            }

            // Faceted gemstone stop markers along the timeline
            int step = ponder.currentStep();
            for (int i = 0; i < player.stopCount(); i++) {
                int stopFrame = player.stopFrame(i);
                int[] mr = ponderMarkerRect(stopFrame, frames);
                boolean hov = isInside(mr, mouseX, mouseY);
                if (hov) {
                    hoveredStep = i;
                    hoveredStepRect = mr;
                }
                drawTimelineGemMarker(g, mr[0], mr[1], i, i == step, stopFrame <= frame, hov, activeIdx);
            }

            // Ornate golden diamond playhead pointer (9x11) on top of track
            blitPonderAtlas(g, 182, 50, knobX - 4, trackY - 3, 9, 11);
        }

        // --- SCULPTED TRANSPORT CONTROLS + RUNE STEP KEYCAPS (strictly inside inner stone cavity) ---
        int[] btnPrev = ponderBtnRect(0);
        int[] btnPlay = ponderBtnRect(1);
        int[] btnNext = ponderBtnRect(2);
        int[] btnReplay = ponderBtnRect(3);

        boolean prevH = isInside(btnPrev, mouseX, mouseY);
        boolean playH = isInside(btnPlay, mouseX, mouseY);
        boolean nextH = isInside(btnNext, mouseX, mouseY);
        boolean repH  = isInside(btnReplay, mouseX, mouseY);
        boolean paused = ponder != null && ponder.mode() == PonderController.Mode.PAUSED;

        blitPonderAtlas(g, 96,  prevH ? 16 : 0, btnPrev[0],   btnPrev[1],   18, 14);
        blitPonderAtlas(g, paused ? 136 : 116, playH ? 16 : (paused ? 32 : 0), btnPlay[0], btnPlay[1], 18, 14);
        blitPonderAtlas(g, 156, nextH ? 16 : 0, btnNext[0],   btnNext[1],   18, 14);
        blitPonderAtlas(g, 176, repH  ? 16 : 0, btnReplay[0], btnReplay[1], 18, 14);

        if (ponder != null) {
            int step = ponder.currentStep();
            int frame = ponder.timelineFrame();
            for (int i = 0; i < ponderChipCount(player); i++) {
                int[] cr = ponderChipRect(i);
                boolean hov = isInside(cr, mouseX, mouseY);
                if (hov) {
                    hoveredStep = i;
                    hoveredStepRect = cr;
                }
                drawStepKeycap(g, cr[0], cr[1], i, i == step, player.stopFrame(i) <= frame, hov, activeIdx);
            }
        }

        // Subtle, translucent above-button tooltips inside Ponder (never covering neighbor buttons!)
        if (hoveredPonderRune >= 0) {
            String catKey = switch (hoveredPonderRune) {
                case 0 -> "gui.simpleraces.cat.features";
                case 1 -> "gui.simpleraces.cat.pros";
                default -> "gui.simpleraces.cat.cons";
            };
            int subtleCatCol = switch (hoveredPonderRune) {
                case 0 -> 0xCCD8BC9C;
                case 1 -> 0xCC8CC8A8;
                default -> 0xCCD68B92;
            };
            renderSubtlePonderTooltip(g, List.of(
                    Component.translatable(catKey),
                    Component.literal(stripParenthetical(Component.translatable(abilities.get(hoveredPonderRune).titleKey()).getString()))
            ), ponderRuneRect(hoveredPonderRune), subtleCatCol);
        } else if (closeHov) {
            renderSubtlePonderTooltip(g, List.of(Component.translatable("gui.simpleraces.btn.close_hint")), closeBtn, 0xCCD0CBE0);
        } else if (titleHov) {
            renderSubtlePonderTooltip(g, List.of(
                    raceName,
                    Component.literal(abTitle)
            ), titleRect, 0xCCD8BC9C);
        } else if (hoveredStep >= 0 && hoveredStepRect != null && player != null) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.translatable("gui.simpleraces.ponder.step", hoveredStep + 1, player.stopCount()));
            String titleKey = "gui.simpleraces.ponder." + activeAb.previewId().clipName() + "." + hoveredStep + ".title";
            if (I18n.exists(titleKey)) {
                lines.add(Component.translatable(titleKey));
            }
            renderSubtlePonderTooltip(g, lines, hoveredStepRect, 0xCCD4CFE6);
        } else if (prevH) {
            renderSubtlePonderTooltip(g, List.of(Component.translatable("gui.simpleraces.ponder.prev_stop")), btnPrev, 0xCCD0CBE0);
        } else if (playH) {
            renderSubtlePonderTooltip(g, List.of(Component.translatable(paused
                    ? "gui.simpleraces.ponder.resume" : "gui.simpleraces.ponder.pause")), btnPlay, 0xCCD0CBE0);
        } else if (nextH) {
            renderSubtlePonderTooltip(g, List.of(Component.translatable("gui.simpleraces.ponder.next_stop")), btnNext, 0xCCD0CBE0);
        } else if (repH) {
            renderSubtlePonderTooltip(g, List.of(Component.translatable("gui.simpleraces.ponder.replay")), btnReplay, 0xCCD0CBE0);
        }
    }

    /** Tiled frame for the adaptive Ponder breakdown modal. */
    private void drawPonderGothicFrame(GuiGraphics g, int px, int py, int pw, int ph, boolean slim) {
        // Soft drop shadow behind modal
        g.fill(px + 3, py + 3, px + pw + 3, py + ph + 3, 0x88040308);

        int headH = slim ? 20 : 23;
        int headV = slim ? 106 : 0;
        int bodyY = py + (slim ? 19 : 22);

        // 1. Stacked Flush Gothic Header Bar (26px left cap + tiled 16px center + 26px right cap)
        for (int x = px + 26; x < px + pw - 26; x += 16) {
            int segW = Math.min(16, (px + pw - 26) - x);
            blitPonderAtlas(g, 28, headV, x, py, segW, headH);
        }
        blitPonderAtlas(g, 0, headV, px, py, 26, headH);
        blitPonderAtlas(g, 46, headV, px + pw - 26, py, 26, headH);

        g.fill(px + 16, bodyY + 16, px + pw - 16, py + ph - 16, 0xFF201F31);

        // 3. Tiled Top & Bottom ornate stone rims
        for (int x = px + 32; x < px + pw - 32; x += 16) {
            int segW = Math.min(16, (px + pw - 32) - x);
            blitPonderAtlas(g, 34, 26, x, bodyY, segW, 22);
            blitPonderAtlas(g, 34, 68, x, py + ph - 22, segW, 22);
        }
        // 4. Tiled Left & Right sculpted stone walls
        for (int y = bodyY + 22; y < py + ph - 22; y += 16) {
            int segH = Math.min(16, (py + ph - 22) - y);
            blitPonderAtlas(g, 0, 50, px, y, 17, segH);
            blitPonderAtlas(g, 19, 50, px + pw - 17, y, 17, segH);
        }

        // 5. Four filigree corners
        blitPonderAtlas(g, 0, 26, px, bodyY, 32, 22);
        blitPonderAtlas(g, 52, 26, px + pw - 32, bodyY, 32, 22);
        blitPonderAtlas(g, 0, 68, px, py + ph - 22, 32, 22);
        blitPonderAtlas(g, 52, 68, px + pw - 32, py + ph - 22, 32, 22);

    }

    /** Recessed carved Gothic bezel around the 16:9 Ponder video viewport (matches detail_wing_ru.png). */
    private void drawRecessedVideoBezel(GuiGraphics g, int vx, int vy, int vw, int vh) {
        // Outer recessed rim (shadow top/left, highlight bottom/right -> carved into stone)
        g.fill(vx - 3, vy - 3, vx + vw + 3, vy + vh + 3, 0xFF1C1C2C);
        g.fill(vx - 2, vy - 2, vx + vw + 2, vy + vh + 2, 0xFF232234);
        g.fill(vx - 2, vy + vh + 1, vx + vw + 2, vy + vh + 2, 0xFF62617A);
        g.fill(vx + vw + 1, vy - 2, vx + vw + 2, vy + vh + 2, 0xFF62617A);
        // Inner crisp black video aperture
        g.fill(vx - 1, vy - 1, vx + vw + 1, vy + vh + 1, 0xFF000000);
        // Four golden corner rivets matching detail_wing_ru.png
        g.fill(vx - 3, vy - 3, vx - 2, vy - 2, COL_GOLD);
        g.fill(vx + vw + 2, vy - 3, vx + vw + 3, vy - 2, COL_GOLD);
        g.fill(vx - 3, vy + vh + 2, vx - 2, vy + vh + 3, COL_GOLD);
        g.fill(vx + vw + 2, vy + vh + 2, vx + vw + 3, vy + vh + 3, COL_GOLD);
    }

    /** Faceted gemstone stop marker on the timeline with Gothic numeral. */
    private void drawTimelineGemMarker(GuiGraphics g, int x, int y, int index, boolean current, boolean passed,
                                       boolean hovered, int catIdx) {
        int gemU;
        if (hovered) gemU = 166;
        else if (current) gemU = switch (catIdx) { case 0 -> 124; case 1 -> 138; default -> 152; };
        else if (passed) gemU = 110;
        else gemU = 96;
        blitPonderAtlas(g, gemU, 50, x, y, 11, 11);
        String digit = Integer.toString(index + 1);
        if (current || hovered) {
            GothicPixelFont.drawCentered(g, digit, x + 5, y + 3, 0xFF1A1424, 0xFF100C18, 1.0F, false);
        } else {
            int hi = passed ? 0xFFFFF4FF : 0xFFE6E2F5;
            int lo = passed ? 0xFFD2C4EE : 0xFFCDC9E4;
            GothicPixelFont.drawCentered(g, digit, x + 5, y + 3, hi, lo, 1.0F, true);
        }
    }

    /** Sculpted Gothic rune keycap (16x14) for quick step selection ("1", "2", "3"). */
    private void drawStepKeycap(GuiGraphics g, int x, int y, int index, boolean current, boolean passed,
                                boolean hovered, int catIdx) {
        int u;
        if (current) u = switch (catIdx) { case 0 -> 132; case 1 -> 150; default -> 168; };
        else if (hovered) u = 186;
        else if (passed) u = 114;
        else u = 96;
        blitPonderAtlas(g, u, 68, x, y, 16, 14);
        String digit = Integer.toString(index + 1);
        int hi = current ? 0xFFFFF4D6 : (hovered ? COL_GOLD : (passed ? 0xFFECE8F7 : 0xFFCDC9E4));
        g.drawCenteredString(font, digit, x + 8, y + 3, hi);
    }

    private void blitPonderAtlas(GuiGraphics g, int u, int v, int x, int y, int w, int h) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(PONDER_FRAME, x, y, u, v, w, h, 256, 128);
        RenderSystem.disableBlend();
    }

    /** {@code text} cut to {@code maxWidth} with an ellipsis, at a word boundary when one is close enough. */
    private String ellipsize(String text, int maxWidth) {
        String cut = font.plainSubstrByWidth(text, Math.max(0, maxWidth - font.width("…")));
        int space = cut.lastIndexOf(' ');
        if (space > cut.length() * 2 / 3) {
            cut = cut.substring(0, space);
        }
        int end = cut.length();
        while (end > 0 && " ·•:,;-—(".indexOf(cut.charAt(end - 1)) >= 0) {
            end--;
        }
        return cut.substring(0, end) + "…";
    }

    private int ponderChipCount(PonderController.Player player) {
        return player == null ? 0 : Math.min(player.stopCount(), 9);
    }

    /** Timeline x of {@code frame} (also used for the click mapping, so markers and seeks always agree). */
    private int ponderTimelineX(int frame, int frames) {
        int[] tl = ponderTimelineRect();
        float frac = Math.max(0, Math.min(frames - 1, frame)) / (float) Math.max(1, frames - 1);
        return tl[0] + 1 + Math.round((tl[2] - 3) * frac);
    }

    private int ponderFrameAt(double mouseX, int frames) {
        int[] tl = ponderTimelineRect();
        double frac = (mouseX - tl[0] - 1) / Math.max(1.0, tl[2] - 3.0);
        frac = Math.max(0.0, Math.min(1.0, frac));
        return (int) Math.round(frac * (frames - 1));
    }

    private int[] ponderTimelineHitRect() {
        int[] tl = ponderTimelineRect();
        // Down to one pixel above the transport buttons.
        return new int[]{tl[0] - 4, tl[1] - 1, tl[2] + 8, ponderButtonsOffset()};
    }

    private int[] ponderMarkerRect(int stopFrame, int frames) {
        int[] tl = ponderTimelineRect();
        int x = ponderTimelineX(stopFrame, frames);
        return new int[]{x - 5, tl[1] + 1, 11, 11}; // 9x9 badge + outline, centred on the 4px track
    }

    // =========================================================================
    // The button and toggle hitboxes share their coordinates with the rendered controls.
    private void renderConfirmModal(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, width, height, 0xC208070E);
        int mx = modalOriginX();
        int my = modalOriginY();
        int center = mx + MODAL_W / 2;
        blitFull(g, confirmModalTexture(localeFolder()), mx, my, MODAL_W, MODAL_H);

        RaceCatalog.RaceEntry entry = RaceCatalog.get(currentRace().getPath());
        RaceLettering.heading(g, font, Component.translatable("gui.simpleraces.confirm_modal.title"),
                center, my + 8, MODAL_W - 36);
        RaceUi.nameOrnaments(g, entry.iconIndex(), mx + 23, my + 33, MODAL_W - 46);
        RaceLettering.centered(g, font, Component.translatable(entry.nameKey()), center,
                my + 33, MODAL_W - 122, COL_TEXT, false);

        confirmSection(g, mx, my + 56, 0, "change", Component.translatable("gui.simpleraces.confirm_modal.shadow"));
        var binding = SimpleracesModKeyMappings.OPEN_SELECT;
        Component hint = binding.isUnbound()
                ? Component.translatable("gui.simpleraces.confirm_modal.unbound")
                : Component.translatable("gui.simpleraces.confirm_modal.bind_hint", archiveKeyName());
        confirmSection(g, mx, my + 98, 1, "archive", hint);

        int[] skin = confirmModalSkinRect();
        boolean hovered = !waitingServer && isInside(skin, mouseX, mouseY);
        if (hovered) {
            g.fill(mx + 40, skin[1], skin[0] + skin[2], skin[1] + skin[3], 0xFF2B2A42);
        }
        confirmSection(g, mx, my + 142, 2, "skin", Component.translatable(keepRaceSkin
                ? "gui.simpleraces.confirm_modal.race_skin" : "gui.simpleraces.confirm_modal.own_skin"));
        int switchX = mx + MODAL_W - 44;
        RaceLettering.trim(g, switchX, my + 146, 141 + (keepRaceSkin ? 27 : 0) + (hovered ? 54 : 0), 119, 24, 12);

        int[] yes = confirmModalYesRect();
        int[] no = confirmModalNoRect();
        RaceLettering.action(g, font, yes, false, !waitingServer && isInside(yes, mouseX, mouseY), waitingServer);
        RaceLettering.action(g, font, no, true, !waitingServer && isInside(no, mouseX, mouseY), false);
    }

    private static Component archiveKeyName() {
        var binding = SimpleracesModKeyMappings.OPEN_SELECT;
        Component localized = binding.getTranslatedKeyMessage();
        String name = binding.saveString();
        String prefix = "key.keyboard.";
        if (!name.startsWith(prefix) || name.length() != prefix.length() + 1) return localized;
        String latin = name.substring(prefix.length()).toUpperCase(Locale.ROOT);
        String printed = localized.getString();
        if (printed.length() != 1 || latin.charAt(0) < 'A' || latin.charAt(0) > 'Z') return localized;
        // A different active layout may label the same GLFW key with another letter.
        String local = printed.toUpperCase(Locale.ROOT);
        return Component.literal(latin.equals(local) ? latin : latin + " / " + local);
    }

    private void confirmSection(GuiGraphics g, int x, int y, int icon, String key, Component body) {
        int color = switch (icon) {
            case 0 -> COL_GOLD;
            case 1 -> 0xFFB5C8E1;
            default -> 0xFF99D3C9;
        };
        int textX = x + 45;
        int available = MODAL_W - 65 - (icon == 2 ? 32 : 0);
        RaceLettering.trim(g, x + 20, y + (icon == 2 ? 5 : 9), 144 + icon * 18, 99, 13, 12);
        Component heading = Component.translatable("gui.simpleraces.confirm_modal." + key);
        RaceLettering.draw(g, font, RaceLettering.label(heading.getString()), textX, y, available, color);

        List<FormattedCharSequence> lines = font.split(body, available);
        int bodyHeight = icon == 2 ? 13 : 21;
        if (lines.isEmpty()) return;
        float scale = Math.min(1.0F, bodyHeight / (float) (lines.size() * 10 - 1));
        g.pose().pushPose();
        g.pose().translate(textX, y + 12, 0);
        g.pose().scale(scale, scale, 1.0F);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), 0, i * 10, COL_TEXT, false);
        }
        g.pose().popPose();
    }

    // =========================================================================
    // INPUT HANDLING (LMB + Drag Scrub + Arrow Keys + WASD + Ponder Hotkeys!)
    // =========================================================================
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        int mx = (int) mouseX;
        int my = (int) mouseY;

        if (ponderOpen) {
            // A drag whose release never arrived must not leave the timeline stuck in scrubbing
            PonderController stale = RaceSkillPreviewRenderer.ponder();
            if (stale != null && stale.isScrubbing()) stale.endScrub(Util.getMillis());
            ponderScrubbing = false;
            ponderMarkerPress = -1;

            if (isInside(ponderCloseBtnRect(), mx, my)) {
                closePonderModal(true);
                return true;
            }
            // Clicking outside the modal closes the breakdown cleanly
            if (!isInside(ponderRect(), mx, my)) {
                closePonderModal(true);
                return true;
            }
            for (int i = 0; i < 3; i++) {
                if (isInside(ponderRuneRect(i), mx, my)) {
                    if (i == pinnedAbilityIndex) restartPonder();
                    else switchPonderAbility(i);
                    return true;
                }
            }
            PonderController ponder = readyPonder();
            if (ponder != null) {
                PonderController.Player player = ponder.player();
                int frames = Math.max(2, player.frameCount());
                // Numbered stop markers sit on the bar: a click jumps to that step, a drag from them scrubs
                for (int i = player.stopCount() - 1; i >= 0; i--) {
                    if (isInside(ponderMarkerRect(player.stopFrame(i), frames), mx, my)) {
                        ponderMarkerPress = i;
                        ponderMarkerPressX = mouseX;
                        return true;
                    }
                }
                if (isInside(ponderTimelineHitRect(), mx, my)) {
                    ponderScrubbing = true;
                    ponder.beginScrub(ponderFrameAt(mouseX, frames), Util.getMillis());
                    return true;
                }
                for (int i = 0; i < ponderChipCount(player); i++) {
                    if (isInside(ponderChipRect(i), mx, my)) {
                        ponder.goToStop(i, Util.getMillis());
                        playClick();
                        return true;
                    }
                }
            }
            if (isInside(ponderBtnRect(0), mx, my)) {
                jumpPonderStop(-1);
                return true;
            }
            if (isInside(ponderBtnRect(1), mx, my)) {
                togglePonderPause();
                return true;
            }
            if (isInside(ponderBtnRect(2), mx, my)) {
                jumpPonderStop(1);
                return true;
            }
            if (isInside(ponderBtnRect(3), mx, my)) {
                restartPonder();
                return true;
            }
            // Clicking directly on the video toggles pause / play
            if (isInside(ponderViewportRect(), mx, my)) {
                togglePonderPause();
                return true;
            }
            return true;
        }

        if (confirmModalOpen) {
            if (waitingServer) return true;
            if (isInside(confirmModalYesRect(), mx, my)) {
                submitSelection();
                return true;
            }
            if (isInside(confirmModalNoRect(), mx, my)) {
                confirmModalOpen = false;
                playClick();
                return true;
            }
            if (isInside(confirmModalSkinRect(), mx, my)) {
                toggleSkinPreference();
                return true;
            }
            return true;
        }

        float scale = contentScale();
        mx = contentCoord(mouseX, width, scale);
        my = contentCoord(mouseY, height, scale);
        if (viewMode == ViewMode.GRID) {
            if (readOnly && isInside(hubCloseBtnRect(), mx, my)) {
                playClick();
                onClose();
                return true;
            }
            if (readOnly && playerCurrentRace != null && isInside(hubMyRaceRect(), mx, my)) {
                int idx = races.indexOf(playerCurrentRace);
                if (idx >= 0) selectRace(idx);
                viewMode = ViewMode.DETAIL;
                playClick();
                return true;
            }
            int gx = hubOriginX();
            int gy = hubOriginY();
            int startX = gx + 17;
            int startY = gy + 46;
            for (int i = 0; i < races.size(); i++) {
                int cx = startX + (i % 4) * 96;
                int cy = startY + (i / 4) * 29;
                if (mx >= cx && mx < cx + 94 && my >= cy && my < cy + 26) {
                    selectRace(i);
                    viewMode = ViewMode.DETAIL;
                    playClick();
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        // DETAIL / PROFILE VIEW clicks
        if (isInside(detailPreviewRect(), mx, my)) {
            openPonderModal();
            return true;
        }
        if (isInside(detailLeftArrowRect(), mx, my)) {
            selectRace((selectedIndex - 1 + races.size()) % races.size());
            playClick();
            return true;
        }
        if (isInside(detailRightArrowRect(), mx, my)) {
            selectRace((selectedIndex + 1) % races.size());
            playClick();
            return true;
        }
        if (isInside(detailGridBtnRect(), mx, my)) {
            viewMode = ViewMode.GRID;
            playClick();
            return true;
        }
        if (!readOnly && isInside(detailRandomBtnRect(), mx, my)) {
            selectRandomRace();
            return true;
        }
        for (int i = 0; i < 3; i++) {
            if (isInside(detailRuneRect(i), mx, my)) {
                pinnedAbilityIndex = i;
                playClick();
                return true;
            }
        }
        if (isInside(detailSkinToggleRect(), mx, my)) {
            toggleSkinPreference();
            return true;
        }
        if (readOnly && isInside(detailCloseBtnRect(), mx, my)) {
            playClick();
            onClose();
            return true;
        }
        if (!readOnly && isInside(detailConfirmRect(), mx, my)) {
            openConfirmModal();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (ponderOpen && button == 0 && (ponderScrubbing || ponderMarkerPress >= 0)) {
            PonderController ponder = readyPonder();
            if (ponder != null) {
                int frames = Math.max(2, ponder.player().frameCount());
                long now = Util.getMillis();
                if (!ponderScrubbing && Math.abs(mouseX - ponderMarkerPressX) >= 3.0) {
                    // The press on a stop marker turned into a drag: scrub instead of jumping
                    ponderMarkerPress = -1;
                    ponderScrubbing = true;
                    ponder.beginScrub(ponderFrameAt(mouseX, frames), now);
                } else if (ponderScrubbing && ponder.isScrubbing()) {
                    ponder.scrubTo(ponderFrameAt(mouseX, frames), now);
                }
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && (ponderScrubbing || ponderMarkerPress >= 0)) {
            PonderController ponder = readyPonder();
            long now = Util.getMillis();
            if (ponder != null) {
                if (ponderScrubbing && ponder.isScrubbing()) {
                    ponder.endScrub(now);
                } else if (ponderMarkerPress >= 0) {
                    ponder.goToStop(ponderMarkerPress, now);
                    playClick();
                }
            }
            ponderScrubbing = false;
            ponderMarkerPress = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (ponderOpen) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                closePonderModal(true);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_SPACE) {
                togglePonderPause();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) {
                jumpPonderStop(-1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
                jumpPonderStop(1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_R) {
                restartPonder();
                return true;
            }
            // 1 / 2 / 3 switch the ability, exactly like the rune switcher in the header
            for (int i = 0; i < 3; i++) {
                if (keyCode == GLFW.GLFW_KEY_1 + i) {
                    if (i == pinnedAbilityIndex) restartPonder();
                    else switchPonderAbility(i);
                    return true;
                }
            }
            return true;
        }

        if (keyCode == GLFW.GLFW_KEY_ESCAPE && confirmModalOpen) {
            if (waitingServer) return true;
            confirmModalOpen = false;
            playClick();
            return true;
        }
        if (!confirmModalOpen && viewMode == ViewMode.DETAIL) {
            if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) {
                selectRace((selectedIndex - 1 + races.size()) % races.size());
                playClick();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
                selectRace((selectedIndex + 1) % races.size());
                playClick();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_W) {
                pinnedAbilityIndex = (pinnedAbilityIndex + 2) % 3;
                playClick();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_S) {
                pinnedAbilityIndex = (pinnedAbilityIndex + 1) % 3;
                playClick();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_1) { pinnedAbilityIndex = 0; playClick(); return true; }
            if (keyCode == GLFW.GLFW_KEY_2) { pinnedAbilityIndex = 1; playClick(); return true; }
            if (keyCode == GLFW.GLFW_KEY_3) { pinnedAbilityIndex = 2; playClick(); return true; }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // =========================================================================
    // PIXEL-EXACT LAYOUT RECTANGLES
    // =========================================================================
    private int hubOriginX() { return (width - HUB_W) / 2; }
    private int hubOriginY() { return (height - HUB_H) / 2; }
    private int detailHeight() { return readOnly ? (CARD_H + 2 + PLAQUE_H) : (CARD_H + 2 + PLAQUE_H + ACCEPT_GAP + ACCEPT_H); }
    private int detailOriginX() { return (width - DETAIL_W) / 2; }
    private int detailOriginY() { return (height - detailHeight()) / 2; }
    private int modalOriginX() { return (width - MODAL_W) / 2; }
    private int modalOriginY() { return (height - MODAL_H) / 2; }
    private int ponderOriginX() { return (width - ponderWidth()) / 2; }
    private int ponderOriginY() { return (height - ponderHeight()) / 2; }
    private int ponderWidth() { return ponderViewportWidth() + 2 * ponderPadX(); }
    private int ponderHeight() { return ponderViewportHeight() + ponderTop() + ponderBottom(); }
    private int[] ponderRect() { return new int[]{ponderOriginX(), ponderOriginY(), ponderWidth(), ponderHeight()}; }

    /**
     * Short screens get a slimmer header and control rows (58 instead of 70 px around the video), so a 320x180 video
     * still fits: GUI 427x240 is the automatic scale of 720p, 1440p and 4K windows, 384x240 that of 1920x1200.
     */
    private boolean ponderSlimRows() { return height < PONDER_MIN_VP_H + PONDER_TOP + PONDER_BOTTOM + 4; }
    private int ponderPadX() { return width < PONDER_MIN_VP_W + 2 * PONDER_PAD_X + 4 ? PONDER_PAD_X_NARROW : PONDER_PAD_X; }
    private int ponderTop() { return ponderSlimRows() ? PONDER_TOP_SLIM : PONDER_TOP; }
    private int ponderBottom() { return ponderSlimRows() ? PONDER_BOTTOM_SLIM : PONDER_BOTTOM; }
    /** Header widgets move up by 1 px in the slim 20px header so they stay cleanly inside the top stone bevel. */
    private int ponderHeaderShift() { return ponderSlimRows() ? 1 : 0; }
    /** Bottom edge of the header bar (its separator line is the row below). */
    private int ponderHeaderBottom() { return ponderOriginY() + (ponderSlimRows() ? 20 : 24); }
    /** Offset of the transport buttons below the top of the timeline row. */
    private int ponderButtonsOffset() { return ponderSlimRows() ? 13 : 15; }

    /**
     * Ponder viewport width: 16:9, as large as ~74% of the screen width and 70% of its height allow, and at least
     * 320x180 on every screen of 360x240 GUI pixels or more (short screens get the slim rows, see
     * {@link #ponderSlimRows()}). Only narrower GUIs (320 wide) get a smaller video. Multiples of 16 keep the 16:9
     * height exact.
     */
    private int ponderViewportWidth() {
        int byWidth = Math.round(width * PONDER_MAX_W_FRACTION);
        int byHeight = Math.round(height * PONDER_MAX_H_FRACTION * 16.0F / 9.0F);
        int want = Math.max(PONDER_MIN_VP_W, Math.min(byWidth, byHeight));
        int fitW = width - 2 * ponderPadX() - 4;
        int fitH = (height - ponderTop() - ponderBottom() - (ponderSlimRows() ? 4 : 10)) * 16 / 9;
        return Math.max(160, Math.min(want, Math.min(fitW, fitH))) / 16 * 16;
    }

    private int ponderViewportHeight() { return ponderViewportWidth() * 9 / 16; }

    private int[] hubMyRaceRect() {
        return new int[]{hubOriginX() + HUB_W - 86, hubOriginY() + 7, 58, 12};
    }

    private int[] hubCloseBtnRect() {
        return new int[]{hubOriginX() + HUB_W - 24, hubOriginY() + 7, 14, 12};
    }

    private int[] detailCloseBtnRect() {
        return new int[]{detailOriginX() + DETAIL_W - 24, detailOriginY() + 7, 14, 12};
    }

    private int[] detailLeftArrowRect() {
        return new int[]{detailOriginX() - ARROW_W - ARROW_GAP, detailOriginY() + 68, ARROW_W, ARROW_H};
    }

    private int[] detailRightArrowRect() {
        return new int[]{detailOriginX() + DETAIL_W + ARROW_GAP, detailOriginY() + 68, ARROW_W, ARROW_H};
    }

    private int[] detailGridBtnRect() {
        return new int[]{detailOriginX() + 10, detailOriginY() + 7, 14, 12};
    }

    private int[] detailRandomBtnRect() {
        return new int[]{detailOriginX() + CARD_W - 24, detailOriginY() + 7, 14, 12};
    }

    private int[] detailSkinToggleRect() {
        return new int[]{detailOriginX() + 86, detailOriginY() + 110, 45, 13};
    }

    private int[] detailRuneRect(int idx) {
        return new int[]{detailOriginX() + 86 + idx * 24, detailOriginY() + 51, 22, 13};
    }

    private int[] detailPreviewRect() {
        return new int[]{detailOriginX() + CARD_W + 26, detailOriginY() + 47, 144, 81};
    }

    private int[] detailConfirmRect() {
        return new int[]{
                detailOriginX() + (DETAIL_W - ACCEPT_W) / 2,
                detailOriginY() + CARD_H + 2 + PLAQUE_H + ACCEPT_GAP,
                ACCEPT_W, ACCEPT_H
        };
    }

    private int[] confirmModalSkinRect() {
        return new int[]{modalOriginX() + 13, modalOriginY() + 136, MODAL_W - 26, 34};
    }

    private int[] confirmModalYesRect() {
        return new int[]{modalOriginX() + 16, modalOriginY() + 177, 132, 22};
    }

    private int[] confirmModalNoRect() {
        return new int[]{modalOriginX() + MODAL_W - 16 - 132, modalOriginY() + 177, 132, 22};
    }

    private int[] ponderRuneRect(int idx) {
        return new int[]{ponderOriginX() + ponderWidth() - 101 + idx * 24, ponderOriginY() + 7 - ponderHeaderShift(), 22, 13};
    }

    private int[] ponderCloseBtnRect() {
        return new int[]{ponderOriginX() + ponderWidth() - 25, ponderOriginY() + 8 - ponderHeaderShift(), 14, 12};
    }

    private int[] ponderViewportRect() {
        return new int[]{ponderOriginX() + ponderPadX(), ponderOriginY() + ponderTop(),
                ponderViewportWidth(), ponderViewportHeight()};
    }

    private int[] ponderTimelineRect() {
        int[] vp = ponderViewportRect();
        return new int[]{vp[0], vp[1] + vp[3] + (ponderSlimRows() ? 4 : 6), vp[2], 12};
    }

    private int[] ponderBtnRect(int idx) {
        int[] tl = ponderTimelineRect();
        return new int[]{tl[0] + idx * 21, tl[1] + ponderButtonsOffset(), 18, 14};
    }

    /** Step keycaps ("1 2 3", 16x14 sculpted Gothic buttons) right of the transport buttons. */
    private int[] ponderChipRect(int idx) {
        int[] tl = ponderTimelineRect();
        return new int[]{tl[0] + 4 * 21 + 8 + idx * 19, tl[1] + ponderButtonsOffset(), 16, 14};
    }

    // =========================================================================
    // PIXEL-ART DRAWING HELPERS & UNIFIED GOTHIC TOOLTIPS
    // =========================================================================

    private void drawGothicPixelBox(GuiGraphics g, int x, int y, int w, int h, int bodyFill) {
        // Soft drop shadow (rounded silhouette)
        g.fill(x + 3, y + 2, x + w + 1, y + h + 2, 0x80040308);
        g.fill(x + 2, y + 3, x + w + 2, y + h + 1, 0x80040308);

        // Authentic warlock.png rounded 1px #000000 outer border (cut outer corners!)
        g.fill(x + 2, y, x + w - 2, y + h, 0xFF000000);
        g.fill(x, y + 2, x + w, y + h - 2, 0xFF000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000);

        // Sculpted stone bevel frame (#6c6b81 lip -> #414057 slate -> #232234 recess)
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, 0xFF414057);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, 0xFF414057);
        // Top & left specular stone highlight
        g.fill(x + 2, y + 1, x + w - 2, y + 2, 0xFF7F7E9E);
        g.fill(x + 1, y + 2, x + 2, y + h - 2, 0xFF7F7E9E);
        // Bottom & right shadow bevel
        g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, 0xFF2B293D);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 2, 0xFF2B293D);

        // Recessed inner cavity border + body fill
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFF1A1929);
        g.fill(x + 4, y + 4, x + w - 4, y + h - 4, bodyFill);

        // Ornate pixel-art corner filigree curls when box is large enough
        if (w >= 20 && h >= 20) {
            blitPonderAtlas(g, 96,  100, x,         y,         7, 7);
            blitPonderAtlas(g, 106, 100, x + w - 7, y,         7, 7);
            blitPonderAtlas(g, 116, 100, x,         y + h - 7, 7, 7);
            blitPonderAtlas(g, 126, 100, x + w - 7, y + h - 7, 7, 7);
        }
    }

    /**
     * Unified Gothic Pixel-Art Tooltip used for EVERY hover tooltip across the entire mod!
     * Features rounded warlock.png stone corners, corner filigree curls, dark header trough,
     * and a gold diamond-centered divider (──◆──).
     */
    private void renderPixelTooltip(GuiGraphics g, List<Component> rawLines, int mouseX, int mouseY) {
        if (rawLines == null || rawLines.isEmpty()) return;
        int maxWrapW = 216;
        List<FormattedCharSequence> rendered = new ArrayList<>();
        int maxLineW = 0;
        for (Component c : rawLines) {
            if (c.getString().isEmpty()) {
                rendered.add(FormattedCharSequence.EMPTY);
                continue;
            }
            for (FormattedCharSequence seq : font.split(c, maxWrapW)) {
                rendered.add(seq);
                maxLineW = Math.max(maxLineW, font.width(seq));
            }
        }
        if (rendered.isEmpty()) return;

        int padX = 10;
        int padY = 8;
        int cardW = Math.max(72, maxLineW + padX * 2);
        int bodyH = rendered.size() * 10 + (rendered.size() > 1 ? 6 : 0);
        int cardH = padY * 2 + bodyH - 1;

        int tx = mouseX + 12;
        if (tx + cardW > width - 6) tx = mouseX - cardW - 10;
        tx = Math.max(6, Math.min(tx, width - cardW - 6));
        int ty = mouseY - 12;
        if (ty + cardH > height - 6) ty = height - cardH - 6;
        ty = Math.max(6, ty);

        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 500.0F);

        drawGothicPixelBox(g, tx, ty, cardW, cardH, 0xFF242336);
        // Dark carved header trough + ornate ──◆── pixel divider when multi-line
        if (rendered.size() > 1) {
            int divY = ty + padY + 11;
            g.fill(tx + 4, ty + 4, tx + cardW - 4, divY, 0xFF1B1A2B);
            g.fill(tx + 8, divY + 1, tx + cardW - 8, divY + 2, 0xFF45435E);
        }

        int curY = ty + padY;
        for (int i = 0; i < rendered.size(); i++) {
            g.drawString(font, rendered.get(i), tx + padX, curY, i == 0 ? COL_GOLD : COL_TEXT, true);
            curY += 10;
            if (i == 0 && rendered.size() > 1) curY += 6;
        }

        g.flush();
        g.pose().popPose();
    }

    /**
     * Translucent, understated control tooltip inside the Ponder modal:
     * anchored cleanly ABOVE the hovered button/chip/marker so it never covers adjacent controls,
     * with soft semi-transparent charcoal-indigo backing and muted lavender typography.
     */
    private void renderSubtlePonderTooltip(GuiGraphics g, List<Component> rawLines, int[] anchorRect, int firstLineColor) {
        if (rawLines == null || rawLines.isEmpty() || anchorRect == null) return;
        int maxWrapW = 192;
        List<FormattedCharSequence> rendered = new ArrayList<>();
        int maxLineW = 0;
        for (Component c : rawLines) {
            String plain = c.getString();
            if (plain.isEmpty()) continue;
            for (FormattedCharSequence seq : font.split(Component.literal(plain), maxWrapW)) {
                rendered.add(seq);
                maxLineW = Math.max(maxLineW, font.width(seq));
            }
        }
        if (rendered.isEmpty()) return;

        int padX = 7;
        int padY = 4;
        int cardW = Math.max(46, maxLineW + padX * 2);
        int extraGap = rendered.size() > 1 ? 2 : 0;
        int cardH = padY * 2 + rendered.size() * 10 - 2 + extraGap;

        int[] vp = ponderViewportRect();
        int[] tl = ponderTimelineRect();
        int minX = Math.max(6, vp[0]);
        int maxX = Math.min(width - cardW - 6, vp[0] + vp[2] - cardW);
        int tx = anchorRect[0] + (anchorRect[2] - cardW) / 2;
        tx = maxX >= minX ? Math.max(minX, Math.min(tx, maxX)) : Math.max(6, Math.min(tx, width - cardW - 6));

        // Keep button/step tooltips cleanly ABOVE the timeline rail as well so nothing overlaps the playhead or buttons!
        int anchorTop = anchorRect[1] >= tl[1] ? Math.min(anchorRect[1], tl[1]) : anchorRect[1];
        int ty = anchorTop - cardH - 5;
        if (ty < 4) {
            ty = anchorRect[1] + anchorRect[3] + 5;
        }
        ty = Math.max(4, Math.min(ty, height - cardH - 4));

        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 500.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // Non-overlapping translucent rounded dark outline + muted slate rim + soft 62% charcoal-indigo fill
        int outerCol = 0x7A08070F;
        int rimCol   = 0x8A5C587A;
        int fillCol  = 0x9E141322;
        g.fill(tx + 1, ty, tx + cardW - 1, ty + 1, outerCol);
        g.fill(tx + 1, ty + cardH - 1, tx + cardW - 1, ty + cardH, outerCol);
        g.fill(tx, ty + 1, tx + 1, ty + cardH - 1, outerCol);
        g.fill(tx + cardW - 1, ty + 1, tx + cardW, ty + cardH - 1, outerCol);

        g.fill(tx + 1, ty + 1, tx + cardW - 1, ty + 2, rimCol);
        g.fill(tx + 1, ty + cardH - 2, tx + cardW - 1, ty + cardH - 1, rimCol);
        g.fill(tx + 1, ty + 2, tx + 2, ty + cardH - 2, rimCol);
        g.fill(tx + cardW - 2, ty + 2, tx + cardW - 1, ty + cardH - 2, rimCol);

        g.fill(tx + 2, ty + 2, tx + cardW - 2, ty + cardH - 2, fillCol);

        int curY = ty + padY;
        int subCol = 0xB8A49FB8;
        for (int i = 0; i < rendered.size(); i++) {
            g.drawString(font, rendered.get(i), tx + padX, curY, i == 0 ? firstLineColor : subCol, false);
            curY += 10;
            if (i == 0 && rendered.size() > 1) curY += extraGap;
        }

        RenderSystem.disableBlend();
        g.flush();
        g.pose().popPose();
    }

    /** Strips noisy parenthetical qualifiers like " (до 10)" or " (6 душ)" from Ponder header titles. */
    private static String stripParenthetical(String text) {
        if (text == null || text.isEmpty()) return "";
        return text.replaceAll("\\s*\\([^)]*\\)", "").trim();
    }

    /**
     * Hand-crafted Gothic pixel-art hover card for the "ВСЕ РАСЫ" hub:
     * Header (Emblem + Gold Name + Gray (Archetype) + Role) ->
     * Exact Card Stats Strip (Sword / Heart / Armor bars from ru/<race>.png!) ->
     * Core Essence Body (no weight icon, no redundant LMB footer!).
     */
    private void renderPixelHubTooltip(GuiGraphics g, RaceCatalog.RaceEntry h, int mouseX, int mouseY) {
        int cardW = 198;
        int innerPad = 8;
        int contentW = cardW - innerPad * 2;

        Component nameStr = RaceLettering.label(Component.translatable(h.nameKey()).getString());
        String archStr = Component.translatable(h.archetypeKey()).getString();
        String roleStr = Component.translatable(h.roleKey()).getString();
        String essenceStr = h.abilities().isEmpty() ? "" : Component.translatable(h.abilities().get(0).summaryKey()).getString();
        List<String> essenceLines = wrapString(essenceStr, contentW - 4);
        if (essenceLines.size() > 4) essenceLines = essenceLines.subList(0, 4);

        int headerH = 27;
        int statsH = 18;
        int bodyH = 7 + essenceLines.size() * 10 + 5;
        int cardH = 4 + headerH + 1 + statsH + 1 + bodyH + 4;

        int tx = mouseX + 12;
        if (tx + cardW > width - 6) tx = mouseX - cardW - 10;
        tx = Math.max(6, Math.min(tx, width - cardW - 6));
        int ty = mouseY - 12;
        if (ty + cardH > height - 6) ty = height - cardH - 6;
        ty = Math.max(6, ty);

        g.flush();
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 300.0F);

        drawGothicPixelBox(g, tx, ty, cardW, cardH, 0xFF242336);

        int curY = ty + 4;

        // --- ZONE 1: HEADER (Emblem + Gold Race Name + Gray (Archetype) + Role) ---
        g.fill(tx + 4, curY, tx + cardW - 4, curY + headerH, 0xFF1D1C2D);
        blitRaceIcon(g, h.iconIndex(), tx + innerPad, curY + 7);
        int nameX = tx + innerPad + 17;
        g.drawString(font, nameStr, nameX, curY + 5, COL_GOLD);
        int archX = nameX + font.width(nameStr) + 3;
        String archBadge = "(" + archStr + ")";
        int availArch = (tx + cardW - innerPad) - archX;
        if (availArch >= font.width(archBadge) + 36 && font.width(roleStr) + 36 <= cardW - innerPad * 2 - 17) {
            RaceUi.miniature(g, h.iconIndex(), tx + cardW - innerPad - 31, curY + 9);
        }
        if (availArch > 12) {
            g.drawString(font, font.plainSubstrByWidth(archBadge, availArch), archX, curY + 5, 0xFF9692AD, false);
        }
        g.drawString(font, font.plainSubstrByWidth(roleStr, cardW - innerPad * 2 - 17), nameX, curY + 15, COL_LAV, false);
        curY += headerH;

        g.fill(tx + 4, curY, tx + cardW - 4, curY + 1, 0xFF3E3C54);
        curY += 1;

        // --- ZONE 2: EXACT CARD STATS STRIP (Sword / Heart / Armor icons + 8-segment bars!) ---
        g.fill(tx + 4, curY, tx + cardW - 4, curY + statsH, 0xFF2B2A40);
        drawCompactCardStat(g, 184, h.atkStat(), tx + 12,  curY + 4);
        drawCompactCardStat(g, 196, h.hpStat(),  tx + 76,  curY + 4);
        drawCompactCardStat(g, 208, h.defStat(), tx + 140, curY + 4);
        curY += statsH;

        g.fill(tx + 4, curY, tx + cardW - 4, curY + 1, 0xFF3A3850);
        curY += 1;

        // --- ZONE 3: CORE ESSENCE BODY ---
        g.fill(tx + 4, curY, tx + cardW - 4, curY + bodyH, 0xFF242336);
        int textY = curY + 6;
        for (int i = 0; i < essenceLines.size(); i++) {
            g.drawString(font, essenceLines.get(i), tx + innerPad + 1, textY + i * 10, COL_TEXT, false);
        }

        g.flush();
        g.pose().popPose();
    }

    /** Shared stat meter for the profile and the grid tooltip. */
    private void drawCompactCardStat(GuiGraphics g, int iconU, int valueOutOf8, int x, int y) {
        blitWidget(g, iconU, 104, x, y, 10, 10);
        int bx = x + 12;
        int by = y + 3;
        // 8 crisp mini segments (4px pitch + 1px dark separator = 33px wide, 4px tall!)
        g.fill(bx, by, bx + 33, by + 4, COL_DARK);
        for (int s = 0; s < 8; s++) {
            int sx = bx + 1 + s * 4;
            boolean filled = s < valueOutOf8;
            g.fill(sx, by + 1, sx + 3, by + 2, filled ? COL_PURP : COL_STAT_EMPTY);
            g.fill(sx, by + 2, sx + 3, by + 3, filled ? COL_PURP_LO : COL_STAT_EMPTY_LO);
        }
    }

    private void drawMiniDifficultyBar(GuiGraphics g, int x, int y, int difficulty) {
        int filled = Math.min(3, Math.max(1, difficulty >= 4 ? 3 : (difficulty == 3 ? 2 : 1)));
        int fillCol = difficulty >= 4 ? 0xFFFF8389 : (difficulty == 3 ? 0xFFFFD582 : 0xFFC4A6FF);
        int shade = difficulty >= 4 ? 0xFFB8375A : (difficulty == 3 ? 0xFFC47A40 : 0xFF7755B4);
        for (int s = 0; s < 3; s++) {
            int sx = x + s * 13;
            g.fill(sx, y, sx + 12, y + 4, COL_DARK);
            g.fill(sx + 1, y + 1, sx + 11, y + 2, s < filled ? fillCol : 0xFF55506E);
            g.fill(sx + 1, y + 2, sx + 11, y + 3, s < filled ? shade : 0xFF39354C);
        }
    }

    private void blitRaceIcon(GuiGraphics g, int iconIndex, int x, int y) {
        int u = (iconIndex % 16) * 16 + 1;
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(RACE_ICONS, x, y, u, 1, 13, 13, 256, 32);
        RenderSystem.disableBlend();
    }

    private void blitWidget(GuiGraphics g, int u, int v, int x, int y, int w, int h) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(WIDGETS, x, y, u, v, w, h, 256, 256);
        RenderSystem.disableBlend();
    }

    private void blitDetailControls(GuiGraphics g, int u, int v, int x, int y, int w, int h) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(DETAIL_CONTROLS, x, y, u, v, w, h, 256, 96);
        RenderSystem.disableBlend();
    }

    private void blitFull(GuiGraphics g, ResourceLocation texture, int x, int y, int w, int h) {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(texture, x, y, 0, 0, w, h, w, h);
        RenderSystem.disableBlend();
    }

    private static void drawOutline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }

    private static boolean isInside(int[] rect, int x, int y) {
        return x >= rect[0] && x < rect[0] + rect[2] && y >= rect[1] && y < rect[1] + rect[3];
    }

    private List<String> wrapString(String text, int maxWidth) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String word : text.split(" ")) {
            if (cur.isEmpty()) {
                cur.append(word);
            } else if (font.width(cur + " " + word) <= maxWidth) {
                cur.append(' ').append(word);
            } else {
                out.add(cur.toString());
                cur.setLength(0);
                cur.append(word);
            }
        }
        if (!cur.isEmpty()) out.add(cur.toString());
        return out;
    }

    private List<Component> buildDetailedAbilityTooltip(RaceCatalog.AbilityEntry ab) {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable(ab.titleKey()).withStyle(ChatFormatting.GOLD));
        out.add(Component.translatable(ab.summaryKey()).withStyle(ChatFormatting.WHITE));
        if (Screen.hasShiftDown()) {
            out.add(Component.empty());
            out.addAll(splitLines(Component.translatable(ab.legacyTooltipKey() + ".extended")));
        } else {
            out.add(Component.translatable("gui.simpleraces.tooltip.hold_shift").withStyle(ChatFormatting.GRAY));
        }
        return out;
    }

    private List<Component> buildDifficultyTooltipLines(String race) {
        String key = "gui.simpleraces." + race + "_select.tooltip_difficulty_scale";
        Component translated = Component.translatable(key);
        if (translated.getString().equals(key)) {
            translated = Component.translatable("gui.simpleraces.race_select.tooltip_difficulty_scale");
        }
        return splitLines(translated);
    }

    private static List<Component> splitLines(Component component) {
        List<Component> lines = new ArrayList<>();
        for (String line : component.getString().split("\n")) {
            lines.add(Component.literal(line));
        }
        return lines;
    }

    private String localeFolder() {
        String language = minecraft == null ? null : minecraft.getLanguageManager().getSelected();
        return language != null && language.toLowerCase(Locale.ROOT).startsWith("ru") ? "ru" : "eng";
    }

    private ResourceLocation gridFrameTexture(String loc) {
        if (readOnly) return "ru".equals(loc) ? ARCHIVE_RU : ARCHIVE_ENG;
        return "ru".equals(loc) ? GRID_FRAME_RU : GRID_FRAME_ENG;
    }

    private static ResourceLocation detailWingTexture(String loc) {
        return "ru".equals(loc) ? DETAIL_WING_RU : DETAIL_WING_ENG;
    }

    private static ResourceLocation confirmModalTexture(String loc) {
        return "ru".equals(loc) ? CONFIRM_MODAL_RU : CONFIRM_MODAL_ENG;
    }

    private static ResourceLocation tex(String path) {
        return ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, path);
    }

    private void playClick() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private ResourceLocation currentRace() {
        return races.get(Math.max(0, Math.min(selectedIndex, races.size() - 1)));
    }

    @Override
    public void onClose() {
        if (ponderOpen) {
            closePonderModal(false);
            return;
        }
        closeSession();
        super.onClose();
    }

    @Override
    public void removed() {
        closeSession();
        clearPreview();
        RaceSkillPreviewRenderer.clearCache();
        super.removed();
    }

    private void closeSession() {
        if (finished) return;
        ModMessages.INSTANCE.sendToServer(new CloseRaceSelectionMessage(sessionId));
        finished = true;
    }

    private void clearPreview() {
        if (previewEntity != null) {
            previewEntity.discard();
            previewEntity = null;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
