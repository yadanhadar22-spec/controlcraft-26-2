package dev.controlcraft.gui.theme;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class UiRenderer {
    private UiRenderer() {}

    public static void drawPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        if (w <= 0 || h <= 0) return;
        g.fill(x, y, x + w, y + h, bg);
        g.fill(x, y, x + w, y + 1, border);
        g.fill(x, y + h - 1, x + w, y + h, border);
        g.fill(x, y, x + 1, y + h, border);
        g.fill(x + w - 1, y, x + w, y + h, border);
    }

    /**
     * Frosted dark-slate beveled panel with subtle top highlight and crisp edge shadow.
     */
    public static void drawBeveledPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int bg, int border) {
        if (w <= 2 || h <= 2) return;
        drawPanel(g, x, y, w, h, bg, border);
        int innerLight = ControlTheme.withAlpha(0xFFFFFFFF, 0.08f);
        int innerDark = ControlTheme.withAlpha(0xFF000000, 0.28f);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, innerLight);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, innerLight);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, innerDark);
        g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, innerDark);
    }

    public static void drawCard(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hovered, boolean selected, int accent) {
        int bg = selected
                ? ControlTheme.lerpColor(ControlTheme.bgCard(), accent, 0.10f)
                : (hovered ? ControlTheme.bgCardHover() : ControlTheme.bgCard());
        int border = selected ? accent : (hovered ? ControlTheme.borderFocus() : ControlTheme.borderSubtle());
        drawBeveledPanel(g, x, y, w, h, bg, border);
        if (selected) {
            g.fill(x + 1, y + 2, x + 4, y + h - 2, accent);
            // Subtle top cyan sheen
            g.fill(x + 4, y + 1, x + Math.min(w - 2, 42), y + 2, ControlTheme.withAlpha(accent, 0.55f));
        }
    }

    public static void drawStatCard(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
                                    String label, String value, String subtext, int accent) {
        drawBeveledPanel(g, x, y, w, h, ControlTheme.bgCard(), ControlTheme.borderSubtle());
        g.fill(x + 1, y + 1, x + w - 1, y + 3, ControlTheme.withAlpha(accent, 0.78f));
        g.text(font, Component.literal(label), x + 10, y + 9, ControlTheme.TEXT_SECONDARY, false);
        g.text(font, Component.literal(font.plainSubstrByWidth(value, w - 20)), x + 10, y + 22, ControlTheme.TEXT_PRIMARY, false);
        if (subtext != null && !subtext.isBlank()) {
            g.text(font, Component.literal(font.plainSubstrByWidth(subtext, w - 20)), x + 10, y + 35, accent, false);
        }
    }

    public static void drawVanillaSlot(GuiGraphicsExtractor g, int x, int y, int size, boolean hovered, boolean selected, int accent) {
        int bg = selected ? ControlTheme.withAlpha(accent, 0.22f) : (hovered ? 0xFF283040 : 0xFF101622);
        int border = selected ? accent : (hovered ? ControlTheme.borderFocus() : ControlTheme.borderSubtle());
        drawPanel(g, x, y, size, size, bg, border);
        g.fill(x + 1, y + 1, x + size - 1, y + 2, 0x55000000);
        g.fill(x + 1, y + 1, x + 2, y + size - 1, 0x55000000);
        g.fill(x + 1, y + size - 2, x + size - 1, y + size - 1, 0x22FFFFFF);
        g.fill(x + size - 2, y + 1, x + size - 1, y + size - 1, 0x22FFFFFF);
    }

    public static void drawSectionHeader(GuiGraphicsExtractor g, Font font, Item iconItem, String title, String subtitle,
                                         int x, int y, int w, int accent) {
        if (iconItem != null) {
            g.item(new ItemStack(iconItem), x, y + 1);
        }
        int tx = iconItem != null ? x + 22 : x;
        g.text(font, Component.literal(title), tx, y + 1, ControlTheme.TEXT_PRIMARY, false);
        if (subtitle != null && !subtitle.isBlank()) {
            g.text(font, Component.literal(font.plainSubstrByWidth(subtitle, Math.max(40, w - 220))), tx, y + 12, ControlTheme.TEXT_SECONDARY, false);
        }
        g.fill(x, y + 24, x + w, y + 25, ControlTheme.borderSubtle());
        g.fill(x, y + 24, x + Math.min(w, 84), y + 25, accent);
    }

    public static void drawBadge(GuiGraphicsExtractor g, Font font, String text, int x, int y, int bg, int textColor) {
        int w = font.width(text) + 10;
        int h = font.lineHeight + 4;
        g.fill(x, y, x + w, y + h, bg);
        g.fill(x, y, x + w, y + 1, ControlTheme.withAlpha(textColor, 0.45f));
        g.fill(x, y + h - 1, x + w, y + h, ControlTheme.withAlpha(textColor, 0.2f));
        g.text(font, Component.literal(text), x + 5, y + 2, textColor, false);
    }

    public static void drawTogglePill(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, boolean state, int accent) {
        int trackColor = state ? ControlTheme.withAlpha(accent, 0.28f) : 0xFF141B29;
        int borderColor = state ? accent : ControlTheme.borderSubtle();
        drawPanel(g, x, y, w, h, trackColor, borderColor);

        int knobW = Math.min(14, Math.max(8, h - 4));
        int knobX = state ? (x + w - knobW - 2) : (x + 2);
        int knobColor = state ? accent : ControlTheme.TEXT_MUTED;
        g.fill(knobX, y + 2, knobX + knobW, y + h - 2, knobColor);

        String label = state ? "ON" : "OFF";
        int labelX = state ? x + 6 : x + w - font.width(label) - 6;
        g.text(font, Component.literal(label), labelX, y + (h - font.lineHeight) / 2 + 1,
                state ? ControlTheme.TEXT_PRIMARY : ControlTheme.TEXT_SECONDARY, false);
    }

    public static void drawScrollbar(GuiGraphicsExtractor g, int x, int y, int h, int scrollOffset, int visibleCount, int totalCount, int accent) {
        if (totalCount <= visibleCount || h < 12) return;
        g.fill(x, y, x + 4, y + h, 0xFF0B111B);
        int thumbH = Math.max(16, (int) (h * (visibleCount / (double) totalCount)));
        int maxOff = Math.max(1, totalCount - visibleCount);
        int thumbY = y + (int) ((h - thumbH) * (scrollOffset / (double) maxOff));
        g.fill(x, thumbY, x + 4, thumbY + thumbH, accent);
    }

    public static void drawEmptyState(GuiGraphicsExtractor g, Font font, Item iconItem, String title, String subtitle,
                                      int cx, int cy, int accent) {
        int boxW = 280;
        int boxH = 88;
        drawBeveledPanel(g, cx - boxW / 2, cy - boxH / 2, boxW, boxH, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
        if (iconItem != null) {
            g.item(new ItemStack(iconItem), cx - 8, cy - 32);
        }
        g.centeredText(font, Component.literal(title), cx, cy - 10, accent);
        g.centeredText(font, Component.literal(font.plainSubstrByWidth(subtitle, boxW - 24)), cx, cy + 5, ControlTheme.TEXT_SECONDARY);
    }

    public static void drawToastBox(GuiGraphicsExtractor g, Font font, int x, int y, int boxWidth, int boxHeight,
                                    String titleText, String subtitleText, ItemStack iconStack,
                                    int accentColor, float bgOpacity, float alpha, boolean compact) {
        int padX = compact ? 8 : 12;
        int padY = compact ? 5 : 8;
        boolean hasIcon = iconStack != null && !iconStack.isEmpty();
        int iconOffset = hasIcon ? 22 : 0;

        int bgAlpha = Math.max(20, (int) (255 * bgOpacity * alpha));
        int fgAlpha = Math.max(20, (int) (255 * alpha));
        int bgColor = (bgAlpha << 24) | (ControlTheme.bgPanel() & 0xFFFFFF);
        int borderCol = (fgAlpha << 24) | (accentColor & 0xFFFFFF);
        int titleCol = (fgAlpha << 24) | (accentColor & 0xFFFFFF);
        int subCol = (fgAlpha << 24) | 0xF8FAFC;

        g.fill(x, y, x + boxWidth, y + boxHeight, bgColor);
        g.fill(x, y, x + 3, y + boxHeight, borderCol);
        g.fill(x, y, x + boxWidth, y + 1, (fgAlpha / 3 << 24) | 0x64748B);
        g.fill(x, y + boxHeight - 1, x + boxWidth, y + boxHeight, (fgAlpha / 3 << 24) | 0x64748B);
        g.fill(x + boxWidth - 1, y, x + boxWidth, y + boxHeight, (fgAlpha / 3 << 24) | 0x64748B);

        if (hasIcon) {
            g.item(iconStack, x + padX, y + (boxHeight - 16) / 2);
        }

        int textX = x + padX + iconOffset;
        if (compact) {
            g.text(font, Component.literal(subtitleText), textX, y + padY, subCol, true);
        } else {
            g.text(font, Component.literal(titleText), textX, y + padY, titleCol, true);
            g.text(font, Component.literal(subtitleText), textX, y + padY + font.lineHeight + 3, subCol, true);
        }
    }

    public static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
