package net.simpleraces.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.simpleraces.SimpleracesMod;
import net.simpleraces.client.gui.preview.CalloutLayout;
import net.simpleraces.client.gui.preview.PonderController;
import net.simpleraces.client.gui.preview.PreviewClip;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Race ability previews: 30 fps H.264 clips decoded in the background ({@link PreviewVideoPlayer}).
 *
 * <ul>
 *     <li>Compact preview in the detail panel: seamless loop with a short crossfade at the wrap, crossfades between
 *     clips when the ability changes, and a subtle hover hint that a click opens the full breakdown.</li>
 *     <li>Ponder viewport: real-time playback that freezes on every stop with a soft spotlight on the point of
 *     interest, an animated focus ring, a slow Ken Burns push-in and a callout card placed beside the focus.</li>
 * </ul>
 * Clips without video assets fall back to the old sprite sheets ({@link LegacySheetPreview}). Render thread only.
 */
public final class RaceSkillPreviewRenderer {
    private static final ResourceLocation PONDER_ATLAS =
            ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, "textures/screens/ui/ponder_frame.png");

    private static final int COL_GOLD = 0xFFE1BA97;
    private static final int COL_TEXT = 0xFFECE8F7;
    private static final int COL_LAV = 0xFFA3A0CC;
    private static final int COL_MUTED = 0xFF8C86A6;
    private static final int PLACEHOLDER_BG = 0xFF14121D;
    private static final int DIM_RGB = 0x05040C;

    private static final long SPINNER_DELAY_MS = 250L;
    private static final long HOVER_FADE_MS = 150L;
    private static final float KEN_BURNS_ZOOM = 0.085F;
    private static final float SPOTLIGHT_STRENGTH = 0.78F;
    private static final float FALLBACK_DIM_STRENGTH = 0.56F;
    private static final int CINEMA_BAR_H = 5;
    private static final long RING_INTRO_MS = 420L;

    public enum PreviewId {
        DWARF_SMITH("dwarf_feat"),           DWARF_MINE("dwarf_pros"),            DWARF_NOBOW("dwarf_cons"),
        ELF_SPIRITS("elf_feat"),             ELF_BOW("elf_pros"),                 ELF_MEAT("elf_cons"),
        MERFOLK_SWIM("merfolk_feat"),        MERFOLK_COMBAT("merfolk_pros"),      MERFOLK_LAND("merfolk_cons"),
        ORC_FERVOR("orc_feat"),              ORC_WARCRY("orc_pros"),              ORC_WEAKNESS("orc_cons"),
        DRAGON_HEAT("dragon_feat"),          DRAGON_FLAME("dragon_pros"),         DRAGON_WATER("dragon_cons"),
        FAIRY_FLIGHT("fairy_feat"),          FAIRY_CROPS("fairy_pros"),           FAIRY_FRAGILE("fairy_cons"),
        SERPENTIN_POTIONS("serpentin_feat"), SERPENTIN_DEBUFF("serpentin_pros"),  SERPENTIN_CLEAN("serpentin_cons"),
        WEREWOLF_NIGHT("werewolf_feat"),     WEREWOLF_BLEED("werewolf_pros"),     WEREWOLF_DAY("werewolf_cons"),
        HALFDEAD_AURA("halfdead_feat"),      HALFDEAD_MARK("halfdead_pros"),      HALFDEAD_NOREGEN("halfdead_cons"),
        WARLOCK_HARVEST("warlock_feat"),     WARLOCK_SOULS("warlock_pros"),       WARLOCK_PENALTY("warlock_cons"),
        HUMAN_MASTERY("human_feat"),         HUMAN_SPRINT("human_pros"),          HUMAN_BLANK("human_cons"),
        MECHARI_FAMILIARS("mechari_feat"),   MECHARI_CALIBRATOR("mechari_pros"),  MECHARI_FRAGILE("mechari_cons"),
        GARGOYLE_STANCES("gargoyle_feat"),   GARGOYLE_PARRY("gargoyle_pros"),     GARGOYLE_PETRIFY("gargoyle_cons"),
        ARACHA_FANGS("aracha_feat"),         ARACHA_CLIMB("aracha_pros"),         ARACHA_WEAKNESS("aracha_cons"),
        SELENITE_STARS("selenite_feat"),     SELENITE_SICKNESS("selenite_pros"),  SELENITE_SHATTER("selenite_cons"),
        CYCLOPS_FOCUS("cyclops_feat"),       CYCLOPS_HEAVY("cyclops_pros"),       CYCLOPS_BLINDSPOT("cyclops_cons");

        private final String clipName;

        PreviewId(String clipName) {
            this.clipName = clipName;
        }

        /** Clip id: names the video assets ({@code previews/<clip>.json}) and the ponder lang keys. */
        public String clipName() {
            return clipName;
        }
    }

    // Compact preview state.
    private static PreviewVideoPlayer compact;
    private static PreviewVideoPlayer compactOutgoing;
    private static boolean compactFrozen;
    private static float compactHover;
    private static long compactLastMs = Long.MIN_VALUE;

    // Ponder state.
    private static PreviewId ponderId;
    private static PreviewVideoPlayer ponderPlayer;
    private static PonderController ponder;
    /** Bottom share of the frame that HUD clips keep free of the callout (hotbar, hearts, food, race bars). */
    private static final float HUD_BAND = 0.28F;
    private static boolean pointerOnCallout;

    // Cached callout layout: wrapping and placement are only redone when the stop, the language or the video
    // rectangle change.
    private static String calloutKey;
    private static CalloutLayout.Placement calloutPlacement;
    private static List<FormattedCharSequence> calloutTitle = List.of();
    private static List<FormattedCharSequence> calloutDesc = List.of();
    private static String calloutTag = "";

    private RaceSkillPreviewRenderer() {
    }

    /** Releases every preview player, texture, decoder task and cached asset (screen close and resource reload). */
    public static void clearCache() {
        PreviewVideoPlayer.closeAll();
        compact = null;
        compactOutgoing = null;
        compactFrozen = false;
        ponderPlayer = null;
        ponder = null;
        calloutKey = null;
        PreviewVideoLibrary.clear();
        LegacySheetPreview.clearCache();
    }

    private static double guiScale() {
        return Minecraft.getInstance().getWindow().getGuiScale();
    }

    // ================================================================================================================
    // Compact preview (detail panel)
    // ================================================================================================================

    /**
     * Renders the looping preview inside the detail panel monitor. {@code frozen} pauses it (while the ponder modal
     * covers the screen). Clicking is handled by the screen.
     */
    public static void renderCompact(GuiGraphics g, Font font, PreviewId preview, int x, int y, int w, int h,
                                     boolean hovered, boolean frozen) {
        long now = Util.getMillis();
        double pixelHeight = h * guiScale();
        String clipName = preview.clipName();
        if (compact == null || compact.isClosed() || !compact.clipId().equals(clipName)) {
            if (compactOutgoing != null) {
                compactOutgoing.close();
            }
            compactOutgoing = compact != null && !compact.isClosed() && compact.hasFrame() ? compact : null;
            if (compactOutgoing != null) {
                compactOutgoing.pause(now);
            } else if (compact != null) {
                compact.close();
            }
            compact = PreviewVideoPlayer.open(clipName, PreviewVideoPlayer.Kind.COMPACT, pixelHeight, now);
            compactFrozen = false;
        }
        if (frozen != compactFrozen) {
            compactFrozen = frozen;
            if (frozen) {
                compact.pause(now);
            } else {
                compact.play(now);
            }
        }
        compact.ensureRendition(pixelHeight, now);
        compact.update(now);

        long dt = compactLastMs == Long.MIN_VALUE ? 0L : Math.max(0L, now - compactLastMs);
        compactLastMs = now;
        compactHover = approach(compactHover, hovered ? 1.0F : 0.0F, dt / (float) HOVER_FADE_MS);

        g.fill(x, y, x + w, y + h, PLACEHOLDER_BG);
        boolean outgoingDrawn = false;
        if (compactOutgoing != null) {
            if (compact.hasFrame() && compact.firstFrameAlpha(now) >= 1.0F) {
                compactOutgoing.close();
                compactOutgoing = null;
            } else if (compactOutgoing.hasFrame()) {
                compactOutgoing.draw(g, x, y, x + w, y + h, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
                outgoingDrawn = true;
            }
        }
        if (compact.hasFrame()) {
            compact.draw(g, x, y, x + w, y + h, 0.0F, 0.0F, 1.0F, 1.0F, compact.firstFrameAlpha(now));
        } else if (compact.status() == PreviewVideoPlayer.Status.MISSING) {
            drawMissing(g, font, x, y, w, h, false);
        } else if (!outgoingDrawn && compact.waitingMs(now) > SPINNER_DELAY_MS) {
            float appear = Math.min(1.0F, (compact.waitingMs(now) - SPINNER_DELAY_MS) / 200.0F);
            PreviewDraw.spinner(g, x + w / 2.0F, y + h / 2.0F, 6.0F, 1.5F, COL_GOLD & 0xFFFFFF, 0.9F * appear,
                    (float) ((now % 1100L) / 1100.0 * Math.PI * 2.0));
        }

        // Hover hint: a soft lower-third with "click to explore".
        if (compactHover > 0.01F && compact.status() != PreviewVideoPlayer.Status.MISSING) {
            float hintTop = y + h - 24.0F;
            PreviewDraw.verticalGradient(g, x, hintTop, x + w, y + h,
                    PreviewDraw.withAlpha(0x000000, 0.0F), PreviewDraw.withAlpha(0x0A0814, 0.78F * compactHover));
            Component hint = Component.translatable("gui.simpleraces.preview.hover_hint");
            int textW = font.width(hint);
            int alpha = Math.max(4, Math.round(255 * compactHover));
            int tx = x + (w - textW) / 2;
            int ty = y + h - 12 + Math.round((1.0F - compactHover) * 3.0F);
            g.drawString(font, hint, tx, ty, (alpha << 24) | (COL_GOLD & 0xFFFFFF), true);
        }

        // Golden loop progress hairline along the bottom edge.
        if (compact.hasFrame()) {
            int barW = Math.max(2, Math.round(w * compact.loopProgress()));
            g.fill(x, y + h - 1, x + w, y + h, 0x88100E18);
            g.fill(x, y + h - 1, x + barW, y + h, hovered ? 0xFFF2D2A2 : 0xFFE1BA97);
        }

        if (hovered) {
            // Gold rim: the whole monitor is a button that opens the full breakdown.
            g.fill(x, y, x + w, y + 1, COL_GOLD);
            g.fill(x, y + h - 1, x + w, y + h, COL_GOLD);
            g.fill(x, y, x + 1, y + h, COL_GOLD);
            g.fill(x + w - 1, y, x + w, y + h, COL_GOLD);
        }
    }

    private static float approach(float value, float target, float step) {
        if (value < target) {
            return Math.min(target, value + step);
        }
        return Math.max(target, value - step);
    }

    // ================================================================================================================
    // Ponder modal
    // ================================================================================================================

    /** Makes sure the ponder modal plays {@code id} (restarts it when the ability changes). */
    public static void ensurePonder(PreviewId id) {
        if (ponderId != id) {
            closePonderPlayer();
            ponderId = id;
        }
    }

    /** Releases the ponder player (modal closed). */
    public static void closePonder() {
        closePonderPlayer();
        ponderId = null;
    }

    private static void closePonderPlayer() {
        if (ponderPlayer != null) {
            ponderPlayer.close();
        }
        ponderPlayer = null;
        ponder = null;
        pointerOnCallout = false;
    }

    /** The ponder state machine, or null before the modal's first frame. */
    public static PonderController ponder() {
        return ponder;
    }

    public static PreviewVideoPlayer ponderPlayer() {
        return ponderPlayer;
    }

    /**
     * Advances and draws the ponder viewport (video, cinematic stop overlays, Gothic callout card with 360°
     * perimeter timer, loading and fallback states). Call once per frame before drawing the timeline.
     */
    public static void renderPonderViewport(GuiGraphics g, Font font, int vx, int vy, int vw, int vh,
                                            int mouseX, int mouseY, int accent) {
        renderPonderViewport(g, font, vx, vy, vw, vh, mouseX, mouseY, accent, 0);
    }

    public static void renderPonderViewport(GuiGraphics g, Font font, int vx, int vy, int vw, int vh,
                                            int mouseX, int mouseY, int accent, int catIdx) {
        long now = Util.getMillis();
        if (ponderId == null) {
            return;
        }
        double pixelHeight = vh * guiScale();
        if (ponderPlayer == null || ponderPlayer.isClosed()) {
            ponderPlayer = PreviewVideoPlayer.open(ponderId.clipName(), PreviewVideoPlayer.Kind.PONDER, pixelHeight, now);
            ponder = new PonderController(ponderPlayer);
        }
        ponderPlayer.ensureRendition(pixelHeight, now);
        ponderPlayer.update(now);
        ponder.update(now, pointerOnCallout);

        g.fill(vx, vy, vx + vw, vy + vh, 0xFF0B0A12);
        PreviewVideoPlayer player = ponderPlayer;
        if (player.status() == PreviewVideoPlayer.Status.MISSING) {
            pointerOnCallout = false;
            drawMissing(g, font, vx, vy, vw, vh, true);
            return;
        }

        PreviewClip clip = player.clip();
        int shown = ponder.shownStop();
        float presence = ponder.stopPresence(now);
        PreviewClip.Focus focus = clip != null && shown >= 0 ? clip.focus(shown) : null;
        float fu = focus != null ? focus.u() : 0.5F;
        float fv = focus != null ? focus.v() : 0.48F;
        float zoom = 1.0F + KEN_BURNS_ZOOM * ponder.kenBurnsAmount(now);

        if (player.hasFrame()) {
            // Ken Burns: scale about the focus point, so the focus stays put while the frame pushes in.
            float u0 = fu - fu / zoom;
            float u1 = fu + (1.0F - fu) / zoom;
            float v0 = fv - fv / zoom;
            float v1 = fv + (1.0F - fv) / zoom;
            player.draw(g, vx, vy, vx + vw, vy + vh, u0, v0, u1, v1, player.firstFrameAlpha(now));
        } else if (player.waitingMs(now) > SPINNER_DELAY_MS) {
            float appear = Math.min(1.0F, (player.waitingMs(now) - SPINNER_DELAY_MS) / 250.0F);
            float cx = vx + vw / 2.0F;
            float cy = vy + vh / 2.0F - 6.0F;
            PreviewDraw.spinner(g, cx, cy, 10.0F, 2.0F, COL_GOLD & 0xFFFFFF, 0.95F * appear,
                    (float) ((now % 1100L) / 1100.0 * Math.PI * 2.0));
            Component loading = Component.translatable("gui.simpleraces.preview.loading");
            int alpha = Math.max(4, Math.round(255 * appear));
            g.drawString(font, loading, vx + (vw - font.width(loading)) / 2, (int) cy + 18,
                    (alpha << 24) | (COL_MUTED & 0xFFFFFF), false);
        }

        int[] card = null;
        if (clip != null && shown >= 0 && presence > 0.01F) {
            float cx = vx + fu * vw;
            float cy = vy + fv * vh;
            float radius = focus != null ? focus.r() * vh * zoom : vh * 0.36F;

            g.enableScissor(vx, vy, vx + vw, vy + vh);
            if (focus != null) {
                // 1. Deep cinematic dimming outside the spotlight focus
                PreviewDraw.spotlight(g, vx, vy, vx + vw, vy + vh, cx, cy, radius, radius,
                        SPOTLIGHT_STRENGTH * presence, DIM_RGB);
                // 2. Warm luminous inner spotlight bloom so the main subject pops brightly out of the shadow
                PreviewDraw.innerHighlight(g, vx, vy, vx + vw, vy + vh, cx, cy, radius * 1.05F, radius * 1.05F,
                        presence, accent);

                long age = ponder.stopAgeMs(now);
                float intro = age < 0L ? 1.0F : PonderController.easeOutCubic(Math.min(1.0F, age / (float) RING_INTRO_MS));
                float pulse = age < 0L ? 0.0F : (float) Math.sin(age / 420.0) * 0.025F * intro;
                float ringRadius = radius * (1.0F + 0.24F * (1.0F - intro) + pulse);
                float sweep = (float) ((now % 2400L) / 2400.0 * Math.PI * 2.0);

                // 3. Layered arcane reticle: dark contrast halo + glowing golden/accent ring + 4 cardinal diamond pips
                PreviewDraw.ring(g, cx, cy, ringRadius - 0.7F, 2.7F,
                        PreviewDraw.withAlpha(0x090812, 0.72F * presence * intro), 1.5F, 0.0F, 0.0F);
                PreviewDraw.ring(g, cx, cy, ringRadius, 1.35F,
                        PreviewDraw.withAlpha(COL_GOLD, 0.96F * presence * intro), 4.2F, sweep, 0.62F);
                PreviewDraw.reticleDiamonds(g, cx, cy, ringRadius + 0.6F, presence * intro, accent);
            } else {
                // Clips without an explicit focus circle still get a cinematic hero vignette & warm center lift!
                PreviewDraw.spotlight(g, vx, vy, vx + vw, vy + vh, cx, cy, radius * 1.15F, radius,
                        FALLBACK_DIM_STRENGTH * presence, DIM_RGB);
                PreviewDraw.innerHighlight(g, vx, vy, vx + vw, vy + vh, cx, cy, radius * 1.15F, radius,
                        0.75F * presence, COL_GOLD);
            }

            // 4. Subtle cinematic letterbox bars sliding in top & bottom during stop-frame presentation
            int barH = Math.round(CINEMA_BAR_H * presence);
            if (barH > 0) {
                int barCol = PreviewDraw.withAlpha(0x05040B, 0.86F * presence);
                int rimCol = PreviewDraw.withAlpha(COL_GOLD, 0.42F * presence);
                g.fill(vx, vy, vx + vw, vy + barH, barCol);
                g.fill(vx, vy + vh - barH, vx + vw, vy + vh, barCol);
                g.fill(vx, vy + barH, vx + vw, vy + barH + 1, rimCol);
                g.fill(vx, vy + vh - barH - 1, vx + vw, vy + vh - barH, rimCol);
            }

            // 5. Hand-crafted Gothic pixel-art stop-frame callout card with 360° perimeter timer!
            card = drawCallout(g, font, clip, shown, presence, accent, catIdx, now, vx, vy, vw, vh, focus, cx, cy, radius * 1.04F);
            g.disableScissor();
        }
        pointerOnCallout = card != null && mouseX >= card[0] && mouseX < card[0] + card[2]
                && mouseY >= card[1] && mouseY < card[1] + card[3];

        // Use the same font for measurement and rendering, including translated labels.
        if (ponder.mode() == PonderController.Mode.PAUSED && player.hasFrame()) {
            String label = Component.translatable("gui.simpleraces.ponder.paused").getString()
                    .replace("⏸", "").replace("||", "").trim();
            int textW = font.width(label);
            int bw = 15 + textW + 7;
            int bh = 15;
            int bx = vx + vw - bw - 6;
            int by = vy + 7;
            drawMiniGothicPill(g, bx, by, bw, bh, 0xE6151422, COL_LAV, 1.0F);
            blitAtlas(g, 132, 86, bx + 4, by + 3, 9, 9, 1.0F);
            g.drawString(font, label, bx + 15, by + 4, COL_TEXT, true);
        }

        // Buffering after a seek or a rendition change: a small corner spinner.
        if (player.hasFrame() && player.isBuffering()) {
            PreviewDraw.spinner(g, vx + vw - 12.0F, vy + vh - 12.0F, 5.0F, 1.5F, COL_GOLD & 0xFFFFFF, 0.85F,
                    (float) ((now % 1100L) / 1100.0 * Math.PI * 2.0));
        }
    }

    private record CardText(List<FormattedCharSequence> title, List<FormattedCharSequence> desc) {
        static CardText wrap(Font font, Component title, Component desc, int innerW) {
            return new CardText(title == null ? List.of() : font.split(title, innerW),
                    desc == null ? List.of() : font.split(desc, innerW));
        }

        int fixedHeight() {
            return 8 + 11 + title.size() * 10 + 8;
        }

        /** Description lines shown on a card at most {@code maxHeight} tall (all of them whenever they fit). */
        int descLines(int maxHeight) {
            return desc.isEmpty() ? 0 : Math.max(1, Math.min(desc.size(), (maxHeight - fixedHeight() - 8) / 10));
        }

        int height(int maxHeight) {
            int d = descLines(maxHeight);
            return fixedHeight() + (d == 0 ? 0 : 8 + d * 10);
        }
    }

    /** Wraps the stop's texts and places the card ({@link CalloutLayout}); cached until the stop or video changes. */
    private static void layoutCallout(Font font, PreviewClip clip, int stop, int vx, int vy, int vw, int vh,
                                      PreviewClip.Focus focus) {
        String clipId = clip.clipId();
        String titleKey = "gui.simpleraces.ponder." + clipId + "." + stop + ".title";
        String descKey = "gui.simpleraces.ponder." + clipId + "." + stop + ".desc";
        calloutTag = Component.translatable("gui.simpleraces.ponder.step", stop + 1, clip.stopCount()).getString();
        Component title = I18n.exists(titleKey) ? Component.translatable(titleKey) : null;
        Component desc = I18n.exists(descKey) ? Component.translatable(descKey) : null;
        Map<Integer, CardText> byWidth = new HashMap<>();
        CalloutLayout.Measure measure = (width, maxHeight) -> byWidth
                .computeIfAbsent(width, w -> CardText.wrap(font, title, desc, w - 20)).height(maxHeight);
        boolean hasFocus = focus != null;
        float cx = vx + (hasFocus ? focus.u() : 0.5F) * vw;
        float cy = vy + (hasFocus ? focus.v() : 0.48F) * vh;
        // The unzoomed ring: the Ken Burns push-in keeps the focus in place, so the card does not have to move.
        float radius = hasFocus ? focus.r() * vh * 1.04F : 0.0F;
        CalloutLayout.Placement placement = CalloutLayout.place(vx, vy, vw, vh, clip.hud() ? HUD_BAND : 0.0F, hasFocus,
                cx, cy, radius, measure);
        CardText text = byWidth.computeIfAbsent(placement.width(), w -> CardText.wrap(font, title, desc, w - 20));
        calloutPlacement = placement;
        calloutTitle = text.title();
        int descLines = Math.max(0, Math.min(text.desc().size(), (placement.height() - text.fixedHeight() - 8) / 10));
        calloutDesc = text.desc().subList(0, descLines);
    }

    /**
     * Hand-crafted Gothic pixel-art stop-frame callout card with:
     * - Rounded warlock.png stone border + corner filigree curls,
     * - Dark carved header trough with category rune emblem + step tag & title,
     * - Ornate ──◆── diamond divider,
     * - Full 360° clockwise countdown timer tracing ALL 4 SIDES around the entire callout card!
     */
    private static int[] drawCallout(GuiGraphics g, Font font, PreviewClip clip, int stop, float presence, int accent,
                                     int catIdx, long nowMs, int vx, int vy, int vw, int vh,
                                     PreviewClip.Focus focus, float cx, float cy, float radius) {
        boolean hasFocus = focus != null;
        String key = clip.clipId() + "#" + stop + "#" + clip.stopCount() + "#" + focus + "#" + clip.hud() + "#" + vx
                + "," + vy + "," + vw + "x" + vh + "#" + Minecraft.getInstance().getLanguageManager().getSelected();
        if (!key.equals(calloutKey)) {
            calloutKey = key;
            layoutCallout(font, clip, stop, vx, vy, vw, vh, focus);
        }
        int cardW = calloutPlacement.width();
        int cardH = calloutPlacement.height();
        // Slide in cleanly from the focus side (or up slightly when unanchored)
        float slide = (1.0F - presence) * 6.0F;
        float dirX = hasFocus ? Math.signum(calloutPlacement.x() + cardW / 2.0F - cx) : 0.0F;
        float dirY = hasFocus ? 0.0F : 1.0F;
        int x = calloutPlacement.x() - Math.round(dirX * slide);
        int y = calloutPlacement.y() + Math.round(dirY * slide);
        // Keep clear of the 5px top/bottom cinema bars
        y = Math.max(vy + CINEMA_BAR_H + 3, Math.min(vy + vh - CINEMA_BAR_H - 3 - cardH, y));

        int a = Math.max(4, Math.round(255 * presence));
        int accentRgb = accent & 0xFFFFFF;

        // 1. Pixel-art leader pointer connecting focus ring -> callout card edge with diamond anchors
        if (hasFocus) {
            float ax = Math.max(x + 2, Math.min(x + cardW - 2, cx));
            float ay = Math.max(y + 2, Math.min(y + cardH - 2, cy));
            float dx = ax - cx;
            float dy = ay - cy;
            float len = (float) Math.sqrt(dx * dx + dy * dy);
            if (len > radius + 5.0F) {
                float sx = cx + dx / len * (radius + 4.5F);
                float sy = cy + dy / len * (radius + 4.5F);
                // Dark contrast backing + glowing golden line
                PreviewDraw.line(g, sx, sy, ax, ay, 2.5F,
                        PreviewDraw.withAlpha(0x090812, 0.65F * presence),
                        PreviewDraw.withAlpha(0x090812, 0.80F * presence));
                PreviewDraw.line(g, sx, sy, ax, ay, 1.0F,
                        PreviewDraw.withAlpha(COL_GOLD, 0.45F * presence),
                        PreviewDraw.withAlpha(0xFFF4D6, 0.95F * presence));
                // Glowing anchor diamond where pointer meets the card
                int adx = Math.round(ax);
                int ady = Math.round(ay);
                int dDark = PreviewDraw.withAlpha(0x090812, 0.90F * presence);
                int dGold = (a << 24) | 0xFFF4D6;
                g.fill(adx - 2, ady - 1, adx + 3, ady + 2, dDark);
                g.fill(adx - 1, ady - 2, adx + 2, ady + 3, dDark);
                g.fill(adx - 1, ady, adx + 2, ady + 1, (a << 24) | accentRgb);
                g.fill(adx, ady - 1, adx + 1, ady + 2, (a << 24) | accentRgb);
                g.fill(adx, ady, adx + 1, ady + 1, dGold);
            }
        }

        // 2. Gothic Pixel-Art Stone Frame (rounded corners, shadow, bevels, filigree curls)
        drawGothicCalloutFrame(g, x, y, cardW, cardH, presence);

        // 3. Dark Carved Header Trough behind Emblem + Step Tag + Title
        int titleH = calloutTitle.size() * 10;
        int headerEndY = y + 8 + 11 + titleH;
        int hdrA = Math.round(0xF0 * presence);
        g.fill(x + 4, y + 4, x + cardW - 4, Math.min(y + cardH - 4, headerEndY), (hdrA << 24) | 0x161524);

        // 4. Category Rune Emblem (9x9) + Step Tag ("ШАГ 1/3") + Hold Indicator
        int tx = x + 10;
        int ty = y + 7;
        int emblemU = switch (catIdx) { case 0 -> 96; case 1 -> 108; default -> 120; };
        blitAtlas(g, emblemU, 86, tx - 1, ty, 9, 9, presence);
        g.drawString(font, calloutTag, tx + 11, ty + 1, (a << 24) | accentRgb, true);

        PonderController controller = ponder;
        boolean onActiveStop = controller != null && controller.activeStop() == stop;
        boolean timerPaused = onActiveStop && (!controller.isCountingDown() || pointerOnCallout);
        if (timerPaused) {
            // Subtle mini pause glyph in top-right corner of header when user hovers card or pauses
            blitAtlas(g, 132, 86, x + cardW - 16, ty, 9, 9, presence * 0.9F);
        }

        ty += 12;
        for (FormattedCharSequence line : calloutTitle) {
            g.drawString(font, line, tx, ty, (a << 24) | 0xFFE1AD, true);
            ty += 10;
        }

        if (!calloutDesc.isEmpty()) {
            int divY = ty + 2;
            int lineCol = (Math.round(0xE8 * presence) << 24) | 0x45435E;
            g.fill(x + 8, divY, x + cardW - 8, divY + 1, lineCol);
            ty += 8;
            for (FormattedCharSequence line : calloutDesc) {
                g.drawString(font, line, tx, ty, (a << 24) | (COL_TEXT & 0xFFFFFF), true);
                ty += 10;
            }
        }

        // 7. FULL 360° PERIMETER COUNTDOWN TIMER AROUND ALL 4 SIDES OF THE CALLOUT CARD!
        //    Bold 2px luminous channel draining smoothly clockwise (Top -> Right -> Bottom -> Left).
        if (controller != null && onActiveStop) {
            float remaining = Math.max(0.0F, Math.min(1.0F, 1.0F - controller.holdProgress()));
            float pulse = timerPaused ? (0.72F + 0.28F * (float) Math.sin(nowMs / 320.0)) : 1.0F;
            drawPerimeterTimer(g, x + 1, y + 1, cardW - 2, cardH - 2, remaining, presence * pulse, accentRgb, !timerPaused);
        }
        return new int[]{x, y, cardW, cardH};
    }

    /** Rounded Gothic pixel-art frame for the stop-frame callout card (matching warlock.png + corner filigree). */
    private static void drawGothicCalloutFrame(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        int aFull = PreviewDraw.alphaByte(alpha);
        int aShadow = PreviewDraw.alphaByte(alpha * 0.56F);
        int aBody = PreviewDraw.alphaByte(alpha * 0.93F);

        // Soft rounded drop shadow
        g.fill(x + 3, y + 2, x + w + 1, y + h + 2, (aShadow << 24) | 0x040308);
        g.fill(x + 2, y + 3, x + w + 2, y + h + 1, (aShadow << 24) | 0x040308);

        // Rounded 1px #000000 outer border (cut outer corners matching warlock.png)
        int blk = (aFull << 24);
        g.fill(x + 2, y, x + w - 2, y + h, blk);
        g.fill(x, y + 2, x + w, y + h - 2, blk);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, blk);

        // Sculpted stone bevel (#747292 hi -> #414057 slate -> #29273B shadow)
        g.fill(x + 2, y + 1, x + w - 2, y + h - 1, (aFull << 24) | 0x414057);
        g.fill(x + 1, y + 2, x + w - 1, y + h - 2, (aFull << 24) | 0x414057);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, (aFull << 24) | 0x747292);
        g.fill(x + 1, y + 2, x + 2, y + h - 2, (aFull << 24) | 0x747292);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h - 1, (aFull << 24) | 0x29273B);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 2, (aFull << 24) | 0x29273B);

        // Recessed perimeter timer channel (#141320) + velvety stone body (#1E1D2F)
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, (aFull << 24) | 0x141320);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, (aFull << 24) | 0x2B293E);
        g.fill(x + 4, y + 4, x + w - 4, y + h - 4, (aBody << 24) | 0x1E1D2F);

        // Subtle ornate Gothic filigree corner curls from ponder_frame.png
        if (w >= 20 && h >= 20) {
            blitAtlas(g, 96,  100, x,         y,         7, 7, alpha);
            blitAtlas(g, 106, 100, x + w - 7, y,         7, 7, alpha);
            blitAtlas(g, 116, 100, x,         y + h - 7, 7, 7, alpha);
            blitAtlas(g, 126, 100, x + w - 7, y + h - 7, 7, 7, alpha);
        }
    }

    /**
     * Draws a bold 2px continuous 360° clockwise perimeter countdown timer around ALL 4 SIDES of the callout
     * frame (x, y, w, h): Top (L->R) -> Right (T->B) -> Bottom (R->L) -> Left (B->T), with bright specular
     * outer highlight, rich category inner line, and glowing 3x3 leading spark jewel right at the moving tip!
     */
    private static void drawPerimeterTimer(GuiGraphics g, int x, int y, int w, int h,
                                           float fraction, float alpha, int rgb, boolean showSpark) {
        if (w < 8 || h < 8 || alpha <= 0.01F) return;
        // Full 360° recessed dark-stone channel so the player sees the entire circular track
        int trackOuter = PreviewDraw.withAlpha(0x32304A, 0.78F * alpha);
        g.fill(x + 1, y, x + w - 1, y + 1, trackOuter);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, trackOuter);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, trackOuter);
        g.fill(x, y + 1, x + 1, y + h - 1, trackOuter);

        float f = Math.max(0.0F, Math.min(1.0F, fraction));
        int topLen = w - 2;
        int rightLen = h - 2;
        int botLen = w - 2;
        int leftLen = h - 2;
        int totalPerim = topLen + rightLen + botLen + leftLen;
        int rem = Math.round(totalPerim * f);
        if (rem <= 0) return;

        // Brighten outer pixel slightly toward warm white for crisp pixel-art sheen
        int r = Math.min(255, ((rgb >> 16) & 0xFF) + 38);
        int gr = Math.min(255, ((rgb >> 8) & 0xFF) + 34);
        int b = Math.min(255, (rgb & 0xFF) + 28);
        int brightRgb = (r << 16) | (gr << 8) | b;

        int outerCol = PreviewDraw.withAlpha(brightRgb, 0.98F * alpha);
        int innerCol = PreviewDraw.withAlpha(rgb, 0.88F * alpha);
        int tipX = x + 1;
        int tipY = y;

        // 1) Top edge: left -> right (2px thick: y and y+1)
        int s1 = Math.min(rem, topLen);
        if (s1 > 0) {
            g.fill(x + 1, y, x + 1 + s1, y + 1, outerCol);
            g.fill(x + 2, y + 1, Math.min(x + 1 + s1, x + w - 2), y + 2, innerCol);
            tipX = x + s1;
            tipY = y + 1;
            rem -= s1;
        }
        // 2) Right edge: top -> bottom (2px thick: x+w-1 and x+w-2)
        if (rem > 0) {
            int s2 = Math.min(rem, rightLen);
            g.fill(x + w - 1, y + 1, x + w, y + 1 + s2, outerCol);
            g.fill(x + w - 2, y + 2, x + w - 1, Math.min(y + 1 + s2, y + h - 2), innerCol);
            tipX = x + w - 2;
            tipY = y + s2;
            rem -= s2;
        }
        // 3) Bottom edge: right -> left (2px thick: y+h-1 and y+h-2)
        if (rem > 0) {
            int s3 = Math.min(rem, botLen);
            int x0 = x + w - 1 - s3;
            g.fill(x0, y + h - 1, x + w - 1, y + h, outerCol);
            g.fill(Math.max(x + 2, x0), y + h - 2, x + w - 2, y + h - 1, innerCol);
            tipX = x0;
            tipY = y + h - 2;
            rem -= s3;
        }
        // 4) Left edge: bottom -> top (2px thick: x and x+1)
        if (rem > 0) {
            int s4 = Math.min(rem, leftLen);
            int y0 = y + h - 1 - s4;
            g.fill(x, y0, x + 1, y + h - 1, outerCol);
            g.fill(x + 1, Math.max(y + 2, y0), x + 2, y + h - 2, innerCol);
            tipX = x + 1;
            tipY = y0;
        }

        // Bright specular 3x3 diamond spark jewel right at the moving tip of the 360° timer!
        if (showSpark && f > 0.015F && f < 0.99F) {
            int sparkHalo = PreviewDraw.withAlpha(rgb, 0.72F * alpha);
            int sparkCore = PreviewDraw.withAlpha(0xFFF9E6, alpha);
            g.fill(tipX - 1, tipY - 1, tipX + 2, tipY + 2, sparkHalo);
            g.fill(tipX, tipY - 1, tipX + 1, tipY + 2, sparkCore);
            g.fill(tipX - 1, tipY, tipX + 2, tipY + 1, sparkCore);
        }
    }

    /** Compact rounded Gothic pixel-art pill (used for the in-viewport PAUSED badge). */
    private static void drawMiniGothicPill(GuiGraphics g, int x, int y, int w, int h, int bgArgb, int borderRgb, float alpha) {
        int blk = PreviewDraw.withAlpha(0x000000, alpha);
        int rim = PreviewDraw.withAlpha(borderRgb, alpha);
        g.fill(x + 1, y, x + w - 1, y + h, blk);
        g.fill(x, y + 1, x + w, y + h - 1, blk);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, rim);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, bgArgb);
    }

    private static void blitAtlas(GuiGraphics g, int u, int v, int x, int y, int w, int h, float alpha) {
        if (alpha <= 0.01F) return;
        g.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, Math.min(1.0F, alpha));
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(PONDER_ATLAS, x, y, u, v, w, h, 256, 128);
        g.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }

    private static void drawMissing(GuiGraphics g, Font font, int x, int y, int w, int h, boolean large) {
        Component title = Component.translatable("gui.simpleraces.preview.missing");
        int cy = y + h / 2 - (large ? 10 : 4);
        g.drawString(font, title, x + (w - font.width(title)) / 2, cy, large ? COL_LAV : COL_MUTED, false);
        if (large) {
            Component hint = Component.translatable("gui.simpleraces.preview.missing_hint");
            List<FormattedCharSequence> lines = font.split(hint, Math.max(60, w - 40));
            int ly = cy + 14;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, x + (w - font.width(line)) / 2, ly, COL_MUTED, false);
                ly += 10;
            }
        }
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y, x + 1, y + h, color);
        g.fill(x + w - 1, y, x + w, y + h, color);
    }
}
