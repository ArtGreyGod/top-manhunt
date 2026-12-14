package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.config.ClientConfig;
import com.artgreygod.topmanhunt.core.DeathRecord;
import com.artgreygod.topmanhunt.core.HudMath;
import com.artgreygod.topmanhunt.net.HudSyncData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.Window;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.math.Vector3f;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class ManhuntHudRenderer implements HudRenderCallback {
    private static final int COMPASS_BOX_SIZE = 24;
    private static final int PADDING = 6;
    private static final int LINE_STEP = 11;

    private static final class ColoredLine {
        final String text;
        final int color;

        ColoredLine(String text, int color) {
            this.text = text;
            this.color = color;
        }
    }

    @Override
    public void onHudRender(MatrixStack matrices, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.options.hudHidden || client.player == null || client.world == null) {
            return;
        }
        HudSyncData hud = ClientState.getHudData();
        if (hud == null || "LOBBY".equals(hud.matchState)) {
            return;
        }
        ClientConfig cfg = ClientState.getClientConfig();
        Window window = client.getWindow();
        int screenWidth = window.getScaledWidth();
        int screenHeight = window.getScaledHeight();
        TextRenderer tr = client.textRenderer;

        if (cfg.showWarnings) {
            renderTopBanners(matrices, tr, screenWidth, hud);
        }
        renderCornerPanel(matrices, client, tr, screenWidth, screenHeight, tickDelta, hud, cfg);
    }

    private void renderTopBanners(MatrixStack matrices, TextRenderer tr, int screenWidth, HudSyncData hud) {
        int bannerY = 10;
        if ("PAUSED".equals(hud.matchState)) {
            List<ColoredLine> lines = new ArrayList<ColoredLine>();
            lines.add(new ColoredLine("PAUSED", 0xFFFFD54F));
            if (hud.pauseReason != null && !hud.pauseReason.isEmpty()) {
                lines.add(new ColoredLine(hud.pauseReason, 0xFFE0E0E0));
            }
            if (hud.offlineRunners != null && !hud.offlineRunners.isEmpty()) {
                lines.add(new ColoredLine("Missing runner(s): " + joinStrings(hud.offlineRunners, ", "), 0xFFFF7043));
            }
            if (hud.resumeCountdownTicks > 0) {
                int secLeft = Math.max(1, (hud.resumeCountdownTicks + 19) / 20);
                lines.add(new ColoredLine("Resuming in " + secLeft + "s...", 0xFF81C784));
            }
            bannerY = drawCenteredBox(matrices, tr, screenWidth, bannerY, lines, 0xBB181408, 0xFFFFB300) + 6;
        } else if ("COUNTDOWN".equals(hud.matchState)) {
            int secLeft = Math.max(1, (hud.phaseRemainingTicks + 19) / 20);
            List<ColoredLine> lines = new ArrayList<ColoredLine>();
            lines.add(new ColoredLine("MATCH STARTING IN " + secLeft + "s", 0xFFFFD54F));
            bannerY = drawCenteredBox(matrices, tr, screenWidth, bannerY, lines, 0xAA101016, 0xFFFFD54F) + 6;
        } else if ("HEAD_START".equals(hud.matchState)) {
            int secLeft = Math.max(1, (hud.phaseRemainingTicks + 19) / 20);
            List<ColoredLine> lines = new ArrayList<ColoredLine>();
            String msg = "HUNTER".equals(hud.selfTeam)
                    ? "HEAD START: Hunters released in " + secLeft + "s"
                    : "HEAD START: " + secLeft + "s remaining";
            lines.add(new ColoredLine(msg, "HUNTER".equals(hud.selfTeam) ? 0xFFFF6E6E : 0xFFFFFF70));
            bannerY = drawCenteredBox(matrices, tr, screenWidth, bannerY, lines, 0xAA141010, 0xFFFF8A65) + 6;
        }

        if (hud.softBorderOutside) {
            List<ColoredLine> lines = new ArrayList<ColoredLine>();
            if (hud.softBorderDamaging) {
                lines.add(new ColoredLine("OUTSIDE BORDER (" + hud.softBorderDistanceOutside + "m) - TAKING DAMAGE!", 0xFFFF5252));
            } else {
                int secLeft = Math.max(1, (hud.softBorderGraceRemainingTicks + 19) / 20);
                lines.add(new ColoredLine("OUTSIDE BORDER (" + hud.softBorderDistanceOutside + "m) - Return within " + secLeft + "s", 0xFFFF8A80));
            }
            bannerY = drawCenteredBox(matrices, tr, screenWidth, bannerY, lines, 0xCC300808, 0xFFFF3B3B) + 6;
        }

        if (hud.timeLimitEnabled && ("RUNNING".equals(hud.matchState) || "HEAD_START".equals(hud.matchState))) {
            long limitTicks = (long) hud.timeLimitMinutes * 60L * 20L;
            long remainingTicks = limitTicks - hud.elapsedMatchTicks;
            if (remainingTicks > 0 && remainingTicks <= 5L * 60L * 20L) {
                List<ColoredLine> lines = new ArrayList<ColoredLine>();
                lines.add(new ColoredLine("TIME LIMIT: " + DeathRecord.formatTimestamp(remainingTicks) + " left", 0xFFFFAB40));
                drawCenteredBox(matrices, tr, screenWidth, bannerY, lines, 0xAA1E1208, 0xFFFFAB40);
            }
        }
    }

    private int drawCenteredBox(
            MatrixStack matrices,
            TextRenderer tr,
            int screenWidth,
            int topY,
            List<ColoredLine> lines,
            int bgColor,
            int borderColor
    ) {
        int maxW = 80;
        for (ColoredLine line : lines) {
            int w = tr.getWidth(line.text);
            if (w > maxW) {
                maxW = w;
            }
        }
        int boxW = maxW + PADDING * 2 + 6;
        int boxH = lines.size() * LINE_STEP + PADDING * 2 - 2;
        int x1 = (screenWidth - boxW) / 2;
        int y1 = topY;
        int x2 = x1 + boxW;
        int y2 = y1 + boxH;
        drawPanelRect(matrices, x1, y1, x2, y2, bgColor, borderColor);
        int textY = y1 + PADDING;
        for (ColoredLine line : lines) {
            int lw = tr.getWidth(line.text);
            tr.drawWithShadow(matrices, line.text, x1 + (boxW - lw) / 2.0f, textY, line.color);
            textY += LINE_STEP;
        }
        return y2;
    }

    private void renderCornerPanel(
            MatrixStack matrices,
            MinecraftClient client,
            TextRenderer tr,
            int screenWidth,
            int screenHeight,
            float tickDelta,
            HudSyncData hud,
            ClientConfig cfg
    ) {
        boolean showTracker = hud.allowTracker && hud.trackerActive && cfg.showTracker;
        boolean showTimer = hud.allowTimer && cfg.showTimer;
        boolean showLives = hud.allowLivesPanel && cfg.showLivesPanel;
        boolean showTeams = hud.allowTeamList && cfg.showTeamList;
        boolean showRunners = !hud.runners.isEmpty() && (showLives || showTeams);
        boolean showHunters = showTeams && !hud.hunters.isEmpty();

        if (!showTracker && !showTimer && !showRunners && !showHunters) {
            return;
        }

        List<ColoredLine> bodyLines = new ArrayList<ColoredLine>();
        if (showTimer) {
            String timerStr = DeathRecord.formatTimestamp(hud.elapsedMatchTicks);
            if (hud.timeLimitEnabled) {
                timerStr = timerStr + " / " + hud.timeLimitMinutes + "m";
            }
            String stateTag = "ENDED".equals(hud.matchState) ? " [ENDED]"
                    : ("PAUSED".equals(hud.matchState) ? " [PAUSED]" : "");
            bodyLines.add(new ColoredLine("Time: " + timerStr + stateTag, 0xFFFFF59D));
        }

        if (showRunners) {
            bodyLines.add(new ColoredLine(showTeams ? "Runners:" : "Lives:", 0xFF69F0AE));
            for (HudSyncData.RunnerHudEntry entry : hud.runners) {
                StringBuilder sb = new StringBuilder();
                sb.append(" ");
                sb.append(entry.name);
                if (entry.offline) {
                    sb.append(" (offline)");
                }
                int color;
                if (entry.eliminated) {
                    sb.append(" - OUT");
                    color = 0xFF9E9E9E;
                } else if (showLives && entry.lives >= 0) {
                    sb.append(" [").append(entry.lives).append(entry.lives == 1 ? " life]" : " lives]");
                    color = entry.lives == 1 ? 0xFFFF5252 : (entry.lives == 2 ? 0xFFFFD54F : 0xFFB9F6CA);
                } else {
                    color = 0xFFE0E0E0;
                }
                bodyLines.add(new ColoredLine(sb.toString(), color));
            }
        }

        if (showHunters) {
            bodyLines.add(new ColoredLine("Hunters (" + hud.hunters.size() + "):", 0xFFFF8A80));
            int shown = Math.min(6, hud.hunters.size());
            StringBuilder line = new StringBuilder(" ");
            for (int i = 0; i < shown; i++) {
                if (i > 0) {
                    line.append(", ");
                }
                line.append(hud.hunters.get(i));
            }
            if (hud.hunters.size() > shown) {
                line.append(" +").append(hud.hunters.size() - shown);
            }
            bodyLines.add(new ColoredLine(line.toString(), 0xFFFFCDD2));
        }

        String trackerTitle = "";
        String trackerSub = "";
        if (showTracker) {
            if ("NO_TARGET".equals(hud.trackerMode)) {
                trackerTitle = "Target: (none)";
            } else {
                trackerTitle = hud.trackerTargetName + (hud.trackerTargetOffline ? " (offline)" : "");
            }
            List<String> subParts = new ArrayList<String>();
            if (hud.allowDistance && cfg.showDistance && hud.trackerDistanceBlocks >= 0) {
                subParts.add(hud.trackerDistanceBlocks + "m");
            }
            if (hud.allowDimension && cfg.showDimension
                    && hud.trackerTargetDimension != null && !hud.trackerTargetDimension.isEmpty()) {
                subParts.add(HudMath.formatDimensionLabel(hud.trackerTargetDimension));
            }
            if ("LAST_PORTAL".equals(hud.trackerMode)) {
                subParts.add("Portal");
            } else if ("SPIN".equals(hud.trackerMode)) {
                subParts.add("Other dim");
            }
            trackerSub = joinStrings(subParts, " | ");
        }

        int contentWidth = 96;
        if (showTracker) {
            int tw = COMPASS_BOX_SIZE + 6 + Math.max(tr.getWidth(trackerTitle), tr.getWidth(trackerSub));
            if (tw > contentWidth) {
                contentWidth = tw;
            }
        }
        for (ColoredLine line : bodyLines) {
            int lw = tr.getWidth(line.text);
            if (lw > contentWidth) {
                contentWidth = lw;
            }
        }

        int trackerHeight = showTracker ? (COMPASS_BOX_SIZE + (bodyLines.isEmpty() ? 0 : 6)) : 0;
        int panelW = contentWidth + PADDING * 2;
        int panelH = PADDING * 2 + trackerHeight + bodyLines.size() * LINE_STEP - (bodyLines.isEmpty() ? 0 : 2);

        float scale = cfg.hudScale;
        int margin = 8;
        float scaledW = panelW * scale;
        float scaledH = panelH * scale;
        float originX;
        float originY;
        switch (cfg.hudCorner) {
            case TOP_LEFT:
                originX = margin;
                originY = margin;
                break;
            case BOTTOM_LEFT:
                originX = margin;
                originY = Math.max(margin, screenHeight - scaledH - margin);
                break;
            case BOTTOM_RIGHT:
                originX = Math.max(margin, screenWidth - scaledW - margin);
                originY = Math.max(margin, screenHeight - scaledH - margin);
                break;
            case TOP_RIGHT:
            default:
                originX = Math.max(margin, screenWidth - scaledW - margin);
                originY = margin;
                break;
        }

        matrices.push();
        matrices.translate(originX, originY, 0.0);
        matrices.scale(scale, scale, 1.0f);

        drawPanelRect(matrices, 0, 0, panelW, panelH, 0xAA101016, 0xFF3E4452);

        int yCursor = PADDING;
        if (showTracker) {
            int cx = PADDING + COMPASS_BOX_SIZE / 2;
            int cy = yCursor + COMPASS_BOX_SIZE / 2;
            drawPanelRect(matrices, PADDING, yCursor, PADDING + COMPASS_BOX_SIZE, yCursor + COMPASS_BOX_SIZE,
                    0xFF191B24, 0xFF565E70);

            if ("SPIN".equals(hud.trackerMode)) {
                float spinAngle = (float) ((System.currentTimeMillis() % 1000L) * 0.36);
                drawArrow(matrices, cx, cy, spinAngle, 0xFFFFB74D);
            } else if (hud.trackerHasBearing) {
                float playerYaw = client.player.getYaw(tickDelta);
                float relAngle = HudMath.computeRelativeArrowAngle(hud.trackerBearingDegrees, playerYaw);
                int arrowColor = "LAST_PORTAL".equals(hud.trackerMode) ? 0xFFCE93D8 : 0xFF69F0AE;
                drawArrow(matrices, cx, cy, relAngle, arrowColor);
            } else {
                DrawableHelper.fill(matrices, cx - 2, cy - 2, cx + 2, cy + 2, 0xFF757575);
            }

            int textX = PADDING + COMPASS_BOX_SIZE + 6;
            int titleColor = hud.trackerTargetOffline ? 0xFFFFD54F : 0xFFFFFFFF;
            tr.drawWithShadow(matrices, trackerTitle, textX, yCursor + 2, titleColor);
            if (!trackerSub.isEmpty()) {
                tr.drawWithShadow(matrices, trackerSub, textX, yCursor + 13, 0xFFB0BEC5);
            }
            yCursor += trackerHeight;
        }

        for (ColoredLine line : bodyLines) {
            tr.drawWithShadow(matrices, line.text, PADDING, yCursor, line.color);
            yCursor += LINE_STEP;
        }

        matrices.pop();
    }

    private static void drawArrow(MatrixStack matrices, int cx, int cy, float angleDegrees, int color) {
        matrices.push();
        matrices.translate(cx, cy, 0.0);
        matrices.multiply(Vector3f.POSITIVE_Z.getDegreesQuaternion(angleDegrees));
        DrawableHelper.fill(matrices, -1, -6, 1, 6, color);
        DrawableHelper.fill(matrices, -2, -5, 2, -3, color);
        DrawableHelper.fill(matrices, -3, -3, 3, -1, color);
        DrawableHelper.fill(matrices, -1, -8, 1, -6, 0xFFFFFFFF);
        matrices.pop();
    }

    private static void drawPanelRect(
            MatrixStack matrices,
            int x1,
            int y1,
            int x2,
            int y2,
            int bgColor,
            int borderColor
    ) {
        DrawableHelper.fill(matrices, x1, y1, x2, y2, bgColor);
        DrawableHelper.fill(matrices, x1, y1, x2, y1 + 1, borderColor);
        DrawableHelper.fill(matrices, x1, y2 - 1, x2, y2, borderColor);
        DrawableHelper.fill(matrices, x1, y1, x1 + 1, y2, borderColor);
        DrawableHelper.fill(matrices, x2 - 1, y1, x2, y2, borderColor);
    }

    private static String joinStrings(List<String> items, String sep) {
        if (items == null || items.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(sep);
            }
            sb.append(items.get(i));
        }
        return sb.toString();
    }

    public static void renderHudPreview(
            MatrixStack matrices,
            TextRenderer tr,
            int boxX,
            int boxY,
            int boxW,
            int boxH,
            ClientConfig cfg
    ) {
        drawPanelRect(matrices, boxX, boxY, boxX + boxW, boxY + boxH, 0xFF141720, 0xFF455A64);
        int baseW = 72;
        int baseH = 44;
        int previewW = Math.max(36, Math.min(boxW - 16, Math.round(baseW * (cfg.hudScale * 0.55f))));
        int previewH = Math.max(20, Math.min(boxH - 16, Math.round(baseH * (cfg.hudScale * 0.55f))));
        int pad = 6;
        int px;
        int py;
        switch (cfg.hudCorner) {
            case TOP_LEFT:
                px = boxX + pad;
                py = boxY + pad;
                break;
            case BOTTOM_LEFT:
                px = boxX + pad;
                py = boxY + boxH - previewH - pad;
                break;
            case BOTTOM_RIGHT:
                px = boxX + boxW - previewW - pad;
                py = boxY + boxH - previewH - pad;
                break;
            case TOP_RIGHT:
            default:
                px = boxX + boxW - previewW - pad;
                py = boxY + pad;
                break;
        }
        drawPanelRect(matrices, px, py, px + previewW, py + previewH, 0xCC1E2633, 0xFF69F0AE);
        tr.drawWithShadow(matrices, "HUD", px + 4, py + 4, 0xFFFFFFFF);
    }
}
