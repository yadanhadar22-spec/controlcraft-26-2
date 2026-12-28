package dev.controlcraft.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.keybind.ItemHotkeyManager;
import dev.controlcraft.keybind.ItemHotkeyManager.RegistryItemInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Modern frosted-glass Item Hotkeys Editor.
 * Lets players search the full live item registry (vanilla + modded) and bind
 * keyboard/mouse keys to select items ALREADY in their Hotbar (slots 0..8).
 */
public class ItemHotkeysScreen extends Screen {
    private record ClickBtn(int x, int y, int w, int h, String label, boolean primary, Runnable action) {}

    private final Screen parent;
    private EditBox searchBox;
    private List<RegistryItemInfo> searchResults = List.of();
    private RegistryItemInfo selectedItem = null;
    private String capturedKeyName = "key.keyboard.u";
    private String missingBehavior = "SILENT";
    private boolean capturingKey = false;
    private int itemScroll = 0;
    private int bindingScroll = 0;
    private final List<ClickBtn> buttons = new ArrayList<>();

    public ItemHotkeysScreen(Screen parent) {
        super(Component.literal("Item Hotkeys"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        buttons.clear();

        String prevQ = searchBox != null ? searchBox.getValue() : "";
        int leftW = Math.max(180, (this.width - 36) / 2);
        searchBox = new EditBox(this.font, 14, 46, leftW - 58, 18, Component.literal("Search Items"));
        searchBox.setHint(Component.literal("Search any item (e.g. pearl, totem, sword)..."));
        searchBox.setValue(prevQ);
        searchBox.setResponder(q -> {
            itemScroll = 0;
            refreshSearch();
        });
        this.addRenderableWidget(searchBox);

        buttons.add(new ClickBtn(14 + leftW - 52, 46, 52, 18, "Clear", false, () -> {
            searchBox.setValue("");
            selectedItem = null;
            itemScroll = 0;
            refreshSearch();
        }));

        buttons.add(new ClickBtn(this.width - 64, 7, 52, 20, "Back", false, this::onClose));

        refreshSearch();
        if (selectedItem == null && !searchResults.isEmpty()) {
            selectedItem = searchResults.get(0);
        }

        int rx = 24 + leftW;
        int rw = this.width - rx - 14;
        String capLabel = capturingKey
                ? "Press Key / Mouse..."
                : "Key: " + ItemHotkeyManager.prettifyKeyName(capturedKeyName);
        buttons.add(new ClickBtn(rx + 8, 86, Math.min(160, rw - 16), 20, capLabel, capturingKey, () -> {
            capturingKey = true;
            this.init();
        }));
        buttons.add(new ClickBtn(rx + 8, 110, Math.min(160, rw - 16), 18, "Missing: " + missingBehavior, false, () -> {
            missingBehavior = "SILENT".equals(missingBehavior) ? "NOTIFY" : "SILENT";
            this.init();
        }));
        buttons.add(new ClickBtn(rx + Math.min(174, rw - 92), 86, Math.max(76, rw - Math.min(188, rw - 84)), 42, "+ Bind Item", true, () -> {
            if (selectedItem != null) {
                ControlCraftClient.getItemHotkeyManager().addBinding(selectedItem.id(), capturedKeyName, missingBehavior);
                ControlCraftClient.getNotificationManager().showSuccess("ITEM HOTKEY",
                        selectedItem.displayName() + " -> " + ItemHotkeyManager.prettifyKeyName(capturedKeyName));
                this.init();
            }
        }));

        // Binding action buttons (Up / Down / Missing / Del)
        List<ModConfig.ItemHotkeyBinding> bindings = ControlCraftClient.getItemHotkeyManager().getAllBindings();
        int bTop = 158;
        int rowH = 26;
        int vis = Math.max(1, (this.height - bTop - 16) / rowH);
        bindingScroll = Math.max(0, Math.min(bindingScroll, Math.max(0, bindings.size() - vis)));
        for (int i = 0; i < vis && (i + bindingScroll) < bindings.size(); i++) {
            ModConfig.ItemHotkeyBinding b = bindings.get(i + bindingScroll);
            int ry = bTop + i * rowH;
            int bx = rx + rw - 110;
            buttons.add(new ClickBtn(bx, ry + 3, 20, 18, "▲", false, () -> {
                ControlCraftClient.getItemHotkeyManager().moveBinding(b.id, -1);
                this.init();
            }));
            buttons.add(new ClickBtn(bx + 22, ry + 3, 20, 18, "▼", false, () -> {
                ControlCraftClient.getItemHotkeyManager().moveBinding(b.id, 1);
                this.init();
            }));
            buttons.add(new ClickBtn(bx + 44, ry + 3, 38, 18, "NOTIFY".equals(b.missingBehavior) ? "Msg" : "Mute", false, () -> {
                ControlCraftClient.getItemHotkeyManager().toggleMissingBehavior(b.id);
                this.init();
            }));
            buttons.add(new ClickBtn(bx + 84, ry + 3, 24, 18, "✕", false, () -> {
                ControlCraftClient.getItemHotkeyManager().removeBinding(b.id);
                this.init();
            }));
        }
    }

    private void refreshSearch() {
        String q = searchBox != null ? searchBox.getValue() : "";
        searchResults = ControlCraftClient.getItemHotkeyManager().searchItems(q, 120);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int accent = ControlTheme.getAccent();
        g.fill(0, 0, this.width, this.height, ControlTheme.bgMain());
        g.fill(0, 0, this.width, 34, ControlTheme.bgTopbar());
        g.fill(0, 33, this.width, 34, ControlTheme.borderSubtle());
        g.text(this.font, Component.literal("Item Hotkeys — Live Registry Search (Hotbar Select Only)"), 14, 13, accent, false);

        int leftW = Math.max(180, (this.width - 36) / 2);
        int listTop = 72;
        int rowH = 24;
        int visItems = Math.max(1, (this.height - listTop - 16) / rowH);
        itemScroll = Math.max(0, Math.min(itemScroll, Math.max(0, searchResults.size() - visItems)));

        // Left: Registry Search List
        UiRenderer.drawRoundedPanel(g, 10, 40, leftW + 8, this.height - 48, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
        for (int i = 0; i < visItems && (i + itemScroll) < searchResults.size(); i++) {
            RegistryItemInfo info = searchResults.get(i + itemScroll);
            int ry = listTop + i * rowH;
            boolean sel = selectedItem != null && selectedItem.id().equals(info.id());
            boolean hov = UiRenderer.isInside(mouseX, mouseY, 14, ry, leftW, rowH - 2);
            UiRenderer.drawCard(g, 14, ry, leftW, rowH - 2, hov, sel, accent);
            g.item(new ItemStack(info.item()), 18, ry + 3);
            g.text(this.font, Component.literal(this.font.plainSubstrByWidth(info.displayName(), leftW - 96)),
                    38, ry + 7, ControlTheme.TEXT_PRIMARY, false);
            g.text(this.font, Component.literal(info.namespace()), 14 + leftW - 56, ry + 7, ControlTheme.TEXT_MUTED, false);
        }
        UiRenderer.drawScrollbar(g, 14 + leftW + 1, listTop, this.height - listTop - 16, itemScroll, visItems, searchResults.size(), accent);

        // Right: Selected Item & Active Bindings
        int rx = 24 + leftW;
        int rw = this.width - rx - 14;
        UiRenderer.drawRoundedPanel(g, rx, 40, rw, 98, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
        if (selectedItem != null) {
            g.item(new ItemStack(selectedItem.item()), rx + 10, 50);
            g.text(this.font, Component.literal(selectedItem.displayName()), rx + 32, 50, ControlTheme.TEXT_PRIMARY, false);
            g.text(this.font, Component.literal(selectedItem.id()), rx + 32, 62, accent, false);
        } else {
            g.text(this.font, Component.literal("Select an item on the left"), rx + 10, 56, ControlTheme.TEXT_MUTED, false);
        }

        // Bindings list
        List<ModConfig.ItemHotkeyBinding> bindings = ControlCraftClient.getItemHotkeyManager().getAllBindings();
        g.text(this.font, Component.literal("Active Hotbar Bindings (" + bindings.size() + ") — Same key cycles in order"),
                rx, 144, ControlTheme.TEXT_PRIMARY, false);
        int bTop = 158;
        int bRowH = 26;
        int visB = Math.max(1, (this.height - bTop - 16) / bRowH);
        for (int i = 0; i < visB && (i + bindingScroll) < bindings.size(); i++) {
            ModConfig.ItemHotkeyBinding b = bindings.get(i + bindingScroll);
            int ry = bTop + i * bRowH;
            UiRenderer.drawCard(g, rx, ry, rw, bRowH - 2, false, false, accent);
            Identifier id = Identifier.tryParse(b.itemId);
            Item it = id != null ? BuiltInRegistries.ITEM.getValue(id) : Items.AIR;
            if (it != Items.AIR) g.item(new ItemStack(it), rx + 4, ry + 4);
            String label = ItemHotkeyManager.prettifyKeyName(b.keyName) + " #" + (b.orderIndex + 1)
                    + " -> " + (it != Items.AIR ? new ItemStack(it).getHoverName().getString() : b.itemId);
            g.text(this.font, Component.literal(this.font.plainSubstrByWidth(label, Math.max(40, rw - 138))),
                    rx + 24, ry + 7, ControlTheme.TEXT_PRIMARY, false);
        }

        for (ClickBtn b : buttons) {
            boolean hov = UiRenderer.isInside(mouseX, mouseY, b.x(), b.y(), b.w(), b.h());
            UiRenderer.drawModernButton(g, this.font, b.x(), b.y(), b.w(), b.h(), b.label(), hov, b.primary(), accent);
        }
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (capturingKey) {
            InputConstants.Key key = InputConstants.getKey(event);
            capturedKeyName = key.getName();
            capturingKey = false;
            this.init();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (capturingKey) {
            InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(event.button());
            capturedKeyName = key.getName();
            capturingKey = false;
            this.init();
            return true;
        }
        for (ClickBtn b : buttons) {
            if (UiRenderer.isInside(event.x(), event.y(), b.x(), b.y(), b.w(), b.h())) {
                b.action().run();
                return true;
            }
        }
        int leftW = Math.max(180, (this.width - 36) / 2);
        int listTop = 72;
        int rowH = 24;
        int visItems = Math.max(1, (this.height - listTop - 16) / rowH);
        for (int i = 0; i < visItems && (i + itemScroll) < searchResults.size(); i++) {
            int ry = listTop + i * rowH;
            if (UiRenderer.isInside(event.x(), event.y(), 14, ry, leftW, rowH - 2)) {
                selectedItem = searchResults.get(i + itemScroll);
                return true;
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int leftW = Math.max(180, (this.width - 36) / 2);
        int delta = (int) Math.signum(scrollY);
        if (mouseX < leftW + 20) {
            itemScroll = Math.max(0, itemScroll - delta * 2);
        } else {
            bindingScroll = Math.max(0, bindingScroll - delta);
        }
        this.init();
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
