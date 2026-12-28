package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.kit.Kit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

public class KitWheelScreen extends Screen {
    private final Screen parent;
    private List<Kit> kits = List.of();
    private int hoveredIdx = -1;

    public KitWheelScreen(Screen parent) {
        super(Component.literal("Quick Kit Wheel"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
        this.addRenderableWidget(Button.builder(Component.literal("Random Kit"), btn -> {
            ControlCraftClient.getKitManager().pickRandomKit().ifPresent(k -> {
                ControlCraftClient.getKitSwitchingManager().applyKit(k);
                onClose();
            });
        }).bounds(this.width / 2 - 105, this.height - 32, 100, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Close"), btn -> onClose())
                .bounds(this.width / 2 + 5, this.height - 32, 100, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x99000000);
        int cx = this.width / 2;
        int cy = this.height / 2 - 12;
        int accent = ControlTheme.getAccent();

        g.centeredText(this.font, Component.literal("QUICK KIT WHEEL"), cx, 18, accent);
        g.centeredText(this.font, Component.literal("Click any Kit slice to equip immediately"), cx, 32, ControlTheme.TEXT_SECONDARY);

        if (kits.isEmpty()) {
            UiRenderer.drawEmptyState(g, this.font, Items.CHEST, "No Kits Available", "Create a Kit in ControlCraft Dashboard first.", cx, cy, accent);
            super.extractRenderState(g, mouseX, mouseY, partialTick);
            return;
        }

        int count = Math.min(8, kits.size());
        int radius = Math.min(115, Math.min(this.width, this.height) / 3);
        int sliceW = 104;
        int sliceH = 38;
        hoveredIdx = -1;

        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0 * i / count) - Math.PI / 2.0;
            int sx = (int) (cx + Math.cos(angle) * radius) - sliceW / 2;
            int sy = (int) (cy + Math.sin(angle) * radius) - sliceH / 2;
            Kit k = kits.get(i);
            int catColor = ControlCraftClient.getKitManager().getCategoryColor(k.category, k.categoryColor != 0 ? k.categoryColor : accent);
            boolean hov = UiRenderer.isInside(mouseX, mouseY, sx, sy, sliceW, sliceH);
            if (hov) hoveredIdx = i;

            UiRenderer.drawCard(g, sx, sy, sliceW, sliceH, hov, k.id.equals(ControlCraftClient.getConfigManager().getConfig().kitSwitching.lastUsedKitId), catColor);

            ItemStack icon = new ItemStack(Items.CHEST);
            Identifier id = Identifier.tryParse(k.iconItemId);
            if (id != null) {
                Item item = BuiltInRegistries.ITEM.getValue(id);
                if (item != Items.AIR) icon = new ItemStack(item);
            }
            g.item(icon, sx + 6, sy + 11);
            g.text(this.font, Component.literal(font.plainSubstrByWidth(k.name, sliceW - 30)), sx + 26, sy + 8, ControlTheme.TEXT_PRIMARY, false);
            g.text(this.font, Component.literal(font.plainSubstrByWidth(k.category, sliceW - 30)), sx + 26, sy + 21, catColor, false);
        }

        // Center hub
        UiRenderer.drawBeveledPanel(g, cx - 34, cy - 16, 68, 32, ControlTheme.bgPanel(), accent);
        g.centeredText(this.font, Component.literal(hoveredIdx >= 0 ? "EQUIP" : count + " Kits"), cx, cy - 4, accent);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (super.mouseClicked(event, isDoubleClick)) return true;
        if (hoveredIdx >= 0 && hoveredIdx < kits.size()) {
            ControlCraftClient.getKitSwitchingManager().applyKit(kits.get(hoveredIdx));
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
