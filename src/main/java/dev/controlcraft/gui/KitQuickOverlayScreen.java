package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.kit.Kit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class KitQuickOverlayScreen extends Screen {
    private final Screen parent;
    private int selectedIndex = 0;

    public KitQuickOverlayScreen(Screen parent) {
        super(Component.translatable("screen.controlcraft.quick_overlay"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
        String lastId = ControlCraftClient.getConfigManager().getConfig().kitSwitching.lastUsedKitId;
        for (int i = 0; i < kits.size(); i++) {
            if (kits.get(i).id.equals(lastId)) {
                selectedIndex = i;
                break;
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0x9906080C);
        List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
        int accent = ControlTheme.getAccent(ControlCraftClient.getConfigManager().getConfig().appearance.accentPreset);
        int cx = this.width / 2;
        int cy = this.height / 2;

        if (kits.isEmpty()) {
            UiRenderer.drawPanel(graphics, cx - 150, cy - 40, 300, 80, ControlTheme.BG_PANEL, accent);
            graphics.centeredText(this.font, Component.literal("No Kits Available"), cx, cy - 16, ControlTheme.TEXT_PRIMARY);
            graphics.centeredText(this.font, Component.literal("Create a Kit in ControlCraft Dashboard (O)"), cx, cy + 4, ControlTheme.TEXT_SECONDARY);
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            return;
        }

        int cols = Math.min(5, Math.max(1, (this.width - 60) / 116));
        int cardW = 108;
        int cardH = 62;
        int gap = 8;
        int visibleCount = Math.min(kits.size(), cols * 3);
        int rows = (int) Math.ceil(visibleCount / (double) cols);
        int gridW = cols * cardW + (cols - 1) * gap;
        int gridH = rows * cardH + (rows - 1) * gap;
        int startX = cx - gridW / 2;
        int startY = cy - gridH / 2;

        UiRenderer.drawPanel(graphics, startX - 16, startY - 36, gridW + 32, gridH + 64, ControlTheme.BG_MAIN, ControlTheme.BORDER_SUBTLE);
        graphics.centeredText(this.font, Component.literal("QUICK KIT SELECTION"), cx, startY - 24, accent);

        for (int i = 0; i < visibleCount; i++) {
            Kit kit = kits.get(i);
            int r = i / cols;
            int c = i % cols;
            int x = startX + c * (cardW + gap);
            int y = startY + r * (cardH + gap);
            boolean hovered = UiRenderer.isInside(mouseX, mouseY, x, y, cardW, cardH);
            if (hovered) selectedIndex = i;

            UiRenderer.drawCard(graphics, x, y, cardW, cardH, hovered, i == selectedIndex, accent);

            ItemStack icon = resolveIcon(kit.iconItemId);
            graphics.item(icon, x + (cardW - 16) / 2, y + 8);
            String shortName = this.font.plainSubstrByWidth(kit.name, cardW - 12);
            graphics.centeredText(this.font, Component.literal(shortName), x + cardW / 2, y + 30, ControlTheme.TEXT_PRIMARY);
            graphics.centeredText(this.font, Component.literal(kit.getTotalItemEntries() + " items"), x + cardW / 2, y + 44, ControlTheme.TEXT_SECONDARY);
        }

        if (ControlCraftClient.getConfigManager().getConfig().kitSwitching.showQuickOverlayHints) {
            graphics.centeredText(this.font, Component.literal("Arrow Keys / Click to Select  |  ESC to Close"),
                    cx, startY + gridH + 10, ControlTheme.TEXT_MUTED);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
            if (!kits.isEmpty()) {
                int cx = this.width / 2;
                int cy = this.height / 2;
                int cols = Math.min(5, Math.max(1, (this.width - 60) / 116));
                int cardW = 108, cardH = 62, gap = 8;
                int visibleCount = Math.min(kits.size(), cols * 3);
                int rows = (int) Math.ceil(visibleCount / (double) cols);
                int gridW = cols * cardW + (cols - 1) * gap;
                int gridH = rows * cardH + (rows - 1) * gap;
                int startX = cx - gridW / 2;
                int startY = cy - gridH / 2;
                for (int i = 0; i < visibleCount; i++) {
                    int r = i / cols, c = i % cols;
                    int x = startX + c * (cardW + gap);
                    int y = startY + r * (cardH + gap);
                    if (UiRenderer.isInside(event.x(), event.y(), x, y, cardW, cardH)) {
                        ControlCraftClient.getKitSwitchingManager().applyKit(kits.get(i));
                        onClose();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
        if (!kits.isEmpty()) {
            int key = event.key();
            if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_D) {
                selectedIndex = (selectedIndex + 1) % kits.size();
                return true;
            } else if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_A) {
                selectedIndex = Math.floorMod(selectedIndex - 1, kits.size());
                return true;
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE) {
                ControlCraftClient.getKitSwitchingManager().applyKit(kits.get(selectedIndex));
                onClose();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    private ItemStack resolveIcon(String itemId) {
        Identifier id = Identifier.tryParse(itemId == null ? "" : itemId);
        Item item = id != null ? BuiltInRegistries.ITEM.getValue(id) : Items.CHEST;
        return item == Items.AIR ? new ItemStack(Items.CHEST) : new ItemStack(item);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
