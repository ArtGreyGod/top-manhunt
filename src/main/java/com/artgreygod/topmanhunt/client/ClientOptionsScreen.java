package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.config.ClientConfig;
import com.artgreygod.topmanhunt.net.HudSyncData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import net.minecraft.text.TranslatableText;

import java.util.Locale;

@Environment(EnvType.CLIENT)
public class ClientOptionsScreen extends Screen {
    private final Screen parent;

    public ClientOptionsScreen(Screen parent) {
        super(new TranslatableText("top-manhunt.client_options.title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        super.init();
        final ClientConfig cfg = ClientState.getClientConfig();
        cfg.validateAndSanitize();
        HudSyncData hud = ClientState.getHudData();

        int panelW = Math.min(440, this.width - 16);
        int leftX = (this.width - panelW) / 2;
        int topY = 30;
        int colW = Math.min(240, Math.max(180, panelW - 140));

        this.addButton(new ButtonWidget(leftX, topY, colW, 18,
                new LiteralText("HUD Corner: " + formatCorner(cfg.hudCorner)),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        ClientConfig.HudCorner[] values = ClientConfig.HudCorner.values();
                        int nextIdx = (cfg.hudCorner.ordinal() + 1) % values.length;
                        cfg.hudCorner = values[nextIdx];
                        ClientState.saveConfig();
                        init(client, width, height);
                    }
                }));

        int scaleY = topY + 22;
        this.addButton(new ButtonWidget(leftX, scaleY, 26, 18, new LiteralText("-"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        cfg.hudScale = Math.round((cfg.hudScale - 0.1f) * 10.0f) / 10.0f;
                        cfg.validateAndSanitize();
                        ClientState.saveConfig();
                        init(client, width, height);
                    }
                }));
        this.addButton(new ButtonWidget(leftX + colW - 26, scaleY, 26, 18, new LiteralText("+"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        cfg.hudScale = Math.round((cfg.hudScale + 0.1f) * 10.0f) / 10.0f;
                        cfg.validateAndSanitize();
                        ClientState.saveConfig();
                        init(client, width, height);
                    }
                }));

        int toggleTop = topY + 46;
        int toggleColW = (colW - 4) / 2;
        int rowStep = 20;

        addToggle(leftX, toggleTop, toggleColW, "Tracker", cfg.showTracker,
                hud != null && !hud.allowTracker, new Runnable() {
                    @Override public void run() { cfg.showTracker = !cfg.showTracker; }
                });
        addToggle(leftX + toggleColW + 4, toggleTop, toggleColW, "Distance", cfg.showDistance,
                hud != null && !hud.allowDistance, new Runnable() {
                    @Override public void run() { cfg.showDistance = !cfg.showDistance; }
                });

        addToggle(leftX, toggleTop + rowStep, toggleColW, "Dimension", cfg.showDimension,
                hud != null && !hud.allowDimension, new Runnable() {
                    @Override public void run() { cfg.showDimension = !cfg.showDimension; }
                });
        addToggle(leftX + toggleColW + 4, toggleTop + rowStep, toggleColW, "Lives", cfg.showLivesPanel,
                hud != null && !hud.allowLivesPanel, new Runnable() {
                    @Override public void run() { cfg.showLivesPanel = !cfg.showLivesPanel; }
                });

        addToggle(leftX, toggleTop + rowStep * 2, toggleColW, "Teams", cfg.showTeamList,
                hud != null && !hud.allowTeamList, new Runnable() {
                    @Override public void run() { cfg.showTeamList = !cfg.showTeamList; }
                });
        addToggle(leftX + toggleColW + 4, toggleTop + rowStep * 2, toggleColW, "Timer", cfg.showTimer,
                hud != null && !hud.allowTimer, new Runnable() {
                    @Override public void run() { cfg.showTimer = !cfg.showTimer; }
                });

        addToggle(leftX, toggleTop + rowStep * 3, colW, "Banners & Warnings", cfg.showWarnings,
                false, new Runnable() {
                    @Override public void run() { cfg.showWarnings = !cfg.showWarnings; }
                });

        int footerY = this.height - 26;
        this.addButton(new ButtonWidget(leftX, footerY, 110, 18, new LiteralText("Reset Defaults"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        cfg.resetDefaults();
                        ClientState.saveConfig();
                        init(client, width, height);
                    }
                }));

        this.addButton(new ButtonWidget(leftX + panelW - 90, footerY, 90, 18, new LiteralText("Done"),
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        onClose();
                    }
                }));
    }

    private void addToggle(
            int x,
            int y,
            int w,
            String label,
            boolean currentValue,
            boolean hostDisabled,
            final Runnable toggleAction
    ) {
        String text = label + ": " + (currentValue ? "ON" : "OFF") + (hostDisabled ? " *" : "");
        this.addButton(new ButtonWidget(x, y, w, 18, new LiteralText(text), new ButtonWidget.PressAction() {
            @Override
            public void onPress(ButtonWidget button) {
                toggleAction.run();
                ClientState.saveConfig();
                init(client, width, height);
            }
        }));
    }

    @Override
    public void render(MatrixStack matrices, int mouseX, int mouseY, float delta) {
        this.renderBackground(matrices);
        ClientConfig cfg = ClientState.getClientConfig();
        int panelW = Math.min(440, this.width - 16);
        int leftX = (this.width - panelW) / 2;
        int topY = 30;
        int colW = Math.min(240, Math.max(180, panelW - 140));

        DrawableHelper.fill(matrices, leftX - 4, 6, leftX + panelW + 4, this.height - 4, 0x77000000);
        drawCenteredString(matrices, this.textRenderer, "TOP Manhunt - HUD Layout Options", this.width / 2, 12, 0xFFFFFF);

        String scaleStr = String.format(Locale.ROOT, "HUD Scale: %.1fx", Float.valueOf(cfg.hudScale));
        drawCenteredString(matrices, this.textRenderer, scaleStr, leftX + colW / 2, topY + 27, 0xFFE082);

        int previewX = leftX + colW + 10;
        int previewW = panelW - colW - 10;
        if (previewW >= 70) {
            this.textRenderer.drawWithShadow(matrices, "Preview:", previewX, topY + 2, 0xFFB0BEC5);
            ManhuntHudRenderer.renderHudPreview(matrices, this.textRenderer, previewX, topY + 14, previewW, 96, cfg);
        }

        if (ClientState.getHudData() != null) {
            this.textRenderer.drawWithShadow(matrices, "* Host currently restricts this element", leftX, topY + 130, 0xFF9E9E9E);
        }

        super.render(matrices, mouseX, mouseY, delta);
    }

    @Override
    public void onClose() {
        ClientState.saveConfig();
        if (this.client != null) {
            this.client.openScreen(this.parent);
        }
    }

    private static String formatCorner(ClientConfig.HudCorner corner) {
        if (corner == null) {
            return "Top Right";
        }
        switch (corner) {
            case TOP_LEFT:
                return "Top Left";
            case BOTTOM_LEFT:
                return "Bottom Left";
            case BOTTOM_RIGHT:
                return "Bottom Right";
            case TOP_RIGHT:
            default:
                return "Top Right";
        }
    }
}
