package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.enchantment.EnchantmentManager;
import dev.controlcraft.enchantment.EnchantmentManager.EnchantmentInfo;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.ResourceAssets;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.kit.KitItemEntry;
import dev.controlcraft.kit.KitSwitchingManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class EnchantmentEditorScreen extends Screen {
    private enum FilterMode { ALL, COMPATIBLE, FAVORITES, MODDED }

    private final Screen parent;
    private final KitItemEntry entry;
    private final Runnable onSaveCallback;
    private final Map<String, Integer> originalEnchantmentsSnapshot;

    private EditBox searchBox;
    private EditBox customNameBox;
    private FilterMode filterMode = FilterMode.ALL;
    private List<EnchantmentInfo> results = new ArrayList<>();
    private EnchantmentInfo selectedEnch = null;
    private int selectedLevel = 1;
    private int searchScroll = 0;
    private int appliedScroll = 0;

    private int panelLeft, panelTop, panelW, panelH;
    private int leftColX, leftColW, listTop, listH;
    private int rightColX, rightColW;

    public EnchantmentEditorScreen(Screen parent, KitItemEntry entry, Runnable onSaveCallback) {
        super(Component.literal("Enchantment & Item Editor"));
        this.parent = parent;
        this.entry = entry;
        this.onSaveCallback = onSaveCallback;
        this.originalEnchantmentsSnapshot = new LinkedHashMap<>(entry.enchantments);

        ModConfig.EnchantmentConfig ecfg = ControlCraftClient.getConfigManager().getConfig().enchantments;
        if (ecfg.compatibleOnlyDefault) this.filterMode = FilterMode.COMPATIBLE;
        else if (ecfg.moddedOnlyFilter) this.filterMode = FilterMode.MODDED;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        panelW = Math.min(this.width - 24, 680);
        panelH = Math.min(this.height - 24, 380);
        panelLeft = (this.width - panelW) / 2;
        panelTop = (this.height - panelH) / 2;

        leftColX = panelLeft + 10;
        leftColW = (panelW - 30) / 2 + 18;
        rightColX = leftColX + leftColW + 10;
        rightColW = panelW - leftColW - 30;
        listTop = panelTop + 86;
        listH = panelH - 122;

        ModConfig.EnchantmentConfig ecfg = ControlCraftClient.getConfigManager().getConfig().enchantments;

        // Item custom name editor in top bar
        String prevName = customNameBox != null ? customNameBox.getValue() : (entry.customName == null ? "" : entry.customName);
        customNameBox = new EditBox(this.font, panelLeft + 150, panelTop + 14, panelW - 310, 18, Component.literal("Custom Item Name"));
        customNameBox.setMaxLength(48);
        customNameBox.setHint(Component.literal("Custom item name (optional, supports § codes)"));
        customNameBox.setValue(prevName);
        customNameBox.setResponder(v -> entry.customName = v);
        this.addRenderableWidget(customNameBox);

        this.addRenderableWidget(Button.builder(Component.literal("Restore"), btn -> {
            entry.enchantments.clear();
            entry.enchantments.putAll(originalEnchantmentsSnapshot);
            refreshResults();
            ControlCraftClient.getNotificationManager().showInfo("Restored item enchantments.");
        }).bounds(panelLeft + panelW - 148, panelTop + 13, 66, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Done"), btn -> {
            if (onSaveCallback != null) onSaveCallback.run();
            onClose();
        }).bounds(panelLeft + panelW - 76, panelTop + 13, 66, 20).build());

        // Search Box
        String prevSearch = searchBox != null ? searchBox.getValue() : (ecfg.rememberLastSearch ? ecfg.lastSearchQuery : "");
        searchBox = new EditBox(this.font, leftColX, panelTop + 42, leftColW, 18, Component.literal("Search Enchantments"));
        searchBox.setMaxLength(48);
        searchBox.setHint(Component.literal("Search enchantments (e.g. Lunge, Sharpness)..."));
        searchBox.setValue(prevSearch);
        searchBox.setResponder(q -> {
            if (ecfg.rememberLastSearch) ecfg.lastSearchQuery = q;
            searchScroll = 0;
            refreshResults();
        });
        this.addRenderableWidget(searchBox);

        // Filter Pills
        int fw = (leftColW - 9) / 4;
        FilterMode[] modes = FilterMode.values();
        String[] labels = {"All", "Compatible", "Favorites", "Modded"};
        for (int i = 0; i < modes.length; i++) {
            FilterMode m = modes[i];
            String lbl = (filterMode == m ? "* " : "") + labels[i];
            this.addRenderableWidget(Button.builder(Component.literal(lbl), btn -> {
                filterMode = m;
                searchScroll = 0;
                refreshResults();
                this.init();
            }).bounds(leftColX + i * (fw + 3), panelTop + 64, fw, 18).build());
        }

        // Right Column: Level Selector & Actions
        int selY = panelTop + 68;
        int btnW = 28;
        this.addRenderableWidget(Button.builder(Component.literal("-"), btn -> {
            if (selectedEnch != null && selectedLevel > 1) selectedLevel--;
        }).bounds(rightColX, selY, btnW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("+"), btn -> {
            if (selectedEnch != null && selectedLevel < selectedEnch.maxLevel()) selectedLevel++;
        }).bounds(rightColX + 86, selY, btnW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Max"), btn -> {
            if (selectedEnch != null) selectedLevel = selectedEnch.maxLevel();
        }).bounds(rightColX + 118, selY, 44, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Apply"), btn -> applySelectedEnchantment())
                .bounds(rightColX + 166, selY, rightColW - 166, 20).build());

        // Bottom right actions: Clear All + Save as Profile + Apply Profile
        int botY = panelTop + panelH - 28;
        this.addRenderableWidget(Button.builder(Component.literal("Clear All"), btn -> {
            if (entry.enchantments.isEmpty()) return;
            if (ecfg.confirmBeforeRemove) {
                Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(
                        this,
                        "Clear Enchantments?",
                        "Remove all " + entry.enchantments.size() + " enchantments from this item?",
                        () -> {
                            entry.enchantments.clear();
                            refreshResults();
                        }
                ));
            } else {
                entry.enchantments.clear();
                refreshResults();
            }
        }).bounds(rightColX, botY, 72, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Save Profile"), btn -> saveCurrentAsProfile())
                .bounds(rightColX + 76, botY, 82, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Apply Profile"), btn -> cycleApplyProfile())
                .bounds(rightColX + 162, botY, rightColW - 162, 20).build());

        refreshResults();
    }

    private void refreshResults() {
        EnchantmentManager em = ControlCraftClient.getEnchantmentManager();
        ModConfig.EnchantmentConfig ecfg = ControlCraftClient.getConfigManager().getConfig().enchantments;
        ItemStack stack = KitSwitchingManager.buildPreviewStack(entry);
        String q = searchBox != null ? searchBox.getValue() : "";

        results = em.queryEnchantments(
                q,
                stack,
                entry.enchantments,
                filterMode == FilterMode.COMPATIBLE,
                filterMode == FilterMode.MODDED,
                filterMode == FilterMode.FAVORITES,
                ecfg.sortAlphabetically
        );
        if (selectedEnch != null) {
            for (EnchantmentInfo info : results) {
                if (info.id().equals(selectedEnch.id())) {
                    selectedEnch = info;
                    selectedLevel = Math.max(1, Math.min(info.maxLevel(), selectedLevel));
                    return;
                }
            }
        }
        if (!results.isEmpty()) {
            selectedEnch = results.get(0);
            selectedLevel = Math.min(selectedEnch.maxLevel(), entry.enchantments.getOrDefault(selectedEnch.id(), 1));
        } else {
            selectedEnch = null;
            selectedLevel = 1;
        }
    }

    private void applySelectedEnchantment() {
        if (selectedEnch == null) return;
        int lvl = Math.max(1, Math.min(selectedEnch.maxLevel(), selectedLevel));
        entry.enchantments.put(selectedEnch.id(), lvl);
        refreshResults();
        ControlCraftClient.getNotificationManager().showSuccess("Enchantment Applied",
                selectedEnch.displayName() + " " + EnchantmentManager.toRoman(lvl));
    }

    private void saveCurrentAsProfile() {
        if (entry.enchantments.isEmpty()) {
            ControlCraftClient.getNotificationManager().showError("Add at least one enchantment first.");
            return;
        }
        ModConfig.EnchantmentConfig ecfg = ControlCraftClient.getConfigManager().getConfig().enchantments;
        ModConfig.EnchantmentProfile prof = new ModConfig.EnchantmentProfile();
        prof.id = java.util.UUID.randomUUID().toString();
        prof.name = "Profile #" + (ecfg.customProfiles.size() + 1);
        prof.enchantments = new LinkedHashMap<>(entry.enchantments);
        ecfg.customProfiles.add(prof);
        ControlCraftClient.getConfigManager().save();
        ControlCraftClient.getNotificationManager().showSuccess("Profile Saved", prof.name + " (" + prof.enchantments.size() + " enchants)");
    }

    private int profileCycleIdx = 0;

    private void cycleApplyProfile() {
        ModConfig.EnchantmentConfig ecfg = ControlCraftClient.getConfigManager().getConfig().enchantments;
        if (ecfg.customProfiles.isEmpty()) {
            ControlCraftClient.getNotificationManager().showInfo("No saved Enchantment Profiles yet. Click 'Save Profile' first.");
            return;
        }
        ModConfig.EnchantmentProfile prof = ecfg.customProfiles.get(profileCycleIdx % ecfg.customProfiles.size());
        profileCycleIdx++;
        ControlCraftClient.getEnchantmentManager().applyProfileToEntry(entry, prof, ecfg.preserveExistingOnAdd);
        refreshResults();
        ControlCraftClient.getNotificationManager().showSuccess("Profile Applied", prof.name);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0xA8000000);
        int accent = ControlTheme.getAccent();
        UiRenderer.drawBeveledPanel(g, panelLeft, panelTop, panelW, panelH, ControlTheme.bgPanel(), ControlTheme.borderFocus());

        // Top item preview header
        ItemStack preview = KitSwitchingManager.buildPreviewStack(entry);
        UiRenderer.drawVanillaSlot(g, panelLeft + 10, panelTop + 12, 22, false, true, accent);
        if (!preview.isEmpty()) {
            g.item(preview, panelLeft + 13, panelTop + 15);
        }
        String itemTitle = preview.isEmpty() ? entry.itemId : preview.getHoverName().getString();
        g.text(this.font, Component.literal(font.plainSubstrByWidth(itemTitle, 110)), panelLeft + 38, panelTop + 18, ControlTheme.TEXT_PRIMARY, false);

        ModConfig.EnchantmentConfig ecfg = ControlCraftClient.getConfigManager().getConfig().enchantments;
        EnchantmentManager em = ControlCraftClient.getEnchantmentManager();

        // Left: Search results list
        UiRenderer.drawBeveledPanel(g, leftColX, listTop, leftColW, listH, ControlTheme.bgMain(), ControlTheme.borderSubtle());
        int rowH = ecfg.showDescriptions ? 32 : 22;
        int visibleRows = Math.max(1, (listH - 4) / rowH);
        int maxScroll = Math.max(0, results.size() - visibleRows);
        searchScroll = Math.max(0, Math.min(searchScroll, maxScroll));

        String hoveredTooltip = null;
        for (int i = 0; i < visibleRows && (i + searchScroll) < results.size(); i++) {
            EnchantmentInfo info = results.get(i + searchScroll);
            int ry = listTop + 2 + i * rowH;
            boolean hovered = UiRenderer.isInside(mouseX, mouseY, leftColX + 2, ry, leftColW - 10, rowH - 2);
            boolean selected = selectedEnch != null && selectedEnch.id().equals(info.id());
            UiRenderer.drawCard(g, leftColX + 2, ry, leftColW - 10, rowH - 2, hovered, selected, accent);

            // Favorite star
            boolean fav = em.isFavorite(info.id());
            g.text(this.font, Component.literal(fav ? "★" : "☆"), leftColX + 7, ry + 4, fav ? ControlTheme.ACCENT_AMBER : ControlTheme.TEXT_MUTED, false);

            // Name & Max Level
            String nameLine = info.displayName();
            if (ecfg.showMaxLevel) {
                nameLine += " (Max " + EnchantmentManager.toRoman(info.maxLevel()) + ")";
            }
            boolean applied = entry.enchantments.containsKey(info.id());
            int nameColor = applied ? accent : ControlTheme.TEXT_PRIMARY;
            g.text(this.font, Component.literal(font.plainSubstrByWidth(nameLine, leftColW - 105)), leftColX + 20, ry + 4, nameColor, false);

            // Compatibility badge
            if (ecfg.showCompatibility) {
                String badge;
                int badgeCol;
                if (!info.conflictsWithApplied().isEmpty()) {
                    badge = "Conflict";
                    badgeCol = ControlTheme.ERROR;
                } else if (info.compatibleWithItem()) {
                    badge = "Compatible";
                    badgeCol = ControlTheme.SUCCESS;
                } else {
                    badge = "Incompatible";
                    badgeCol = ControlTheme.WARNING;
                }
                int bw = font.width(badge);
                g.text(this.font, Component.literal(badge), leftColX + leftColW - bw - 14, ry + 4, badgeCol, false);
            }

            if (ecfg.showDescriptions) {
                g.text(this.font, Component.literal(font.plainSubstrByWidth(info.description(), leftColW - 28)),
                        leftColX + 20, ry + 16, ControlTheme.TEXT_SECONDARY, false);
            }

            if (hovered) {
                hoveredTooltip = info.displayName() + " [" + info.id() + "] - " + info.description();
            }
        }
        UiRenderer.drawScrollbar(g, leftColX + leftColW - 6, listTop + 2, listH - 4, searchScroll, visibleRows, results.size(), accent);

        // Right Top: Selected Enchantment & Level Selector
        UiRenderer.drawBeveledPanel(g, rightColX, panelTop + 42, rightColW, 56, ControlTheme.bgCard(), ControlTheme.borderSubtle());
        String selLabel = selectedEnch != null
                ? "ENCHANTMENT: " + selectedEnch.displayName()
                : "Select an enchantment from the list";
        g.text(this.font, Component.literal(font.plainSubstrByWidth(selLabel, rightColW - 16)), rightColX + 8, panelTop + 50, accent, false);

        String lvlStr = selectedEnch != null ? EnchantmentManager.toRoman(selectedLevel) : "-";
        g.centeredText(this.font, Component.literal(lvlStr), rightColX + 57, panelTop + 74, ControlTheme.TEXT_PRIMARY);

        // Right Bottom: Currently Applied Enchantments List
        int appTop = panelTop + 106;
        int appH = panelH - 142;
        UiRenderer.drawBeveledPanel(g, rightColX, appTop, rightColW, appH, ControlTheme.bgMain(), ControlTheme.borderSubtle());
        g.text(this.font, Component.literal("Applied Enchantments (" + entry.enchantments.size() + ")"), rightColX + 8, appTop + 6, ControlTheme.TEXT_SECONDARY, false);

        List<Map.Entry<String, Integer>> appliedList = new ArrayList<>(entry.enchantments.entrySet());
        int appRowH = 22;
        int appVisible = Math.max(1, (appH - 22) / appRowH);
        appliedScroll = Math.max(0, Math.min(appliedScroll, Math.max(0, appliedList.size() - appVisible)));

        for (int i = 0; i < appVisible && (i + appliedScroll) < appliedList.size(); i++) {
            var e = appliedList.get(i + appliedScroll);
            int ry = appTop + 20 + i * appRowH;
            UiRenderer.drawCard(g, rightColX + 4, ry, rightColW - 14, appRowH - 2, false, false, accent);
            String label = em.getDisplayNameFor(e.getKey()) + " " + EnchantmentManager.toRoman(e.getValue());
            g.text(this.font, Component.literal(font.plainSubstrByWidth(label, rightColW - 96)), rightColX + 10, ry + 5, ControlTheme.TEXT_PRIMARY, false);

            // Inline [-], [+], [X] indicators
            int bx = rightColX + rightColW - 76;
            UiRenderer.drawPanel(g, bx, ry + 2, 18, 16, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
            g.centeredText(this.font, Component.literal("-"), bx + 9, ry + 6, ControlTheme.TEXT_PRIMARY);
            UiRenderer.drawPanel(g, bx + 20, ry + 2, 18, 16, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
            g.centeredText(this.font, Component.literal("+"), bx + 29, ry + 6, ControlTheme.TEXT_PRIMARY);
            UiRenderer.drawPanel(g, bx + 40, ry + 2, 22, 16, ControlTheme.bgPanel(), ControlTheme.ERROR);
            g.centeredText(this.font, Component.literal("X"), bx + 51, ry + 6, ControlTheme.ERROR);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
        if (hoveredTooltip != null) {
            g.setTooltipForNextFrame(this.font, Component.literal(hoveredTooltip), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        if (super.mouseClicked(event, isDoubleClick)) return true;
        double mx = event.x();
        double my = event.y();

        ModConfig.EnchantmentConfig ecfg = ControlCraftClient.getConfigManager().getConfig().enchantments;
        EnchantmentManager em = ControlCraftClient.getEnchantmentManager();

        // Click in search results
        int rowH = ecfg.showDescriptions ? 32 : 22;
        int visibleRows = Math.max(1, (listH - 4) / rowH);
        for (int i = 0; i < visibleRows && (i + searchScroll) < results.size(); i++) {
            int ry = listTop + 2 + i * rowH;
            if (UiRenderer.isInside(mx, my, leftColX + 2, ry, leftColW - 10, rowH - 2)) {
                EnchantmentInfo info = results.get(i + searchScroll);
                if (mx <= leftColX + 20) {
                    em.toggleFavorite(info.id());
                } else {
                    selectedEnch = info;
                    selectedLevel = Math.min(info.maxLevel(), entry.enchantments.getOrDefault(info.id(), 1));
                    if (isDoubleClick) applySelectedEnchantment();
                }
                return true;
            }
        }

        // Click in applied enchantments inline [-], [+], [X]
        int appTop = panelTop + 106;
        int appH = panelH - 142;
        List<Map.Entry<String, Integer>> appliedList = new ArrayList<>(entry.enchantments.entrySet());
        int appRowH = 22;
        int appVisible = Math.max(1, (appH - 22) / appRowH);
        for (int i = 0; i < appVisible && (i + appliedScroll) < appliedList.size(); i++) {
            var e = appliedList.get(i + appliedScroll);
            int ry = appTop + 20 + i * appRowH;
            int bx = rightColX + rightColW - 76;
            if (UiRenderer.isInside(mx, my, bx, ry + 2, 18, 16)) {
                int next = e.getValue() - 1;
                if (next <= 0) entry.enchantments.remove(e.getKey());
                else entry.enchantments.put(e.getKey(), next);
                refreshResults();
                return true;
            }
            if (UiRenderer.isInside(mx, my, bx + 20, ry + 2, 18, 16)) {
                int max = em.getMaxLevelFor(e.getKey());
                if (e.getValue() < max) entry.enchantments.put(e.getKey(), e.getValue() + 1);
                refreshResults();
                return true;
            }
            if (UiRenderer.isInside(mx, my, bx + 40, ry + 2, 22, 16)) {
                if (ecfg.confirmBeforeRemove) {
                    Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(
                            this,
                            "Remove Enchantment?",
                            "Remove " + em.getDisplayNameFor(e.getKey()) + "?",
                            () -> {
                                entry.enchantments.remove(e.getKey());
                                refreshResults();
                            }
                    ));
                } else {
                    entry.enchantments.remove(e.getKey());
                    refreshResults();
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (UiRenderer.isInside(mouseX, mouseY, leftColX, listTop, leftColW, listH)) {
            searchScroll = Math.max(0, searchScroll - (int) Math.signum(scrollY));
            return true;
        }
        if (UiRenderer.isInside(mouseX, mouseY, rightColX, panelTop + 106, rightColW, panelH - 142)) {
            appliedScroll = Math.max(0, appliedScroll - (int) Math.signum(scrollY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
