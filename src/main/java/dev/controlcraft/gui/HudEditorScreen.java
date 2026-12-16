package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.hud.HudOverlayManager;
import dev.controlcraft.keybind.KeySequenceManager;
import dev.controlcraft.kit.Kit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

public class HudEditorScreen extends Screen {
    private final Screen parent;
    private int draggingIdx = -1; // 0 = activeKit, 1 = sequence, 2 = suggestion
    private int dragOffX = 0;
    private int dragOffY = 0;
    private int selectedIdx = 0;

    public HudEditorScreen(Screen parent) {
        super(Component.literal("Custom HUD Layout Editor"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        ModConfig.HudConfig hud = ControlCraftClient.getConfigManager().getConfig().hud;
        int bx = this.width / 2 - 220;
        int by = this.height - 54;

        this.addRenderableWidget(Button.builder(Component.literal("Preset: " + hud.activePreset), btn -> {
            String[] presets = {"TACTICAL", "MINIMAL", "STREAMER"};
            int idx = 0;
            for (int i = 0; i < presets.length; i++) if (presets[i].equals(hud.activePreset)) { idx = (i + 1) % presets.length; break; }
            ControlCraftClient.getHudOverlayManager().applyPreset(presets[idx]);
            this.init();
        }).bounds(bx, by, 136, 20).build());

        ModConfig.HudWidgetRect sel = getRect(selectedIdx);
        this.addRenderableWidget(Button.builder(Component.literal("Visible: " + (sel.visible ? "ON" : "OFF")), btn -> {
            sel.visible = !sel.visible;
            hud.activePreset = "CUSTOM";
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(bx + 142, by, 100, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("W-"), btn -> {
            sel.width = Math.max(110, sel.width - 15);
            hud.activePreset = "CUSTOM";
            ControlCraftClient.getConfigManager().save();
        }).bounds(bx + 248, by, 32, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("W+"), btn -> {
            sel.width = Math.min(280, sel.width + 15);
            hud.activePreset = "CUSTOM";
            ControlCraftClient.getConfigManager().save();
        }).bounds(bx + 284, by, 32, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Reset"), btn -> {
            ControlCraftClient.getHudOverlayManager().applyPreset("TACTICAL");
            this.init();
        }).bounds(bx + 322, by, 60, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Save & Back"), btn -> onClose())
                .bounds(this.width / 2 - 70, this.height - 28, 140, 20).build());
    }

    private ModConfig.HudWidgetRect getRect(int idx) {
        ModConfig.HudConfig hud = ControlCraftClient.getConfigManager().getConfig().hud;
        return switch (idx) {
            case 1 -> hud.sequenceProgressWidget;
            case 2 -> hud.smartSuggestionWidget;
            default -> hud.activeKitWidget;
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xA00D111A);
        g.centeredText(this.font, Component.literal("HUD Layout Editor — Drag widgets to reposition, click to select"), this.width / 2, 10, ControlTheme.getAccent());

        ModConfig.HudConfig hud = ControlCraftClient.getConfigManager().getConfig().hud;
        List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
        Kit sampleKit = kits.isEmpty() ? null : kits.get(0);

        drawEditableBox(g, hud.activeKitWidget, selectedIdx == 0, () ->
                HudOverlayManager.renderActiveKitWidget(g, this.font, hud.activeKitWidget, sampleKit, ControlTheme.getAccent()));

        drawEditableBox(g, hud.sequenceProgressWidget, selectedIdx == 1, () ->
                HudOverlayManager.renderSequenceWidget(g, this.font, hud.sequenceProgressWidget,
                        new KeySequenceManager.ActiveSequenceProgress("F", "Attack / Destroy", 2, 3, 1, 3), ControlTheme.getAccent()));

        drawEditableBox(g, hud.smartSuggestionWidget, selectedIdx == 2, () ->
                HudOverlayManager.renderSuggestionWidget(g, this.font, hud.smartSuggestionWidget,
                        "Suggested Kit: Miner Pro (Mining)", ControlTheme.getAccent()));

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawEditableBox(GuiGraphicsExtractor g, ModConfig.HudWidgetRect rect, boolean selected, Runnable drawContent) {
        drawContent.run();
        int border = selected ? ControlTheme.ACCENT_AMBER : (rect.visible ? ControlTheme.TEXT_SECONDARY : ControlTheme.ERROR);
        UiRenderer.drawPanel(g, rect.x - 1, rect.y - 1, rect.width + 2, rect.height + 2, 0x00000000, border);
        if (!rect.visible) {
            g.text(this.font, Component.literal("HIDDEN"), rect.x + rect.width - 38, rect.y + 3, ControlTheme.ERROR, false);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (super.mouseClicked(event, isDoubleClick)) return true;
        double mx = event.x();
        double my = event.y();
        for (int i = 0; i < 3; i++) {
            ModConfig.HudWidgetRect r = getRect(i);
            if (UiRenderer.isInside(mx, my, r.x, r.y, r.width, r.height)) {
                selectedIdx = i;
                draggingIdx = i;
                dragOffX = (int) mx - r.x;
                dragOffY = (int) my - r.y;
                this.init();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggingIdx >= 0) {
            ModConfig.HudWidgetRect r = getRect(draggingIdx);
            r.x = Math.max(4, Math.min(this.width - r.width - 4, (int) event.x() - dragOffX));
            r.y = Math.max(24, Math.min(this.height - r.height - 64, (int) event.y() - dragOffY));
            ControlCraftClient.getConfigManager().getConfig().hud.activePreset = "CUSTOM";
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingIdx >= 0) {
            draggingIdx = -1;
            ControlCraftClient.getConfigManager().save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        ControlCraftClient.getConfigManager().save();
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
