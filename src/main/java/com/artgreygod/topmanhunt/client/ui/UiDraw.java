package com.artgreygod.topmanhunt.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * Shared drawing primitives and palette for the TOP Manhunt HUD and screens.
 */
@Environment(EnvType.CLIENT)
public final class UiDraw {
    // Palette
    public static final int TEXT = 0xFFE8EBF0;
    public static final int MUTED = 0xFF9AA3B2;
    public static final int DIM = 0xFF5F6775;
    public static final int ACCENT = 0xFFFFC94D;
    public static final int RUNNER = 0xFF5BD68A;
    public static final int HUNTER = 0xFFFF6B6B;
    public static final int SPECTATOR = 0xFF9AA4B5;
    public static final int OK = 0xFF5BD68A;
    public static final int WARN = 0xFFFFB648;
    public static final int DANGER = 0xFFFF5A5A;
    public static final int INFO = 0xFF6CB8FF;
    public static final int PORTAL = 0xFFC792EA;

    public static final int HUD_BG = 0xA00E1015;
    public static final int HUD_BORDER = 0x30FFFFFF;
    public static final int DIVIDER = 0x22FFFFFF;

    public static final int SCREEN_BG = 0xE8111318;
    public static final int SCREEN_BORDER = 0xFF2A2F39;
    public static final int ROW_HOVER = 0x14FFFFFF;
    public static final int ROW_ALT = 0x08FFFFFF;

    private UiDraw() {
    }

    public static int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 0xFF) * alpha)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    public static int teamColor(String team) {
        if ("RUNNER".equals(team)) {
            return RUNNER;
        }
        if ("HUNTER".equals(team)) {
            return HUNTER;
        }
        return SPECTATOR;
    }

    public static void fill(MatrixStack m, int x1, int y1, int x2, int y2, int color) {
        DrawableHelper.fill(m, x1, y1, x2, y2, color);
    }

    public static void hLine(MatrixStack m, int x1, int x2, int y, int color) {
        DrawableHelper.fill(m, x1, y, x2, y + 1, color);
    }

    /** Filled rectangle with 1px clipped corners. */
    public static void roundRect(MatrixStack m, int x1, int y1, int x2, int y2, int color) {
        DrawableHelper.fill(m, x1 + 1, y1, x2 - 1, y2, color);
        DrawableHelper.fill(m, x1, y1 + 1, x1 + 1, y2 - 1, color);
        DrawableHelper.fill(m, x2 - 1, y1 + 1, x2, y2 - 1, color);
    }

    /** Rounded panel: translucent fill plus a 1px outline that never overlaps the fill. */
    public static void panel(MatrixStack m, int x1, int y1, int x2, int y2, int bg, int border) {
        DrawableHelper.fill(m, x1 + 1, y1 + 1, x2 - 1, y2 - 1, bg);
        if ((border >>> 24) != 0) {
            DrawableHelper.fill(m, x1 + 1, y1, x2 - 1, y1 + 1, border);
            DrawableHelper.fill(m, x1 + 1, y2 - 1, x2 - 1, y2, border);
            DrawableHelper.fill(m, x1, y1 + 1, x1 + 1, y2 - 1, border);
            DrawableHelper.fill(m, x2 - 1, y1 + 1, x2, y2 - 1, border);
        }
    }

    /** Draws a player's face (with hat layer) using their loaded skin, or the default skin if unknown. */
    public static void face(MatrixStack m, String playerName, int x, int y, int size, boolean dimmed) {
        MinecraftClient client = MinecraftClient.getInstance();
        Identifier skin = DefaultSkinHelper.getTexture();
        ClientPlayNetworkHandler handler = client.getNetworkHandler();
        if (handler != null && playerName != null && !playerName.isEmpty()) {
            PlayerListEntry entry = handler.getPlayerListEntry(playerName);
            if (entry != null) {
                skin = entry.getSkinTexture();
            }
        }
        client.getTextureManager().bindTexture(skin);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.color4f(1.0f, 1.0f, 1.0f, 1.0f);
        DrawableHelper.drawTexture(m, x, y, size, size, 8.0f, 8.0f, 8, 8, 64, 64);
        DrawableHelper.drawTexture(m, x, y, size, size, 40.0f, 8.0f, 8, 8, 64, 64);
        RenderSystem.disableBlend();
        if (dimmed) {
            DrawableHelper.fill(m, x, y, x + size, y + size, 0x99101216);
        }
    }

    /** Vanilla heart sprite: full red heart, or the empty container when {@code full} is false. */
    public static void heart(MatrixStack m, int x, int y, boolean full) {
        MinecraftClient client = MinecraftClient.getInstance();
        client.getTextureManager().bindTexture(DrawableHelper.GUI_ICONS_TEXTURE);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.color4f(1.0f, 1.0f, 1.0f, 1.0f);
        DrawableHelper.drawTexture(m, x, y, 16.0f, 0.0f, 9, 9, 256, 256);
        if (full) {
            DrawableHelper.drawTexture(m, x, y, 52.0f, 0.0f, 9, 9, 256, 256);
        }
        RenderSystem.disableBlend();
    }

    /** Draws untextured triangles; {@code xy} holds 3 vertices (6 floats) per triangle. */
    public static void triangles(MatrixStack m, int color, float... xy) {
        Matrix4f mat = m.peek().getModel();
        int a = (color >>> 24) & 0xFF;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        RenderSystem.enableBlend();
        RenderSystem.disableTexture();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(GL11.GL_TRIANGLES, VertexFormats.POSITION_COLOR);
        for (int i = 0; i + 1 < xy.length; i += 2) {
            buf.vertex(mat, xy[i], xy[i + 1], 0.0f).color(r, g, b, a).next();
        }
        Tessellator.getInstance().draw();
        RenderSystem.enableCull();
        RenderSystem.enableTexture();
        RenderSystem.disableBlend();
    }

    public static void disc(MatrixStack m, float cx, float cy, float radius, int color, int segments) {
        float[] xy = new float[segments * 6];
        for (int i = 0; i < segments; i++) {
            double a0 = (Math.PI * 2.0 * i) / segments;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segments;
            int o = i * 6;
            xy[o] = cx;
            xy[o + 1] = cy;
            xy[o + 2] = cx + (float) (Math.cos(a0) * radius);
            xy[o + 3] = cy + (float) (Math.sin(a0) * radius);
            xy[o + 4] = cx + (float) (Math.cos(a1) * radius);
            xy[o + 5] = cy + (float) (Math.sin(a1) * radius);
        }
        triangles(m, color, xy);
    }

    public static void ring(MatrixStack m, float cx, float cy, float rIn, float rOut, int color, int segments) {
        float[] xy = new float[segments * 12];
        for (int i = 0; i < segments; i++) {
            double a0 = (Math.PI * 2.0 * i) / segments;
            double a1 = (Math.PI * 2.0 * (i + 1)) / segments;
            float ix0 = cx + (float) (Math.cos(a0) * rIn);
            float iy0 = cy + (float) (Math.sin(a0) * rIn);
            float ox0 = cx + (float) (Math.cos(a0) * rOut);
            float oy0 = cy + (float) (Math.sin(a0) * rOut);
            float ix1 = cx + (float) (Math.cos(a1) * rIn);
            float iy1 = cy + (float) (Math.sin(a1) * rIn);
            float ox1 = cx + (float) (Math.cos(a1) * rOut);
            float oy1 = cy + (float) (Math.sin(a1) * rOut);
            int o = i * 12;
            xy[o] = ix0;
            xy[o + 1] = iy0;
            xy[o + 2] = ox0;
            xy[o + 3] = oy0;
            xy[o + 4] = ox1;
            xy[o + 5] = oy1;
            xy[o + 6] = ix0;
            xy[o + 7] = iy0;
            xy[o + 8] = ox1;
            xy[o + 9] = oy1;
            xy[o + 10] = ix1;
            xy[o + 11] = iy1;
        }
        triangles(m, color, xy);
    }

    /**
     * Compass needle centered at (cx, cy) pointing "up" rotated clockwise by {@code angleDegrees}.
     * The tip half uses {@code tipColor} (shaded left/right), the tail half is neutral grey.
     */
    public static void needle(MatrixStack m, float cx, float cy, float length, float halfWidth, float angleDegrees, int tipColor) {
        double rad = Math.toRadians(angleDegrees);
        float cos = (float) Math.cos(rad);
        float sin = (float) Math.sin(rad);
        float[] tip = rot(0.0f, -length, cos, sin, cx, cy);
        float[] tail = rot(0.0f, length * 0.75f, cos, sin, cx, cy);
        float[] left = rot(-halfWidth, 0.0f, cos, sin, cx, cy);
        float[] right = rot(halfWidth, 0.0f, cos, sin, cx, cy);
        int tipDark = shade(tipColor, 0.72f);
        triangles(m, tipColor, tip[0], tip[1], left[0], left[1], cx, cy);
        triangles(m, tipDark, tip[0], tip[1], cx, cy, right[0], right[1]);
        triangles(m, 0xFFB9C0CC, tail[0], tail[1], cx, cy, left[0], left[1]);
        triangles(m, 0xFF7D8594, tail[0], tail[1], right[0], right[1], cx, cy);
    }

    private static float[] rot(float x, float y, float cos, float sin, float cx, float cy) {
        return new float[]{cx + x * cos - y * sin, cy + x * sin + y * cos};
    }

    /** Quad with per-corner colors (top-left, top-right, bottom-right, bottom-left), for gradients. */
    public static void gradient(MatrixStack m, int x1, int y1, int x2, int y2, int tl, int tr, int br, int bl) {
        Matrix4f mat = m.peek().getModel();
        RenderSystem.enableBlend();
        RenderSystem.disableTexture();
        RenderSystem.defaultBlendFunc();
        RenderSystem.shadeModel(GL11.GL_SMOOTH);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(GL11.GL_QUADS, VertexFormats.POSITION_COLOR);
        vertex(buf, mat, x2, y1, tr);
        vertex(buf, mat, x1, y1, tl);
        vertex(buf, mat, x1, y2, bl);
        vertex(buf, mat, x2, y2, br);
        Tessellator.getInstance().draw();
        RenderSystem.shadeModel(GL11.GL_FLAT);
        RenderSystem.enableTexture();
        RenderSystem.disableBlend();
    }

    private static void vertex(BufferBuilder buf, Matrix4f mat, float x, float y, int color) {
        buf.vertex(mat, x, y, 0.0f)
                .color((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, (color >>> 24) & 0xFF)
                .next();
    }

    /** Soft colored glow along all four screen edges (used for the soft-border warning). */
    public static void edgeVignette(MatrixStack m, int width, int height, int thickness, int color) {
        int clear = color & 0x00FFFFFF;
        gradient(m, 0, 0, width, thickness, color, color, clear, clear);
        gradient(m, 0, height - thickness, width, height, clear, clear, color, color);
        gradient(m, 0, 0, thickness, height, color, clear, clear, color);
        gradient(m, width - thickness, 0, width, height, clear, color, color, clear);
    }

    public static int shade(int color, float factor) {
        int a = (color >>> 24) & 0xFF;
        int r = Math.round(((color >> 16) & 0xFF) * factor);
        int g = Math.round(((color >> 8) & 0xFF) * factor);
        int b = Math.round((color & 0xFF) * factor);
        return (a << 24) | (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b);
    }
}
