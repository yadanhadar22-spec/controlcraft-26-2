package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.UndoHistory;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.kit.Kit;
import dev.controlcraft.kit.KitItemEntry;
import dev.controlcraft.kit.KitSwitchingManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class KitEditorScreen extends Screen {
    private enum SlotGroup { HOTBAR, MAIN, ARMOR, OFFHAND }

    private record KitSnapshot(
            List<KitItemEntry> hotbar,
            List<KitItemEntry> main,
            List<KitItemEntry> armor,
            KitItemEntry offhand
    ) {}

    private final Screen parent;
    private final Kit kit;
    private final UndoHistory<KitSnapshot> undoHistory = new UndoHistory<>(25);

    private EditBox nameBox;
    private EditBox descBox;
    private EditBox categoryBox;
    private EditBox iconBox;
    private EditBox itemBox;
    private EditBox countBox;
    private EditBox customNameBox;
    private EditBox enchantBox;
    private EditBox pickerSearchBox;
    private EditBox notesBox;

    private SlotGroup selectedGroup = SlotGroup.HOTBAR;
    private int selectedSlot = 0;

    // Drag and drop state
    private boolean dragging = false;
    private SlotGroup dragSourceGroup = null;
    private int dragSourceSlot = -1;
    private KitItemEntry dragEntry = null;

    private final List<Item> pickerItems = new ArrayList<>();
    private int pickerPage = 0;

    private int gridLeft;
    private int gridTop;

    public KitEditorScreen(Screen parent, Kit kit) {
        super(Component.translatable("screen.controlcraft.kit_editor"));
        this.parent = parent;
        this.kit = kit;
        rebuildPickerItems("");
    }

    private void rebuildPickerItems(String query) {
        pickerItems.clear();
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            String name = item.getName(new ItemStack(item)).getString().toLowerCase(Locale.ROOT);
            if (q.isEmpty() || id.contains(q) || name.contains(q)) {
                pickerItems.add(item);
                if (pickerItems.size() >= 180) break;
            }
        }
        pickerPage = 0;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int totalW = Math.min(this.width - 24, 680);
        int leftMargin = Math.max(12, (this.width - totalW) / 2);
        gridLeft = leftMargin + 6;
        gridTop = 76;

        // Top metadata row
        int metaW = (totalW - 18) / 4;
        nameBox = new EditBox(this.font, leftMargin, 36, metaW, 18, Component.literal("Name"));
        nameBox.setMaxLength(40);
        nameBox.setValue(kit.name);
        this.addRenderableWidget(nameBox);

        categoryBox = new EditBox(this.font, leftMargin + metaW + 6, 36, metaW, 18, Component.literal("Category"));
        categoryBox.setMaxLength(24);
        categoryBox.setValue(kit.category);
        this.addRenderableWidget(categoryBox);

        iconBox = new EditBox(this.font, leftMargin + (metaW + 6) * 2, 36, metaW, 18, Component.literal("Icon ID"));
        iconBox.setMaxLength(64);
        iconBox.setValue(kit.iconItemId);
        this.addRenderableWidget(iconBox);

        descBox = new EditBox(this.font, leftMargin + (metaW + 6) * 3, 36, metaW, 18, Component.literal("Description"));
        descBox.setMaxLength(80);
        descBox.setValue(kit.description);
        this.addRenderableWidget(descBox);

        // Inspector panel (middle/right)
        int rightX = gridLeft + 206;
        int rightW = Math.min(230, Math.max(185, totalW - 220));
        int rightY = gridTop + 16;

        itemBox = new EditBox(this.font, rightX, rightY + 14, rightW - 52, 18, Component.literal("Item ID"));
        itemBox.setMaxLength(80);
        this.addRenderableWidget(itemBox);

        countBox = new EditBox(this.font, rightX + rightW - 46, rightY + 14, 46, 18, Component.literal("Qty"));
        this.addRenderableWidget(countBox);

        customNameBox = new EditBox(this.font, rightX, rightY + 46, rightW, 18, Component.literal("Custom Item Name"));
        customNameBox.setMaxLength(48);
        this.addRenderableWidget(customNameBox);

        enchantBox = new EditBox(this.font, rightX, rightY + 78, rightW - 92, 18, Component.literal("Enchant (id=level)"));
        enchantBox.setMaxLength(80);
        this.addRenderableWidget(enchantBox);

        this.addRenderableWidget(Button.builder(Component.literal("Enchantments"), btn -> openEnchantmentEditorForSelected())
                .bounds(rightX + rightW - 88, rightY + 77, 88, 20).build());

        loadSelectedSlotIntoInputs();

        int halfBtn = (rightW - 6) / 2;
        this.addRenderableWidget(Button.builder(Component.literal("Set Slot"), btn -> applyInputsToSelectedSlot())
                .bounds(rightX, rightY + 102, halfBtn, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Clear Slot"), btn -> clearSelectedSlot())
                .bounds(rightX + halfBtn + 6, rightY + 102, halfBtn, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal(kit.favorite ? "Favorite: YES" : "Favorite: NO"), btn -> {
            kit.favorite = !kit.favorite;
            saveMetadata();
            this.init();
        }).bounds(rightX, rightY + 126, halfBtn, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Save Kit"), btn -> {
            saveMetadata();
            ControlCraftClient.getConfigManager().getActivityLog().record("Kit", "Updated Kit '" + kit.name + "'");
            ControlCraftClient.getNotificationManager().showSuccess("KIT SAVED", kit.name);
        }).bounds(rightX + halfBtn + 6, rightY + 126, halfBtn, 20).build());

        // Undo / Redo row
        Button undoBtn = Button.builder(Component.literal("Undo"), btn -> {
            KitSnapshot prev = undoHistory.undo(captureSnapshot());
            if (prev != null) {
                restoreSnapshot(prev);
                this.init();
            }
        }).bounds(gridLeft, gridTop + 132, 60, 18).build();
        undoBtn.active = undoHistory.canUndo();
        this.addRenderableWidget(undoBtn);

        Button redoBtn = Button.builder(Component.literal("Redo"), btn -> {
            KitSnapshot next = undoHistory.redo(captureSnapshot());
            if (next != null) {
                restoreSnapshot(next);
                this.init();
            }
        }).bounds(gridLeft + 64, gridTop + 132, 60, 18).build();
        redoBtn.active = undoHistory.canRedo();
        this.addRenderableWidget(redoBtn);

        this.addRenderableWidget(Button.builder(Component.literal("Cat Color"), btn -> {
            int[] palette = {0xFF00D4FF, 0xFF9D6BFF, 0xFF22C55E, 0xFFF59E0B, 0xFFEF4444, 0xFFEC4899, 0};
            int curIdx = 0;
            for (int i = 0; i < palette.length; i++) {
                if (palette[i] == kit.categoryColor) { curIdx = i; break; }
            }
            kit.categoryColor = palette[(curIdx + 1) % palette.length];
            ControlCraftClient.getKitManager().setCategoryColor(kit.category, kit.categoryColor);
            saveMetadata();
        }).bounds(gridLeft + 128, gridTop + 132, 66, 18).build());

        notesBox = new EditBox(this.font, gridLeft, gridTop + 154, 194, 18, Component.literal("Kit Notes"));
        notesBox.setMaxLength(160);
        notesBox.setHint(Component.literal("Kit notes..."));
        notesBox.setValue(kit.notes == null ? "" : kit.notes);
        this.addRenderableWidget(notesBox);

        // Item Picker (bottom or far-right)
        int pickerX = (totalW >= 620) ? (rightX + rightW + 12) : gridLeft;
        int pickerY = (totalW >= 620) ? gridTop : (gridTop + 168);
        int pickerW = (totalW >= 620) ? (leftMargin + totalW - pickerX - 6) : totalW - 12;

        String prevPickerQ = pickerSearchBox != null ? pickerSearchBox.getValue() : "";
        pickerSearchBox = new EditBox(this.font, pickerX, pickerY + 14, Math.max(80, pickerW - 50), 16, Component.literal("Find Item"));
        pickerSearchBox.setHint(Component.literal("Search items..."));
        pickerSearchBox.setValue(prevPickerQ);
        pickerSearchBox.setResponder(q -> rebuildPickerItems(q));
        this.addRenderableWidget(pickerSearchBox);

        this.addRenderableWidget(Button.builder(Component.literal("<"), btn -> {
            if (pickerPage > 0) pickerPage--;
        }).bounds(pickerX + pickerW - 44, pickerY + 14, 20, 16).build());

        this.addRenderableWidget(Button.builder(Component.literal(">"), btn -> {
            pickerPage++;
        }).bounds(pickerX + pickerW - 22, pickerY + 14, 20, 16).build());

        this.addRenderableWidget(Button.builder(Component.literal("Back to Kit Manager"), btn -> onClose())
                .bounds(this.width / 2 - 100, this.height - 28, 200, 20).build());
    }

    private void openEnchantmentEditorForSelected() {
        KitItemEntry entry = findEntry(selectedGroup, selectedSlot);
        if (entry == null) {
            String rawItem = itemBox != null ? itemBox.getValue().trim() : "";
            if (rawItem.isEmpty() || rawItem.equals("minecraft:air")) {
                ControlCraftClient.getNotificationManager().showError("Select or place an item in this slot first.");
                return;
            }
            applyInputsToSelectedSlot();
            entry = findEntry(selectedGroup, selectedSlot);
        }
        if (entry == null) return;
        undoHistory.pushSnapshot(captureSnapshot());
        KitItemEntry target = entry;
        Minecraft.getInstance().gui.setScreen(new EnchantmentEditorScreen(this, target, () -> {
            ControlCraftClient.getKitManager().saveKit(kit);
            loadSelectedSlotIntoInputs();
        }));
    }

    private KitSnapshot captureSnapshot() {
        List<KitItemEntry> h = new ArrayList<>();
        for (KitItemEntry e : kit.hotbar) h.add(e.copy());
        List<KitItemEntry> m = new ArrayList<>();
        for (KitItemEntry e : kit.mainInventory) m.add(e.copy());
        List<KitItemEntry> a = new ArrayList<>();
        for (KitItemEntry e : kit.armor) a.add(e.copy());
        return new KitSnapshot(h, m, a, kit.offhand != null ? kit.offhand.copy() : null);
    }

    private void restoreSnapshot(KitSnapshot snap) {
        kit.hotbar.clear();
        kit.hotbar.addAll(snap.hotbar);
        kit.mainInventory.clear();
        kit.mainInventory.addAll(snap.main);
        kit.armor.clear();
        kit.armor.addAll(snap.armor);
        kit.offhand = snap.offhand;
        ControlCraftClient.getKitManager().saveKit(kit);
        loadSelectedSlotIntoInputs();
    }

    private void saveMetadata() {
        if (nameBox == null) return;
        String n = nameBox.getValue().trim();
        if (!n.isEmpty()) kit.name = n;
        String c = categoryBox.getValue().trim();
        kit.category = c.isEmpty() ? "General" : c;
        String ic = iconBox.getValue().trim();
        kit.iconItemId = ic.isEmpty() ? "minecraft:chest" : ic;
        kit.description = descBox.getValue().trim();
        if (notesBox != null) kit.notes = notesBox.getValue().trim();
        ControlCraftClient.getKitManager().saveKit(kit);
    }

    private KitItemEntry findEntry(SlotGroup group, int slot) {
        List<KitItemEntry> list = switch (group) {
            case HOTBAR -> kit.hotbar;
            case MAIN -> kit.mainInventory;
            case ARMOR -> kit.armor;
            case OFFHAND -> kit.offhand == null ? List.of() : List.of(kit.offhand);
        };
        for (KitItemEntry e : list) {
            if (e.slot == slot) return e;
        }
        return null;
    }

    private void setEntry(SlotGroup group, int slot, KitItemEntry entry) {
        if (group == SlotGroup.OFFHAND) {
            if (entry != null) entry.slot = 0;
            kit.offhand = entry;
            return;
        }
        List<KitItemEntry> list = switch (group) {
            case HOTBAR -> kit.hotbar;
            case MAIN -> kit.mainInventory;
            case ARMOR -> kit.armor;
            default -> kit.hotbar;
        };
        list.removeIf(e -> e.slot == slot);
        if (entry != null) {
            entry.slot = slot;
            list.add(entry);
        }
    }

    private void loadSelectedSlotIntoInputs() {
        KitItemEntry e = findEntry(selectedGroup, selectedSlot);
        if (e == null) {
            itemBox.setValue("minecraft:diamond_sword");
            countBox.setValue("1");
            customNameBox.setValue("");
            enchantBox.setValue("");
        } else {
            itemBox.setValue(e.itemId);
            countBox.setValue(String.valueOf(e.count));
            customNameBox.setValue(e.customName == null ? "" : e.customName);
            if (e.enchantments != null && !e.enchantments.isEmpty()) {
                var first = e.enchantments.entrySet().iterator().next();
                enchantBox.setValue(first.getKey() + "=" + first.getValue());
            } else {
                enchantBox.setValue("");
            }
        }
    }

    private void applyInputsToSelectedSlot() {
        String id = itemBox.getValue().trim();
        if (id.isEmpty()) return;
        undoHistory.pushSnapshot(captureSnapshot());
        int qty = 1;
        try {
            qty = Math.max(1, Math.min(64, Integer.parseInt(countBox.getValue().trim())));
        } catch (NumberFormatException ignored) {}

        KitItemEntry entry = new KitItemEntry(selectedSlot, id, qty);
        entry.customName = customNameBox.getValue().trim();
        String enchRaw = enchantBox.getValue().trim();
        if (enchRaw.contains("=")) {
            String[] parts = enchRaw.split("=", 2);
            try {
                entry.enchantments.put(parts[0].trim(), Math.max(1, Integer.parseInt(parts[1].trim())));
            } catch (NumberFormatException ignored) {}
        }
        setEntry(selectedGroup, selectedSlot, entry);
        saveMetadata();
        this.init();
    }

    private void clearSelectedSlot() {
        undoHistory.pushSnapshot(captureSnapshot());
        setEntry(selectedGroup, selectedSlot, null);
        saveMetadata();
        loadSelectedSlotIntoInputs();
        this.init();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int accent = ControlTheme.getAccent();
        int totalW = Math.min(this.width - 24, 680);
        int leftMargin = Math.max(12, (this.width - totalW) / 2);

        graphics.fill(0, 0, this.width, this.height, ControlTheme.bgMain());
        graphics.fill(0, 0, this.width, 24, ControlTheme.bgTopbar());
        graphics.fill(0, 23, this.width, 24, ControlTheme.borderSubtle());
        graphics.text(this.font, Component.literal("KIT INVENTORY EDITOR  |  " + kit.name), leftMargin, 8, accent, false);
        graphics.text(this.font, Component.literal("Drag & drop slots or Shift-Click to swap"), this.width - 230, 8, ControlTheme.TEXT_MUTED, false);

        // Labels for top inputs
        int metaW = (totalW - 18) / 4;
        graphics.text(this.font, Component.literal("Name"), leftMargin, 27, ControlTheme.TEXT_MUTED, false);
        graphics.text(this.font, Component.literal("Category"), leftMargin + metaW + 6, 27, ControlTheme.TEXT_MUTED, false);
        graphics.text(this.font, Component.literal("Icon Item"), leftMargin + (metaW + 6) * 2, 27, ControlTheme.TEXT_MUTED, false);
        graphics.text(this.font, Component.literal("Description"), leftMargin + (metaW + 6) * 3, 27, ControlTheme.TEXT_MUTED, false);

        // Left Inventory Panel
        UiRenderer.drawBeveledPanel(graphics, gridLeft - 6, gridTop - 6, 198, 164, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
        String[] armorLabels = { "Boots", "Legs", "Chest", "Helm" };
        for (int i = 0; i < 4; i++) {
            drawSlot(graphics, mouseX, mouseY, gridLeft + i * 21, gridTop, SlotGroup.ARMOR, i, armorLabels[i], accent);
        }
        drawSlot(graphics, mouseX, mouseY, gridLeft + 168, gridTop, SlotGroup.OFFHAND, 0, "Offhand", accent);

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slot = 9 + row * 9 + col;
                drawSlot(graphics, mouseX, mouseY, gridLeft + col * 21, gridTop + 26 + row * 21, SlotGroup.MAIN, slot, "Slot " + slot, accent);
            }
        }

        for (int col = 0; col < 9; col++) {
            drawSlot(graphics, mouseX, mouseY, gridLeft + col * 21, gridTop + 96, SlotGroup.HOTBAR, col, "Hotbar " + (col + 1), accent);
        }

        // Inspector Panel
        int rightX = gridLeft + 206;
        int rightW = Math.min(230, Math.max(185, totalW - 220));
        UiRenderer.drawBeveledPanel(graphics, rightX - 6, gridTop - 6, rightW + 12, 164, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
        graphics.text(this.font, Component.literal("Slot: " + selectedGroup.name() + " #" + selectedSlot),
                rightX, gridTop + 2, accent, false);
        graphics.text(this.font, Component.literal("Item ID & Qty"), rightX, gridTop + 20, ControlTheme.TEXT_SECONDARY, false);
        graphics.text(this.font, Component.literal("Custom Item Name"), rightX, gridTop + 52, ControlTheme.TEXT_SECONDARY, false);
        graphics.text(this.font, Component.literal("Enchantment (id=level)"), rightX, gridTop + 84, ControlTheme.TEXT_SECONDARY, false);

        // Item Picker Grid
        int pickerX = (totalW >= 620) ? (rightX + rightW + 12) : gridLeft;
        int pickerY = (totalW >= 620) ? gridTop : (gridTop + 168);
        int pickerW = (totalW >= 620) ? (leftMargin + totalW - pickerX - 6) : totalW - 12;
        int pickerH = (totalW >= 620) ? 164 : Math.max(70, this.height - pickerY - 34);
        UiRenderer.drawBeveledPanel(graphics, pickerX - 6, pickerY - 6, pickerW + 12, pickerH, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
        graphics.text(this.font, Component.literal("ITEM PICKER"), pickerX, pickerY + 2, accent, false);

        int cols = Math.max(4, pickerW / 20);
        int rows = Math.max(1, (pickerH - 42) / 20);
        int perPage = cols * rows;
        int maxPage = Math.max(0, (pickerItems.size() - 1) / Math.max(1, perPage));
        if (pickerPage > maxPage) pickerPage = maxPage;

        int startIdx = pickerPage * perPage;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int idx = startIdx + r * cols + c;
                if (idx >= pickerItems.size()) break;
                int sx = pickerX + c * 20;
                int sy = pickerY + 34 + r * 20;
                Item item = pickerItems.get(idx);
                boolean hov = UiRenderer.isInside(mouseX, mouseY, sx, sy, 18, 18);
                UiRenderer.drawVanillaSlot(graphics, sx, sy, 18, hov, false, accent);
                ItemStack stack = new ItemStack(item);
                graphics.item(stack, sx + 1, sy + 1);
                if (hov) {
                    graphics.setTooltipForNextFrame(this.font, item.getName(stack), mouseX, mouseY);
                }
            }
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        // Draw dragged item under cursor
        if (dragging && dragEntry != null) {
            ItemStack dragStack = KitSwitchingManager.buildPreviewStack(dragEntry);
            if (!dragStack.isEmpty()) {
                graphics.item(dragStack, mouseX - 8, mouseY - 8);
                graphics.itemDecorations(this.font, dragStack, mouseX - 8, mouseY - 8);
            }
        }
    }

    private void drawSlot(GuiGraphicsExtractor g, int mx, int my, int x, int y, SlotGroup group, int slot, String emptyTip, int accent) {
        boolean selected = (selectedGroup == group && selectedSlot == slot);
        boolean hovered = UiRenderer.isInside(mx, my, x, y, 18, 18);
        UiRenderer.drawVanillaSlot(g, x, y, 18, hovered, selected, accent);

        KitItemEntry entry = findEntry(group, slot);
        if (entry != null) {
            ItemStack stack = KitSwitchingManager.buildPreviewStack(entry);
            if (!stack.isEmpty()) {
                g.item(stack, x + 1, y + 1);
                g.itemDecorations(this.font, stack, x + 1, y + 1);
                if (hovered && !dragging) {
                    g.setTooltipForNextFrame(this.font, Component.literal(entry.itemId + " x" + entry.count), mx, my);
                }
                return;
            }
        }
        if (hovered && !dragging) {
            g.setTooltipForNextFrame(this.font, Component.literal(emptyTip + " (Empty)"), mx, my);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();

            // Check inventory slots
            SlotHit hit = findSlotAt(mx, my);
            if (hit != null) {
                if (Minecraft.getInstance().hasShiftDown() && (selectedGroup != hit.group || selectedSlot != hit.slot)) {
                    undoHistory.pushSnapshot(captureSnapshot());
                    KitItemEntry a = findEntry(selectedGroup, selectedSlot);
                    KitItemEntry b = findEntry(hit.group, hit.slot);
                    setEntry(selectedGroup, selectedSlot, b == null ? null : b.copy());
                    setEntry(hit.group, hit.slot, a == null ? null : a.copy());
                    saveMetadata();
                } else {
                    KitItemEntry clicked = findEntry(hit.group, hit.slot);
                    if (clicked != null) {
                        dragging = true;
                        dragSourceGroup = hit.group;
                        dragSourceSlot = hit.slot;
                        dragEntry = clicked.copy();
                    }
                }
                selectedGroup = hit.group;
                selectedSlot = hit.slot;
                loadSelectedSlotIntoInputs();
                return true;
            }

            // Check Item Picker click
            int totalW = Math.min(this.width - 24, 680);
            int leftMargin = Math.max(12, (this.width - totalW) / 2);
            int rightX = gridLeft + 206;
            int rightW = Math.min(230, Math.max(185, totalW - 220));
            int pickerX = (totalW >= 620) ? (rightX + rightW + 12) : gridLeft;
            int pickerY = (totalW >= 620) ? gridTop : (gridTop + 168);
            int pickerW = (totalW >= 620) ? (leftMargin + totalW - pickerX - 6) : totalW - 12;
            int pickerH = (totalW >= 620) ? 164 : Math.max(70, this.height - pickerY - 34);
            int cols = Math.max(4, pickerW / 20);
            int rows = Math.max(1, (pickerH - 42) / 20);
            int perPage = cols * rows;
            int startIdx = pickerPage * perPage;
            for (int r = 0; r < rows; r++) {
                for (int c = 0; c < cols; c++) {
                    int idx = startIdx + r * cols + c;
                    if (idx >= pickerItems.size()) break;
                    int sx = pickerX + c * 20;
                    int sy = pickerY + 34 + r * 20;
                    if (UiRenderer.isInside(mx, my, sx, sy, 18, 18)) {
                        undoHistory.pushSnapshot(captureSnapshot());
                        String id = BuiltInRegistries.ITEM.getKey(pickerItems.get(idx)).toString();
                        itemBox.setValue(id);
                        applyInputsToSelectedSlot();
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging && event.button() == 0) {
            SlotHit target = findSlotAt(event.x(), event.y());
            if (target != null && (target.group != dragSourceGroup || target.slot != dragSourceSlot)) {
                undoHistory.pushSnapshot(captureSnapshot());
                KitItemEntry targetExisting = findEntry(target.group, target.slot);
                setEntry(target.group, target.slot, dragEntry);
                setEntry(dragSourceGroup, dragSourceSlot, targetExisting == null ? null : targetExisting.copy());
                saveMetadata();
                selectedGroup = target.group;
                selectedSlot = target.slot;
                loadSelectedSlotIntoInputs();
            }
            dragging = false;
            dragSourceGroup = null;
            dragSourceSlot = -1;
            dragEntry = null;
            return true;
        }
        return super.mouseReleased(event);
    }

    private record SlotHit(SlotGroup group, int slot) {}

    private SlotHit findSlotAt(double mx, double my) {
        for (int i = 0; i < 4; i++) {
            if (UiRenderer.isInside(mx, my, gridLeft + i * 21, gridTop, 18, 18)) return new SlotHit(SlotGroup.ARMOR, i);
        }
        if (UiRenderer.isInside(mx, my, gridLeft + 168, gridTop, 18, 18)) return new SlotHit(SlotGroup.OFFHAND, 0);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int slot = 9 + row * 9 + col;
                if (UiRenderer.isInside(mx, my, gridLeft + col * 21, gridTop + 26 + row * 21, 18, 18)) {
                    return new SlotHit(SlotGroup.MAIN, slot);
                }
            }
        }
        for (int col = 0; col < 9; col++) {
            if (UiRenderer.isInside(mx, my, gridLeft + col * 21, gridTop + 96, 18, 18)) {
                return new SlotHit(SlotGroup.HOTBAR, col);
            }
        }
        return null;
    }

    @Override
    public void onClose() {
        saveMetadata();
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
