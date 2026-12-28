package dev.controlcraft.gui.theme;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Custom interactive 360-degree radial Hue/Saturation circular color wheel
 * with dedicated Brightness/Value and Alpha/Opacity linear sliders.
 * Pure Minecraft 26.2 GuiGraphicsExtractor rendering with zero external dependencies.
 */
public class CircularColorWheelWidget {
    private int cx, cy, radius;
    private int valBarX, valBarY, valBarW, valBarH;
    private int alphaBarX, alphaBarY, alphaBarW, alphaBarH;

    private float hue = 0.52f;        // 0..1 (0..360 deg)
    private float saturation = 0.90f; // 0..1
    private float brightness = 1.0f;  // 0..1
    private float alpha = 1.0f;       // 0..1

    private boolean draggingWheel = false;
    private boolean draggingVal = false;
    private boolean draggingAlpha = false;

    public void layout(int cx, int cy, int radius, int valBarX, int valBarY, int valBarW, int valBarH,
                       int alphaBarX, int alphaBarY, int alphaBarW, int alphaBarH) {
        this.cx = cx;
        this.cy = cy;
        this.radius = radius;
        this.valBarX = valBarX;
        this.valBarY = valBarY;
        this.valBarW = valBarW;
        this.valBarH = valBarH;
        this.alphaBarX = alphaBarX;
        this.alphaBarY = alphaBarY;
        this.alphaBarW = alphaBarW;
        this.alphaBarH = alphaBarH;
    }

    public void setArgb(int argb) {
        int a = (argb >>> 24) & 0xFF;
        float[] hsb = ControlTheme.rgbToHsb(argb);
        this.hue = hsb[0];
        this.saturation = hsb[1];
        this.brightness = hsb[2];
        this.alpha = a / 255.0f;
    }

    public int getArgb() {
        int rgb = ControlTheme.hsbToRgb(hue, saturation, brightness) & 0x00FFFFFF;
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0f)));
        return (a << 24) | rgb;
    }

    public float getHue() { return hue; }
    public float getSaturation() { return saturation; }
    public float getBrightness() { return brightness; }
    public float getAlpha() { return alpha; }

    public int getRed() { return (getArgb() >>> 16) & 0xFF; }
    public int getGreen() { return (getArgb() >>> 8) & 0xFF; }
    public int getBlue() { return getArgb() & 0xFF; }
    public int getAlphaByte() { return (getArgb() >>> 24) & 0xFF; }

    public void setRgbaBytes(int r, int g, int b, int a) {
        r = Math.max(0, Math.min(255, r));
        g = Math.max(0, Math.min(255, g));
        b = Math.max(0, Math.min(255, b));
        a = Math.max(0, Math.min(255, a));
        int argb = (a << 24) | (r << 16) | (g << 8) | b;
        setArgb(argb);
    }

    public void render(GuiGraphicsExtractor g) {
        // 1. Subtle outer rim behind the circular wheel
        int rimR = radius + 3;
        for (int dy = -rimR; dy <= rimR; dy += 2) {
            int half = (int) Math.sqrt(Math.max(0, rimR * rimR - dy * dy));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 2, 0xFF2B3A4F);
        }

        // 2. Smooth 360-degree radial Hue x Saturation wheel rendered in 3x3 pixel tiles
        int step = 3;
        int rSq = radius * radius;
        for (int dy = -radius; dy <= radius; dy += step) {
            for (int dx = -radius; dx <= radius; dx += step) {
                int distSq = dx * dx + dy * dy;
                if (distSq > rSq) continue;
                double dist = Math.sqrt(distSq);
                float sat = (float) Math.min(1.0, dist / Math.max(1.0, radius));
                double angle = Math.atan2(dy, dx); // -PI..PI
                float h = (float) ((angle + Math.PI) / (2.0 * Math.PI));
                int rgb = ControlTheme.hsbToRgb(h, sat, brightness) & 0x00FFFFFF;
                g.fill(cx + dx, cy + dy, cx + dx + step, cy + dy + step, 0xFF000000 | rgb);
            }
        }

        // 3. Crosshair indicator on the active wheel coordinate
        double activeAngle = (hue * 2.0 * Math.PI) - Math.PI;
        int px = cx + (int) Math.round(Math.cos(activeAngle) * saturation * radius);
        int py = cy + (int) Math.round(Math.sin(activeAngle) * saturation * radius);
        g.fill(px - 5, py - 5, px + 6, py + 6, 0xFF000000);
        g.fill(px - 4, py - 4, px + 5, py + 5, 0xFFFFFFFF);
        g.fill(px - 2, py - 2, px + 3, py + 3, 0xFF000000 | (getArgb() & 0x00FFFFFF));

        // 4. Brightness / Value vertical bar
        UiRenderer.drawPanel(g, valBarX - 1, valBarY - 1, valBarW + 2, valBarH + 2, 0xFF0B111B, 0xFF3C5275);
        for (int i = 0; i < valBarH; i += 2) {
            float v = 1.0f - (i / (float) Math.max(1, valBarH - 1));
            int rgb = ControlTheme.hsbToRgb(hue, saturation, v) & 0x00FFFFFF;
            g.fill(valBarX, valBarY + i, valBarX + valBarW, Math.min(valBarY + valBarH, valBarY + i + 2), 0xFF000000 | rgb);
        }
        int vy = valBarY + (int) ((1.0f - brightness) * Math.max(1, valBarH - 1));
        g.fill(valBarX - 2, vy - 1, valBarX + valBarW + 2, vy + 2, 0xFFFFFFFF);

        // 5. Alpha / Opacity vertical bar with checkerboard backing
        UiRenderer.drawPanel(g, alphaBarX - 1, alphaBarY - 1, alphaBarW + 2, alphaBarH + 2, 0xFF0B111B, 0xFF3C5275);
        int pureRgb = getArgb() & 0x00FFFFFF;
        for (int i = 0; i < alphaBarH; i += 4) {
            boolean flip = ((i / 4) % 2) == 0;
            int halfW = alphaBarW / 2;
            g.fill(alphaBarX, alphaBarY + i, alphaBarX + halfW, Math.min(alphaBarY + alphaBarH, alphaBarY + i + 4),
                    flip ? 0xFF334155 : 0xFF1E293B);
            g.fill(alphaBarX + halfW, alphaBarY + i, alphaBarX + alphaBarW, Math.min(alphaBarY + alphaBarH, alphaBarY + i + 4),
                    flip ? 0xFF1E293B : 0xFF334155);
            float a = 1.0f - (i / (float) Math.max(1, alphaBarH - 1));
            int aByte = Math.max(0, Math.min(255, Math.round(a * 255.0f)));
            g.fill(alphaBarX, alphaBarY + i, alphaBarX + alphaBarW, Math.min(alphaBarY + alphaBarH, alphaBarY + i + 4),
                    (aByte << 24) | pureRgb);
        }
        int ay = alphaBarY + (int) ((1.0f - alpha) * Math.max(1, alphaBarH - 1));
        g.fill(alphaBarX - 2, ay - 1, alphaBarX + alphaBarW + 2, ay + 2, 0xFFFFFFFF);
    }

    public boolean mouseClicked(double mx, double my) {
        double dx = mx - cx;
        double dy = my - cy;
        if (dx * dx + dy * dy <= (radius + 4) * (radius + 4)) {
            draggingWheel = true;
            updateFromWheel(mx, my);
            return true;
        }
        if (UiRenderer.isInside(mx, my, valBarX - 2, valBarY, valBarW + 4, valBarH)) {
            draggingVal = true;
            updateFromVal(my);
            return true;
        }
        if (UiRenderer.isInside(mx, my, alphaBarX - 2, alphaBarY, alphaBarW + 4, alphaBarH)) {
            draggingAlpha = true;
            updateFromAlpha(my);
            return true;
        }
        return false;
    }

    public boolean mouseDragged(double mx, double my) {
        if (draggingWheel) {
            updateFromWheel(mx, my);
            return true;
        }
        if (draggingVal) {
            updateFromVal(my);
            return true;
        }
        if (draggingAlpha) {
            updateFromAlpha(my);
            return true;
        }
        return false;
    }

    public boolean mouseReleased() {
        boolean changed = draggingWheel || draggingVal || draggingAlpha;
        draggingWheel = false;
        draggingVal = false;
        draggingAlpha = false;
        return changed;
    }

    private void updateFromWheel(double mx, double my) {
        double dx = mx - cx;
        double dy = my - cy;
        double dist = Math.sqrt(dx * dx + dy * dy);
        this.saturation = (float) Math.max(0.0, Math.min(1.0, dist / Math.max(1.0, radius)));
        double angle = Math.atan2(dy, dx);
        this.hue = (float) ((angle + Math.PI) / (2.0 * Math.PI));
    }

    private void updateFromVal(double my) {
        double norm = (my - valBarY) / Math.max(1.0, valBarH - 1);
        this.brightness = (float) Math.max(0.0, Math.min(1.0, 1.0 - norm));
    }

    private void updateFromAlpha(double my) {
        double norm = (my - alphaBarY) / Math.max(1.0, alphaBarH - 1);
        this.alpha = (float) Math.max(0.0, Math.min(1.0, 1.0 - norm));
    }
}
