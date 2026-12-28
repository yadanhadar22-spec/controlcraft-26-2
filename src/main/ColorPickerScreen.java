package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.theme.CircularColorWheelWidget;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.guide.GuideNavigationRouter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-featured Circular Color Wheel Studio screen supporting 360° Hue/Saturation wheel,
 * Value & Alpha bars, #RRGGBB / #AARRGGBB HEX input, discrete R/G/B/A steppers,
 * per-element color targets, saved swatch palette, and real-time WYSIWYG preview.
 */
public class ColorPickerScreen extends Screen {
    private record TargetSpec(String key, String label) {}
    private record ClickRegion(int x, int y, int w, int h, Runnable action) {}

    private static final List<TargetSpec> TARGETS = List.of(
            new TargetSpec("accent", "Accent"),
            new TargetSpec("primary", "Primary"),
            new TargetSpec("secondary", "Panel"),
            new TargetSpec("background", "Background"),
            new TargetSpec("card", "Card"),
            new TargetSpec("border", "Border"),
            new TargetSpec("selection", "Selection"),
            new TargetSpec("hover", "Hover"),
            new TargetSpec("button", "Button"),
            new TargetSpec("text", "Text"),
            new TargetSpec("icon", "Icon Tint"),
            new TargetSpec("warning", "Warning"),
            new TargetSpec("toast", "Toast")
    );

    private final Screen parent;
    private final CircularColorWheelWidget wheel = new CircularColorWheelWidget();
    private final List<ClickRegion> regions = new ArrayList<>();
    private String activeTarget = "accent";
    private int originalArgb = 0xFF00E5FF;
    private EditBox hexBox;
    private boolean updatingHexFromWheel = false;

    private int panelX, panelY, panelW, panelH;

    public ColorPickerScreen(Screen parent) {
        super(Component.literal("Circular Color Wheel Studio"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        panelW = Math.min(this.width - 24, 760);
        panelH = Math.min(this.height - 24, 440);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        loadTargetColor(activeTarget);

        int wheelRadius = Math.min(82, Math.max(60, (panelH - 170) / 2));
        int wheelCx = panelX + 20 + wheelRadius;
        int wheelCy = panelY + 86 + wheelRadius;
        int valX = wheelCx + wheelRadius + 22;
        int alphaX = valX + 28;
        wheel.layout(wheelCx, wheelCy, wheelRadius, valX, wheelCy - wheelRadius, 16, wheelRadius * 2,
                alphaX, wheelCy - wheelRadius, 16, wheelRadius * 2);

        // Top bar buttons
        this.addRenderableWidget(Button.builder(Component.literal("? Guide"), btn ->
                GuideNavigationRouter.openGuideChapter(this, 8))
                .bounds(panelX + panelW - 146, panelY + 11, 68, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Done"), btn -> this.onClose())
                .bounds(panelX + panelW - 72, panelY + 11, 60, 20).build());

        // HEX input
        int rightX = alphaX + 42;
        hexBox = new EditBox(this.font, rightX, panelY + 128, 118, 20, Component.literal("HEX"));
        hexBox.setMaxLength(9);
        hexBox.setValue(formatArgbHex(wheel.getArgb()));
        hexBox.setResponder(txt -> {
            if (updatingHexFromWheel) return;
            Integer parsed = parseFlexibleHex(txt);
            if (parsed != null) {
                wheel.setArgb(parsed);
                applyCurrentColorToConfig(false);
            }
        });
        this.addRenderableWidget(hexBox);

        // Save to swatches & Reset buttons
        this.addRenderableWidget(Button.builder(Component.literal("Save Swatch"), btn -> {
            ModConfig.AppearanceConfig acfg = ControlCraftClient.getConfigManager().getConfig().appearance;
            String hex = formatRgbHex(wheel.getArgb());
            if (!acfg.favoriteColors.contains(hex)) {
                if (acfg.favoriteColors.size() >= 18) acfg.favoriteColors.remove(0);
                acfg.favoriteColors.add(hex);
                ControlCraftClient.getConfigManager().save();
            }
        }).bounds(rightX + 124, panelY + 128, 86, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Reset Target"), btn -> {
            ModConfig.AppearanceConfig acfg = ControlCraftClient.getConfigManager().getConfig().appearance;
            acfg.customElementColors.remove(activeTarget);
            if ("accent".equals(activeTarget)) {
                acfg.accentPreset = "CYAN";
                acfg.customAccentHex = "";
                wheel.setArgb(0xFF00E5FF);
            } else {
                loadTargetColor(activeTarget);
            }
            syncHexBox();
            ControlCraftClient.getConfigManager().save();
        }).bounds(rightX + 216, panelY + 128, 86, 20).build());

        // Discrete R/G/B/A channel steppers
        int stepY = panelY + 162;
        String[] chNames = {"R", "G", "B", "A"};
        for (int i = 0; i < 4; i++) {
            final int ch = i;
            int bx = rightX + i * 76;
            this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> nudgeChannel(ch, -8))
                    .bounds(bx, stepY + 12, 22, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> nudgeChannel(ch, 8))
                    .bounds(bx + 44, stepY + 12, 22, 18).build());
        }
    }

    private void nudgeChannel(int ch, int delta) {
        int r = wheel.getRed();
        int g = wheel.getGreen();
        int b = wheel.getBlue();
        int a = wheel.getAlphaByte();
        switch (ch) {
            case 0 -> r += delta;
            case 1 -> g += delta;
            case 2 -> b += delta;
            case 3 -> a += delta;
            default -> {}
        }
        wheel.setRgbaBytes(r, g, b, a);
        syncHexBox();
        applyCurrentColorToConfig(true);
    }

    private void loadTargetColor(String key) {
        ModConfig.AppearanceConfig acfg = ControlCraftClient.getConfigManager().getConfig().appearance;
        String stored = acfg.customElementColors.get(key);
        int argb;
        if (stored != null && !stored.isBlank()) {
            Integer parsed = parseFlexibleHex(stored);
            argb = parsed != null ? parsed : ControlTheme.getAccent();
        } else if ("accent".equals(key)) {
            argb = ControlTheme.getAccent();
        } else {
            argb = switch (key) {
                case "background" -> ControlTheme.bgMain();
                case "secondary" -> ControlTheme.bgSidebar();
                case "card" -> ControlTheme.bgCard();
                case "border" -> ControlTheme.BORDER_SUBTLE;
                case "text" -> ControlTheme.TEXT_PRIMARY;
                case "warning" -> ControlTheme.WARNING;
                case "toast" -> ControlTheme.ACCENT_ICE_BLUE;
                default -> ControlTheme.getAccent();
            };
        }
        this.originalArgb = argb;
        wheel.setArgb(argb);
        if (hexBox != null) syncHexBox();
    }

    private void applyCurrentColorToConfig(boolean saveDisk) {
        ModConfig.AppearanceConfig acfg = ControlCraftClient.getConfigManager().getConfig().appearance;
        int argb = wheel.getArgb();
        String fullHex = formatArgbHex(argb);
        acfg.customElementColors.put(activeTarget, fullHex);
        if ("accent".equals(activeTarget)) {
            acfg.customAccentHex = formatRgbHex(argb);
            acfg.accentPreset = "CUSTOM";
            acfg.globalColorAlpha = wheel.getAlpha();
        }
        if (saveDisk) {
            ControlCraftClient.getConfigManager().save();
        }
    }

    private void syncHexBox() {
        if (hexBox == null) return;
        updatingHexFromWheel = true;
        hexBox.setValue(formatArgbHex(wheel.getArgb()));
        updatingHexFromWheel = false;
    }

    private static String formatRgbHex(int argb) {
        return String.format("#%06X", argb & 0x00FFFFFF);
    }

    private static String formatArgbHex(int argb) {
        return String.format("#%08X", argb);
    }

    private static Integer parseFlexibleHex(String raw) {
        if (raw == null) return null;
        String s = raw.trim().replace("#", "");
        if (s.length() == 6) {
            try { return 0xFF000000 | Integer.parseInt(s, 16); } catch (NumberFormatException ignored) { return null; }
        }
        if (s.length() == 8) {
            try { return (int) Long.parseLong(s, 16); } catch (NumberFormatException ignored) { return null; }
        }
        return null;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        regions.clear();
        int accent = ControlTheme.getAccent();
        g.fill(0, 0, this.width, this.height, 0xCC06090F);
        UiRenderer.drawRoundedPanel(g, panelX, panelY, panelW, panelH, ControlTheme.bgPanel(), ControlTheme.borderFocus());

        g.text(this.font, Component.literal("Circular Color Wheel Studio"), panelX + 14, panelY + 12, ControlTheme.TEXT_PRIMARY, false);
        g.text(this.font, Component.literal("360° Hue/Saturation Wheel • Value & Alpha Bars • Independent UI Targets"),
                panelX + 14, panelY + 25, ControlTheme.TEXT_MUTED, false);

        // Element target chips row
        int tx = panelX + 14;
        int ty = panelY + 42;
        for (TargetSpec spec : TARGETS) {
            int cw = this.font.width(spec.label()) + 12;
            if (tx + cw > panelX + panelW - 14) {
                tx = panelX + 14;
                ty += 20;
            }
            boolean sel = spec.key().equals(activeTarget);
            boolean hov = UiRenderer.isInside(mouseX, mouseY, tx, ty, cw, 16);
            UiRenderer.drawPanel(g, tx, ty, cw, 16,
                    sel ? ControlTheme.withAlpha(accent, 0.28f) : (hov ? ControlTheme.bgCardHover() : ControlTheme.bgCard()),
                    sel ? accent : ControlTheme.BORDER_SUBTLE);
            g.text(this.font, Component.literal(spec.label()), tx + 6, ty + 4,
                    sel ? ControlTheme.TEXT_PRIMARY : ControlTheme.TEXT_SECONDARY, false);
            final String k = spec.key();
            regions.add(new ClickRegion(tx, ty, cw, 16, () -> {
                activeTarget = k;
                loadTargetColor(k);
            }));
            tx += cw + 4;
        }

        // Render circular color wheel + value + alpha bars
        wheel.render(g);

        // Right column: Before / After swatch comparison
        int rightX = panelX + 264;
        int swY = panelY + 88;
        g.text(this.font, Component.literal("Before / After (" + activeTarget + ")"), rightX, swY - 12, ControlTheme.TEXT_SECONDARY, false);
        UiRenderer.drawPanel(g, rightX, swY, 148, 30, 0xFF0B111B, ControlTheme.BORDER_SUBTLE);
        g.fill(rightX + 2, swY + 2, rightX + 74, swY + 28, originalArgb);
        g.fill(rightX + 74, swY + 2, rightX + 146, swY + 28, wheel.getArgb());
        g.text(this.font, Component.literal("Old"), rightX + 12, swY + 11, 0xFFFFFFFF, true);
        g.text(this.font, Component.literal("New"), rightX + 94, swY + 11, 0xFFFFFFFF, true);

        // Discrete RGBA numeric readouts
        int stepY = panelY + 162;
        String[] chLabels = {"R", "G", "B", "A"};
        int[] chVals = {wheel.getRed(), wheel.getGreen(), wheel.getBlue(), wheel.getAlphaByte()};
        for (int i = 0; i < 4; i++) {
            int bx = rightX + i * 76;
            g.text(this.font, Component.literal(chLabels[i] + " (0-255)"), bx + 6, stepY, ControlTheme.TEXT_SECONDARY, false);
            g.text(this.font, Component.literal(String.valueOf(chVals[i])), bx + 26, stepY + 17, ControlTheme.TEXT_PRIMARY, false);
        }

        // Saved swatch palette
        int palY = panelY + 214;
        g.text(this.font, Component.literal("Saved Swatch Palette (click to apply)"), rightX, palY - 12, ControlTheme.TEXT_SECONDARY, false);
        ModConfig.AppearanceConfig acfg = ControlCraftClient.getConfigManager().getConfig().appearance;
        int sx = rightX;
        int sy = palY;
        for (String hex : acfg.favoriteColors) {
            Integer parsed = parseFlexibleHex(hex);
            if (parsed == null) continue;
            if (sx + 24 > panelX + panelW - 16) {
                sx = rightX;
                sy += 24;
            }
            boolean hov = UiRenderer.isInside(mouseX, mouseY, sx, sy, 20, 20);
            UiRenderer.drawPanel(g, sx, sy, 20, 20, parsed, hov ? 0xFFFFFFFF : ControlTheme.BORDER_SUBTLE);
            final int col = parsed;
            regions.add(new ClickRegion(sx, sy, 20, 20, () -> {
                wheel.setArgb(col);
                syncHexBox();
                applyCurrentColorToConfig(true);
            }));
            sx += 24;
        }

        // Real-time WYSIWYG Preview card
        int prevY = panelY + 276;
        int prevW = panelX + panelW - 18 - rightX;
        UiRenderer.drawRoundedPanel(g, rightX, prevY, prevW, 130, ControlTheme.bgMain(), wheel.getArgb());
        g.text(this.font, Component.literal("LIVE WYSIWYG PREVIEW"), rightX + 12, prevY + 10, wheel.getArgb(), false);
        UiRenderer.drawCard(g, rightX + 12, prevY + 28, prevW - 24, 38, false, true, wheel.getArgb());
        g.text(this.font, Component.literal("Sample Selection Highlight & Heading"), rightX + 20, prevY + 37, ControlTheme.TEXT_PRIMARY, false);
        g.text(this.font, Component.literal("Alpha: " + Math.round(wheel.getAlpha() * 100) + "%  •  HEX: " + formatArgbHex(wheel.getArgb())),
                rightX + 20, prevY + 50, ControlTheme.TEXT_SECONDARY, false);
        UiRenderer.drawModernButton(g, this.font, rightX + 12, prevY + 76, 128, 22, "Active Button", false, true, wheel.getArgb());
        UiRenderer.drawModernButton(g, this.font, rightX + 148, prevY + 76, 128, 22, "Secondary", false, false, wheel.getArgb());
        g.text(this.font, Component.literal("Changes update ControlCraft live across all screens."), rightX + 12, prevY + 108, ControlTheme.TEXT_MUTED, false);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        for (ClickRegion r : regions) {
            if (UiRenderer.isInside(event.x(), event.y(), r.x(), r.y(), r.w(), r.h())) {
                r.action().run();
                return true;
            }
        }
        if (wheel.mouseClicked(event.x(), event.y())) {
            syncHexBox();
            applyCurrentColorToConfig(false);
            return true;
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (wheel.mouseDragged(event.x(), event.y())) {
            syncHexBox();
            applyCurrentColorToConfig(false);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (wheel.mouseReleased()) {
            applyCurrentColorToConfig(true);
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        ControlCraftClient.getConfigManager().save();
        if (this.minecraft != null && this.minecraft.gui != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }
}
