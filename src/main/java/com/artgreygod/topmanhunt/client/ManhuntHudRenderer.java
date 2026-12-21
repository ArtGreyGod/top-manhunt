package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.client.ui.GuiText;
import com.artgreygod.topmanhunt.client.ui.UiDraw;
import com.artgreygod.topmanhunt.config.ClientConfig;
import com.artgreygod.topmanhunt.core.HudMath;
import com.artgreygod.topmanhunt.mixin.BossBarHudAccessor;
import com.artgreygod.topmanhunt.net.HudSyncData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.effect.StatusEffectInstance;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the in-game HUD: the corner panel (timer, tracker, runners, hunters) and the top-center status pills.
 */
@Environment(EnvType.CLIENT)
public class ManhuntHudRenderer implements HudRenderCallback {
    private static final int PAD = 5;
    private static final int LINE = 10;
    private static final int ROW = 11;
    private static final int DIAL = 26;
    private static final int MARGIN = 6;
    private static final int MIN_WIDTH = 112;
    private static final int MAX_HEART_ICONS = 5;
    private static final int MAX_HUNTER_ROWS = 5;

    /** Smoothed tracker bearing so the needle glides between server updates instead of snapping. */
    private static float smoothedBearing = Float.NaN;
    private static long lastFrameNanos = 0L;

    @Override
    public void onHudRender(MatrixStack matrices, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.options.hudHidden || client.options.debugEnabled
                || client.player == null || client.world == null) {
            return;
        }
        HudSyncData hud = ClientState.getHudData();
        if (hud == null || "LOBBY".equals(hud.matchState)) {
            return;
        }
        ClientConfig cfg = ClientState.getClientConfig();
        int screenW = client.getWindow().getScaledWidth();
        int screenH = client.getWindow().getScaledHeight();
        float yaw = client.player.getYaw(tickDelta);
        String selfName = client.player.getGameProfile().getName();

        if (hud.softBorderOutside && cfg.showWarnings) {
            float pulse = 0.55f + 0.25f * (float) Math.sin(System.currentTimeMillis() / 260.0);
            int base = hud.softBorderDamaging ? 0x80FF2A2A : 0x4CFF5A3A;
            UiDraw.edgeVignette(matrices, screenW, screenH, 28, UiDraw.withAlpha(base, pulse));
        }

        Panel panel = Panel.build(client.textRenderer, hud, cfg, selfName, false);
        int[] panelRect = null;
        if (panel != null) {
            panelRect = drawPanelAtCorner(matrices, client, panel, cfg, screenW, screenH, yaw, true);
        }
        if (cfg.showWarnings) {
            renderPills(matrices, client, hud, screenW, panelRect);
        }
    }

    // ------------------------------------------------------------------
    // Corner panel
    // ------------------------------------------------------------------

    /** Draws the panel at the configured corner and returns its screen rectangle {x1, y1, x2, y2}. */
    static int[] drawPanelAtCorner(
            MatrixStack m,
            MinecraftClient client,
            Panel panel,
            ClientConfig cfg,
            int screenW,
            int screenH,
            float playerYaw,
            boolean avoidEffects
    ) {
        float scale = cfg.hudScale;
        float w = panel.width * scale;
        float h = panel.height * scale;
        float topInset = MARGIN;
        if (avoidEffects && cfg.hudCorner == ClientConfig.HudCorner.TOP_RIGHT) {
            topInset = Math.max(topInset, statusEffectInset(client));
        }
        float x;
        float y;
        switch (cfg.hudCorner) {
            case TOP_LEFT:
                x = MARGIN;
                y = MARGIN;
                break;
            case BOTTOM_LEFT:
                x = MARGIN;
                y = screenH - h - MARGIN;
                break;
            case BOTTOM_RIGHT:
                x = screenW - w - MARGIN;
                y = screenH - h - MARGIN;
                break;
            case TOP_RIGHT:
            default:
                x = screenW - w - MARGIN;
                y = topInset;
                break;
        }
        x = Math.max(MARGIN, x);
        y = Math.max(MARGIN, y);

        m.push();
        m.translate(x, y, 0.0);
        m.scale(scale, scale, 1.0f);
        panel.render(m, client.textRenderer, playerYaw);
        m.pop();
        return new int[]{(int) x, (int) y, (int) Math.ceil(x + w), (int) Math.ceil(y + h)};
    }

    /** Vertical space taken by vanilla's status-effect icons in the top-right corner. */
    private static float statusEffectInset(MinecraftClient client) {
        if (client.player == null) {
            return 0;
        }
        boolean beneficial = false;
        boolean harmful = false;
        for (StatusEffectInstance effect : client.player.getStatusEffects()) {
            if (!effect.shouldShowIcon()) {
                continue;
            }
            if (effect.getEffectType().isBeneficial()) {
                beneficial = true;
            } else {
                harmful = true;
            }
        }
        if (harmful) {
            return 27 + 24 + 3;
        }
        if (beneficial) {
            return 1 + 24 + 3;
        }
        return 0;
    }

    /** Pre-measured panel contents; built once per frame from the synced HUD data. */
    static final class Panel {
        final HudSyncData hud;
        final ClientConfig cfg;
        final String selfName;
        final boolean preview;

        boolean showHeader;
        boolean showTracker;
        boolean showRunners;
        boolean showLives;
        boolean showHunters;
        /** Width of the teammate locator column (arrow + distance), 0 when no teammate is located. */
        int locatorWidth;
        /** Width of the lives column at the right edge of runner rows. */
        int livesColumnWidth;

        String timerText = "";
        String timerSuffix = "";
        String stateText = "";
        int stateColor = UiDraw.TEXT;

        String trackerLabel = "";
        String trackerName = "";
        int trackerNameColor = UiDraw.TEXT;
        String trackerSub = "";
        int trackerSubColor = UiDraw.MUTED;

        int width;
        int height;

        private Panel(HudSyncData hud, ClientConfig cfg, String selfName, boolean preview) {
            this.hud = hud;
            this.cfg = cfg;
            this.selfName = selfName == null ? "" : selfName;
            this.preview = preview;
        }

        static Panel build(TextRenderer tr, HudSyncData hud, ClientConfig cfg, String selfName, boolean preview) {
            Panel p = new Panel(hud, cfg, selfName, preview);
            p.showHeader = hud.allowTimer && cfg.showTimer;
            p.showTracker = hud.allowTracker && hud.trackerActive && cfg.showTracker;
            p.showLives = hud.allowLivesPanel && cfg.showLivesPanel;
            boolean showTeams = hud.allowTeamList && cfg.showTeamList;
            boolean anyLocated = false;
            for (HudSyncData.RunnerHudEntry r : hud.runners) {
                anyLocated |= r.located;
            }
            p.showRunners = !hud.runners.isEmpty() && (p.showLives || showTeams || anyLocated);
            p.showHunters = showTeams && !hud.hunters.isEmpty();
            if (!p.showHeader && !p.showTracker && !p.showRunners && !p.showHunters) {
                return null;
            }
            p.measure(tr);
            return p;
        }

        private void measure(TextRenderer tr) {
            int w = MIN_WIDTH;
            int h = PAD;
            boolean first = true;

            if (showHeader) {
                timerText = GuiText.clock(hud.elapsedMatchTicks);
                timerSuffix = hud.timeLimitEnabled
                        ? " / " + GuiText.clock((long) hud.timeLimitMinutes * 60L * 20L)
                        : "";
                if ("ENDED".equals(hud.matchState)) {
                    stateText = GuiText.outcomeLabel(hud.winOutcome);
                    stateColor = GuiText.outcomeColor(hud.winOutcome);
                } else {
                    stateText = GuiText.stateLabel(hud.matchState);
                    stateColor = GuiText.stateColor(hud.matchState);
                }
                w = Math.max(w, PAD * 2 + tr.getWidth(timerText + timerSuffix) + 14 + tr.getWidth(stateText) + 6);
                h += LINE;
                first = false;
            }

            if (showTracker) {
                buildTrackerText();
                int textW = Math.max(tr.getWidth(trackerLabel), Math.max(tr.getWidth(trackerName), tr.getWidth(trackerSub)));
                w = Math.max(w, PAD * 2 + DIAL + 6 + textW);
                h += (first ? 0 : 5) + 30;
                first = false;
            }

            if (showRunners) {
                h += (first ? 0 : 5) + LINE + hud.runners.size() * ROW;
                w = Math.max(w, PAD * 2 + sectionHeaderWidth(tr, "top-manhunt.hud.runners", aliveCountText()));
                for (HudSyncData.RunnerHudEntry r : hud.runners) {
                    locatorWidth = Math.max(locatorWidth, locatorWidth(tr, r));
                    livesColumnWidth = Math.max(livesColumnWidth, livesWidth(tr, r));
                }
                int locatorGap = locatorWidth > 0 && livesColumnWidth > 0 ? 6 : 0;
                for (HudSyncData.RunnerHudEntry r : hud.runners) {
                    w = Math.max(w, PAD * 2 + 12 + tr.getWidth(r.name) + 8 + locatorWidth + locatorGap + livesColumnWidth);
                }
                first = false;
            }

            if (showHunters) {
                int shown = Math.min(MAX_HUNTER_ROWS, hud.hunters.size());
                int extra = hud.hunters.size() > shown ? 1 : 0;
                h += (first ? 0 : 5) + LINE + (shown + extra) * ROW;
                w = Math.max(w, PAD * 2 + sectionHeaderWidth(tr, "top-manhunt.hud.hunters",
                        Integer.toString(hud.hunters.size())));
                for (int i = 0; i < shown; i++) {
                    w = Math.max(w, PAD * 2 + 12 + tr.getWidth(hud.hunters.get(i)));
                }
            }

            h += PAD - 1;
            this.width = w + 2; // + accent stripe
            this.height = h;
        }

        private void buildTrackerText() {
            boolean runnerSide = "RUNNER".equals(hud.selfTeam);
            trackerLabel = GuiText.tr(runnerSide ? "top-manhunt.hud.tracker.label_hunter" : "top-manhunt.hud.tracker.label");
            if ("NO_TARGET".equals(hud.trackerMode)) {
                trackerName = GuiText.tr(runnerSide ? "top-manhunt.hud.tracker.no_hunters" : "top-manhunt.hud.tracker.no_target");
                trackerNameColor = UiDraw.MUTED;
                trackerSub = "";
                return;
            }
            trackerName = hud.trackerTargetName;
            trackerNameColor = hud.trackerTargetOffline ? UiDraw.WARN : UiDraw.TEXT;

            List<String> parts = new ArrayList<String>();
            String dim = (hud.allowDimension && cfg.showDimension) ? GuiText.dimensionLabel(hud.trackerTargetDimension) : "";
            boolean showDist = hud.allowDistance && cfg.showDistance && hud.trackerDistanceBlocks >= 0;
            if ("LAST_PORTAL".equals(hud.trackerMode)) {
                parts.add(GuiText.tr("top-manhunt.hud.tracker.last_portal"));
                if (showDist) {
                    parts.add(GuiText.distance(hud.trackerDistanceBlocks));
                }
                trackerSubColor = UiDraw.PORTAL;
            } else if ("SPIN".equals(hud.trackerMode)) {
                parts.add(dim.isEmpty() ? GuiText.tr("top-manhunt.hud.tracker.other_dimension") : dim);
                trackerSubColor = UiDraw.WARN;
            } else {
                if (showDist) {
                    parts.add(GuiText.distance(hud.trackerDistanceBlocks));
                }
                if (!dim.isEmpty()) {
                    parts.add(dim);
                }
                trackerSubColor = UiDraw.MUTED;
            }
            if (hud.trackerTargetOffline) {
                parts.add(GuiText.tr("top-manhunt.hud.offline"));
            }
            trackerSub = join(parts, " · ");
        }

        private String aliveCountText() {
            int alive = 0;
            for (HudSyncData.RunnerHudEntry r : hud.runners) {
                if (!r.eliminated) {
                    alive++;
                }
            }
            return GuiText.tr("top-manhunt.hud.alive", Integer.toString(alive), Integer.toString(hud.runners.size()));
        }

        private static int sectionHeaderWidth(TextRenderer tr, String key, String right) {
            return tr.getWidth(GuiText.tr(key)) + 10 + tr.getWidth(right);
        }

        private static int locatorWidth(TextRenderer tr, HudSyncData.RunnerHudEntry r) {
            if (!r.located) {
                return 0;
            }
            return 11 + tr.getWidth(locatorText(r));
        }

        private static String locatorText(HudSyncData.RunnerHudEntry r) {
            if (!r.hasBearing) {
                String dim = GuiText.dimensionLabel(r.otherDimension);
                return dim.isEmpty() ? GuiText.tr("top-manhunt.hud.tracker.other_dimension") : dim;
            }
            return r.distanceBlocks >= 0 ? GuiText.distance(r.distanceBlocks) : "";
        }

        private int livesWidth(TextRenderer tr, HudSyncData.RunnerHudEntry r) {
            if (r.eliminated) {
                return tr.getWidth(GuiText.tr("top-manhunt.hud.out"));
            }
            if (r.offline && (!showLives || r.lives < 0)) {
                return tr.getWidth(GuiText.tr("top-manhunt.hud.offline"));
            }
            if (!showLives || r.lives < 0) {
                return 0;
            }
            if (r.lives <= MAX_HEART_ICONS) {
                return r.lives * 8 + 1;
            }
            return 10 + tr.getWidth("×" + r.lives);
        }

        void render(MatrixStack m, TextRenderer tr, float playerYaw) {
            UiDraw.panel(m, 0, 0, width, height, UiDraw.HUD_BG, UiDraw.HUD_BORDER);
            UiDraw.fill(m, 1, 1, 3, height - 1, UiDraw.withAlpha(UiDraw.teamColor(hud.selfTeam), 0.9f));

            int left = PAD + 2;
            int right = width - PAD;
            int y = PAD;
            boolean first = true;

            if (showHeader) {
                tr.drawWithShadow(m, timerText, left, y, UiDraw.TEXT);
                if (!timerSuffix.isEmpty()) {
                    tr.drawWithShadow(m, timerSuffix, left + tr.getWidth(timerText), y, UiDraw.DIM);
                }
                int sw = tr.getWidth(stateText);
                int dotX = right - sw - 7;
                UiDraw.disc(m, dotX + 2.0f, y + 3.5f, 2.2f, stateColorPulse(), 12);
                tr.drawWithShadow(m, stateText, right - sw, y, stateColor);
                y += LINE;
                first = false;
            }

            if (showTracker) {
                y = divider(m, left, right, y, first);
                renderTracker(m, tr, left, y, playerYaw);
                y += 30;
                first = false;
            }

            if (showRunners) {
                y = divider(m, left, right, y, first);
                y = sectionHeader(m, tr, left, right, y, GuiText.tr("top-manhunt.hud.runners"), UiDraw.RUNNER, aliveCountText());
                for (HudSyncData.RunnerHudEntry r : hud.runners) {
                    renderRunnerRow(m, tr, left, right, y, r, playerYaw);
                    y += ROW;
                }
                first = false;
            }

            if (showHunters) {
                y = divider(m, left, right, y, first);
                y = sectionHeader(m, tr, left, right, y, GuiText.tr("top-manhunt.hud.hunters"), UiDraw.HUNTER,
                        Integer.toString(hud.hunters.size()));
                int shown = Math.min(MAX_HUNTER_ROWS, hud.hunters.size());
                for (int i = 0; i < shown; i++) {
                    String name = hud.hunters.get(i);
                    UiDraw.face(m, name, left, y, 8, false);
                    tr.drawWithShadow(m, name, left + 12, y, name.equals(selfName) ? UiDraw.ACCENT : UiDraw.TEXT);
                    y += ROW;
                }
                if (hud.hunters.size() > shown) {
                    tr.drawWithShadow(m, GuiText.tr("top-manhunt.hud.more", Integer.toString(hud.hunters.size() - shown)),
                            left + 12, y, UiDraw.DIM);
                }
            }
        }

        private int stateColorPulse() {
            if ("RUNNING".equals(hud.matchState) || "PAUSED".equals(hud.matchState)) {
                float a = 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 400.0);
                return UiDraw.withAlpha(stateColor, a);
            }
            return stateColor;
        }

        private static int divider(MatrixStack m, int left, int right, int y, boolean first) {
            if (first) {
                return y;
            }
            UiDraw.hLine(m, left, right, y + 1, UiDraw.DIVIDER);
            return y + 5;
        }

        private static int sectionHeader(MatrixStack m, TextRenderer tr, int left, int right, int y,
                                         String title, int color, String rightText) {
            tr.drawWithShadow(m, title, left, y, color);
            tr.drawWithShadow(m, rightText, right - tr.getWidth(rightText), y, UiDraw.DIM);
            return y + LINE + 1;
        }

        private void renderTracker(MatrixStack m, TextRenderer tr, int left, int y, float playerYaw) {
            float cx = left + DIAL / 2.0f;
            float cy = y + 15.0f;
            UiDraw.disc(m, cx, cy, 12.0f, 0x66000000, 28);
            UiDraw.ring(m, cx, cy, 11.4f, 12.4f, 0x38FFFFFF, 28);
            // Forward tick: the top of the dial is the direction you are facing.
            UiDraw.triangles(m, 0x88FFFFFF, cx - 1.6f, cy - 12.6f, cx + 1.6f, cy - 12.6f, cx, cy - 10.2f);

            if ("SPIN".equals(hud.trackerMode)) {
                float spin = (System.currentTimeMillis() % 1400L) / 1400.0f * 360.0f;
                UiDraw.needle(m, cx, cy, 9.0f, 3.0f, spin, UiDraw.WARN);
            } else if (hud.trackerHasBearing) {
                float bearing = preview ? (System.currentTimeMillis() % 9000L) / 9000.0f * 360.0f
                        : smoothBearing(hud.trackerBearingDegrees);
                float rel = preview ? bearing : HudMath.computeRelativeArrowAngle(bearing, playerYaw);
                int color = "LAST_PORTAL".equals(hud.trackerMode) ? UiDraw.PORTAL
                        : ("RUNNER".equals(hud.selfTeam) ? UiDraw.HUNTER : UiDraw.RUNNER);
                UiDraw.needle(m, cx, cy, 9.0f, 3.0f, rel, color);
            } else {
                UiDraw.disc(m, cx, cy, 2.0f, UiDraw.DIM, 10);
            }
            UiDraw.disc(m, cx, cy, 1.2f, 0xFF1A1D24, 8);

            int tx = left + DIAL + 6;
            tr.drawWithShadow(m, trackerLabel, tx, y, UiDraw.DIM);
            tr.drawWithShadow(m, trackerName, tx, y + LINE, trackerNameColor);
            if (!trackerSub.isEmpty()) {
                tr.drawWithShadow(m, trackerSub, tx, y + LINE * 2, trackerSubColor);
            }
        }

        private void renderRunnerRow(MatrixStack m, TextRenderer tr, int left, int right, int y,
                                     HudSyncData.RunnerHudEntry r, float playerYaw) {
            boolean dimmed = r.eliminated || r.offline;
            UiDraw.face(m, r.name, left, y, 8, dimmed);
            int nameColor = r.eliminated ? UiDraw.DIM
                    : (r.offline ? UiDraw.MUTED : (r.name.equals(selfName) ? UiDraw.ACCENT : UiDraw.TEXT));
            tr.drawWithShadow(m, r.name, left + 12, y, nameColor);
            if (r.located) {
                int gap = livesColumnWidth > 0 ? 6 : 0;
                renderLocator(m, tr, right - livesColumnWidth - gap - locatorWidth, y, r, playerYaw);
            }
            if (r.eliminated) {
                int nw = tr.getWidth(r.name);
                UiDraw.fill(m, left + 11, y + 4, left + 13 + nw, y + 5, UiDraw.withAlpha(UiDraw.DIM, 0.9f));
                String out = GuiText.tr("top-manhunt.hud.out");
                tr.drawWithShadow(m, out, right - tr.getWidth(out), y, UiDraw.DIM);
                return;
            }
            if (showLives && r.lives >= 0) {
                if (r.lives <= MAX_HEART_ICONS) {
                    int hx = right - (r.lives * 8 + 1);
                    for (int i = 0; i < r.lives; i++) {
                        UiDraw.heart(m, hx + i * 8, y - 1, true);
                    }
                } else {
                    String count = "×" + r.lives;
                    int cw = tr.getWidth(count);
                    UiDraw.heart(m, right - cw - 10, y - 1, true);
                    tr.drawWithShadow(m, count, right - cw, y, UiDraw.TEXT);
                }
            } else if (r.offline) {
                String off = GuiText.tr("top-manhunt.hud.offline");
                tr.drawWithShadow(m, off, right - tr.getWidth(off), y, UiDraw.WARN);
            }
        }
    }

    /** A teammate's direction (arrow relative to where you face) and distance, or the dimension they're in. */
    private static void renderLocator(MatrixStack m, TextRenderer tr, int x, int y,
                                      HudSyncData.RunnerHudEntry r, float playerYaw) {
        float cx = x + 4.0f;
        float cy = y + 3.5f;
        if (r.hasBearing) {
            float rel = HudMath.computeRelativeArrowAngle(r.bearingDegrees, playerYaw);
            UiDraw.needle(m, cx, cy, 4.5f, 2.2f, rel, UiDraw.RUNNER);
            tr.drawWithShadow(m, Panel.locatorText(r), x + 11, y, UiDraw.MUTED);
        } else {
            UiDraw.disc(m, cx, cy, 1.8f, UiDraw.PORTAL, 10);
            tr.drawWithShadow(m, Panel.locatorText(r), x + 11, y, UiDraw.PORTAL);
        }
    }

    private static float smoothBearing(float target) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 1.0f : Math.min(1.0f, (now - lastFrameNanos) / 1.0e9f);
        lastFrameNanos = now;
        if (Float.isNaN(smoothedBearing) || dt >= 0.5f) {
            smoothedBearing = target;
            return target;
        }
        float diff = target - smoothedBearing;
        while (diff > 180.0f) {
            diff -= 360.0f;
        }
        while (diff < -180.0f) {
            diff += 360.0f;
        }
        smoothedBearing += diff * Math.min(1.0f, dt * 10.0f);
        return smoothedBearing;
    }

    // ------------------------------------------------------------------
    // Top-center status pills
    // ------------------------------------------------------------------

    private static final class Pill {
        final String title;
        final int color;
        final List<String> lines = new ArrayList<String>();
        final List<Integer> lineColors = new ArrayList<Integer>();

        Pill(String title, int color) {
            this.title = title;
            this.color = color;
        }

        Pill line(String text, int color) {
            if (text != null && !text.isEmpty()) {
                lines.add(text);
                lineColors.add(Integer.valueOf(color));
            }
            return this;
        }
    }

    private static void renderPills(MatrixStack m, MinecraftClient client, HudSyncData hud, int screenW, int[] panelRect) {
        List<Pill> pills = new ArrayList<Pill>();
        String state = hud.matchState;

        if ("PAUSED".equals(state)) {
            Pill p = new Pill(GuiText.tr("top-manhunt.hud.pill.paused"), UiDraw.WARN);
            p.line(hud.pauseReason, UiDraw.MUTED);
            if (hud.offlineRunners != null && !hud.offlineRunners.isEmpty()) {
                p.line(GuiText.tr("top-manhunt.hud.pill.waiting_for", join(hud.offlineRunners, ", ")), UiDraw.HUNTER);
            }
            if (hud.resumeCountdownTicks > 0) {
                p.line(GuiText.tr("top-manhunt.hud.pill.resuming", GuiText.secondsCeil(hud.resumeCountdownTicks)), UiDraw.OK);
            }
            pills.add(p);
        } else if ("COUNTDOWN".equals(state)) {
            pills.add(new Pill(GuiText.tr("top-manhunt.hud.pill.starting", GuiText.secondsCeil(hud.phaseRemainingTicks)),
                    UiDraw.ACCENT));
        } else if ("HEAD_START".equals(state)) {
            String time = GuiText.clock(Math.max(20, hud.phaseRemainingTicks + 19));
            if ("HUNTER".equals(hud.selfTeam)) {
                pills.add(new Pill(GuiText.tr("top-manhunt.hud.pill.released_in", time), UiDraw.HUNTER)
                        .line(GuiText.tr("top-manhunt.hud.pill.head_start_hunter"), UiDraw.MUTED));
            } else if ("RUNNER".equals(hud.selfTeam)) {
                pills.add(new Pill(GuiText.tr("top-manhunt.hud.pill.head_start", time), UiDraw.RUNNER)
                        .line(GuiText.tr("top-manhunt.hud.pill.head_start_runner"), UiDraw.MUTED));
            } else {
                pills.add(new Pill(GuiText.tr("top-manhunt.hud.pill.head_start", time), UiDraw.ACCENT));
            }
        }

        if (hud.softBorderOutside) {
            Pill p = new Pill(GuiText.tr("top-manhunt.hud.pill.outside_border"), UiDraw.DANGER);
            if (hud.softBorderDamaging) {
                p.line(GuiText.tr("top-manhunt.hud.pill.border_damage", GuiText.grouped(hud.softBorderDistanceOutside)), UiDraw.DANGER);
            } else {
                p.line(GuiText.tr("top-manhunt.hud.pill.border_return",
                        GuiText.secondsCeil(hud.softBorderGraceRemainingTicks),
                        GuiText.grouped(hud.softBorderDistanceOutside)), UiDraw.TEXT);
            }
            pills.add(p);
        }

        if (hud.timeLimitEnabled && ("RUNNING".equals(state) || "HEAD_START".equals(state))) {
            long remaining = (long) hud.timeLimitMinutes * 60L * 20L - hud.elapsedMatchTicks;
            if (remaining > 0 && remaining <= 5L * 60L * 20L) {
                pills.add(new Pill(GuiText.tr("top-manhunt.hud.pill.time_left", GuiText.clock(remaining + 19)),
                        remaining <= 60L * 20L ? UiDraw.DANGER : UiDraw.WARN));
            }
        }

        if (pills.isEmpty()) {
            return;
        }

        TextRenderer tr = client.textRenderer;
        int y = 4 + bossBarInset(client);
        for (Pill pill : pills) {
            int w = tr.getWidth(pill.title);
            for (String line : pill.lines) {
                w = Math.max(w, tr.getWidth(line));
            }
            int boxW = w + 16;
            int boxH = 6 + 10 + pill.lines.size() * 10 + 2;
            int x = (screenW - boxW) / 2;

            if (panelRect != null && x < panelRect[2] && x + boxW > panelRect[0] && y < panelRect[3] && y + boxH > panelRect[1]) {
                // Overlaps the corner panel: center in the free horizontal span, or drop below the panel.
                boolean panelOnRight = panelRect[0] > screenW / 2;
                int freeLeft = panelOnRight ? 0 : panelRect[2];
                int freeRight = panelOnRight ? panelRect[0] : screenW;
                if (freeRight - freeLeft >= boxW + 8) {
                    x = freeLeft + (freeRight - freeLeft - boxW) / 2;
                } else {
                    y = panelRect[3] + 4;
                }
            }

            UiDraw.panel(m, x, y, x + boxW, y + boxH, 0xC80E1015, UiDraw.withAlpha(pill.color, 0.55f));
            UiDraw.fill(m, x + 1, y + 1, x + boxW - 1, y + 2, UiDraw.withAlpha(pill.color, 0.85f));
            int ty = y + 5;
            tr.drawWithShadow(m, pill.title, x + (boxW - tr.getWidth(pill.title)) / 2.0f, ty, pill.color);
            ty += 11;
            for (int i = 0; i < pill.lines.size(); i++) {
                String line = pill.lines.get(i);
                tr.drawWithShadow(m, line, x + (boxW - tr.getWidth(line)) / 2.0f, ty, pill.lineColors.get(i).intValue());
                ty += 10;
            }
            y += boxH + 3;
        }
    }

    private static int bossBarInset(MinecraftClient client) {
        try {
            int count = ((BossBarHudAccessor) client.inGameHud.getBossBarHud()).topmanhunt$getBossBars().size();
            return count <= 0 ? 0 : Math.min(count, 4) * 19 + 2;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    // ------------------------------------------------------------------
    // Preview (used by the HUD Layout screen)
    // ------------------------------------------------------------------

    /** Renders a sample panel at the configured position so players can see placement and scale. */
    public static void renderPreview(MatrixStack m, ClientConfig cfg, int screenW, int screenH) {
        MinecraftClient client = MinecraftClient.getInstance();
        String selfName = client.player != null ? client.player.getGameProfile().getName() : "You";
        HudSyncData sample = sampleData(selfName);
        Panel panel = Panel.build(client.textRenderer, sample, cfg, selfName, true);
        if (panel == null) {
            return;
        }
        int[] rect = drawPanelAtCorner(m, client, panel, cfg, screenW, screenH, 0.0f, false);
        String tag = GuiText.tr("top-manhunt.options.preview_tag");
        TextRenderer tr = client.textRenderer;
        int tw = tr.getWidth(tag) + 8;
        boolean top = cfg.hudCorner == ClientConfig.HudCorner.TOP_LEFT || cfg.hudCorner == ClientConfig.HudCorner.TOP_RIGHT;
        boolean leftSide = cfg.hudCorner == ClientConfig.HudCorner.TOP_LEFT || cfg.hudCorner == ClientConfig.HudCorner.BOTTOM_LEFT;
        int tx = leftSide ? rect[0] : rect[2] - tw;
        int ty = top ? rect[3] + 3 : rect[1] - 14;
        UiDraw.panel(m, tx, ty, tx + tw, ty + 11, 0xCC1B1F27, UiDraw.withAlpha(UiDraw.ACCENT, 0.6f));
        tr.drawWithShadow(m, tag, tx + 4, ty + 2, UiDraw.ACCENT);
    }

    private static HudSyncData sampleData(String selfName) {
        HudSyncData d = new HudSyncData();
        d.matchState = "RUNNING";
        d.elapsedMatchTicks = (12L * 60L + 34L) * 20L;
        d.selfTeam = "HUNTER";
        d.trackerActive = true;
        d.trackerMode = "SAME_DIMENSION";
        d.trackerTargetName = GuiText.tr("top-manhunt.options.sample_runner", "1");
        d.trackerHasBearing = true;
        d.trackerDistanceBlocks = 312;
        d.trackerTargetDimension = "minecraft:overworld";
        d.runners.add(new HudSyncData.RunnerHudEntry(GuiText.tr("top-manhunt.options.sample_runner", "1"), 3, false, false));
        d.runners.add(new HudSyncData.RunnerHudEntry(GuiText.tr("top-manhunt.options.sample_runner", "2"), 1, false, false));
        d.runners.add(new HudSyncData.RunnerHudEntry(GuiText.tr("top-manhunt.options.sample_runner", "3"), 0, true, false));
        d.hunters.add(selfName);
        d.hunters.add(GuiText.tr("top-manhunt.options.sample_hunter", "2"));
        return d;
    }

    private static String join(List<String> items, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : items) {
            if (s == null || s.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(s);
        }
        return sb.toString();
    }
}
