package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.enhancements.EnhancementRegistry;
import dev.controlcraft.enhancements.EnhancementRegistry.CategoryDef;
import dev.controlcraft.enhancements.EnhancementRegistry.EnhancementDef;
import dev.controlcraft.enhancements.EnhancementRegistry.ExcludedFeature;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.IconPackManager;
import dev.controlcraft.gui.theme.UiRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Dedicated accordion UI for ControlCraft's 20 fair-play Enhancement categories.
 * All categories start collapsed by default and every enhancement starts OFF by default.
 */
public class EnhancementsScreen extends Screen {
    private final Screen parent;
    private final Set<String> expandedCategories = new LinkedHashSet<>(); // ALL collapsed by default!
    private EditBox searchBox;
    private boolean showExcludedView = false;
    private int scrollOffset = 0;

    private record Row(boolean isCategory, CategoryDef category, EnhancementDef enhancement) {}
    private List<Row> cachedRows = List.of();

    public EnhancementsScreen(Screen parent) {
        super(Component.literal("Enhancements"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();

        // Top Bar
        String prevQ = searchBox != null ? searchBox.getValue() : "";
        searchBox = new EditBox(this.font, 12, 7, Math.min(200, Math.max(110, this.width / 4)), 20, Component.literal("Search Enhancements"));
        searchBox.setHint(Component.literal("Search enhancements..."));
        searchBox.setValue(prevQ);
        searchBox.setResponder(q -> {
            scrollOffset = 0;
            this.init();
        });
        this.addRenderableWidget(searchBox);

        this.addRenderableWidget(Button.builder(Component.literal(showExcludedView ? "Back to List" : "Fair-Play Audit"), btn -> {
            showExcludedView = !showExcludedView;
            scrollOffset = 0;
            this.init();
        }).bounds(this.width - 310, 7, 94, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Collapse All"), btn -> {
            expandedCategories.clear();
            scrollOffset = 0;
            this.init();
        }).bounds(this.width - 212, 7, 78, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Disable All"), btn ->
                Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(
                        this,
                        "Disable All Enhancements?",
                        "Turn OFF every Enhancement toggle? Your other settings and Kits stay untouched.",
                        () -> {
                            EnhancementRegistry.disableAll();
                            ControlCraftClient.getNotificationManager().showInfo("All enhancements disabled.");
                            this.init();
                        }
                ))
        ).bounds(this.width - 130, 7, 70, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Back"), btn -> onClose())
                .bounds(this.width - 56, 7, 48, 20).build());

        if (showExcludedView) return;

        rebuildRows();
        int topY = 42;
        int rowH = 26;
        int visible = Math.max(1, (this.height - topY - 12) / rowH);
        int maxScroll = Math.max(0, cachedRows.size() - visible);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        for (int i = 0; i < visible && (i + scrollOffset) < cachedRows.size(); i++) {
            Row row = cachedRows.get(i + scrollOffset);
            int ry = topY + i * rowH;

            if (row.isCategory()) {
                CategoryDef cat = row.category();
                boolean exp = expandedCategories.contains(cat.id());
                String prefix = exp ? "[-] " : "[+] ";
                int total = EnhancementRegistry.getByCategory(cat.id()).size();
                int enabledInCat = 0;
                for (EnhancementDef d : EnhancementRegistry.getByCategory(cat.id())) {
                    if (EnhancementRegistry.isEnabled(d.id())) enabledInCat++;
                }
                String label = prefix + cat.name() + " (" + enabledInCat + "/" + total + ")";
                this.addRenderableWidget(Button.builder(Component.literal(label), btn -> {
                    if (expandedCategories.contains(cat.id())) expandedCategories.remove(cat.id());
                    else expandedCategories.add(cat.id());
                    this.init();
                }).bounds(34, ry + 1, this.width - 54, 22).build());
            } else {
                EnhancementDef def = row.enhancement();
                boolean on = EnhancementRegistry.isEnabled(def.id());
                int rightX = this.width - 20;

                this.addRenderableWidget(Button.builder(Component.literal(on ? "ON" : "OFF"), btn -> {
                    EnhancementRegistry.setEnabled(def.id(), !on);
                    this.init();
                }).bounds(rightX - 46, ry + 2, 46, 20).build());

                if (def.hasThreshold()) {
                    int val = EnhancementRegistry.getThreshold(def.id());
                    this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
                        EnhancementRegistry.setThreshold(def.id(), val + 5);
                        this.init();
                    }).bounds(rightX - 70, ry + 2, 20, 20).build());

                    this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
                        EnhancementRegistry.setThreshold(def.id(), val - 5);
                        this.init();
                    }).bounds(rightX - 134, ry + 2, 20, 20).build());
                }
            }
        }
    }

    private void rebuildRows() {
        String q = searchBox != null ? searchBox.getValue().toLowerCase(Locale.ROOT).trim() : "";
        List<Row> rows = new ArrayList<>();
        for (CategoryDef cat : EnhancementRegistry.getCategories()) {
            List<EnhancementDef> items = EnhancementRegistry.getByCategory(cat.id());
            if (!q.isEmpty()) {
                List<EnhancementDef> matching = new ArrayList<>();
                boolean catMatches = cat.name().toLowerCase(Locale.ROOT).contains(q)
                        || cat.description().toLowerCase(Locale.ROOT).contains(q);
                for (EnhancementDef d : items) {
                    if (catMatches || d.name().toLowerCase(Locale.ROOT).contains(q)
                            || d.description().toLowerCase(Locale.ROOT).contains(q)) {
                        matching.add(d);
                    }
                }
                if (matching.isEmpty()) continue;
                rows.add(new Row(true, cat, null));
                for (EnhancementDef d : matching) rows.add(new Row(false, cat, d));
            } else {
                rows.add(new Row(true, cat, null));
                if (expandedCategories.contains(cat.id())) {
                    for (EnhancementDef d : items) rows.add(new Row(false, cat, d));
                }
            }
        }
        cachedRows = rows;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int accent = ControlTheme.getAccent();
        g.fill(0, 0, this.width, this.height, ControlTheme.bgMain());
        g.fill(0, 0, this.width, 34, ControlTheme.bgTopbar());
        g.fill(0, 33, this.width, 34, ControlTheme.borderSubtle());

        if (showExcludedView) {
            UiRenderer.drawBeveledPanel(g, 14, 42, this.width - 28, this.height - 56, ControlTheme.bgPanel(), ControlTheme.WARNING);
            g.text(this.font, Component.literal("Fair-Play & Anti-Cheat Exclusion Audit"), 24, 52, ControlTheme.WARNING, false);
            g.text(this.font, Component.literal("These requested features were intentionally excluded and NOT implemented (not even as OFF toggles):"),
                    24, 66, ControlTheme.TEXT_SECONDARY, false);
            int y = 88;
            for (ExcludedFeature ex : EnhancementRegistry.EXCLUDED_FEATURES) {
                g.text(this.font, Component.literal("• [" + ex.category() + "] " + ex.featureName()), 24, y, ControlTheme.ERROR, false);
                y += 12;
                g.text(this.font, Component.literal("  Why: " + ex.reason()), 26, y, ControlTheme.TEXT_SECONDARY, false);
                y += 12;
                g.text(this.font, Component.literal("  Fair Alternative: " + ex.fairAlternative()), 26, y, ControlTheme.SUCCESS, false);
                y += 18;
            }
            super.extractRenderState(g, mouseX, mouseY, partialTick);
            return;
        }

        int topY = 42;
        int rowH = 26;
        int visible = Math.max(1, (this.height - topY - 12) / rowH);

        for (int i = 0; i < visible && (i + scrollOffset) < cachedRows.size(); i++) {
            Row row = cachedRows.get(i + scrollOffset);
            int ry = topY + i * rowH;

            if (row.isCategory()) {
                CategoryDef cat = row.category();
                IconPackManager.drawCategoryIcon(g, cat.iconKey(), 14, ry + 4, false, expandedCategories.contains(cat.id()), false, false, accent);
            } else {
                EnhancementDef def = row.enhancement();
                boolean on = EnhancementRegistry.isEnabled(def.id());
                UiRenderer.drawCard(g, 34, ry + 1, this.width - 54, 22, false, on, accent);
                int maxTextW = this.width - (def.hasThreshold() ? 200 : 120);
                g.text(this.font, Component.literal(this.font.plainSubstrByWidth(def.name(), Math.max(80, maxTextW / 2))),
                        42, ry + 7, on ? ControlTheme.TEXT_PRIMARY : ControlTheme.TEXT_SECONDARY, false);
                g.text(this.font, Component.literal(this.font.plainSubstrByWidth(def.description(), Math.max(80, maxTextW / 2))),
                        48 + Math.max(80, maxTextW / 2), ry + 7, ControlTheme.TEXT_MUTED, false);

                if (def.hasThreshold()) {
                    int val = EnhancementRegistry.getThreshold(def.id());
                    String tStr = val + def.thresholdUnit();
                    g.text(this.font, Component.literal(tStr), this.width - 130, ry + 7, accent, false);
                }
            }
        }

        UiRenderer.drawScrollbar(g, this.width - 10, topY, this.height - topY - 12, scrollOffset, visible, cachedRows.size(), accent);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!showExcludedView) {
            scrollOffset = Math.max(0, scrollOffset - (int) Math.signum(scrollY) * 2);
            this.init();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
