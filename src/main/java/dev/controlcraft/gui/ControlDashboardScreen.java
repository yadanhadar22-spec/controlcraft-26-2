package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ActivityLog;
import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.SettingsSearchIndex.SearchEntry;
import dev.controlcraft.gui.SettingsSearchIndex.Section;
import dev.controlcraft.enhancements.EnhancementRegistry;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.IconPackManager;
import dev.controlcraft.gui.theme.ResourceAssets;
import dev.controlcraft.testing.ControlCraftSelfTest;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.keybind.KeybindManager;
import dev.controlcraft.kit.Kit;
import dev.controlcraft.kit.KitItemEntry;
import dev.controlcraft.kit.KitManager;
import dev.controlcraft.kit.StarterKitsRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class ControlDashboardScreen extends Screen {
    private enum KeyFilter { ALL, CONFLICTING, SEQUENCED, UNASSIGNED }
    private enum KitSort { ORDER, NAME, RECENT }
    private enum KeySubTab { MAP, PRESETS, QOL }
    private enum ToolSubTab { CHANGELOG, DEPENDENCIES, DIAGNOSTICS }

    private final Screen parent;
    private Section activeSection;
    private boolean sidebarCollapsed;

    private EditBox globalSearchBox;
    private EditBox sectionSearchBox;
    private EditBox profileNameBox;
    private EditBox customHexBox;
    private int scrollOffset = 0;

    private String kitCategoryFilter = "All";
    private KitSort kitSort = KitSort.ORDER;
    private boolean showTemplatesView = false;
    private KeyFilter keyFilter = KeyFilter.ALL;
    private KeySubTab keySubTab = KeySubTab.MAP;
    private ToolSubTab toolSubTab = ToolSubTab.CHANGELOG;

    private int sidebarW;
    private final int topBarH = 34;
    private int contentX;
    private int contentY;
    private int contentW;
    private int contentH;

    // Performance caches (rebuilt on init/filter change, never per-frame)
    private List<Kit> cachedFilteredKits = List.of();
    private List<KeyMapping> cachedFilteredKeys = List.of();
    private Map<String, List<KeyMapping>> cachedConflicts = Map.of();
    private final Map<String, ItemStack> cachedItemIcons = new HashMap<>();
    private String cachedGlobalQuery = "";
    private List<SearchEntry> cachedGlobalResults = List.of();
    private ControlCraftSelfTest.TestReport lastTestReport;
    private String selectedPreviewKitId = null;
    private final java.util.Deque<String> appearanceUndoStack = new java.util.ArrayDeque<>();
    private final java.util.Deque<String> appearanceRedoStack = new java.util.ArrayDeque<>();
    private record ClickRegion(int x, int y, int w, int h, String label, boolean primary, Runnable action) {}
    private final List<ClickRegion> modernButtons = new ArrayList<>();
    private final List<ClickRegion> sidebarRegions = new ArrayList<>();
    private boolean lastEffectiveCollapsed = false;

    public ControlDashboardScreen(Screen parent) {
        this(parent, Section.OVERVIEW);
    }

    public ControlDashboardScreen(Screen parent, Section initialSection) {
        super(Component.translatable("screen.controlcraft.dashboard"));
        this.parent = parent;
        this.activeSection = initialSection;
        this.sidebarCollapsed = ControlCraftClient.getConfigManager().getConfig().general.sidebarCollapsedByDefault;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        modernButtons.clear();
        sidebarRegions.clear();
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        boolean autoNarrow = this.width < 560;
        boolean effectiveCollapsed = sidebarCollapsed || autoNarrow;
        lastEffectiveCollapsed = effectiveCollapsed;
        sidebarW = effectiveCollapsed ? 42 : Math.max(152, Math.min(210, Math.max(166, cfg.appearance.sidebarWidth)));
        contentX = sidebarW + 12;
        contentY = topBarH + 8;
        contentW = this.width - contentX - 12;
        contentH = this.height - contentY - 10;

        // Top Bar custom modern buttons
        modernButtons.add(new ClickRegion(6, 7, 26, 20, effectiveCollapsed ? ">>" : "<<", false, () -> {
            sidebarCollapsed = !sidebarCollapsed;
            this.init();
        }));

        String prevGlobal = globalSearchBox != null ? globalSearchBox.getValue() : "";
        int searchW = Math.min(200, Math.max(100, this.width / 5));
        globalSearchBox = new EditBox(this.font, this.width - searchW - 66, 8, searchW, 18, Component.literal("Search Everywhere"));
        globalSearchBox.setMaxLength(48);
        globalSearchBox.setHint(Component.literal("Search everywhere..."));
        globalSearchBox.setValue(prevGlobal);
        this.addRenderableWidget(globalSearchBox);

        modernButtons.add(new ClickRegion(this.width - 58, 7, 50, 20, "Close", false, this::onClose));

        // Sidebar Navigation (borderless sleek modern items, no grey vanilla boxes)
        int sy = topBarH + 8;
        int btnH = Math.min(25, Math.max(20, (this.height - topBarH - 24) / Section.values().length - 3));
        for (Section sec : Section.values()) {
            int bx = 6;
            int bw = sidebarW - 12;
            Section target = sec;
            sidebarRegions.add(new ClickRegion(bx, sy, bw, btnH, sec.title, false, () -> switchSection(target)));
            sy += btnH + 3;
        }

        refreshCaches();
        initSectionWidgets();
    }

    private void refreshCaches() {
        cachedConflicts = ControlCraftClient.getKeybindManager().detectConflicts();
        cachedFilteredKits = computeFilteredKits();
        cachedFilteredKeys = computeFilteredKeyMappings();
    }

    private ItemStack resolveCachedItemIcon(String itemId) {
        if (itemId == null || itemId.isBlank()) return new ItemStack(Items.CHEST);
        if (cachedItemIcons.size() > 128) cachedItemIcons.clear();
        return cachedItemIcons.computeIfAbsent(itemId, key -> {
            Identifier id = Identifier.tryParse(key);
            if (id != null) {
                Item it = BuiltInRegistries.ITEM.getValue(id);
                if (it != Items.AIR) return new ItemStack(it);
            }
            return new ItemStack(Items.CHEST);
        });
    }

    private List<SearchEntry> getGlobalSearchResults(String query) {
        if (!query.equals(cachedGlobalQuery)) {
            cachedGlobalQuery = query;
            cachedGlobalResults = SettingsSearchIndex.search(query);
        }
        return cachedGlobalResults;
    }

    private void switchSection(Section sec) {
        this.activeSection = sec;
        this.scrollOffset = 0;
        if (globalSearchBox != null) globalSearchBox.setValue("");
        this.init();
    }

    private void initSectionWidgets() {
        switch (activeSection) {
            case OVERVIEW -> initOverviewWidgets();
            case KIT_MANAGER -> initKitManagerWidgets();
            case KEYBINDS -> initKeybindWidgets();
            case HUD -> initHudWidgets();
            case ENHANCEMENTS -> initEnhancementsWidgets();
            case PROFILES -> initProfileWidgets();
            case APPEARANCE -> initAppearanceWidgets();
            case TOOLS -> initToolsWidgets();
        }
    }

    private void initOverviewWidgets() {
        int y = contentY + 94;
        int gap = 6;
        int bw = Math.min(116, (contentW - gap * 4) / 5);
        modernButtons.add(new ClickRegion(contentX, y, bw, 22, "+ New Kit", true, () -> {
            Kit k = ControlCraftClient.getKitManager().createKit("New Kit");
            Minecraft.getInstance().gui.setScreen(new KitEditorScreen(this, k));
        }));
        modernButtons.add(new ClickRegion(contentX + (bw + gap), y, bw, 22, "Kit Wheel", false, () ->
                Minecraft.getInstance().gui.setScreen(new KitWheelScreen(this))));
        modernButtons.add(new ClickRegion(contentX + (bw + gap) * 2, y, bw, 22, "Keybind Profiles", false, () ->
                Minecraft.getInstance().gui.setScreen(new KeybindProfilesScreen(this))));
        modernButtons.add(new ClickRegion(contentX + (bw + gap) * 3, y, bw, 22, "HUD Editor", false, () ->
                Minecraft.getInstance().gui.setScreen(new HudEditorScreen(this))));
        modernButtons.add(new ClickRegion(contentX + (bw + gap) * 4, y, bw, 22, "Enhancements", false, () ->
                Minecraft.getInstance().gui.setScreen(new EnhancementsScreen(this))));

        int y2 = y + 28;
        modernButtons.add(new ClickRegion(contentX, y2, bw, 22, "Random Kit", false, () ->
                ControlCraftClient.getKitManager().pickRandomKit().ifPresent(k ->
                        ControlCraftClient.getKitSwitchingManager().applyKit(k))));
        modernButtons.add(new ClickRegion(contentX + (bw + gap), y2, bw, 22, "Item Hotkeys", false, () ->
                Minecraft.getInstance().gui.setScreen(new ItemHotkeysScreen(this))));
        modernButtons.add(new ClickRegion(contentX + (bw + gap) * 2, y2, bw, 22, "Profile Studio", false, () ->
                Minecraft.getInstance().gui.setScreen(new ProfileStudioScreen(this))));
        modernButtons.add(new ClickRegion(contentX + (bw + gap) * 3, y2, bw, 22, "MC Keybinds", false, () ->
                Minecraft.getInstance().gui.setScreen(new KeyBindsScreen(this, Minecraft.getInstance().options))));
        boolean hidden = ControlCraftClient.getConfigManager().getConfig().hud.globalWidgetsHidden;
        modernButtons.add(new ClickRegion(contentX + (bw + gap) * 4, y2, bw, 22, hidden ? "Show Widgets" : "Hide Widgets", false, () -> {
            var h = ControlCraftClient.getConfigManager().getConfig().hud;
            h.globalWidgetsHidden = !h.globalWidgetsHidden;
            ControlCraftClient.getConfigManager().save();
            this.init();
        }));
    }

    private void initKitManagerWidgets() {
        KitManager km = ControlCraftClient.getKitManager();
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        int y = contentY + 28;

        this.addRenderableWidget(Button.builder(Component.literal("+ New Kit"), btn -> {
            Kit k = km.createKit("New Kit");
            Minecraft.getInstance().gui.setScreen(new KitEditorScreen(this, k));
        }).bounds(contentX, y, 76, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("From Inv"), btn -> {
            km.createKitFromPlayerInventory("Inventory Kit").ifPresentOrElse(
                    k -> { ControlCraftClient.getNotificationManager().showSuccess("KIT CREATED", k.name); this.init(); },
                    () -> ControlCraftClient.getNotificationManager().showError("Join a world first to capture inventory.")
            );
        }).bounds(contentX + 80, y, 72, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("Compare"), btn ->
                Minecraft.getInstance().gui.setScreen(new KitComparisonScreen(this))
        ).bounds(contentX + 156, y, 68, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("Random"), btn ->
                km.pickRandomKit().ifPresent(k -> ControlCraftClient.getKitSwitchingManager().applyKit(k))
        ).bounds(contentX + 228, y, 64, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal(showTemplatesView ? "Kits" : "Templates"), btn -> {
            showTemplatesView = !showTemplatesView;
            scrollOffset = 0;
            this.init();
        }).bounds(contentX + 296, y, 74, 18).build());

        this.addRenderableWidget(Button.builder(Component.literal("Starter"), btn -> {
            StarterKitsRegistry.installStarterPack(km);
            ControlCraftClient.getNotificationManager().showSuccess("STARTER KITS", "Installed 4 starter kits.");
            this.init();
        }).bounds(contentX + 374, y, 64, 18).build());

        // Category filter & sort row
        int cy = y + 22;
        List<String> cats = km.getAllCategories();
        int cx = contentX;
        for (String cat : cats) {
            int cw = Math.min(78, this.font.width(cat) + 14);
            if (cx + cw > contentX + contentW - 110) break;
            String lbl = cat.equals(kitCategoryFilter) ? ("* " + cat) : cat;
            this.addRenderableWidget(Button.builder(Component.literal(lbl), btn -> {
                kitCategoryFilter = cat;
                scrollOffset = 0;
                this.init();
            }).bounds(cx, cy, cw, 16).build());
            cx += cw + 3;
        }

        this.addRenderableWidget(Button.builder(Component.literal("Sort: " + kitSort.name()), btn -> {
            KitSort[] vals = KitSort.values();
            kitSort = vals[(kitSort.ordinal() + 1) % vals.length];
            this.init();
        }).bounds(contentX + contentW - 102, cy, 102, 16).build());

        // Kit list action buttons
        int listTop = cy + 22;
        int listBottom = contentY + contentH - 28;
        int rowH = 30;
        int visible = Math.max(1, (listBottom - listTop) / rowH);

        if (showTemplatesView) {
            List<Kit> tpls = km.getAllTemplatesOrdered();
            scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, tpls.size() - visible)));
            for (int i = 0; i < visible && (i + scrollOffset) < tpls.size(); i++) {
                Kit tpl = tpls.get(i + scrollOffset);
                int ry = listTop + i * rowH;
                this.addRenderableWidget(Button.builder(Component.literal("Use"), btn -> {
                    km.createKitFromTemplate(tpl.id).ifPresent(k -> {
                        showTemplatesView = false;
                        this.init();
                    });
                }).bounds(contentX + contentW - 104, ry + 4, 48, 20).build());
                this.addRenderableWidget(Button.builder(Component.literal("Del"), btn -> {
                    km.deleteTemplate(tpl.id);
                    this.init();
                }).bounds(contentX + contentW - 52, ry + 4, 42, 20).build());
            }
        } else {
            List<Kit> kits = getFilteredKits();
            boolean splitPreview = contentW >= 460;
            int listW = splitPreview ? (contentW - 196) : contentW;
            if (!kits.isEmpty() && (selectedPreviewKitId == null || km.getKit(selectedPreviewKitId).isEmpty())) {
                selectedPreviewKitId = kits.get(0).id;
            }
            scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, kits.size() - visible)));
            for (int i = 0; i < visible && (i + scrollOffset) < kits.size(); i++) {
                Kit k = kits.get(i + scrollOffset);
                int ry = listTop + i * rowH;
                int rx = splitPreview ? (contentX + listW - 118) : (contentX + contentW - 224);
                if (splitPreview) {
                    this.addRenderableWidget(Button.builder(Component.literal(k.favorite ? "★" : "☆"), btn -> {
                        k.favorite = !k.favorite;
                        km.saveKit(k);
                        this.init();
                    }).bounds(rx, ry + 4, 22, 20).build());
                    this.addRenderableWidget(Button.builder(Component.literal("View"), btn -> {
                        selectedPreviewKitId = k.id;
                        this.init();
                    }).bounds(rx + 25, ry + 4, 40, 20).build());
                    this.addRenderableWidget(Button.builder(Component.literal("Equip"), btn ->
                            ControlCraftClient.getKitSwitchingManager().applyKit(k)
                    ).bounds(rx + 68, ry + 4, 44, 20).build());
                } else {
                    this.addRenderableWidget(Button.builder(Component.literal(k.favorite ? "★" : "☆"), btn -> {
                        k.favorite = !k.favorite;
                        km.saveKit(k);
                        this.init();
                    }).bounds(rx, ry + 4, 22, 20).build());
                    this.addRenderableWidget(Button.builder(Component.literal("Edit"), btn ->
                            Minecraft.getInstance().gui.setScreen(new KitEditorScreen(this, k))
                    ).bounds(rx + 25, ry + 4, 40, 20).build());
                    this.addRenderableWidget(Button.builder(Component.literal("Clone"), btn ->
                            Minecraft.getInstance().gui.setScreen(new KitCloneDialogScreen(this, k, this::init))
                    ).bounds(rx + 68, ry + 4, 46, 20).build());
                    this.addRenderableWidget(Button.builder(Component.literal("Equip"), btn ->
                            ControlCraftClient.getKitSwitchingManager().applyKit(k)
                    ).bounds(rx + 117, ry + 4, 46, 20).build());
                    this.addRenderableWidget(Button.builder(Component.literal("Del"), btn -> {
                        if (cfg.general.confirmBeforeDeletingKit) {
                            Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(this, "Delete Kit?",
                                    "Delete '" + k.name + "' permanently?", () -> { km.deleteKit(k.id); this.init(); }));
                        } else {
                            km.deleteKit(k.id);
                            this.init();
                        }
                    }).bounds(rx + 166, ry + 4, 40, 20).build());
                }
            }
        }

        // Loadout Preview actions (when split layout active)
        if (!showTemplatesView && contentW >= 460 && selectedPreviewKitId != null) {
            km.getKit(selectedPreviewKitId).ifPresent(sel -> {
                int px = contentX + (contentW - 186);
                int pw = 186;
                int btnY = listBottom - 50;
                this.addRenderableWidget(Button.builder(Component.literal("Edit"), btn ->
                        Minecraft.getInstance().gui.setScreen(new KitEditorScreen(this, sel))
                ).bounds(px + 8, btnY, 54, 18).build());
                this.addRenderableWidget(Button.builder(Component.literal("Clone"), btn ->
                        Minecraft.getInstance().gui.setScreen(new KitCloneDialogScreen(this, sel, this::init))
                ).bounds(px + 66, btnY, 54, 18).build());
                this.addRenderableWidget(Button.builder(Component.literal("Del"), btn -> {
                    if (cfg.general.confirmBeforeDeletingKit) {
                        Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(this, "Delete Kit?",
                                "Delete '" + sel.name + "' permanently?", () -> { km.deleteKit(sel.id); selectedPreviewKitId = null; this.init(); }));
                    } else {
                        km.deleteKit(sel.id);
                        selectedPreviewKitId = null;
                        this.init();
                    }
                }).bounds(px + 124, btnY, 54, 18).build());
                this.addRenderableWidget(Button.builder(Component.literal("Equip Loadout"), btn ->
                        ControlCraftClient.getKitSwitchingManager().applyKit(sel)
                ).bounds(px + 8, btnY + 22, pw - 16, 20).build());
            });
        }

        // Bottom switching mode bar
        int botY = contentY + contentH - 22;
        this.addRenderableWidget(Button.builder(Component.literal("Switch Mode: " + cfg.kitSwitching.mode.getDisplayName()), btn -> {
            ModConfig.SwitchingMode[] modes = ModConfig.SwitchingMode.values();
            cfg.kitSwitching.mode = modes[(cfg.kitSwitching.mode.ordinal() + 1) % modes.length];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX, botY, 240, 20).build());
    }

    private void initEnchantmentWidgets() {
        ModConfig.EnchantmentConfig ecfg = ControlCraftClient.getConfigManager().getConfig().enchantments;
        int y = contentY + 28;
        this.addRenderableWidget(Button.builder(Component.literal("Open Enchantment & Item Editor"), btn ->
                openStandaloneEnchantmentEditor()
        ).bounds(contentX, y, 220, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("New Sample Profile"), btn -> {
            ModConfig.EnchantmentProfile prof = new ModConfig.EnchantmentProfile();
            prof.id = UUID.randomUUID().toString();
            prof.name = "PvP Spear Profile #" + (ecfg.customProfiles.size() + 1);
            prof.enchantments.put("minecraft:lunge", 3);
            prof.enchantments.put("minecraft:unbreaking", 3);
            ecfg.customProfiles.add(prof);
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX + 228, y, 148, 20).build());

        // 10 Enchantment QoL Settings in 2 clean columns
        int qolY = y + 30;
        int colW = Math.min(250, (contentW - 12) / 2);
        addBoolToggle(contentX, qolY, colW, "Remember Last Search", ecfg.rememberLastSearch, v -> ecfg.rememberLastSearch = v);
        addBoolToggle(contentX + colW + 10, qolY, colW, "Show Max Level", ecfg.showMaxLevel, v -> ecfg.showMaxLevel = v);
        addBoolToggle(contentX, qolY + 22, colW, "Show Compatibility", ecfg.showCompatibility, v -> ecfg.showCompatibility = v);
        addBoolToggle(contentX + colW + 10, qolY + 22, colW, "Confirm Before Remove", ecfg.confirmBeforeRemove, v -> ecfg.confirmBeforeRemove = v);
        addBoolToggle(contentX, qolY + 44, colW, "Preserve Existing Enchants", ecfg.preserveExistingOnAdd, v -> ecfg.preserveExistingOnAdd = v);
        addBoolToggle(contentX + colW + 10, qolY + 44, colW, "Show Descriptions", ecfg.showDescriptions, v -> ecfg.showDescriptions = v);
        addBoolToggle(contentX, qolY + 66, colW, "Sort Alphabetically", ecfg.sortAlphabetically, v -> ecfg.sortAlphabetically = v);
        addBoolToggle(contentX + colW + 10, qolY + 66, colW, "Compatible-Only Default", ecfg.compatibleOnlyDefault, v -> ecfg.compatibleOnlyDefault = v);
        addBoolToggle(contentX, qolY + 88, colW, "Modded-Only Default", ecfg.moddedOnlyFilter, v -> ecfg.moddedOnlyFilter = v);

        // Saved Enchantment Profiles list
        int profY = qolY + 120;
        for (int i = 0; i < Math.min(4, ecfg.customProfiles.size()); i++) {
            ModConfig.EnchantmentProfile prof = ecfg.customProfiles.get(i);
            int ry = profY + i * 24;
            if (ry + 22 > contentY + contentH) break;
            this.addRenderableWidget(Button.builder(Component.literal("Dup"), btn -> {
                ModConfig.EnchantmentProfile dup = new ModConfig.EnchantmentProfile();
                dup.id = UUID.randomUUID().toString();
                dup.name = prof.name + " Copy";
                dup.enchantments.putAll(prof.enchantments);
                ecfg.customProfiles.add(dup);
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(contentX + contentW - 96, ry, 44, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("Del"), btn -> {
                ecfg.customProfiles.remove(prof);
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(contentX + contentW - 48, ry, 44, 18).build());
        }
    }

    private void initKeybindWidgets() {
        int y = contentY + 28;
        // Sub-tabs
        String[] tabs = {"Keybind Map", "Presets & I/O", "15 Sequence QoL"};
        KeySubTab[] tabVals = KeySubTab.values();
        int tw = 114;
        for (int i = 0; i < tabs.length; i++) {
            KeySubTab t = tabVals[i];
            String lbl = (keySubTab == t ? "* " : "") + tabs[i];
            this.addRenderableWidget(Button.builder(Component.literal(lbl), btn -> {
                keySubTab = t;
                scrollOffset = 0;
                this.init();
            }).bounds(contentX + i * (tw + 4), y, tw, 18).build());
        }

        if (keySubTab == KeySubTab.MAP) {
            int fy = y + 22;
            String prevQ = sectionSearchBox != null ? sectionSearchBox.getValue() : "";
            sectionSearchBox = new EditBox(this.font, contentX, fy, 160, 18, Component.literal("Filter Keybinds"));
            sectionSearchBox.setHint(Component.literal("Filter actions or keys..."));
            sectionSearchBox.setValue(prevQ);
            sectionSearchBox.setResponder(q -> { scrollOffset = 0; cachedFilteredKeys = computeFilteredKeyMappings(); });
            this.addRenderableWidget(sectionSearchBox);

            int fx = contentX + 166;
            for (KeyFilter f : KeyFilter.values()) {
                int fw = 76;
                if (fx + fw > contentX + contentW) break;
                String lbl = (keyFilter == f ? "* " : "") + f.name();
                this.addRenderableWidget(Button.builder(Component.literal(lbl), btn -> {
                    keyFilter = f;
                    scrollOffset = 0;
                    this.init();
                }).bounds(fx, fy, fw, 18).build());
                fx += fw + 3;
            }
            if (fx + 108 <= contentX + contentW) {
                modernButtons.add(new ClickRegion(contentX + contentW - 108, fy, 108, 18, "Preview Cleanup", false, () ->
                        Minecraft.getInstance().gui.setScreen(new KeybindProfilesScreen(this))));
            }
            if (fx + 206 <= contentX + contentW) {
                modernButtons.add(new ClickRegion(contentX + contentW - 204, fy, 92, 18, "Item Hotkeys", true, () ->
                        Minecraft.getInstance().gui.setScreen(new ItemHotkeysScreen(this))));
            }

            List<KeyMapping> list = getFilteredKeyMappings();
            Map<String, List<KeyMapping>> conflicts = ControlCraftClient.getKeybindManager().detectConflicts();
            int listTop = fy + 24;
            int rowH = 26;
            int visible = Math.max(1, (contentY + contentH - listTop) / rowH);
            scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, list.size() - visible)));

            for (int i = 0; i < visible && (i + scrollOffset) < list.size(); i++) {
                KeyMapping km = list.get(i + scrollOffset);
                int ry = listTop + i * rowH;
                String keyId = km.saveString();
                List<KeyMapping> shared = conflicts.get(keyId);
                if (shared != null && shared.size() >= 2) {
                    this.addRenderableWidget(Button.builder(Component.literal("Sequence"), btn -> {
                        ModConfig.KeySequenceRule rule = ControlCraftClient.getKeySequenceManager().getOrCreateRule(keyId, shared);
                        Minecraft.getInstance().gui.setScreen(new ConflictSequenceEditorScreen(this, rule, shared));
                    }).bounds(contentX + contentW - 122, ry + 3, 68, 18).build());
                }
                this.addRenderableWidget(Button.builder(Component.literal("Reset"), btn -> {
                    ControlCraftClient.getKeybindManager().resetKeybindToDefault(km);
                    this.init();
                }).bounds(contentX + contentW - 50, ry + 3, 46, 18).build());
            }
        } else if (keySubTab == KeySubTab.PRESETS) {
            int py = y + 26;
            this.addRenderableWidget(Button.builder(Component.literal("Export Sequences to Clipboard"), btn -> {
                String json = ControlCraftClient.getConfigManager().exportKeySequencesJson();
                Minecraft.getInstance().keyboardHandler.setClipboard(json);
                ControlCraftClient.getNotificationManager().showSuccess("EXPORTED", "Key sequences copied to clipboard.");
            }).bounds(contentX, py, 200, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Import Sequences (with Backup)"), btn -> {
                String json = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (ControlCraftClient.getConfigManager().importKeySequencesJson(json)) {
                    ControlCraftClient.getNotificationManager().showSuccess("IMPORTED", "Key sequences restored.");
                    this.init();
                } else {
                    ControlCraftClient.getNotificationManager().showError("Clipboard does not contain valid sequence JSON.");
                }
            }).bounds(contentX + 206, py, 200, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Apply 'Fast Auto' to All Rules"), btn -> {
                for (ModConfig.KeySequenceRule r : ControlCraftClient.getConfigManager().getConfig().keySequences.values()) {
                    r.automaticSequence = true;
                    r.speedPreset = "FAST";
                    r.delayMs = 100;
                }
                ControlCraftClient.getConfigManager().save();
                ControlCraftClient.getNotificationManager().showSuccess("PRESET APPLIED", "All sequences set to Fast Auto (100ms).");
            }).bounds(contentX, py + 28, 200, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Cancel All Active Sequences"), btn ->
                    ControlCraftClient.getKeySequenceManager().cancelAllActiveSequences(true)
            ).bounds(contentX + 206, py + 28, 200, 20).build());

            modernButtons.add(new ClickRegion(contentX, py + 56, 195, 22, "Keybind Profiles & Multi-Keys", false, () ->
                    Minecraft.getInstance().gui.setScreen(new KeybindProfilesScreen(this))));
            modernButtons.add(new ClickRegion(contentX + 201, py + 56, 195, 22, "Item Hotkeys (Registry Search)", true, () ->
                    Minecraft.getInstance().gui.setScreen(new ItemHotkeysScreen(this))));
        } else {
            ModConfig.KeySequenceGlobalConfig gcfg = ControlCraftClient.getConfigManager().getConfig().sequenceSettings;
            int qy = y + 24;
            int colW = Math.min(250, (contentW - 12) / 2);
            addBoolToggle(contentX, qy, colW, "Reset on World Exit", gcfg.autoResetOnWorldExit, v -> gcfg.autoResetOnWorldExit = v);
            addBoolToggle(contentX + colW + 10, qy, colW, "Reset on Screen Open", gcfg.autoResetOnScreenOpen, v -> gcfg.autoResetOnScreenOpen = v);
            addBoolToggle(contentX, qy + 22, colW, "Global Interruption", gcfg.globalInterruptionAllowed, v -> gcfg.globalInterruptionAllowed = v);
            addBoolToggle(contentX + colW + 10, qy + 22, colW, "Show Step Toasts", gcfg.showStepToasts, v -> gcfg.showStepToasts = v);
            addBoolToggle(contentX, qy + 44, colW, "Show Completion Toasts", gcfg.showCompletionToasts, v -> gcfg.showCompletionToasts = v);
            addBoolToggle(contentX + colW + 10, qy + 44, colW, "Play Sound Effects", gcfg.playSoundEffects, v -> gcfg.playSoundEffects = v);
            addBoolToggle(contentX, qy + 66, colW, "Highlight Active HUD", gcfg.highlightActiveSequenceHud, v -> gcfg.highlightActiveSequenceHud = v);
            addBoolToggle(contentX + colW + 10, qy + 66, colW, "Validate Before Run", gcfg.validateBeforeRun, v -> gcfg.validateBeforeRun = v);
            addBoolToggle(contentX, qy + 88, colW, "Warn Missing Keybind", gcfg.warnOnMissingKeybind, v -> gcfg.warnOnMissingKeybind = v);
            addBoolToggle(contentX + colW + 10, qy + 88, colW, "Stop on Cancel Key", gcfg.stopOnCancelKey, v -> gcfg.stopOnCancelKey = v);
            addBoolToggle(contentX, qy + 110, colW, "Log Execution", gcfg.logSequenceExecution, v -> gcfg.logSequenceExecution = v);
            addBoolToggle(contentX + colW + 10, qy + 110, colW, "Show Loop Counter HUD", gcfg.showLoopCounterInHud, v -> gcfg.showLoopCounterInHud = v);
            addBoolToggle(contentX, qy + 132, colW, "Pause on Low FPS", gcfg.pauseOnLowFps, v -> gcfg.pauseOnLowFps = v);

            this.addRenderableWidget(Button.builder(Component.literal("Default Delay: " + gcfg.defaultDelayMs + "ms"), btn -> {
                int[] d = {100, 250, 500, 1000};
                int idx = 0;
                for (int i = 0; i < d.length; i++) if (d[i] == gcfg.defaultDelayMs) { idx = (i + 1) % d.length; break; }
                gcfg.defaultDelayMs = d[idx];
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(contentX + colW + 10, qy + 132, colW, 20).build());
        }
    }

    private void initHudWidgets() {
        ModConfig.HudConfig hud = ControlCraftClient.getConfigManager().getConfig().hud;
        ModConfig.NotificationsConfig ncfg = ControlCraftClient.getConfigManager().getConfig().notifications;
        int y = contentY + 28;
        int colW = Math.min(240, (contentW - 12) / 2);

        this.addRenderableWidget(Button.builder(Component.literal("Open Custom HUD Editor"), btn ->
                Minecraft.getInstance().gui.setScreen(new HudEditorScreen(this))
        ).bounds(contentX, y, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Open Quick Kit Wheel"), btn ->
                Minecraft.getInstance().gui.setScreen(new KitWheelScreen(this))
        ).bounds(contentX + colW + 10, y, colW, 20).build());

        addBoolToggle(contentX, y + 26, colW, "HUD Widgets Enabled", hud.enabled, v -> hud.enabled = v);
        addBoolToggle(contentX + colW + 10, y + 26, colW, "Contextual HUD Only", hud.contextualHudOnly, v -> hud.contextualHudOnly = v);
        addBoolToggle(contentX, y + 104, colW, "Global Hide All Widgets", hud.globalWidgetsHidden, v -> hud.globalWidgetsHidden = v);
        addBoolToggle(contentX + colW + 10, y + 104, colW, "Show 'CC Hidden' Badge", hud.showHiddenIndicator, v -> hud.showHiddenIndicator = v);

        this.addRenderableWidget(Button.builder(Component.literal("HUD Preset: " + hud.activePreset), btn -> {
            String[] p = {"TACTICAL", "MINIMAL", "STREAMER"};
            int idx = 0;
            for (int i = 0; i < p.length; i++) if (p[i].equals(hud.activePreset)) { idx = (i + 1) % p.length; break; }
            ControlCraftClient.getHudOverlayManager().applyPreset(p[idx]);
            this.init();
        }).bounds(contentX, y + 52, colW, 20).build());

        addBoolToggle(contentX + colW + 10, y + 52, colW, "Toast Notifications", ncfg.enabled, v -> ncfg.enabled = v);

        this.addRenderableWidget(Button.builder(Component.literal("Toast Pos: " + ncfg.position.getDisplayName()), btn -> {
            ModConfig.NotificationPosition[] vals = ModConfig.NotificationPosition.values();
            ncfg.position = vals[(ncfg.position.ordinal() + 1) % vals.length];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX, y + 78, colW, 20).build());

        addBoolToggle(contentX + colW + 10, y + 78, colW, "Toast Sound Feedback", ncfg.soundFeedback, v -> ncfg.soundFeedback = v);
    }

    private void initSmartWidgets() {
        ModConfig.SmartFeaturesConfig scfg = ControlCraftClient.getConfigManager().getConfig().smart;
        int y = contentY + 28;
        int colW = Math.min(240, (contentW - 12) / 2);

        addBoolToggle(contentX, y, colW, "Smart Kit Suggestions", scfg.smartSuggestionsEnabled, v -> scfg.smartSuggestionsEnabled = v);
        addBoolToggle(contentX + colW + 10, y, colW, "Kit Reminder", scfg.kitReminderEnabled, v -> scfg.kitReminderEnabled = v);
        addBoolToggle(contentX, y + 24, colW, "Auto Profile Switching", scfg.autoProfileSwitchingEnabled, v -> scfg.autoProfileSwitchingEnabled = v);
        addBoolToggle(contentX + colW + 10, y + 24, colW, "Smart Conflict Resolver", scfg.smartConflictResolverEnabled, v -> scfg.smartConflictResolverEnabled = v);

        // One-Click Configuration
        int oy = y + 58;
        int bw = Math.min(120, (contentW - 18) / 4);
        String[] setups = {"PVP_READY", "BUILDER_SETUP", "MINER_SETUP", "CLEAN_VANILLA"};
        String[] labels = {"PvP Ready", "Builder Setup", "Miner Setup", "Clean Vanilla"};
        for (int i = 0; i < setups.length; i++) {
            String s = setups[i];
            this.addRenderableWidget(Button.builder(Component.literal(labels[i]), btn -> {
                ControlCraftClient.getSmartFeaturesManager().applyOneClickSetup(s);
                this.init();
            }).bounds(contentX + i * (bw + 6), oy, bw, 20).build());
        }

        // Auto-Switch Rule Manager
        this.addRenderableWidget(Button.builder(Component.literal("+ Add Auto-Switch Rule"), btn -> {
            ModConfig.AutoSwitchRule rule = new ModConfig.AutoSwitchRule();
            rule.id = UUID.randomUUID().toString();
            rule.name = "Sword -> Default #" + (scfg.autoSwitchRules.size() + 1);
            rule.condition = "HOLDING_SWORD";
            rule.targetId = "Default";
            rule.priority = (scfg.autoSwitchRules.size() + 1) * 10;
            scfg.autoSwitchRules.add(rule);
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX, oy + 30, 180, 20).build());

        for (int i = 0; i < Math.min(3, scfg.autoSwitchRules.size()); i++) {
            ModConfig.AutoSwitchRule r = scfg.autoSwitchRules.get(i);
            int ry = oy + 56 + i * 24;
            this.addRenderableWidget(Button.builder(Component.literal(r.enabled ? "ON" : "OFF"), btn -> {
                r.enabled = !r.enabled;
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(contentX + contentW - 92, ry, 42, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("Del"), btn -> {
                scfg.autoSwitchRules.remove(r);
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(contentX + contentW - 46, ry, 42, 18).build());
        }
    }

    private void initProfileWidgets() {
        ConfigManager cm = ControlCraftClient.getConfigManager();
        ModConfig cfg = cm.getConfig();
        int y = contentY + 28;
        int colW = Math.min(240, (contentW - 12) / 2);

        // Pause Menu Preservation & Top-Right Logo
        addBoolToggle(contentX, y, colW, "Pause Top-Right Logo", cfg.pauseMenu.showTopRightLogoButton, v -> cfg.pauseMenu.showTopRightLogoButton = v);
        addBoolToggle(contentX + colW + 10, y, colW, "Custom Pause Layout", cfg.pauseMenu.enableCustomPauseMenu, v -> cfg.pauseMenu.enableCustomPauseMenu = v);

        this.addRenderableWidget(Button.builder(Component.literal("Open Profile Studio (2M+)"), btn ->
                Minecraft.getInstance().gui.setScreen(new ProfileStudioScreen(this))
        ).bounds(contentX + colW + 10, y + 24, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Restore Vanilla Pause Menu"), btn -> {
            ControlCraftClient.getPauseMenuModule().restoreAllDefaults();
            cfg.pauseMenu.showTopRightLogoButton = true;
            cm.save();
            ControlCraftClient.getNotificationManager().showSuccess("PAUSED RESTORED", "Vanilla ESC menu restored.");
            this.init();
        }).bounds(contentX, y + 24, colW, 20).build());

        // Profile creation
        profileNameBox = new EditBox(this.font, contentX, y + 56, 160, 18, Component.literal("Profile Name"));
        profileNameBox.setHint(Component.literal("New profile name..."));
        this.addRenderableWidget(profileNameBox);

        this.addRenderableWidget(Button.builder(Component.literal("Save Profile"), btn -> {
            String name = profileNameBox.getValue().trim();
            if (!name.isEmpty() && cm.saveProfile(name)) {
                ControlCraftClient.getNotificationManager().showSuccess("PROFILE SAVED", name);
                this.init();
            }
        }).bounds(contentX + 166, y + 55, 96, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Export Config"), btn -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(cm.exportConfigJson());
            ControlCraftClient.getNotificationManager().showSuccess("EXPORTED", "Config JSON copied to clipboard.");
        }).bounds(contentX + 268, y + 55, 96, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Import Config"), btn -> {
            if (cm.importConfigJson(Minecraft.getInstance().keyboardHandler.getClipboard())) {
                ControlCraftClient.getNotificationManager().showSuccess("IMPORTED", "Configuration loaded.");
                this.init();
            } else {
                ControlCraftClient.getNotificationManager().showError("Invalid config JSON in clipboard.");
            }
        }).bounds(contentX + 368, y + 55, 96, 20).build());

        List<String> profiles = cm.listProfiles();
        int py = y + 84;
        for (int i = 0; i < Math.min(4, profiles.size()); i++) {
            String prof = profiles.get(i);
            int ry = py + i * 24;
            this.addRenderableWidget(Button.builder(Component.literal("Load"), btn -> {
                cm.loadProfile(prof);
                ControlCraftClient.getNotificationManager().showSuccess("PROFILE LOADED", prof);
                this.init();
            }).bounds(contentX + contentW - 98, ry, 46, 18).build());

            Button delBtn = Button.builder(Component.literal("Del"), btn -> {
                cm.deleteProfile(prof);
                this.init();
            }).bounds(contentX + contentW - 48, ry, 44, 18).build();
            delBtn.active = !"Default".equalsIgnoreCase(prof);
            this.addRenderableWidget(delBtn);
        }
    }

    private String snapshotAppearanceState() {
        ModConfig.AppearanceConfig a = ControlCraftClient.getConfigManager().getConfig().appearance;
        String pack = ControlCraftClient.getConfigManager().getConfig().profileStudio.iconPack;
        return a.themePreset.name() + "|" + a.accentPreset + "|" + (a.customAccentHex == null ? "" : a.customAccentHex)
                + "|" + pack + "|" + a.previewScale + "|" + a.showChatOverlay;
    }

    private void applyAppearanceSnapshot(String snap) {
        String[] parts = snap.split("\\|", -1);
        if (parts.length < 6) return;
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        try {
            cfg.appearance.themePreset = ModConfig.ThemePreset.valueOf(parts[0]);
        } catch (IllegalArgumentException ignored) {}
        cfg.appearance.accentPreset = parts[1];
        cfg.appearance.customAccentHex = parts[2];
        cfg.profileStudio.iconPack = parts[3];
        try {
            cfg.appearance.previewScale = Integer.parseInt(parts[4]);
        } catch (NumberFormatException ignored) {}
        cfg.appearance.showChatOverlay = Boolean.parseBoolean(parts[5]);
        ControlCraftClient.getConfigManager().save();
    }

    private void pushAppearanceUndo() {
        appearanceUndoStack.push(snapshotAppearanceState());
        if (appearanceUndoStack.size() > 25) appearanceUndoStack.removeLast();
        appearanceRedoStack.clear();
    }

    private void initAppearanceWidgets() {
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        ModConfig.AppearanceConfig acfg = cfg.appearance;

        // Sleek header action buttons (modernButtons — zero grey vanilla boxes)
        int hBtnY = contentY + 1;
        int rx = contentX + contentW;
        modernButtons.add(new ClickRegion(rx - 86, hBtnY, 86, 19, "Save As New", true, () ->
                Minecraft.getInstance().gui.setScreen(new ProfileStudioScreen(this))));
        modernButtons.add(new ClickRegion(rx - 150, hBtnY, 60, 19, "Compare", false, () ->
                Minecraft.getInstance().gui.setScreen(new ProfileStudioScreen(this))));
        modernButtons.add(new ClickRegion(rx - 196, hBtnY, 42, 19, "Redo", false, () -> {
            if (!appearanceRedoStack.isEmpty()) {
                appearanceUndoStack.push(snapshotAppearanceState());
                applyAppearanceSnapshot(appearanceRedoStack.pop());
                this.init();
            }
        }));
        modernButtons.add(new ClickRegion(rx - 242, hBtnY, 42, 19, "Undo", false, () -> {
            if (!appearanceUndoStack.isEmpty()) {
                appearanceRedoStack.push(snapshotAppearanceState());
                applyAppearanceSnapshot(appearanceUndoStack.pop());
                this.init();
            }
        }));

        int leftW = contentW >= 460 ? (int) (contentW * 0.58) : contentW;
        int y = contentY + 40;

        // 4 Featured Theme Preset Cards (2x2 grid)
        int tCardW = (leftW - 8) / 2;
        int tCardH = 26;
        for (int i = 0; i < ControlTheme.STUDIO_THEMES.length; i++) {
            ModConfig.ThemePreset preset = ControlTheme.STUDIO_THEMES[i];
            int cx = contentX + (i % 2) * (tCardW + 8);
            int cy = y + (i / 2) * (tCardH + 5);
            boolean active = acfg.themePreset == preset;
            modernButtons.add(new ClickRegion(cx, cy, tCardW, tCardH, (active ? "✓ " : "") + preset.getDisplayName(), active, () -> {
                pushAppearanceUndo();
                acfg.themePreset = preset;
                ControlCraftClient.getConfigManager().save();
                this.init();
            }));
        }

        // Cycle through ALL 9 themes + Background + FX + Opacity row
        int optY = y + 66;
        int optW = (leftW - 9) / 4;
        modernButtons.add(new ClickRegion(contentX, optY, optW, 18, "Theme (" + (acfg.themePreset.ordinal() + 1) + "/9)", false, () -> {
            pushAppearanceUndo();
            ModConfig.ThemePreset[] all = ModConfig.ThemePreset.values();
            acfg.themePreset = all[(acfg.themePreset.ordinal() + 1) % all.length];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }));
        modernButtons.add(new ClickRegion(contentX + optW + 3, optY, optW, 18, "Bg: " + acfg.backgroundStyle, false, () -> {
            String[] bgs = {"NONE", "GRID_TECH", "NEBULA_DARK", "MINIMAL_MESH"};
            int idx = 0;
            for (int i = 0; i < bgs.length; i++) if (bgs[i].equals(acfg.backgroundStyle)) { idx = (i + 1) % bgs.length; break; }
            acfg.backgroundStyle = bgs[idx];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }));
        modernButtons.add(new ClickRegion(contentX + (optW + 3) * 2, optY, optW, 18, "FX: " + acfg.animatedThemeEffect, false, () -> {
            String[] fx = {"NONE", "PULSE", "SHIMMER", "SCANLINE"};
            int idx = 0;
            for (int i = 0; i < fx.length; i++) if (fx[i].equals(acfg.animatedThemeEffect)) { idx = (i + 1) % fx.length; break; }
            acfg.animatedThemeEffect = fx[idx];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }));
        modernButtons.add(new ClickRegion(contentX + (optW + 3) * 3, optY, optW, 18, "Op: " + Math.round(acfg.panelOpacity * 100) + "%", false, () -> {
            float[] ops = {0.78f, 0.88f, 0.94f, 0.98f, 1.0f};
            int idx = 0;
            for (int i = 0; i < ops.length; i++) if (Math.abs(ops[i] - acfg.panelOpacity) < 0.03f) { idx = (i + 1) % ops.length; break; }
            acfg.panelOpacity = ops[idx];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }));

        // 12 Accent Color Swatches (2 rows x 6)
        int swY = optY + 34;
        int swW = Math.max(36, (leftW - 20) / 6);
        for (int i = 0; i < ControlTheme.ACCENT_NAMES.length; i++) {
            String name = ControlTheme.ACCENT_NAMES[i];
            int col = i % 6;
            int row = i / 6;
            int sx = contentX + col * (swW + 4);
            int sy = swY + row * 24;
            boolean active = name.equalsIgnoreCase(acfg.accentPreset)
                    || ("VIOLET".equals(name) && "PURPLE".equalsIgnoreCase(acfg.accentPreset));
            modernButtons.add(new ClickRegion(sx, sy, swW, 20, "", active, () -> {
                pushAppearanceUndo();
                acfg.accentPreset = name;
                ControlCraftClient.getConfigManager().save();
                this.init();
            }));
        }

        // Custom #RRGGBB HEX Color Picker (16.7 million colors!)
        int hexY = swY + 52;
        String prevHex = customHexBox != null ? customHexBox.getValue()
                : (acfg.customAccentHex != null && !acfg.customAccentHex.isBlank() ? acfg.customAccentHex : ControlTheme.getAccentHex(acfg.accentPreset));
        customHexBox = new EditBox(this.font, contentX, hexY, Math.min(110, leftW - 96), 18, Component.literal("Custom HEX"));
        customHexBox.setMaxLength(7);
        customHexBox.setHint(Component.literal("#00E5FF"));
        customHexBox.setValue(prevHex);
        this.addRenderableWidget(customHexBox);

        modernButtons.add(new ClickRegion(contentX + Math.min(110, leftW - 96) + 6, hexY, 84, 18, "Apply HEX", "CUSTOM".equalsIgnoreCase(acfg.accentPreset), () -> {
            String raw = customHexBox.getValue().trim();
            if (ControlTheme.parseHexColor(raw) != null) {
                pushAppearanceUndo();
                acfg.customAccentHex = raw.startsWith("#") ? raw.toUpperCase(Locale.ROOT) : ("#" + raw.toUpperCase(Locale.ROOT));
                acfg.accentPreset = "CUSTOM";
                ControlCraftClient.getConfigManager().save();
                ControlCraftClient.getNotificationManager().showSuccess("CUSTOM COLOR", "Applied " + acfg.customAccentHex);
                this.init();
            } else {
                ControlCraftClient.getNotificationManager().showError("Use format #RRGGBB (e.g. #FF55AA).");
            }
        }));

        // 3 Icon Pack Cards (Classic, Cyber Neon, Molten Forge)
        int ipY = hexY + 34;
        IconPackManager.IconPack[] packs = IconPackManager.IconPack.values();
        int ipW = Math.max(66, (leftW - 12) / 3);
        for (int i = 0; i < packs.length; i++) {
            IconPackManager.IconPack p = packs[i];
            int px = contentX + i * (ipW + 6);
            boolean active = IconPackManager.getActivePack() == p;
            String shortName = p.displayName.replace("ControlCraft ", "");
            modernButtons.add(new ClickRegion(px, ipY, ipW, 44, "", active, () -> {
                pushAppearanceUndo();
                cfg.profileStudio.iconPack = p.folder;
                ControlCraftClient.getConfigManager().save();
                ControlCraftClient.getNotificationManager().showSuccess("ICON PACK", "Switched to " + p.displayName);
                this.init();
            }));
        }

        // Right Column: Live Preview Controls
        if (contentW >= 460) {
            int rColX = contentX + leftW + 12;
            int rColW = contentW - leftW - 12;
            int pBotY = contentY + contentH - 50;
            modernButtons.add(new ClickRegion(rColX + 8, pBotY, (rColW - 20) / 2, 18, "Scale: " + acfg.previewScale + "%", false, () -> {
                pushAppearanceUndo();
                acfg.previewScale = acfg.previewScale == 100 ? 75 : 100;
                ControlCraftClient.getConfigManager().save();
                this.init();
            }));
            modernButtons.add(new ClickRegion(rColX + 12 + (rColW - 20) / 2, pBotY, (rColW - 20) / 2, 18, "Chat: " + (acfg.showChatOverlay ? "ON" : "OFF"), acfg.showChatOverlay, () -> {
                pushAppearanceUndo();
                acfg.showChatOverlay = !acfg.showChatOverlay;
                ControlCraftClient.getConfigManager().save();
                this.init();
            }));
            modernButtons.add(new ClickRegion(rColX + 8, pBotY + 22, (rColW - 20) / 2, 18, "Share JSON", false, () -> {
                Minecraft.getInstance().keyboardHandler.setClipboard(ControlCraftClient.getConfigManager().exportThemeJson());
                ControlCraftClient.getNotificationManager().showSuccess("THEME COPIED", "Theme JSON copied to clipboard.");
            }));
            // RGB Fine-Tune Controls + Save Favorite + Style toggles above bottom buttons
            int rgbY = pBotY - 46;
            int chW = Math.max(44, (rColW - 24) / 3);
            int curRgb = ControlTheme.getAccent();
            int curR = (curRgb >> 16) & 0xFF;
            int curG = (curRgb >> 8) & 0xFF;
            int curB = curRgb & 0xFF;
            String[] chLabels = {"R:" + curR, "G:" + curG, "B:" + curB};
            int[] chShifts = {16, 8, 0};
            for (int c = 0; c < 3; c++) {
                int cx = rColX + 8 + c * (chW + 4);
                final int shift = chShifts[c];
                final int val = (curRgb >> shift) & 0xFF;
                modernButtons.add(new ClickRegion(cx, rgbY, chW, 16, chLabels[c] + " +", false, () -> {
                    pushAppearanceUndo();
                    int nv = Math.min(255, val + 16);
                    int mask = ~(0xFF << shift);
                    int nextRgb = (ControlTheme.getAccent() & mask) | (nv << shift);
                    acfg.customAccentHex = String.format("#%06X", (nextRgb & 0x00FFFFFF));
                    acfg.accentPreset = "CUSTOM";
                    ControlCraftClient.getConfigManager().save();
                    this.init();
                }));
            }
            // Corner, Glow, Save Fav row
            int stY = pBotY - 26;
            int stW = Math.max(44, (rColW - 24) / 3);
            modernButtons.add(new ClickRegion(rColX + 8, stY, stW, 18, "★ Save Fav", true, () -> {
                String hex = ControlTheme.getAccentHex(acfg.accentPreset);
                if (acfg.favoriteColors == null) acfg.favoriteColors = new ArrayList<>();
                if (!acfg.favoriteColors.contains(hex)) {
                    acfg.favoriteColors.add(0, hex);
                    if (acfg.favoriteColors.size() > 8) acfg.favoriteColors.remove(acfg.favoriteColors.size() - 1);
                    ControlCraftClient.getConfigManager().save();
                    ControlCraftClient.getNotificationManager().showSuccess("FAVORITE SAVED", hex);
                }
            }));
            modernButtons.add(new ClickRegion(rColX + 12 + stW, stY, stW, 18, acfg.cornerStyle, false, () -> {
                String[] cs = {"ROUNDED", "SHARP", "PILL"};
                int idx = 0;
                for (int i = 0; i < cs.length; i++) if (cs[i].equals(acfg.cornerStyle)) { idx = (i + 1) % cs.length; break; }
                acfg.cornerStyle = cs[idx];
                ControlCraftClient.getConfigManager().save();
                this.init();
            }));
            modernButtons.add(new ClickRegion(rColX + 16 + stW * 2, stY, stW, 18, "Grad:" + acfg.gradientDirection.substring(0, Math.min(4, acfg.gradientDirection.length())), false, () -> {
                String[] gs = {"DIAGONAL", "VERTICAL", "HORIZONTAL", "OFF"};
                int idx = 0;
                for (int i = 0; i < gs.length; i++) if (gs[i].equals(acfg.gradientDirection)) { idx = (i + 1) % gs.length; break; }
                acfg.gradientDirection = gs[idx];
                ControlCraftClient.getConfigManager().save();
                this.init();
            }));
            modernButtons.add(new ClickRegion(rColX + 12 + (rColW - 20) / 2, pBotY + 22, (rColW - 20) / 2, 18, "Import JSON", false, () -> {
                String json = Minecraft.getInstance().keyboardHandler.getClipboard();
                Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(this, "Import Theme?",
                        "Apply theme settings from clipboard?", () -> {
                    if (ControlCraftClient.getConfigManager().importThemeJson(json)) {
                        ControlCraftClient.getNotificationManager().showSuccess("THEME IMPORTED", "Applied shared theme.");
                        this.init();
                    } else {
                        ControlCraftClient.getNotificationManager().showError("Invalid theme JSON in clipboard.");
                    }
                }));
            }));
        }
    }

    private void initEnhancementsWidgets() {
        int y = contentY + 32;
        int bw = Math.min(230, (contentW - 10) / 2);
        modernButtons.add(new ClickRegion(contentX, y, bw, 24, "Open Enhancements (20 Categories)", true, () ->
                Minecraft.getInstance().gui.setScreen(new EnhancementsScreen(this))));
        modernButtons.add(new ClickRegion(contentX + bw + 8, y, bw, 24, "Keybind Profiles & Multi-Keys", false, () ->
                Minecraft.getInstance().gui.setScreen(new KeybindProfilesScreen(this))));
    }

    private void initToolsWidgets() {
        int y = contentY + 28;
        ToolSubTab[] tabs = ToolSubTab.values();
        String[] labels = {"Change Log", "Dependency Viewer", "Diagnostics & Reset"};
        for (int i = 0; i < tabs.length; i++) {
            ToolSubTab t = tabs[i];
            String lbl = (toolSubTab == t ? "* " : "") + labels[i];
            this.addRenderableWidget(Button.builder(Component.literal(lbl), btn -> {
                toolSubTab = t;
                this.init();
            }).bounds(contentX + i * 136, y, 132, 18).build());
        }

        if (toolSubTab == ToolSubTab.DIAGNOSTICS) {
            int dy = y + 30;
            this.addRenderableWidget(Button.builder(Component.literal("Validate Config"), btn -> {
                List<String> warns = ControlCraftClient.getConfigManager().validateConfig();
                if (warns.isEmpty()) ControlCraftClient.getNotificationManager().showSuccess("VALID", "No configuration issues found.");
                else ControlCraftClient.getNotificationManager().showError(warns.get(0));
            }).bounds(contentX, dy, 130, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Create Backup"), btn -> {
                if (ControlCraftClient.getConfigManager().createBackup("manual")) {
                    ControlCraftClient.getNotificationManager().showSuccess("BACKUP SAVED", "Saved under config/controlcraft/backups");
                }
            }).bounds(contentX + 136, dy, 130, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Full Reset"), btn ->
                    Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(this, "Reset All Settings?",
                            "Restore all ControlCraft settings to defaults?", () -> {
                        ControlCraftClient.getConfigManager().resetAll();
                        this.init();
                    }))
            ).bounds(contentX + 272, dy, 104, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Run Self-Tests"), btn -> {
                lastTestReport = ControlCraftSelfTest.runAll();
                if (lastTestReport.allPassed()) {
                    ControlCraftClient.getNotificationManager().showSuccess("SELF-TESTS PASSED",
                            lastTestReport.passed() + "/" + (lastTestReport.passed() + lastTestReport.failed()) + " checks passed.");
                } else {
                    ControlCraftClient.getNotificationManager().showError(lastTestReport.failed() + " self-test check(s) failed.");
                }
            }).bounds(contentX + 382, dy, 118, 20).build());
        }
    }

    private void openStandaloneEnchantmentEditor() {
        KitItemEntry sample = new KitItemEntry(0, "minecraft:iron_spear", 1);
        List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
        if (!kits.isEmpty() && !kits.get(0).hotbar.isEmpty()) {
            sample = kits.get(0).hotbar.get(0);
        }
        KitItemEntry target = sample;
        Minecraft.getInstance().gui.setScreen(new EnchantmentEditorScreen(this, target, () -> {
            if (!kits.isEmpty()) ControlCraftClient.getKitManager().saveKit(kits.get(0));
        }));
    }

    private void addBoolToggle(int x, int y, int w, String label, boolean val, java.util.function.Consumer<Boolean> setter) {
        this.addRenderableWidget(Button.builder(Component.literal(label + ": " + (val ? "ON" : "OFF")), btn -> {
            setter.accept(!val);
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(x, y, w, 20).build());
    }

    private List<Kit> getFilteredKits() {
        return cachedFilteredKits;
    }

    private List<Kit> computeFilteredKits() {
        List<Kit> all = ControlCraftClient.getKitManager().getAllKitsOrdered();
        List<Kit> filtered = new ArrayList<>();
        for (Kit k : all) {
            if ("All".equals(kitCategoryFilter)) filtered.add(k);
            else if ("Favorites".equals(kitCategoryFilter) && k.favorite) filtered.add(k);
            else if (k.category != null && k.category.equalsIgnoreCase(kitCategoryFilter)) filtered.add(k);
        }
        switch (kitSort) {
            case NAME -> filtered.sort(Comparator.comparing(k -> k.name, String.CASE_INSENSITIVE_ORDER));
            case RECENT -> filtered.sort((a, b) -> Long.compare(b.updatedAt, a.updatedAt));
            default -> {}
        }
        return filtered;
    }

    private List<KeyMapping> getFilteredKeyMappings() {
        return cachedFilteredKeys;
    }

    private List<KeyMapping> computeFilteredKeyMappings() {
        KeybindManager kmMgr = ControlCraftClient.getKeybindManager();
        Map<String, List<KeyMapping>> conflicts = kmMgr.detectConflicts();
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        String q = sectionSearchBox != null ? sectionSearchBox.getValue().toLowerCase(Locale.ROOT).trim() : "";

        List<KeyMapping> res = new ArrayList<>();
        for (KeyMapping km : kmMgr.getAllKeyMappings()) {
            String keyId = km.saveString();
            boolean isConf = conflicts.containsKey(keyId);
            boolean isSeq = cfg.keySequences.containsKey(keyId);
            if (keyFilter == KeyFilter.CONFLICTING && !isConf) continue;
            if (keyFilter == KeyFilter.SEQUENCED && !isSeq) continue;
            if (keyFilter == KeyFilter.UNASSIGNED && !km.isUnbound()) continue;
            if (!q.isEmpty()) {
                String name = Component.translatable(km.getName()).getString().toLowerCase(Locale.ROOT);
                String key = km.getTranslatedKeyMessage().getString().toLowerCase(Locale.ROOT);
                if (!name.contains(q) && !key.contains(q)) continue;
            }
            res.add(km);
        }
        return res;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int accent = ControlTheme.getAccent();
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();

        g.fill(0, 0, this.width, this.height, ControlTheme.bgMain());
        renderBackgroundEffect(g, cfg.appearance, accent);

        // Top bar & Sidebar
        g.fill(0, 0, this.width, topBarH, ControlTheme.bgTopbar());
        g.fill(0, topBarH - 1, this.width, topBarH, ControlTheme.borderSubtle());
        ResourceAssets.drawIcon(g, ResourceAssets.LOGO, 38, 9);
        g.text(this.font, Component.literal("CONTROLCRAFT"), 58, 13, accent, false);

        g.fill(0, topBarH, sidebarW, this.height, ControlTheme.bgSidebar());
        g.fill(sidebarW - 1, topBarH, sidebarW, this.height, ControlTheme.borderSubtle());

        // Sleek Borderless Sidebar Navigation
        Section[] sections = Section.values();
        for (int i = 0; i < Math.min(sections.length, sidebarRegions.size()); i++) {
            Section sec = sections[i];
            ClickRegion r = sidebarRegions.get(i);
            boolean isSel = (sec == activeSection);
            boolean isHov = UiRenderer.isInside(mouseX, mouseY, r.x(), r.y(), r.w(), r.h());
            boolean isAct = (sec == Section.ENHANCEMENTS && EnhancementRegistry.countEnabled() > 0)
                    || (sec == Section.HUD && cfg.hud.enabled && !cfg.hud.globalWidgetsHidden);
            UiRenderer.drawSidebarNavItem(g, this.font, r.x(), r.y(), r.w(), r.h(),
                    r.label(), isHov, isSel, accent, lastEffectiveCollapsed);
            int iconX = lastEffectiveCollapsed ? r.x() + (r.w() - 16) / 2 : r.x() + 7;
            IconPackManager.drawCategoryIcon(g, sec.iconKey, iconX, r.y() + (r.h() - 16) / 2, isHov, isSel, isAct, false, accent);
        }

        // Draw custom modern buttons (top bar + dashboard quick actions)
        for (ClickRegion b : modernButtons) {
            boolean hov = UiRenderer.isInside(mouseX, mouseY, b.x(), b.y(), b.w(), b.h());
            UiRenderer.drawModernButton(g, this.font, b.x(), b.y(), b.w(), b.h(), b.label(), hov, b.primary(), accent);
        }

        // Section Header (only reserve right space on Appearance tab where header buttons sit)
        int rightReserve = (activeSection == Section.APPEARANCE) ? 250 : 0;
        UiRenderer.drawSectionHeader(g, this.font, activeSection.iconItem, activeSection.title, activeSection.description,
                contentX, contentY, contentW, accent, rightReserve);

        // Global Search Everywhere Overlay
        String gq = globalSearchBox != null ? globalSearchBox.getValue().trim() : "";
        if (!gq.isEmpty()) {
            renderGlobalSearchResults(g, gq, accent);
            super.extractRenderState(g, mouseX, mouseY, partialTick);
            return;
        }

        renderActiveSectionBody(g, accent);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void renderBackgroundEffect(GuiGraphicsExtractor g, ModConfig.AppearanceConfig acfg, int accent) {
        if ("GRID_TECH".equals(acfg.backgroundStyle)) {
            int lineCol = ControlTheme.withAlpha(accent, 0.08f);
            for (int x = 0; x < this.width; x += 28) g.fill(x, 0, x + 1, this.height, lineCol);
            for (int y = 0; y < this.height; y += 28) g.fill(0, y, this.width, y + 1, lineCol);
        } else if ("NEBULA_DARK".equals(acfg.backgroundStyle)) {
            g.fillGradient(0, 0, this.width, this.height, ControlTheme.withAlpha(ControlTheme.ACCENT_PURPLE, 0.14f), 0x00000000);
        } else if ("MINIMAL_MESH".equals(acfg.backgroundStyle)) {
            int dotCol = ControlTheme.withAlpha(0xFFFFFFFF, 0.05f);
            for (int x = 16; x < this.width; x += 24) {
                for (int y = 16; y < this.height; y += 24) g.fill(x, y, x + 2, y + 2, dotCol);
            }
        }
        if ("SCANLINE".equals(acfg.animatedThemeEffect) && ControlTheme.animationsEnabled()) {
            int scanY = (int) ((System.currentTimeMillis() / 18L) % Math.max(1, this.height));
            g.fill(0, scanY, this.width, scanY + 2, ControlTheme.withAlpha(accent, 0.12f));
        }
    }

    private void renderGlobalSearchResults(GuiGraphicsExtractor g, String query, int accent) {
        List<SearchEntry> matches = getGlobalSearchResults(query);
        int top = contentY + 30;
        UiRenderer.drawBeveledPanel(g, contentX, top, contentW, contentH - 36, ControlTheme.bgPanel(), accent);
        g.text(this.font, Component.literal("Search Everywhere Results (" + matches.size() + ") — Click a result to jump"),
                contentX + 10, top + 8, accent, false);

        int ry = top + 24;
        for (int i = 0; i < Math.min(10, matches.size()); i++) {
            SearchEntry e = matches.get(i);
            UiRenderer.drawCard(g, contentX + 8, ry, contentW - 16, 24, false, false, accent);
            UiRenderer.drawBadge(g, this.font, e.categoryTag(), contentX + 14, ry + 5, ControlTheme.withAlpha(accent, 0.25f), accent);
            g.text(this.font, Component.literal(e.label()), contentX + 92, ry + 7, ControlTheme.TEXT_PRIMARY, false);
            g.text(this.font, Component.literal(font.plainSubstrByWidth(e.description(), contentW - 310)),
                    contentX + 290, ry + 7, ControlTheme.TEXT_SECONDARY, false);
            ry += 28;
        }
    }

    private void renderActiveSectionBody(GuiGraphicsExtractor g, int accent) {
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        switch (activeSection) {
            case OVERVIEW -> {
                int cardW = (contentW - 18) / 4;
                UiRenderer.drawStatCard(g, this.font, contentX, contentY + 32, cardW, 50,
                        "Active Profile", cfg.activeProfile, "Keybinds: " + cfg.activeKeybindProfile, accent);
                String activeKitName = ControlCraftClient.getKitManager().getKit(cfg.kitSwitching.lastUsedKitId).map(k -> k.name).orElse("None");
                int totalKits = ControlCraftClient.getKitManager().getAllKitsOrdered().size();
                UiRenderer.drawStatCard(g, this.font, contentX + cardW + 6, contentY + 32, cardW, 50,
                        "Active Kit", activeKitName, (totalKits == 1 ? "1 saved kit" : totalKits + " saved kits"), ControlTheme.ACCENT_EMERALD);
                int confs = cachedConflicts.size();
                UiRenderer.drawStatCard(g, this.font, contentX + (cardW + 6) * 2, contentY + 32, cardW, 50,
                        "Key Conflicts", confs + " Shared", confs > 0 ? "Review in Keybinds" : "All clean", confs > 0 ? ControlTheme.WARNING : ControlTheme.SUCCESS);
                int enhOn = EnhancementRegistry.countEnabled();
                UiRenderer.drawStatCard(g, this.font, contentX + (cardW + 6) * 3, contentY + 32, cardW, 50,
                        "Enhancements", enhOn + " Active", (cfg.hud.enabled && !cfg.hud.globalWidgetsHidden ? "HUD ON" : "HUD Hidden"), ControlTheme.ACCENT_VIOLET);

                // Recent Activity panel
                int actTop = contentY + 152;
                UiRenderer.drawBeveledPanel(g, contentX, actTop, contentW, contentH - 156, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                g.text(this.font, Component.literal("Recent Activity"), contentX + 10, actTop + 8, accent, false);
                List<ActivityLog.Entry> allLogs = ControlCraftClient.getConfigManager().getActivityLog().getEntries();
                List<ActivityLog.Entry> logs = allLogs.subList(0, Math.min(6, allLogs.size()));
                int ly = actTop + 24;
                for (var entry : logs) {
                    g.text(this.font, Component.literal("[" + entry.category() + "] " + entry.description()),
                            contentX + 12, ly, ControlTheme.TEXT_SECONDARY, false);
                    ly += 14;
                }
                if (logs.isEmpty()) {
                    g.text(this.font, Component.literal("No recent actions yet. Create a Kit or configure a Sequence!"),
                            contentX + 12, ly, ControlTheme.TEXT_MUTED, false);
                }
            }
            case KIT_MANAGER -> {
                int listTop = contentY + 72;
                int listBottom = contentY + contentH - 28;
                int rowH = 30;
                int visible = Math.max(1, (listBottom - listTop) / rowH);
                boolean splitPreview = !showTemplatesView && contentW >= 460;
                int listW = splitPreview ? (contentW - 196) : contentW;
                List<Kit> items = showTemplatesView ? ControlCraftClient.getKitManager().getAllTemplatesOrdered() : getFilteredKits();
                if (items.isEmpty()) {
                    UiRenderer.drawEmptyState(g, this.font, Items.CHEST, "No Kits Found", "Click '+ New Kit' or 'Starter' to begin.",
                            contentX + listW / 2, (listTop + listBottom) / 2, accent);
                } else {
                    for (int i = 0; i < visible && (i + scrollOffset) < items.size(); i++) {
                        Kit k = items.get(i + scrollOffset);
                        int ry = listTop + i * rowH;
                        boolean isSel = splitPreview && k.id.equals(selectedPreviewKitId);
                        int catColor = ControlCraftClient.getKitManager().getCategoryColor(k.category, k.categoryColor != 0 ? k.categoryColor : accent);
                        UiRenderer.drawCard(g, contentX, ry, listW - 8, rowH - 2, false, isSel, catColor);
                        ItemStack icon = resolveCachedItemIcon(k.iconItemId);
                        g.item(icon, contentX + 8, ry + 6);
                        int maxNameW = Math.max(60, listW - (splitPreview ? 160 : 270));
                        g.text(this.font, Component.literal(font.plainSubstrByWidth(k.name, maxNameW)), contentX + 30, ry + 5, ControlTheme.TEXT_PRIMARY, false);
                        String meta = k.category + " • " + k.getTotalItemEntries() + " items";
                        g.text(this.font, Component.literal(font.plainSubstrByWidth(meta, maxNameW)),
                                contentX + 30, ry + 16, catColor, false);
                    }
                    UiRenderer.drawScrollbar(g, contentX + listW - 5, listTop, listBottom - listTop, scrollOffset, visible, items.size(), accent);
                }
                if (splitPreview) {
                    int px = contentX + contentW - 186;
                    int pw = 186;
                    int ph = listBottom - listTop;
                    UiRenderer.drawBeveledPanel(g, px, listTop, pw, ph, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                    g.text(this.font, Component.literal("Loadout Preview"), px + 8, listTop + 8, accent, false);
                    if (selectedPreviewKitId != null) {
                        ControlCraftClient.getKitManager().getKit(selectedPreviewKitId).ifPresent(sel -> {
                            int catColor = ControlCraftClient.getKitManager().getCategoryColor(sel.category, sel.categoryColor != 0 ? sel.categoryColor : accent);
                            g.item(resolveCachedItemIcon(sel.iconItemId), px + 8, listTop + 24);
                            g.text(this.font, Component.literal(font.plainSubstrByWidth(sel.name, pw - 38)), px + 28, listTop + 24, ControlTheme.TEXT_PRIMARY, false);
                            g.text(this.font, Component.literal(sel.category + " • " + sel.getTotalItemEntries() + " items"), px + 28, listTop + 35, catColor, false);
                            if (sel.notes != null && !sel.notes.isBlank()) {
                                g.text(this.font, Component.literal(font.plainSubstrByWidth(sel.notes, pw - 16)), px + 8, listTop + 50, ControlTheme.TEXT_MUTED, false);
                            }
                            // 5x2 mini loadout grid
                            int gx = px + 8;
                            int gy = listTop + 66;
                            int slotSz = 20;
                            int shown = 0;
                            for (KitItemEntry entry : sel.hotbar) {
                                if (shown >= 10) break;
                                int sx = gx + (shown % 5) * (slotSz + 4);
                                int sy = gy + (shown / 5) * (slotSz + 4);
                                UiRenderer.drawVanillaSlot(g, sx, sy, slotSz, false, false, accent);
                                g.item(resolveCachedItemIcon(entry.itemId), sx + 2, sy + 2);
                                shown++;
                            }
                            while (shown < 10) {
                                int sx = gx + (shown % 5) * (slotSz + 4);
                                int sy = gy + (shown / 5) * (slotSz + 4);
                                UiRenderer.drawVanillaSlot(g, sx, sy, slotSz, false, false, accent);
                                shown++;
                            }
                        });
                    } else {
                        g.text(this.font, Component.literal("Select a kit to preview"), px + 8, listTop + 28, ControlTheme.TEXT_MUTED, false);
                    }
                }
            }
            case KEYBINDS -> {
                if (keySubTab == KeySubTab.MAP) {
                    int listTop = contentY + 74;
                    int rowH = 26;
                    int visible = Math.max(1, (contentY + contentH - listTop) / rowH);
                    List<KeyMapping> list = getFilteredKeyMappings();
                    Map<String, List<KeyMapping>> conflicts = cachedConflicts;
                    for (int i = 0; i < visible && (i + scrollOffset) < list.size(); i++) {
                        KeyMapping km = list.get(i + scrollOffset);
                        int ry = listTop + i * rowH;
                        boolean isConf = conflicts.containsKey(km.saveString());
                        UiRenderer.drawCard(g, contentX, ry, contentW - 8, rowH - 2, false, isConf, isConf ? ControlTheme.WARNING : accent);
                        String act = Component.translatable(km.getName()).getString();
                        String keyName = km.getTranslatedKeyMessage().getString();
                        g.text(this.font, Component.literal(font.plainSubstrByWidth(act, contentW - 220)), contentX + 8, ry + 7, ControlTheme.TEXT_PRIMARY, false);
                        g.text(this.font, Component.literal("[" + keyName + "]"), contentX + contentW - 190, ry + 7, isConf ? ControlTheme.WARNING : accent, false);
                    }
                    UiRenderer.drawScrollbar(g, contentX + contentW - 5, listTop, contentY + contentH - listTop, scrollOffset, visible, list.size(), accent);
                }
            }
            case PROFILES -> {
                List<String> profiles = ControlCraftClient.getConfigManager().listProfiles();
                int py = contentY + 112;
                for (int i = 0; i < Math.min(4, profiles.size()); i++) {
                    String prof = profiles.get(i);
                    int ry = py + i * 24;
                    boolean active = prof.equals(cfg.activeProfile);
                    UiRenderer.drawCard(g, contentX, ry, contentW - 106, 20, false, active, accent);
                    g.text(this.font, Component.literal(prof + (active ? " (ACTIVE)" : "")), contentX + 8, ry + 6, ControlTheme.TEXT_PRIMARY, false);
                }
            }
            case TOOLS -> {
                int boxY = contentY + 54;
                UiRenderer.drawBeveledPanel(g, contentX, boxY, contentW, contentH - 58, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                if (toolSubTab == ToolSubTab.CHANGELOG) {
                    String[] lines = {
                            "ControlCraft v6.0 — Item Hotkeys, Full Color Studio & 1024px Assets",
                            "• Vanilla Pause Menu preserved + clickable top-right ControlCraft Logo",
                            "• Clean 8-Tab Navigation (Enchantments & AI tabs removed)",
                            "• Dual-Mode Key Sequences (Manual + Automatic non-blocking tick scheduler, loops, conditions)",
                            "• Custom HUD Editor, Active Kit HUD, Sequence Progress HUD & Quick Kit Wheel",
                            "• 2-Column Enhancements Grid (20 Fair-Play Categories, All OFF by default)",
                            "• Kit Clone, Visual Comparison Diff, Randomizer, Notes & Category Colors"
                    };
                    for (int i = 0; i < lines.length; i++) {
                        g.text(this.font, Component.literal(lines[i]), contentX + 10, boxY + 10 + i * 15, i == 0 ? accent : ControlTheme.TEXT_PRIMARY, false);
                    }
                } else if (toolSubTab == ToolSubTab.DEPENDENCIES) {
                    int totalKits = ControlCraftClient.getKitManager().getAllKitsOrdered().size();
                    int totalSeqs = cfg.keySequences.size();
                    int totalProfs = cfg.enchantments.customProfiles.size();
                    int totalRules = cfg.smart.autoSwitchRules.size();
                    String[] deps = {
                            "Configuration Dependency Graph:",
                            "• Active Profile '" + cfg.activeProfile + "' -> Controls " + totalSeqs + " Key Sequences & Theme '" + cfg.appearance.themePreset.getDisplayName() + "'",
                            "• Kit Switching Mode '" + cfg.kitSwitching.mode.getDisplayName() + "' -> References " + totalKits + " saved Kits",
                            "• Enchantment Profiles (" + totalProfs + ") -> Reusable across all Kit items",
                            "• Smart Auto-Switch (" + (cfg.smart.autoProfileSwitchingEnabled ? "ON" : "OFF") + ") -> Evaluates " + totalRules + " priority rules"
                    };
                    for (int i = 0; i < deps.length; i++) {
                        g.text(this.font, Component.literal(deps[i]), contentX + 10, boxY + 10 + i * 16, i == 0 ? accent : ControlTheme.TEXT_SECONDARY, false);
                    }
                } else if (toolSubTab == ToolSubTab.DIAGNOSTICS) {
                    int ty = boxY + 38;
                    if (lastTestReport == null) {
                        g.text(this.font, Component.literal("Click 'Run Self-Tests' above to verify Profile Studio, Icon Packs, Kits, Enhancements, Keybinds & Config."),
                                contentX + 10, ty, ControlTheme.TEXT_SECONDARY, false);
                    } else {
                        String summary = "Self-Test Results: " + lastTestReport.passed() + " passed, " + lastTestReport.failed() + " failed";
                        g.text(this.font, Component.literal(summary), contentX + 10, ty,
                                lastTestReport.allPassed() ? ControlTheme.SUCCESS : ControlTheme.ERROR, false);
                        ty += 18;
                        for (String line : lastTestReport.details()) {
                            int col = line.startsWith("[PASS]") ? ControlTheme.TEXT_PRIMARY : ControlTheme.ERROR;
                            g.text(this.font, Component.literal(line), contentX + 12, ty, col, false);
                            ty += 14;
                        }
                    }
                }
            }
            case ENHANCEMENTS -> {
                int boxY = contentY + 62;
                UiRenderer.drawBeveledPanel(g, contentX, boxY, contentW, contentH - 66, ControlTheme.bgPanel(), accent);
                int totalEnh = EnhancementRegistry.getAll().size();
                int enabledEnh = EnhancementRegistry.countEnabled();
                int excludedGroups = EnhancementRegistry.EXCLUDED_FEATURES.size();
                String[] lines = {
                        "ControlCraft Enhancements — Fair-Play Modular Improvements",
                        "• 20 organized accordion categories — ALL collapsed by default when opened.",
                        "• " + totalEnh + " legitimate fair-play enhancements currently available (" + enabledEnh + " enabled).",
                        "• Every enhancement starts OFF by default and saves independently.",
                        "• Fair-Play Enforced: " + excludedGroups + " cheat/automation groups intentionally excluded (view in Fair-Play Audit).",
                        "• Active Keybind Profile: " + cfg.activeKeybindProfile + " | Extra Multi-Keys: " + ControlCraftClient.getMultiKeyBindingManager().countTotalExtraBindings(),
                        "• Press [HOME] anytime to globally hide/restore all ControlCraft widgets."
                };
                for (int i = 0; i < lines.length; i++) {
                    String fitted = this.font.plainSubstrByWidth(lines[i], Math.max(80, contentW - 24));
                    g.text(this.font, Component.literal(fitted), contentX + 12, boxY + 12 + i * 16, i == 0 ? accent : ControlTheme.TEXT_SECONDARY, false);
                }
            }
            case APPEARANCE -> {
                ModConfig.AppearanceConfig acfg = cfg.appearance;
                int leftW = contentW >= 460 ? (int) (contentW * 0.58) : contentW;
                int y = contentY + 40;

                // Section 1: Theme Presets
                g.text(this.font, Component.literal("Theme Presets (" + acfg.themePreset.getDisplayName() + ")"),
                        contentX, y - 12, ControlTheme.TEXT_PRIMARY, false);

                // Section 2: 12 Accent Color Swatches
                int optY = y + 66;
                int swY = optY + 34;
                g.text(this.font, Component.literal("Accent Colors — 12 Presets + Custom HEX (" + ControlTheme.getAccentHex(acfg.accentPreset) + ")"),
                        contentX, swY - 12, ControlTheme.TEXT_PRIMARY, false);
                int swW = Math.max(36, (leftW - 20) / 6);
                for (int i = 0; i < ControlTheme.ACCENT_NAMES.length; i++) {
                    String name = ControlTheme.ACCENT_NAMES[i];
                    int swCol = ControlTheme.getAccent(name);
                    int col = i % 6;
                    int row = i / 6;
                    int sx = contentX + col * (swW + 4);
                    int sy = swY + row * 24;
                    boolean active = name.equalsIgnoreCase(acfg.accentPreset)
                            || ("VIOLET".equals(name) && "PURPLE".equalsIgnoreCase(acfg.accentPreset));
                    UiRenderer.drawRoundedPanel(g, sx, sy, swW, 20, ControlTheme.withAlpha(swCol, active ? 0.42f : 0.20f), active ? 0xFFFFFFFF : swCol);
                    g.fill(sx + 4, sy + 5, sx + 14, sy + 15, swCol);
                    String lbl = ControlTheme.getAccentDisplayName(name);
                    if (swW < 54 && lbl.length() > 4) lbl = lbl.substring(0, 4);
                    g.text(this.font, Component.literal(lbl), sx + 18, sy + 6, ControlTheme.TEXT_PRIMARY, false);
                }

                // Custom HEX preview dot
                int hexY = swY + 52;
                int currentRgb = ControlTheme.getAccent();
                int dotX = contentX + Math.min(110, leftW - 96) + 96;
                g.fill(dotX, hexY + 1, dotX + 16, hexY + 17, currentRgb);
                UiRenderer.drawPanel(g, dotX, hexY + 1, 16, 16, 0x00000000, 0xFFFFFFFF);
                g.text(this.font, Component.literal("Active"), dotX + 20, hexY + 5, ControlTheme.TEXT_SECONDARY, false);

                // Section 3: Icon Pack Preview Cards
                int ipY = hexY + 34;
                g.text(this.font, Component.literal("Icon Pack Preview"), contentX, ipY - 12, ControlTheme.TEXT_PRIMARY, false);
                IconPackManager.IconPack[] packs = IconPackManager.IconPack.values();
                int ipW = Math.max(66, (leftW - 12) / 3);
                String[] previewCats = {"dashboard", "kits", "keybinds", "enhancements"};
                for (int i = 0; i < packs.length; i++) {
                    IconPackManager.IconPack p = packs[i];
                    int px = contentX + i * (ipW + 6);
                    boolean active = IconPackManager.getActivePack() == p;
                    int startIx = px + Math.max(4, (ipW - (previewCats.length * 18)) / 2);
                    for (int k = 0; k < previewCats.length; k++) {
                        IconPackManager.drawCategoryIcon(g, previewCats[k], startIx + k * 18, ipY + 6, p, false, active, false, false, accent);
                    }
                    String shortName = p.displayName.replace("ControlCraft ", "");
                    g.centeredText(this.font, Component.literal((active ? "✓ " : "") + shortName), px + ipW / 2, ipY + 28,
                            active ? accent : ControlTheme.TEXT_SECONDARY);
                }

                // Right Column: Live Profile Preview Card
                if (contentW >= 460) {
                    int rColX = contentX + leftW + 12;
                    int rColW = contentW - leftW - 12;
                    int pTop = contentY + 30;
                    int pH = contentH - 34;
                    UiRenderer.drawRoundedPanel(g, rColX, pTop, rColW, pH, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                    g.text(this.font, Component.literal("Live Profile Preview"), rColX + 10, pTop + 8, ControlTheme.TEXT_PRIMARY, false);
                    UiRenderer.drawBadge(g, this.font, "Sandbox", rColX + rColW - 56, pTop + 6,
                            ControlTheme.withAlpha(accent, 0.20f), accent);

                    int hx = rColX + 10;
                    int hy = pTop + 26;
                    int hw = rColW - 20;
                    int hh = Math.max(68, pH - 134);
                    UiRenderer.drawRoundedPanel(g, hx, hy, hw, hh, ControlTheme.bgMain(), accent);

                    for (int i = 0; i < 8; i++) {
                        g.fill(hx + 8 + i * 7, hy + 8, hx + 13 + i * 7, hy + 13, 0xFF94A3B8);
                        g.fill(hx + 8 + i * 7, hy + 15, hx + 13 + i * 7, hy + 20, 0xFFEF4444);
                    }
                    g.text(this.font, Component.literal("XYZ: -142, 64, 256"), hx + 8, hy + 28, ControlTheme.TEXT_PRIMARY, false);
                    g.text(this.font, Component.literal("320 FPS  •  24 ms"), hx + 8, hy + 40, accent, false);

                    if (hw >= 180) {
                        int kx = hx + hw - 58;
                        int ky = hy + 8;
                        UiRenderer.drawRoundedPanel(g, kx + 16, ky, 15, 14, ControlTheme.bgCard(), ControlTheme.borderSubtle());
                        g.text(this.font, Component.literal("W"), kx + 21, ky + 3, ControlTheme.TEXT_PRIMARY, false);
                        UiRenderer.drawRoundedPanel(g, kx, ky + 16, 15, 14, ControlTheme.bgCard(), ControlTheme.borderSubtle());
                        g.text(this.font, Component.literal("A"), kx + 5, ky + 19, ControlTheme.TEXT_PRIMARY, false);
                        UiRenderer.drawRoundedPanel(g, kx + 16, ky + 16, 15, 14, ControlTheme.bgCard(), ControlTheme.borderSubtle());
                        g.text(this.font, Component.literal("S"), kx + 21, ky + 19, ControlTheme.TEXT_PRIMARY, false);
                        UiRenderer.drawRoundedPanel(g, kx + 32, ky + 16, 15, 14, ControlTheme.bgCard(), ControlTheme.borderSubtle());
                        g.text(this.font, Component.literal("D"), kx + 37, ky + 19, ControlTheme.TEXT_PRIMARY, false);
                    }

                    if (hh >= 96) {
                        UiRenderer.drawBadge(g, this.font, "Speed II", hx + 8, hy + 56, ControlTheme.withAlpha(accent, 0.22f), accent);
                        UiRenderer.drawBadge(g, this.font, "Haste I", hx + 64, hy + 56, ControlTheme.withAlpha(ControlTheme.ACCENT_AMBER, 0.22f), ControlTheme.ACCENT_AMBER);
                        UiRenderer.drawTogglePill(g, this.font, hx + hw - 48, hy + 56, 40, 14, true, accent);
                    }
                    if (acfg.showChatOverlay && hh >= 112) {
                        g.fill(hx + 6, hy + hh - 20, hx + hw - 6, hy + hh - 5, ControlTheme.withAlpha(0xFF000000, 0.55f));
                        g.text(this.font, Component.literal("[ControlCraft] Theme applied"), hx + 10, hy + hh - 16, ControlTheme.TEXT_SECONDARY, false);
                    }
                    g.text(this.font, Component.literal("Env: Game HUD  •  " + ControlTheme.getAccentHex(acfg.accentPreset)),
                            rColX + 10, pTop + pH - 104, ControlTheme.TEXT_MUTED, false);
                }
            }
            default -> {}
        }
        return filtered;
    }

    private List<KeyMapping> getFilteredKeyMappings() {
        return cachedFilteredKeys;
    }

    private List<KeyMapping> computeFilteredKeyMappings() {
        KeybindManager kmMgr = ControlCraftClient.getKeybindManager();
        Map<String, List<KeyMapping>> conflicts = kmMgr.detectConflicts();
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        String q = sectionSearchBox != null ? sectionSearchBox.getValue().toLowerCase(Locale.ROOT).trim() : "";

        List<KeyMapping> res = new ArrayList<>();
        for (KeyMapping km : kmMgr.getAllKeyMappings()) {
            String keyId = km.saveString();
            boolean isConf = conflicts.containsKey(keyId);
            boolean isSeq = cfg.keySequences.containsKey(keyId);
            if (keyFilter == KeyFilter.CONFLICTING && !isConf) continue;
            if (keyFilter == KeyFilter.SEQUENCED && !isSeq) continue;
            if (keyFilter == KeyFilter.UNASSIGNED && !km.isUnbound()) continue;
            if (!q.isEmpty()) {
                String name = Component.translatable(km.getName()).getString().toLowerCase(Locale.ROOT);
                String key = km.getTranslatedKeyMessage().getString().toLowerCase(Locale.ROOT);
                if (!name.contains(q) && !key.contains(q)) continue;
            }
            res.add(km);
        }
        return res;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int accent = ControlTheme.getAccent();
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();

        g.fill(0, 0, this.width, this.height, ControlTheme.bgMain());
        renderBackgroundEffect(g, cfg.appearance, accent);

        // Top bar & Sidebar
        g.fill(0, 0, this.width, topBarH, ControlTheme.bgTopbar());
        g.fill(0, topBarH - 1, this.width, topBarH, ControlTheme.borderSubtle());
        ResourceAssets.drawIcon(g, ResourceAssets.LOGO, 38, 9);
        g.text(this.font, Component.literal("CONTROLCRAFT"), 58, 13, accent, false);

        g.fill(0, topBarH, sidebarW, this.height, ControlTheme.bgSidebar());
        g.fill(sidebarW - 1, topBarH, sidebarW, this.height, ControlTheme.borderSubtle());

        // Sleek Borderless Sidebar Navigation
        Section[] sections = Section.values();
        for (int i = 0; i < Math.min(sections.length, sidebarRegions.size()); i++) {
            Section sec = sections[i];
            ClickRegion r = sidebarRegions.get(i);
            boolean isSel = (sec == activeSection);
            boolean isHov = UiRenderer.isInside(mouseX, mouseY, r.x(), r.y(), r.w(), r.h());
            boolean isAct = (sec == Section.ENHANCEMENTS && EnhancementRegistry.countEnabled() > 0)
                    || (sec == Section.HUD && cfg.hud.enabled && !cfg.hud.globalWidgetsHidden);
            UiRenderer.drawSidebarNavItem(g, this.font, r.x(), r.y(), r.w(), r.h(),
                    r.label(), isHov, isSel, accent, lastEffectiveCollapsed);
            int iconX = lastEffectiveCollapsed ? r.x() + (r.w() - 16) / 2 : r.x() + 7;
            IconPackManager.drawCategoryIcon(g, sec.iconKey, iconX, r.y() + (r.h() - 16) / 2, isHov, isSel, isAct, false, accent);
        }

        // Draw custom modern buttons (top bar + dashboard quick actions)
        for (ClickRegion b : modernButtons) {
            boolean hov = UiRenderer.isInside(mouseX, mouseY, b.x(), b.y(), b.w(), b.h());
            UiRenderer.drawModernButton(g, this.font, b.x(), b.y(), b.w(), b.h(), b.label(), hov, b.primary(), accent);
        }

        // Section Header (only reserve right space on Appearance tab where header buttons sit)
        int rightReserve = (activeSection == Section.APPEARANCE) ? 250 : 0;
        UiRenderer.drawSectionHeader(g, this.font, activeSection.iconItem, activeSection.title, activeSection.description,
                contentX, contentY, contentW, accent, rightReserve);

        // Global Search Everywhere Overlay
        String gq = globalSearchBox != null ? globalSearchBox.getValue().trim() : "";
        if (!gq.isEmpty()) {
            renderGlobalSearchResults(g, gq, accent);
            super.extractRenderState(g, mouseX, mouseY, partialTick);
            return;
        }

        renderActiveSectionBody(g, accent);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void renderBackgroundEffect(GuiGraphicsExtractor g, ModConfig.AppearanceConfig acfg, int accent) {
        if ("GRID_TECH".equals(acfg.backgroundStyle)) {
            int lineCol = ControlTheme.withAlpha(accent, 0.08f);
            for (int x = 0; x < this.width; x += 28) g.fill(x, 0, x + 1, this.height, lineCol);
            for (int y = 0; y < this.height; y += 28) g.fill(0, y, this.width, y + 1, lineCol);
        } else if ("NEBULA_DARK".equals(acfg.backgroundStyle)) {
            g.fillGradient(0, 0, this.width, this.height, ControlTheme.withAlpha(ControlTheme.ACCENT_PURPLE, 0.14f), 0x00000000);
        } else if ("MINIMAL_MESH".equals(acfg.backgroundStyle)) {
            int dotCol = ControlTheme.withAlpha(0xFFFFFFFF, 0.05f);
            for (int x = 16; x < this.width; x += 24) {
                for (int y = 16; y < this.height; y += 24) g.fill(x, y, x + 2, y + 2, dotCol);
            }
        }
        if ("SCANLINE".equals(acfg.animatedThemeEffect) && ControlTheme.animationsEnabled()) {
            int scanY = (int) ((System.currentTimeMillis() / 18L) % Math.max(1, this.height));
            g.fill(0, scanY, this.width, scanY + 2, ControlTheme.withAlpha(accent, 0.12f));
        }
    }

    private void renderGlobalSearchResults(GuiGraphicsExtractor g, String query, int accent) {
        List<SearchEntry> matches = getGlobalSearchResults(query);
        int top = contentY + 30;
        UiRenderer.drawBeveledPanel(g, contentX, top, contentW, contentH - 36, ControlTheme.bgPanel(), accent);
        g.text(this.font, Component.literal("Search Everywhere Results (" + matches.size() + ") — Click a result to jump"),
                contentX + 10, top + 8, accent, false);

        int ry = top + 24;
        for (int i = 0; i < Math.min(10, matches.size()); i++) {
            SearchEntry e = matches.get(i);
            UiRenderer.drawCard(g, contentX + 8, ry, contentW - 16, 24, false, false, accent);
            UiRenderer.drawBadge(g, this.font, e.categoryTag(), contentX + 14, ry + 5, ControlTheme.withAlpha(accent, 0.25f), accent);
            g.text(this.font, Component.literal(e.label()), contentX + 92, ry + 7, ControlTheme.TEXT_PRIMARY, false);
            g.text(this.font, Component.literal(font.plainSubstrByWidth(e.description(), contentW - 310)),
                    contentX + 290, ry + 7, ControlTheme.TEXT_SECONDARY, false);
            ry += 28;
        }
    }

    private void renderActiveSectionBody(GuiGraphicsExtractor g, int accent) {
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        switch (activeSection) {
            case OVERVIEW -> {
                int cardW = (contentW - 18) / 4;
                UiRenderer.drawStatCard(g, this.font, contentX, contentY + 32, cardW, 50,
                        "Active Profile", cfg.activeProfile, "Keybinds: " + cfg.activeKeybindProfile, accent);
                String activeKitName = ControlCraftClient.getKitManager().getKit(cfg.kitSwitching.lastUsedKitId).map(k -> k.name).orElse("None");
                int totalKits = ControlCraftClient.getKitManager().getAllKitsOrdered().size();
                UiRenderer.drawStatCard(g, this.font, contentX + cardW + 6, contentY + 32, cardW, 50,
                        "Active Kit", activeKitName, (totalKits == 1 ? "1 saved kit" : totalKits + " saved kits"), ControlTheme.ACCENT_EMERALD);
                int confs = cachedConflicts.size();
                UiRenderer.drawStatCard(g, this.font, contentX + (cardW + 6) * 2, contentY + 32, cardW, 50,
                        "Key Conflicts", confs + " Shared", confs > 0 ? "Review in Keybinds" : "All clean", confs > 0 ? ControlTheme.WARNING : ControlTheme.SUCCESS);
                int enhOn = EnhancementRegistry.countEnabled();
                UiRenderer.drawStatCard(g, this.font, contentX + (cardW + 6) * 3, contentY + 32, cardW, 50,
                        "Enhancements", enhOn + " Active", (cfg.hud.enabled && !cfg.hud.globalWidgetsHidden ? "HUD ON" : "HUD Hidden"), ControlTheme.ACCENT_VIOLET);

                // Recent Activity panel
                int actTop = contentY + 152;
                UiRenderer.drawBeveledPanel(g, contentX, actTop, contentW, contentH - 156, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                g.text(this.font, Component.literal("Recent Activity"), contentX + 10, actTop + 8, accent, false);
                List<ActivityLog.Entry> allLogs = ControlCraftClient.getConfigManager().getActivityLog().getEntries();
                List<ActivityLog.Entry> logs = allLogs.subList(0, Math.min(6, allLogs.size()));
                int ly = actTop + 24;
                for (var entry : logs) {
                    g.text(this.font, Component.literal("[" + entry.category() + "] " + entry.description()),
                            contentX + 12, ly, ControlTheme.TEXT_SECONDARY, false);
                    ly += 14;
                }
                if (logs.isEmpty()) {
                    g.text(this.font, Component.literal("No recent actions yet. Create a Kit or configure a Sequence!"),
                            contentX + 12, ly, ControlTheme.TEXT_MUTED, false);
                }
            }
            case KIT_MANAGER -> {
                int listTop = contentY + 72;
                int listBottom = contentY + contentH - 28;
                int rowH = 30;
                int visible = Math.max(1, (listBottom - listTop) / rowH);
                boolean splitPreview = !showTemplatesView && contentW >= 460;
                int listW = splitPreview ? (contentW - 196) : contentW;
                List<Kit> items = showTemplatesView ? ControlCraftClient.getKitManager().getAllTemplatesOrdered() : getFilteredKits();
                if (items.isEmpty()) {
                    UiRenderer.drawEmptyState(g, this.font, Items.CHEST, "No Kits Found", "Click '+ New Kit' or 'Starter' to begin.",
                            contentX + listW / 2, (listTop + listBottom) / 2, accent);
                } else {
                    for (int i = 0; i < visible && (i + scrollOffset) < items.size(); i++) {
                        Kit k = items.get(i + scrollOffset);
                        int ry = listTop + i * rowH;
                        boolean isSel = splitPreview && k.id.equals(selectedPreviewKitId);
                        int catColor = ControlCraftClient.getKitManager().getCategoryColor(k.category, k.categoryColor != 0 ? k.categoryColor : accent);
                        UiRenderer.drawCard(g, contentX, ry, listW - 8, rowH - 2, false, isSel, catColor);
                        ItemStack icon = resolveCachedItemIcon(k.iconItemId);
                        g.item(icon, contentX + 8, ry + 6);
                        int maxNameW = Math.max(60, listW - (splitPreview ? 160 : 270));
                        g.text(this.font, Component.literal(font.plainSubstrByWidth(k.name, maxNameW)), contentX + 30, ry + 5, ControlTheme.TEXT_PRIMARY, false);
                        String meta = k.category + " • " + k.getTotalItemEntries() + " items";
                        g.text(this.font, Component.literal(font.plainSubstrByWidth(meta, maxNameW)),
                                contentX + 30, ry + 16, catColor, false);
                    }
                    UiRenderer.drawScrollbar(g, contentX + listW - 5, listTop, listBottom - listTop, scrollOffset, visible, items.size(), accent);
                }
                if (splitPreview) {
                    int px = contentX + contentW - 186;
                    int pw = 186;
                    int ph = listBottom - listTop;
                    UiRenderer.drawBeveledPanel(g, px, listTop, pw, ph, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                    g.text(this.font, Component.literal("Loadout Preview"), px + 8, listTop + 8, accent, false);
                    if (selectedPreviewKitId != null) {
                        ControlCraftClient.getKitManager().getKit(selectedPreviewKitId).ifPresent(sel -> {
                            int catColor = ControlCraftClient.getKitManager().getCategoryColor(sel.category, sel.categoryColor != 0 ? sel.categoryColor : accent);
                            g.item(resolveCachedItemIcon(sel.iconItemId), px + 8, listTop + 24);
                            g.text(this.font, Component.literal(font.plainSubstrByWidth(sel.name, pw - 38)), px + 28, listTop + 24, ControlTheme.TEXT_PRIMARY, false);
                            g.text(this.font, Component.literal(sel.category + " • " + sel.getTotalItemEntries() + " items"), px + 28, listTop + 35, catColor, false);
                            if (sel.notes != null && !sel.notes.isBlank()) {
                                g.text(this.font, Component.literal(font.plainSubstrByWidth(sel.notes, pw - 16)), px + 8, listTop + 50, ControlTheme.TEXT_MUTED, false);
                            }
                            // 5x2 mini loadout grid
                            int gx = px + 8;
                            int gy = listTop + 66;
                            int slotSz = 20;
                            int shown = 0;
                            for (KitItemEntry entry : sel.hotbar) {
                                if (shown >= 10) break;
                                int sx = gx + (shown % 5) * (slotSz + 4);
                                int sy = gy + (shown / 5) * (slotSz + 4);
                                UiRenderer.drawVanillaSlot(g, sx, sy, slotSz, false, false, accent);
                                g.item(resolveCachedItemIcon(entry.itemId), sx + 2, sy + 2);
                                shown++;
                            }
                            while (shown < 10) {
                                int sx = gx + (shown % 5) * (slotSz + 4);
                                int sy = gy + (shown / 5) * (slotSz + 4);
                                UiRenderer.drawVanillaSlot(g, sx, sy, slotSz, false, false, accent);
                                shown++;
                            }
                        });
                    } else {
                        g.text(this.font, Component.literal("Select a kit to preview"), px + 8, listTop + 28, ControlTheme.TEXT_MUTED, false);
                    }
                }
            }
            case KEYBINDS -> {
                if (keySubTab == KeySubTab.MAP) {
                    int listTop = contentY + 74;
                    int rowH = 26;
                    int visible = Math.max(1, (contentY + contentH - listTop) / rowH);
                    List<KeyMapping> list = getFilteredKeyMappings();
                    Map<String, List<KeyMapping>> conflicts = cachedConflicts;
                    for (int i = 0; i < visible && (i + scrollOffset) < list.size(); i++) {
                        KeyMapping km = list.get(i + scrollOffset);
                        int ry = listTop + i * rowH;
                        boolean isConf = conflicts.containsKey(km.saveString());
                        UiRenderer.drawCard(g, contentX, ry, contentW - 8, rowH - 2, false, isConf, isConf ? ControlTheme.WARNING : accent);
                        String act = Component.translatable(km.getName()).getString();
                        String keyName = km.getTranslatedKeyMessage().getString();
                        g.text(this.font, Component.literal(font.plainSubstrByWidth(act, contentW - 220)), contentX + 8, ry + 7, ControlTheme.TEXT_PRIMARY, false);
                        g.text(this.font, Component.literal("[" + keyName + "]"), contentX + contentW - 190, ry + 7, isConf ? ControlTheme.WARNING : accent, false);
                    }
                    UiRenderer.drawScrollbar(g, contentX + contentW - 5, listTop, contentY + contentH - listTop, scrollOffset, visible, list.size(), accent);
                }
            }
            case PROFILES -> {
                List<String> profiles = ControlCraftClient.getConfigManager().listProfiles();
                int py = contentY + 112;
                for (int i = 0; i < Math.min(4, profiles.size()); i++) {
                    String prof = profiles.get(i);
                    int ry = py + i * 24;
                    boolean active = prof.equals(cfg.activeProfile);
                    UiRenderer.drawCard(g, contentX, ry, contentW - 106, 20, false, active, accent);
                    g.text(this.font, Component.literal(prof + (active ? " (ACTIVE)" : "")), contentX + 8, ry + 6, ControlTheme.TEXT_PRIMARY, false);
                }
            }
            case TOOLS -> {
                int boxY = contentY + 54;
                UiRenderer.drawBeveledPanel(g, contentX, boxY, contentW, contentH - 58, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                if (toolSubTab == ToolSubTab.CHANGELOG) {
                    String[] lines = {
                            "ControlCraft v6.0 — Item Hotkeys, Full Color Studio & 1024px Assets",
                            "• Vanilla Pause Menu preserved + clickable top-right ControlCraft Logo",
                            "• Clean 8-Tab Navigation (Enchantments & AI tabs removed)",
                            "• Dual-Mode Key Sequences (Manual + Automatic non-blocking tick scheduler, loops, conditions)",
                            "• Custom HUD Editor, Active Kit HUD, Sequence Progress HUD & Quick Kit Wheel",
                            "• 2-Column Enhancements Grid (20 Fair-Play Categories, All OFF by default)",
                            "• Kit Clone, Visual Comparison Diff, Randomizer, Notes & Category Colors"
                    };
                    for (int i = 0; i < lines.length; i++) {
                        g.text(this.font, Component.literal(lines[i]), contentX + 10, boxY + 10 + i * 15, i == 0 ? accent : ControlTheme.TEXT_PRIMARY, false);
                    }
                } else if (toolSubTab == ToolSubTab.DEPENDENCIES) {
                    int totalKits = ControlCraftClient.getKitManager().getAllKitsOrdered().size();
                    int totalSeqs = cfg.keySequences.size();
                    int totalProfs = cfg.enchantments.customProfiles.size();
                    int totalRules = cfg.smart.autoSwitchRules.size();
                    String[] deps = {
                            "Configuration Dependency Graph:",
                            "• Active Profile '" + cfg.activeProfile + "' -> Controls " + totalSeqs + " Key Sequences & Theme '" + cfg.appearance.themePreset.getDisplayName() + "'",
                            "• Kit Switching Mode '" + cfg.kitSwitching.mode.getDisplayName() + "' -> References " + totalKits + " saved Kits",
                            "• Enchantment Profiles (" + totalProfs + ") -> Reusable across all Kit items",
                            "• Smart Auto-Switch (" + (cfg.smart.autoProfileSwitchingEnabled ? "ON" : "OFF") + ") -> Evaluates " + totalRules + " priority rules"
                    };
                    for (int i = 0; i < deps.length; i++) {
                        g.text(this.font, Component.literal(deps[i]), contentX + 10, boxY + 10 + i * 16, i == 0 ? accent : ControlTheme.TEXT_SECONDARY, false);
                    }
                } else if (toolSubTab == ToolSubTab.DIAGNOSTICS) {
                    int ty = boxY + 38;
                    if (lastTestReport == null) {
                        g.text(this.font, Component.literal("Click 'Run Self-Tests' above to verify Profile Studio, Icon Packs, Kits, Enhancements, Keybinds & Config."),
                                contentX + 10, ty, ControlTheme.TEXT_SECONDARY, false);
                    } else {
                        String summary = "Self-Test Results: " + lastTestReport.passed() + " passed, " + lastTestReport.failed() + " failed";
                        g.text(this.font, Component.literal(summary), contentX + 10, ty,
                                lastTestReport.allPassed() ? ControlTheme.SUCCESS : ControlTheme.ERROR, false);
                        ty += 18;
                        for (String line : lastTestReport.details()) {
                            int col = line.startsWith("[PASS]") ? ControlTheme.TEXT_PRIMARY : ControlTheme.ERROR;
                            g.text(this.font, Component.literal(line), contentX + 12, ty, col, false);
                            ty += 14;
                        }
                    }
                }
            }
            case ENHANCEMENTS -> {
                int boxY = contentY + 62;
                UiRenderer.drawBeveledPanel(g, contentX, boxY, contentW, contentH - 66, ControlTheme.bgPanel(), accent);
                int totalEnh = EnhancementRegistry.getAll().size();
                int enabledEnh = EnhancementRegistry.countEnabled();
                int excludedGroups = EnhancementRegistry.EXCLUDED_FEATURES.size();
                String[] lines = {
                        "ControlCraft Enhancements — Fair-Play Modular Improvements",
                        "• 20 organized accordion categories — ALL collapsed by default when opened.",
                        "• " + totalEnh + " legitimate fair-play enhancements currently available (" + enabledEnh + " enabled).",
                        "• Every enhancement starts OFF by default and saves independently.",
                        "• Fair-Play Enforced: " + excludedGroups + " cheat/automation groups intentionally excluded (view in Fair-Play Audit).",
                        "• Active Keybind Profile: " + cfg.activeKeybindProfile + " | Extra Multi-Keys: " + ControlCraftClient.getMultiKeyBindingManager().countTotalExtraBindings(),
                        "• Press [HOME] anytime to globally hide/restore all ControlCraft widgets."
                };
                for (int i = 0; i < lines.length; i++) {
                    String fitted = this.font.plainSubstrByWidth(lines[i], Math.max(80, contentW - 24));
                    g.text(this.font, Component.literal(fitted), contentX + 12, boxY + 12 + i * 16, i == 0 ? accent : ControlTheme.TEXT_SECONDARY, false);
                }
            }
            case APPEARANCE -> {
                ModConfig.AppearanceConfig acfg = cfg.appearance;
                int leftW = contentW >= 460 ? (int) (contentW * 0.56) : contentW;
                int y = contentY + 42;

                // Section 1: Theme Presets
                g.text(this.font, Component.literal("Theme Presets"), contentX, y - 12, ControlTheme.TEXT_PRIMARY, false);
                int tCardW = (leftW - 8) / 2;
                int tCardH = 30;
                int[] themeDotColors = {0xFF00E5FF, 0xFF8B5CF6, 0xFF94A3B8, 0xFFF97316};
                for (int i = 0; i < ControlTheme.STUDIO_THEMES.length; i++) {
                    ModConfig.ThemePreset preset = ControlTheme.STUDIO_THEMES[i];
                    int cx = contentX + (i % 2) * (tCardW + 8);
                    int cy = y + (i / 2) * (tCardH + 6);
                    boolean active = acfg.themePreset == preset;
                    UiRenderer.drawCard(g, cx, cy, tCardW, tCardH, false, active, accent);
                    g.fill(cx + 6, cy + 7, cx + 18, cy + 19, themeDotColors[i]);
                    g.fill(cx + 9, cy + 10, cx + 15, cy + 16, ControlTheme.withAlpha(0xFFFFFFFF, 0.25f));
                }

                // Section 2: Accent Colors
                int swY = y + 92;
                g.text(this.font, Component.literal("Accent Colors"), contentX, swY - 12, ControlTheme.TEXT_PRIMARY, false);
                int swW = Math.max(36, (leftW - 25) / 6);
                for (int i = 0; i < ControlTheme.ACCENT_NAMES.length; i++) {
                    String name = ControlTheme.ACCENT_NAMES[i];
                    int swCol = ControlTheme.getAccent(name);
                    int sx = contentX + i * (swW + 5);
                    boolean active = name.equalsIgnoreCase(acfg.accentPreset)
                            || ("VIOLET".equals(name) && "PURPLE".equalsIgnoreCase(acfg.accentPreset));
                    int dotSz = 16;
                    int dx = sx + (swW - dotSz) / 2;
                    if (active) {
                        g.fill(dx - 2, swY - 2, dx + dotSz + 2, swY + dotSz + 2, 0xFFFFFFFF);
                    }
                    g.fill(dx, swY, dx + dotSz, swY + dotSz, swCol);
                    g.centeredText(this.font, Component.literal(ControlTheme.getAccentHex(name)), sx + swW / 2, swY + 39, ControlTheme.TEXT_MUTED);
                }

                // Section 3: Icon Pack Preview (Classic, Cyber Neon, Molten Forge)
                int ipY = swY + 62;
                g.text(this.font, Component.literal("Icon Pack Preview"), contentX, ipY - 12, ControlTheme.TEXT_PRIMARY, false);
                IconPackManager.IconPack[] packs = IconPackManager.IconPack.values();
                int ipW = Math.max(66, (leftW - 12) / 3);
                String[] previewCats = {"dashboard", "kits", "keybinds", "enhancements"};
                for (int i = 0; i < packs.length; i++) {
                    IconPackManager.IconPack p = packs[i];
                    int px = contentX + i * (ipW + 6);
                    boolean active = IconPackManager.getActivePack() == p;
                    UiRenderer.drawCard(g, px, ipY, ipW, 56, false, active, accent);
                    int startIx = px + Math.max(4, (ipW - (previewCats.length * 18)) / 2);
                    for (int k = 0; k < previewCats.length; k++) {
                        IconPackManager.drawCategoryIcon(g, previewCats[k], startIx + k * 18, ipY + 10, p, false, active, false, false, accent);
                    }
                }

                // Right Column: Live Profile Preview Card
                if (contentW >= 460) {
                    int rColX = contentX + leftW + 12;
                    int rColW = contentW - leftW - 12;
                    int pTop = contentY + 30;
                    int pH = contentH - 34;
                    UiRenderer.drawBeveledPanel(g, rColX, pTop, rColW, pH, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                    g.text(this.font, Component.literal("Live Profile Preview"), rColX + 10, pTop + 8, ControlTheme.TEXT_PRIMARY, false);
                    UiRenderer.drawBadge(g, this.font, "Studio Sandbox", rColX + rColW - 86, pTop + 6,
                            ControlTheme.withAlpha(accent, 0.16f), accent);

                    // Miniature HUD preview box
                    int hx = rColX + 10;
                    int hy = pTop + 26;
                    int hw = rColW - 20;
                    int hh = Math.max(76, pH - 84);
                    UiRenderer.drawBeveledPanel(g, hx, hy, hw, hh, ControlTheme.bgMain(), accent);

                    // Hearts & armor bar mockup
                    for (int i = 0; i < 8; i++) {
                        g.fill(hx + 8 + i * 7, hy + 8, hx + 13 + i * 7, hy + 13, 0xFF94A3B8);
                        g.fill(hx + 8 + i * 7, hy + 15, hx + 13 + i * 7, hy + 20, 0xFFEF4444);
                    }
                    // XYZ / FPS / Ping
                    g.text(this.font, Component.literal("XYZ: -142, 64, 256"), hx + 8, hy + 28, ControlTheme.TEXT_PRIMARY, false);
                    g.text(this.font, Component.literal("320 FPS  •  24 ms"), hx + 8, hy + 40, accent, false);

                    // Mini Keystrokes box on right inside preview
                    if (hw >= 180) {
                        int kx = hx + hw - 58;
                        int ky = hy + 8;
                        UiRenderer.drawPanel(g, kx + 16, ky, 15, 14, ControlTheme.bgCard(), ControlTheme.borderSubtle());
                        g.text(this.font, Component.literal("W"), kx + 21, ky + 3, ControlTheme.TEXT_PRIMARY, false);
                        UiRenderer.drawPanel(g, kx, ky + 16, 15, 14, ControlTheme.bgCard(), ControlTheme.borderSubtle());
                        g.text(this.font, Component.literal("A"), kx + 5, ky + 19, ControlTheme.TEXT_PRIMARY, false);
                        UiRenderer.drawPanel(g, kx + 16, ky + 16, 15, 14, ControlTheme.bgCard(), ControlTheme.borderSubtle());
                        g.text(this.font, Component.literal("S"), kx + 21, ky + 19, ControlTheme.TEXT_PRIMARY, false);
                        UiRenderer.drawPanel(g, kx + 32, ky + 16, 15, 14, ControlTheme.bgCard(), ControlTheme.borderSubtle());
                        g.text(this.font, Component.literal("D"), kx + 37, ky + 19, ControlTheme.TEXT_PRIMARY, false);
                    }

                    // Mini toggle pills & effect badges
                    if (hh >= 96) {
                        UiRenderer.drawBadge(g, this.font, "Speed II", hx + 8, hy + 56, ControlTheme.withAlpha(accent, 0.22f), accent);
                        UiRenderer.drawBadge(g, this.font, "Haste I", hx + 64, hy + 56, ControlTheme.withAlpha(ControlTheme.ACCENT_AMBER, 0.22f), ControlTheme.ACCENT_AMBER);
                        UiRenderer.drawTogglePill(g, this.font, hx + hw - 48, hy + 56, 40, 14, true, accent);
                    }
                    if (acfg.showChatOverlay && hh >= 112) {
                        g.fill(hx + 6, hy + hh - 20, hx + hw - 6, hy + hh - 5, ControlTheme.withAlpha(0xFF000000, 0.5f));
                        g.text(this.font, Component.literal("[ControlCraft] Theme applied"), hx + 10, hy + hh - 16, ControlTheme.TEXT_SECONDARY, false);
                    }
                    g.text(this.font, Component.literal("Env: Game HUD  •  Scale: " + acfg.previewScale + "%"),
                            rColX + 10, pTop + pH - 104, ControlTheme.TEXT_MUTED, false);
                }
            }
            default -> {}
        }
    }

    private void drawStatCard(GuiGraphicsExtractor g, int x, int y, int w, String label, String value, int accent) {
        UiRenderer.drawCard(g, x, y, w, 46, false, true, accent);
        g.text(this.font, Component.literal(label), x + 8, y + 7, ControlTheme.TEXT_SECONDARY, false);
        g.text(this.font, Component.literal(font.plainSubstrByWidth(value, w - 16)), x + 8, y + 22, ControlTheme.TEXT_PRIMARY, false);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        for (ClickRegion r : sidebarRegions) {
            if (UiRenderer.isInside(event.x(), event.y(), r.x(), r.y(), r.w(), r.h())) {
                r.action().run();
                return true;
            }
        }
        for (ClickRegion b : modernButtons) {
            if (UiRenderer.isInside(event.x(), event.y(), b.x(), b.y(), b.w(), b.h())) {
                b.action().run();
                return true;
            }
        }
        if (super.mouseClicked(event, isDoubleClick)) return true;
        String gq = globalSearchBox != null ? globalSearchBox.getValue().trim() : "";
        if (!gq.isEmpty()) {
            List<SearchEntry> matches = getGlobalSearchResults(gq);
            int top = contentY + 30 + 24;
            for (int i = 0; i < Math.min(10, matches.size()); i++) {
                int ry = top + i * 28;
                if (UiRenderer.isInside(event.x(), event.y(), contentX + 8, ry, contentW - 16, 24)) {
                    switchSection(matches.get(i).section());
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollOffset = Math.max(0, scrollOffset - (int) Math.signum(scrollY));
        this.init();
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
