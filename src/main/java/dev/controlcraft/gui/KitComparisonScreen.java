package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.enchantment.EnchantmentManager;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.kit.Kit;
import dev.controlcraft.kit.KitItemEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class KitComparisonScreen extends Screen {
    private record DiffLine(String label, String detail, int color) {}

    private final Screen parent;
    private int idxA = 0;
    private int idxB = 1;
    private int scroll = 0;
    private final List<DiffLine> diffs = new ArrayList<>();

    public KitComparisonScreen(Screen parent) {
        super(Component.literal("Kit Comparison"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int panelW = Math.min(this.width - 28, 640);
        int left = (this.width - panelW) / 2;
        int top = 16;

        List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
        if (!kits.isEmpty()) {
            idxA = Math.floorMod(idxA, kits.size());
            idxB = kits.size() > 1 ? Math.floorMod(idxB, kits.size()) : 0;
        }

        String nameA = kits.isEmpty() ? "None" : kits.get(idxA).name;
        String nameB = kits.isEmpty() ? "None" : kits.get(idxB).name;

        int btnW = (panelW - 24) / 2;
        this.addRenderableWidget(Button.builder(Component.literal("Kit A: " + nameA), btn -> {
            if (!kits.isEmpty()) {
                idxA = (idxA + 1) % kits.size();
                recomputeDiffs();
                this.init();
            }
        }).bounds(left + 8, top + 28, btnW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Kit B: " + nameB), btn -> {
            if (!kits.isEmpty()) {
                idxB = (idxB + 1) % kits.size();
                recomputeDiffs();
                this.init();
            }
        }).bounds(left + 16 + btnW, top + 28, btnW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Back"), btn -> onClose())
                .bounds(this.width / 2 - 60, this.height - 28, 120, 20).build());

        recomputeDiffs();
    }

    private void recomputeDiffs() {
        diffs.clear();
        scroll = 0;
        List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
        if (kits.size() < 2) {
            diffs.add(new DiffLine("Not Enough Kits", "Create at least 2 Kits to compare differences.", ControlTheme.WARNING));
            return;
        }
        Kit a = kits.get(idxA);
        Kit b = kits.get(idxB);

        if (!a.category.equals(b.category)) {
            diffs.add(new DiffLine("Category", a.category + "  ->  " + b.category, ControlTheme.ACCENT_CYAN));
        }
        if (a.favorite != b.favorite) {
            diffs.add(new DiffLine("Favorite", (a.favorite ? "Yes" : "No") + "  ->  " + (b.favorite ? "Yes" : "No"), ControlTheme.ACCENT_AMBER));
        }
        if (!a.notes.equals(b.notes)) {
            diffs.add(new DiffLine("Notes", (a.notes.isEmpty() ? "(empty)" : a.notes) + "  ->  " + (b.notes.isEmpty() ? "(empty)" : b.notes), ControlTheme.TEXT_SECONDARY));
        }

        compareSlotGroup("Hotbar", indexBySlot(a.hotbar), indexBySlot(b.hotbar));
        compareSlotGroup("Main Inventory", indexBySlot(a.mainInventory), indexBySlot(b.mainInventory));
        compareSlotGroup("Armor", indexBySlot(a.armor), indexBySlot(b.armor));

        if (a.offhand != null || b.offhand != null) {
            compareEntry("Offhand", a.offhand, b.offhand);
        }

        if (diffs.isEmpty()) {
            diffs.add(new DiffLine("Identical Kits", "No differences found between '" + a.name + "' and '" + b.name + "'.", ControlTheme.SUCCESS));
        }
    }

    private Map<Integer, KitItemEntry> indexBySlot(List<KitItemEntry> list) {
        Map<Integer, KitItemEntry> map = new LinkedHashMap<>();
        for (KitItemEntry e : list) map.put(e.slot, e);
        return map;
    }

    private void compareSlotGroup(String groupName, Map<Integer, KitItemEntry> aMap, Map<Integer, KitItemEntry> bMap) {
        Set<Integer> allSlots = new LinkedHashSet<>(aMap.keySet());
        allSlots.addAll(bMap.keySet());
        for (int slot : allSlots) {
            compareEntry(groupName + " #" + (slot + 1), aMap.get(slot), bMap.get(slot));
        }
    }

    private void compareEntry(String label, KitItemEntry ea, KitItemEntry eb) {
        if (ea == null && eb != null) {
            diffs.add(new DiffLine("+ " + label, "Added in Kit B: " + eb.itemId + " x" + eb.count + formatEnch(eb), ControlTheme.SUCCESS));
        } else if (ea != null && eb == null) {
            diffs.add(new DiffLine("- " + label, "Only in Kit A: " + ea.itemId + " x" + ea.count + formatEnch(ea), ControlTheme.ERROR));
        } else if (ea != null) {
            if (!ea.itemId.equals(eb.itemId)) {
                diffs.add(new DiffLine("~ " + label, ea.itemId + " -> " + eb.itemId, ControlTheme.WARNING));
            } else {
                if (ea.count != eb.count) {
                    diffs.add(new DiffLine("# " + label + " (" + ea.itemId + ")", "Qty: x" + ea.count + " -> x" + eb.count, ControlTheme.ACCENT_CYAN));
                }
                if (!ea.enchantments.equals(eb.enchantments)) {
                    diffs.add(new DiffLine("* " + label + " Enchants", formatEnch(ea) + " -> " + formatEnch(eb), ControlTheme.ACCENT_PURPLE));
                }
                if (!ea.customName.equals(eb.customName)) {
                    diffs.add(new DiffLine("Name " + label, "'" + ea.customName + "' -> '" + eb.customName + "'", ControlTheme.TEXT_PRIMARY));
                }
            }
        }
    }

    private String formatEnch(KitItemEntry e) {
        if (e.enchantments == null || e.enchantments.isEmpty()) return "";
        EnchantmentManager em = ControlCraftClient.getEnchantmentManager();
        StringBuilder sb = new StringBuilder(" [");
        int i = 0;
        for (var en : e.enchantments.entrySet()) {
            if (i++ > 0) sb.append(", ");
            sb.append(em.getDisplayNameFor(en.getKey())).append(" ").append(EnchantmentManager.toRoman(en.getValue()));
        }
        sb.append("]");
        return sb.toString();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xFF0E1118);
        int panelW = Math.min(this.width - 28, 640);
        int left = (this.width - panelW) / 2;
        int top = 16;
        int listTop = top + 58;
        int listH = this.height - listTop - 38;

        UiRenderer.drawBeveledPanel(g, left, top, panelW, this.height - 52, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
        g.text(this.font, Component.literal("Kit Comparison & Visual Diff"), left + 10, top + 10, ControlTheme.getAccent(), false);

        UiRenderer.drawBeveledPanel(g, left + 8, listTop, panelW - 16, listH, ControlTheme.bgMain(), ControlTheme.borderSubtle());
        int rowH = 22;
        int visible = Math.max(1, (listH - 6) / rowH);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, diffs.size() - visible)));

        for (int i = 0; i < visible && (i + scroll) < diffs.size(); i++) {
            DiffLine d = diffs.get(i + scroll);
            int ry = listTop + 4 + i * rowH;
            UiRenderer.drawCard(g, left + 12, ry, panelW - 28, rowH - 2, false, false, d.color());
            g.text(this.font, Component.literal(d.label()), left + 18, ry + 5, d.color(), false);
            int lx = left + 170;
            g.text(this.font, Component.literal(font.plainSubstrByWidth(d.detail(), panelW - 196)), lx, ry + 5, ControlTheme.TEXT_PRIMARY, false);
        }
        UiRenderer.drawScrollbar(g, left + panelW - 14, listTop + 4, listH - 8, scroll, visible, diffs.size(), ControlTheme.getAccent());

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
