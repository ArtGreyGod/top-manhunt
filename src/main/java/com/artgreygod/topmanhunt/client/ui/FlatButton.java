package com.artgreygod.topmanhunt.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import net.minecraft.text.StringRenderable;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Flat, theme-consistent button used across the TOP Manhunt screens.
 */
@Environment(EnvType.CLIENT)
public class FlatButton extends ButtonWidget {
    public enum Style {
        /** Neutral control. */
        NORMAL,
        /** Confirm / go actions (green). */
        PRIMARY,
        /** Destructive actions (red). */
        DANGER,
        /** Tab header: text only with an underline when selected. */
        TAB,
        /** Segmented choice: filled with the accent color when selected. */
        SEGMENT,
        /** Borderless icon-ish button (scroll arrows, small inline actions). */
        GHOST
    }

    private final Style style;
    private boolean selected;
    private int accent = UiDraw.ACCENT;
    private int textColorOverride = 0;
    private List<StringRenderable> tooltip = Collections.emptyList();

    public FlatButton(int x, int y, int width, int height, String label, Style style, PressAction onPress) {
        super(x, y, width, height, new LiteralText(label), onPress);
        this.style = style;
    }

    public FlatButton selected(boolean selected) {
        this.selected = selected;
        return this;
    }

    public FlatButton accent(int color) {
        this.accent = color;
        return this;
    }

    public FlatButton textColor(int color) {
        this.textColorOverride = color;
        return this;
    }

    public FlatButton enabled(boolean enabled) {
        this.active = enabled;
        return this;
    }

    public FlatButton tooltip(String... lines) {
        List<StringRenderable> list = new ArrayList<StringRenderable>();
        for (String line : lines) {
            if (line != null && !line.isEmpty()) {
                list.add(new LiteralText(line));
            }
        }
        this.tooltip = list;
        return this;
    }

    public List<StringRenderable> getTooltipLines() {
        return tooltip;
    }

    /** Bounds check that also works while the button is inactive (vanilla's isMouseOver requires active). */
    public boolean isWithin(double mouseX, double mouseY) {
        return this.visible && mouseX >= this.x && mouseY >= this.y
                && mouseX < this.x + this.width && mouseY < this.y + this.height;
    }

    public boolean isSelected() {
        return selected;
    }

    @Override
    public void renderButton(MatrixStack m, int mouseX, int mouseY, float delta) {
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        boolean hover = this.active && this.isHovered();
        int x1 = this.x;
        int y1 = this.y;
        int x2 = this.x + this.width;
        int y2 = this.y + this.height;
        int textColor;

        switch (style) {
            case TAB: {
                if (selected) {
                    UiDraw.fill(m, x1, y2 - 2, x2, y2, accent);
                    textColor = UiDraw.TEXT;
                } else {
                    if (hover) {
                        UiDraw.fill(m, x1, y2 - 1, x2, y2, UiDraw.withAlpha(accent, 0.45f));
                    }
                    textColor = hover ? UiDraw.TEXT : UiDraw.MUTED;
                }
                break;
            }
            case SEGMENT: {
                if (selected) {
                    UiDraw.panel(m, x1, y1, x2, y2, UiDraw.withAlpha(accent, 0.30f), accent);
                    textColor = 0xFFFFFFFF;
                } else {
                    UiDraw.panel(m, x1, y1, x2, y2,
                            hover ? 0xFF2F3542 : 0xFF1F232C,
                            hover ? 0xFF4C5566 : 0xFF2E333E);
                    textColor = this.active ? (hover ? UiDraw.TEXT : UiDraw.MUTED) : UiDraw.DIM;
                }
                break;
            }
            case GHOST: {
                if (hover) {
                    UiDraw.roundRect(m, x1, y1, x2, y2, 0x22FFFFFF);
                }
                textColor = this.active ? (hover ? UiDraw.TEXT : UiDraw.MUTED) : UiDraw.DIM;
                break;
            }
            case PRIMARY:
            case DANGER: {
                int base = style == Style.PRIMARY ? 0xFF2B6B47 : 0xFF7A2C2C;
                int hov = style == Style.PRIMARY ? 0xFF348457 : 0xFF943636;
                int edge = style == Style.PRIMARY ? 0xFF46A26E : 0xFFB84A4A;
                if (!this.active) {
                    UiDraw.panel(m, x1, y1, x2, y2, 0xFF1B1F27, 0xFF262B35);
                    textColor = UiDraw.DIM;
                } else {
                    UiDraw.panel(m, x1, y1, x2, y2, hover ? hov : base, edge);
                    textColor = 0xFFFFFFFF;
                }
                break;
            }
            case NORMAL:
            default: {
                if (!this.active) {
                    UiDraw.panel(m, x1, y1, x2, y2, 0xFF1B1F27, 0xFF262B35);
                    textColor = UiDraw.DIM;
                } else {
                    UiDraw.panel(m, x1, y1, x2, y2,
                            hover ? 0xFF323946 : 0xFF262B35,
                            hover ? 0xFF5A6478 : 0xFF3A4150);
                    textColor = UiDraw.TEXT;
                }
                break;
            }
        }

        if (textColorOverride != 0 && this.active && !(style == Style.SEGMENT && selected)) {
            textColor = textColorOverride;
        }

        Text msg = this.getMessage();
        String label = tr.trimToWidth(msg.getString(), Math.max(4, this.width - 6));
        int textW = tr.getWidth(label);
        int ty = this.y + (this.height - 8) / 2 + (style == Style.TAB ? -1 : 0);
        tr.drawWithShadow(m, label, this.x + (this.width - textW) / 2.0f, ty, textColor);
    }
}
