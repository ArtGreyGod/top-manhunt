package com.artgreygod.topmanhunt.client.ui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;

/**
 * Flat-styled slider mapping 0..1 onto a stepped numeric range.
 */
@Environment(EnvType.CLIENT)
public class FlatSlider extends SliderWidget {
    public interface Listener {
        void onChanged(double value);
    }

    public interface Formatter {
        String format(double value);
    }

    private final double min;
    private final double max;
    private final double step;
    private final Listener listener;
    private final Formatter formatter;

    public FlatSlider(int x, int y, int width, int height, double min, double max, double step, double current,
                      Formatter formatter, Listener listener) {
        super(x, y, width, height, LiteralText.EMPTY, (clamp(current, min, max) - min) / (max - min));
        this.min = min;
        this.max = max;
        this.step = step;
        this.formatter = formatter;
        this.listener = listener;
        updateMessage();
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    public double getMappedValue() {
        double raw = min + this.value * (max - min);
        double stepped = Math.round(raw / step) * step;
        return clamp(stepped, min, max);
    }

    @Override
    protected void updateMessage() {
        this.setMessage(new LiteralText(formatter.format(getMappedValue())));
    }

    @Override
    protected void applyValue() {
        listener.onChanged(getMappedValue());
    }

    @Override
    public void renderButton(MatrixStack m, int mouseX, int mouseY, float delta) {
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        boolean hover = this.isHovered();
        int x1 = this.x;
        int y1 = this.y;
        int x2 = this.x + this.width;
        int y2 = this.y + this.height;
        UiDraw.panel(m, x1, y1, x2, y2, hover ? 0xFF262B35 : 0xFF1F232C, hover ? 0xFF4C5566 : 0xFF2E333E);
        double shown = (getMappedValue() - min) / (max - min);
        int fillTo = x1 + 1 + (int) Math.round((this.width - 2) * shown);
        UiDraw.fill(m, x1 + 1, y1 + 1, fillTo, y2 - 1, UiDraw.withAlpha(UiDraw.ACCENT, 0.22f));
        int knobX = Math.max(x1 + 1, Math.min(x2 - 5, fillTo - 2));
        UiDraw.roundRect(m, knobX, y1 + 1, knobX + 4, y2 - 1, hover ? 0xFFFFD87A : UiDraw.ACCENT);
        String label = this.getMessage().getString();
        tr.drawWithShadow(m, label, x1 + (this.width - tr.getWidth(label)) / 2.0f, y1 + (this.height - 8) / 2.0f, UiDraw.TEXT);
    }
}
