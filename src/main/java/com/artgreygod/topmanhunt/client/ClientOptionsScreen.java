package com.artgreygod.topmanhunt.client;

import com.artgreygod.topmanhunt.client.ui.FlatButton;
import com.artgreygod.topmanhunt.client.ui.FlatSlider;
import com.artgreygod.topmanhunt.client.ui.GuiText;
import com.artgreygod.topmanhunt.client.ui.UiDraw;
import com.artgreygod.topmanhunt.config.ClientConfig;
import com.artgreygod.topmanhunt.net.HudSyncData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.TranslatableText;

import java.util.Locale;

/**
 * Per-player HUD layout: corner, scale and which allowed elements to show. Changes apply live.
 */
@Environment(EnvType.CLIENT)
public class ClientOptionsScreen extends Screen {
    private static final int CARD_W = 232;
    private static final int CARD_H = 228;

    private final Screen parent;
    private int cardX;
    private int cardY;

    public ClientOptionsScreen(Screen parent) {
        super(new TranslatableText("top-manhunt.client_options.title"));
        this.parent = parent;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private interface Toggle {
        boolean get(ClientConfig c);

        void flip(ClientConfig c);
    }

    @Override
    protected void init() {
        super.init();
        final ClientConfig cfg = ClientState.getClientConfig();
        cfg.validateAndSanitize();
        HudSyncData hud = ClientState.getHudData();

        // Dock the card on the side opposite the HUD so the live preview stays visible.
        boolean hudOnRight = cfg.hudCorner == ClientConfig.HudCorner.TOP_RIGHT
                || cfg.hudCorner == ClientConfig.HudCorner.BOTTOM_RIGHT;
        int side = Math.max(8, Math.min(24, (this.width - CARD_W) / 2));
        cardX = hudOnRight ? side : this.width - CARD_W - side;
        cardY = Math.max(6, (this.height - CARD_H) / 2);
        int inner = cardX + 10;
        int innerW = CARD_W - 20;
        int half = (innerW - 4) / 2;

        // Position (2x2 grid mirroring the screen corners)
        int posY = cardY + 44;
        addCorner(inner, posY, half, ClientConfig.HudCorner.TOP_LEFT, "top-manhunt.options.corner.top_left");
        addCorner(inner + half + 4, posY, half, ClientConfig.HudCorner.TOP_RIGHT, "top-manhunt.options.corner.top_right");
        addCorner(inner, posY + 20, half, ClientConfig.HudCorner.BOTTOM_LEFT, "top-manhunt.options.corner.bottom_left");
        addCorner(inner + half + 4, posY + 20, half, ClientConfig.HudCorner.BOTTOM_RIGHT, "top-manhunt.options.corner.bottom_right");

        // Scale
        int scaleY = posY + 56;
        this.addButton(new FlatSlider(inner, scaleY, innerW, 16, ClientConfig.MIN_SCALE, ClientConfig.MAX_SCALE, 0.05,
                cfg.hudScale,
                new FlatSlider.Formatter() {
                    @Override
                    public String format(double value) {
                        return GuiText.tr("top-manhunt.options.scale_value",
                                String.format(Locale.ROOT, "%.2f", Double.valueOf(value)).replaceAll("0$", ""));
                    }
                },
                new FlatSlider.Listener() {
                    @Override
                    public void onChanged(double value) {
                        cfg.hudScale = (float) value;
                        cfg.validateAndSanitize();
                    }
                }));

        // Element toggles
        int elY = scaleY + 36;
        int third = (innerW - 8) / 3;
        addToggle(inner, elY, third, "top-manhunt.options.element.timer", hud == null || hud.allowTimer, new Toggle() {
            public boolean get(ClientConfig c) { return c.showTimer; }
            public void flip(ClientConfig c) { c.showTimer = !c.showTimer; }
        });
        addToggle(inner + third + 4, elY, third, "top-manhunt.options.element.tracker", hud == null || hud.allowTracker, new Toggle() {
            public boolean get(ClientConfig c) { return c.showTracker; }
            public void flip(ClientConfig c) { c.showTracker = !c.showTracker; }
        });
        addToggle(inner + (third + 4) * 2, elY, third, "top-manhunt.options.element.distance", hud == null || hud.allowDistance, new Toggle() {
            public boolean get(ClientConfig c) { return c.showDistance; }
            public void flip(ClientConfig c) { c.showDistance = !c.showDistance; }
        });
        addToggle(inner, elY + 20, third, "top-manhunt.options.element.dimension", hud == null || hud.allowDimension, new Toggle() {
            public boolean get(ClientConfig c) { return c.showDimension; }
            public void flip(ClientConfig c) { c.showDimension = !c.showDimension; }
        });
        addToggle(inner + third + 4, elY + 20, third, "top-manhunt.options.element.lives", hud == null || hud.allowLivesPanel, new Toggle() {
            public boolean get(ClientConfig c) { return c.showLivesPanel; }
            public void flip(ClientConfig c) { c.showLivesPanel = !c.showLivesPanel; }
        });
        addToggle(inner + (third + 4) * 2, elY + 20, third, "top-manhunt.options.element.teams", hud == null || hud.allowTeamList, new Toggle() {
            public boolean get(ClientConfig c) { return c.showTeamList; }
            public void flip(ClientConfig c) { c.showTeamList = !c.showTeamList; }
        });
        addToggle(inner, elY + 40, innerW, "top-manhunt.options.element.warnings", true, new Toggle() {
            public boolean get(ClientConfig c) { return c.showWarnings; }
            public void flip(ClientConfig c) { c.showWarnings = !c.showWarnings; }
        });

        // Footer
        int footY = cardY + CARD_H - 24;
        this.addButton(new FlatButton(inner, footY, half, 16, GuiText.tr("top-manhunt.options.reset"), FlatButton.Style.NORMAL,
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        cfg.resetDefaults();
                        ClientState.saveConfig();
                        init(client, width, height);
                    }
                }));
        this.addButton(new FlatButton(inner + half + 4, footY, half, 16, GuiText.tr("top-manhunt.gui.done"), FlatButton.Style.PRIMARY,
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        onClose();
                    }
                }));
    }

    private void addCorner(int x, int y, int w, final ClientConfig.HudCorner corner, String labelKey) {
        final ClientConfig cfg = ClientState.getClientConfig();
        this.addButton(new FlatButton(x, y, w, 16, GuiText.tr(labelKey), FlatButton.Style.SEGMENT,
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        cfg.hudCorner = corner;
                        ClientState.saveConfig();
                        init(client, width, height);
                    }
                }).selected(cfg.hudCorner == corner));
    }

    private void addToggle(int x, int y, int w, String labelKey, boolean allowedByHost, final Toggle toggle) {
        final ClientConfig cfg = ClientState.getClientConfig();
        FlatButton b = new FlatButton(x, y, w, 16, GuiText.tr(labelKey), FlatButton.Style.SEGMENT,
                new ButtonWidget.PressAction() {
                    @Override
                    public void onPress(ButtonWidget button) {
                        toggle.flip(cfg);
                        ClientState.saveConfig();
                        init(client, width, height);
                    }
                });
        b.selected(allowedByHost && toggle.get(cfg)).accent(UiDraw.OK).enabled(allowedByHost);
        if (!allowedByHost) {
            b.tooltip(GuiText.tr("top-manhunt.options.host_disabled"));
        } else {
            b.tooltip(GuiText.tr(toggle.get(cfg) ? "top-manhunt.options.tooltip.shown" : "top-manhunt.options.tooltip.hidden"));
        }
        this.addButton(b);
    }

    @Override
    public void render(MatrixStack m, int mouseX, int mouseY, float delta) {
        ClientConfig cfg = ClientState.getClientConfig();
        HudSyncData hud = ClientState.getHudData();
        boolean liveHudVisible = hud != null && !"LOBBY".equals(hud.matchState);
        // Light dim so the world (and the live HUD, during a match) stays visible behind the card.
        UiDraw.fill(m, 0, 0, this.width, this.height, 0x55000000);
        if (!liveHudVisible) {
            ManhuntHudRenderer.renderPreview(m, cfg, this.width, this.height);
        }

        UiDraw.panel(m, cardX, cardY, cardX + CARD_W, cardY + CARD_H, UiDraw.SCREEN_BG, UiDraw.SCREEN_BORDER);
        UiDraw.fill(m, cardX + 1, cardY + 1, cardX + CARD_W - 1, cardY + 2, UiDraw.withAlpha(UiDraw.ACCENT, 0.8f));
        int inner = cardX + 10;
        this.textRenderer.drawWithShadow(m, GuiText.tr("top-manhunt.client_options.title"), inner, cardY + 9, UiDraw.TEXT);
        String hint = GuiText.tr(liveHudVisible ? "top-manhunt.options.hint_live" : "top-manhunt.options.hint_preview");
        this.textRenderer.drawWithShadow(m, this.textRenderer.trimToWidth(hint, CARD_W - 20), inner, cardY + 20, UiDraw.DIM);

        int posY = cardY + 44;
        sectionLabel(m, GuiText.tr("top-manhunt.options.section.position"), inner, posY - 11);
        sectionLabel(m, GuiText.tr("top-manhunt.options.section.scale"), inner, posY + 46);
        sectionLabel(m, GuiText.tr("top-manhunt.options.section.elements"), inner, posY + 82);

        super.render(m, mouseX, mouseY, delta);

        for (Element e : this.children()) {
            if (e instanceof FlatButton) {
                FlatButton b = (FlatButton) e;
                if (b.isWithin(mouseX, mouseY) && !b.getTooltipLines().isEmpty()) {
                    this.renderTooltip(m, b.getTooltipLines(), mouseX, mouseY);
                }
            }
        }
    }

    private void sectionLabel(MatrixStack m, String text, int x, int y) {
        this.textRenderer.drawWithShadow(m, text, x, y, UiDraw.MUTED);
    }

    @Override
    public void onClose() {
        ClientState.saveConfig();
        if (this.client != null) {
            this.client.openScreen(this.parent);
        }
    }
}
