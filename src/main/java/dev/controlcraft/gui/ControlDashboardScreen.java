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
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        boolean autoNarrow = this.width < 560;
        boolean effectiveCollapsed = sidebarCollapsed || autoNarrow;
        sidebarW = effectiveCollapsed ? 42 : Math.max(115, Math.min(200, cfg.appearance.sidebarWidth));
        contentX = sidebarW + 10;
        contentY = topBarH + 8;
        contentW = this.width - contentX - 10;
        contentH = this.height - contentY - 10;

        // Top Bar
        this.addRenderableWidget(Button.builder(Component.literal(effectiveCollapsed ? ">>" : "<<"), btn -> {
            sidebarCollapsed = !sidebarCollapsed;
            this.init();
        }).bounds(6, 7, 26, 20).build());

        String prevGlobal = globalSearchBox != null ? globalSearchBox.getValue() : "";
        int searchW = Math.min(200, Math.max(100, this.width / 5));
        globalSearchBox = new EditBox(this.font, this.width - searchW - 66, 8, searchW, 18, Component.literal("Search Everywhere"));
        globalSearchBox.setMaxLength(48);
        globalSearchBox.setHint(Component.literal("Search everywhere..."));
        globalSearchBox.setValue(prevGlobal);
        this.addRenderableWidget(globalSearchBox);

        this.addRenderableWidget(Button.builder(Component.literal("Close"), btn -> onClose())
                .bounds(this.width - 58, 7, 50, 20).build());

        // Sidebar Navigation
        int sy = topBarH + 8;
        int btnH = Math.min(24, Math.max(18, (this.height - topBarH - 24) / Section.values().length - 2));
        for (Section sec : Section.values()) {
            String label = effectiveCollapsed ? "" : sec.title;
            int bx = effectiveCollapsed ? 6 : 28;
            int bw = effectiveCollapsed ? sidebarW - 12 : sidebarW - 34;
            this.addRenderableWidget(Button.builder(Component.literal(label), btn -> switchSection(sec))
                    .bounds(bx, sy, bw, btnH).build());
            sy += btnH + 2;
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
            case ENCHANTMENTS -> initEnchantmentWidgets();
            case KEYBINDS -> initKeybindWidgets();
            case HUD -> initHudWidgets();
            case SMART -> initSmartWidgets();
            case ENHANCEMENTS -> initEnhancementsWidgets();
            case PROFILES -> initProfileWidgets();
            case APPEARANCE -> initAppearanceWidgets();
            case TOOLS -> initToolsWidgets();
        }
    }

    private void initOverviewWidgets() {
        int y = contentY + 92;
        int bw = Math.min(110, (contentW - 24) / 5);
        this.addRenderableWidget(Button.builder(Component.literal("+ New Kit"), btn -> {
            Kit k = ControlCraftClient.getKitManager().createKit("New Kit");
            Minecraft.getInstance().gui.setScreen(new KitEditorScreen(this, k));
        }).bounds(contentX, y, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Kit Wheel"), btn ->
                Minecraft.getInstance().gui.setScreen(new KitWheelScreen(this))
        ).bounds(contentX + bw + 6, y, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Enchant Editor"), btn ->
                openStandaloneEnchantmentEditor()
        ).bounds(contentX + (bw + 6) * 2, y, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("HUD Editor"), btn ->
                Minecraft.getInstance().gui.setScreen(new HudEditorScreen(this))
        ).bounds(contentX + (bw + 6) * 3, y, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Enhancements"), btn ->
                Minecraft.getInstance().gui.setScreen(new EnhancementsScreen(this))
        ).bounds(contentX + (bw + 6) * 4, y, bw, 20).build());

        int y2 = y + 26;
        this.addRenderableWidget(Button.builder(Component.literal("Random Kit"), btn ->
                ControlCraftClient.getKitManager().pickRandomKit().ifPresent(k ->
                        ControlCraftClient.getKitSwitchingManager().applyKit(k))
        ).bounds(contentX, y2, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Compare Kits"), btn ->
                Minecraft.getInstance().gui.setScreen(new KitComparisonScreen(this))
        ).bounds(contentX + bw + 6, y2, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Profile Studio"), btn ->
                Minecraft.getInstance().gui.setScreen(new ProfileStudioScreen(this))
        ).bounds(contentX + (bw + 6) * 2, y2, bw, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("MC Keybinds"), btn ->
                Minecraft.getInstance().gui.setScreen(new KeyBindsScreen(this, Minecraft.getInstance().options))
        ).bounds(contentX + (bw + 6) * 3, y2, bw, 20).build());

        boolean hidden = ControlCraftClient.getConfigManager().getConfig().hud.globalWidgetsHidden;
        this.addRenderableWidget(Button.builder(Component.literal(hidden ? "Show Widgets" : "Hide Widgets"), btn -> {
            var h = ControlCraftClient.getConfigManager().getConfig().hud;
            h.globalWidgetsHidden = !h.globalWidgetsHidden;
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX + (bw + 6) * 4, y2, bw, 20).build());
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
            scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, kits.size() - visible)));
            for (int i = 0; i < visible && (i + scrollOffset) < kits.size(); i++) {
                Kit k = kits.get(i + scrollOffset);
                int ry = listTop + i * rowH;
                int rx = contentX + contentW - 224;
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

            this.addRenderableWidget(Button.builder(Component.literal("Keybind Profiles & Multi-Keys"), btn ->
                    Minecraft.getInstance().gui.setScreen(new KeybindProfilesScreen(this))
            ).bounds(contentX, py + 56, 220, 20).build());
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

    private void initAppearanceWidgets() {
        ModConfig.AppearanceConfig acfg = ControlCraftClient.getConfigManager().getConfig().appearance;
        int y = contentY + 28;
        int colW = Math.min(240, (contentW - 12) / 2);

        this.addRenderableWidget(Button.builder(Component.literal("Theme: " + acfg.themePreset.getDisplayName()), btn -> {
            ModConfig.ThemePreset[] vals = ModConfig.ThemePreset.values();
            acfg.themePreset = vals[(acfg.themePreset.ordinal() + 1) % vals.length];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX, y, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Accent: " + acfg.accentPreset), btn -> {
            String[] acc = {"CYAN", "PURPLE", "EMERALD", "AMBER"};
            int idx = 0;
            for (int i = 0; i < acc.length; i++) if (acc[i].equalsIgnoreCase(acfg.accentPreset)) { idx = (i + 1) % acc.length; break; }
            acfg.accentPreset = acc[idx];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX + colW + 10, y, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Background: " + acfg.backgroundStyle), btn -> {
            String[] bgs = {"NONE", "GRID_TECH", "NEBULA_DARK", "MINIMAL_MESH"};
            int idx = 0;
            for (int i = 0; i < bgs.length; i++) if (bgs[i].equals(acfg.backgroundStyle)) { idx = (i + 1) % bgs.length; break; }
            acfg.backgroundStyle = bgs[idx];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX, y + 26, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Animated FX: " + acfg.animatedThemeEffect), btn -> {
            String[] fx = {"NONE", "PULSE", "SHIMMER", "SCANLINE"};
            int idx = 0;
            for (int i = 0; i < fx.length; i++) if (fx[i].equals(acfg.animatedThemeEffect)) { idx = (i + 1) % fx.length; break; }
            acfg.animatedThemeEffect = fx[idx];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX + colW + 10, y + 26, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Sidebar Width: " + acfg.sidebarWidth + "px"), btn -> {
            int[] w = {128, 148, 172};
            int idx = 0;
            for (int i = 0; i < w.length; i++) if (w[i] == acfg.sidebarWidth) { idx = (i + 1) % w.length; break; }
            acfg.sidebarWidth = w[idx];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX, y + 52, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Density: " + acfg.density.getDisplayName()), btn -> {
            ModConfig.DensityMode[] d = ModConfig.DensityMode.values();
            acfg.density = d[(acfg.density.ordinal() + 1) % d.length];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(contentX + colW + 10, y + 52, colW, 20).build());

        // Theme Sharing
        this.addRenderableWidget(Button.builder(Component.literal("Share Theme (Copy)"), btn -> {
            Minecraft.getInstance().keyboardHandler.setClipboard(ControlCraftClient.getConfigManager().exportThemeJson());
            ControlCraftClient.getNotificationManager().showSuccess("THEME COPIED", "Theme JSON copied to clipboard.");
        }).bounds(contentX, y + 82, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Import Theme (Clipboard)"), btn -> {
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
        }).bounds(contentX + colW + 10, y + 82, colW, 20).build());

        IconPackManager.IconPack activePack = IconPackManager.getActivePack();
        this.addRenderableWidget(Button.builder(Component.literal("Icon Pack: " + activePack.displayName), btn -> {
            IconPackManager.IconPack[] packs = IconPackManager.IconPack.values();
            IconPackManager.IconPack next = packs[(activePack.ordinal() + 1) % packs.length];
            ControlCraftClient.getConfigManager().getConfig().profileStudio.iconPack = next.folder;
            ControlCraftClient.getConfigManager().save();
            ControlCraftClient.getNotificationManager().showSuccess("ICON PACK", "Switched to " + next.displayName);
            this.init();
        }).bounds(contentX, y + 108, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Restore Default Icons"), btn -> {
            ControlCraftClient.getConfigManager().getConfig().profileStudio.iconPack = "default";
            ControlCraftClient.getConfigManager().save();
            ControlCraftClient.getNotificationManager().showInfo("Restored ControlCraft Classic icons.");
            this.init();
        }).bounds(contentX + colW + 10, y + 108, colW, 20).build());
    }

    private void initEnhancementsWidgets() {
        int y = contentY + 30;
        this.addRenderableWidget(Button.builder(Component.literal("Open Enhancements (20 Categories)"), btn ->
                Minecraft.getInstance().gui.setScreen(new EnhancementsScreen(this))
        ).bounds(contentX, y, 230, 22).build());

        this.addRenderableWidget(Button.builder(Component.literal("Keybind Profiles & Multi-Keys"), btn ->
                Minecraft.getInstance().gui.setScreen(new KeybindProfilesScreen(this))
        ).bounds(contentX + 238, y, 210, 22).build());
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

        // Sidebar Icons
        int sy = topBarH + 8;
        int btnH = Math.min(24, Math.max(18, (this.height - topBarH - 24) / Section.values().length - 2));
        for (Section sec : Section.values()) {
            boolean isSel = (sec == activeSection);
            boolean isHov = UiRenderer.isInside(mouseX, mouseY, 2, sy, sidebarW - 6, btnH);
            boolean isAct = (sec == Section.ENHANCEMENTS && EnhancementRegistry.countEnabled() > 0)
                    || (sec == Section.HUD && cfg.hud.enabled && !cfg.hud.globalWidgetsHidden)
                    || (sec == Section.SMART && cfg.smart.smartSuggestionsEnabled);
            if (isSel) {
                g.fill(2, sy, 5, sy + btnH, accent);
            }
            if (!sidebarCollapsed && this.width >= 560) {
                IconPackManager.drawCategoryIcon(g, sec.iconKey, 8, sy + (btnH - 16) / 2, isHov, isSel, isAct, false, accent);
            }
            sy += btnH + 2;
        }

        // Section Header
        UiRenderer.drawSectionHeader(g, this.font, activeSection.iconItem, activeSection.title, activeSection.description,
                contentX, contentY, contentW, accent);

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
                drawStatCard(g, contentX, contentY + 32, cardW, "Active Profile", cfg.activeProfile, accent);
                String activeKitName = ControlCraftClient.getKitManager().getKit(cfg.kitSwitching.lastUsedKitId).map(k -> k.name).orElse("None");
                drawStatCard(g, contentX + cardW + 6, contentY + 32, cardW, "Active Kit", activeKitName, ControlTheme.ACCENT_EMERALD);
                int confs = cachedConflicts.size();
                drawStatCard(g, contentX + (cardW + 6) * 2, contentY + 32, cardW, "Shared Keys", confs + " Conflicts", confs > 0 ? ControlTheme.WARNING : ControlTheme.SUCCESS);
                drawStatCard(g, contentX + (cardW + 6) * 3, contentY + 32, cardW, "HUD & Smart", (cfg.hud.enabled ? "HUD ON" : "HUD OFF"), ControlTheme.ACCENT_PURPLE);

                // Recent Activity panel
                int actTop = contentY + 146;
                UiRenderer.drawBeveledPanel(g, contentX, actTop, contentW, contentH - 150, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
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
                List<Kit> items = showTemplatesView ? ControlCraftClient.getKitManager().getAllTemplatesOrdered() : getFilteredKits();
                if (items.isEmpty()) {
                    UiRenderer.drawEmptyState(g, this.font, Items.CHEST, "No Kits Found", "Click '+ New Kit' or 'Starter' to begin.",
                            contentX + contentW / 2, (listTop + listBottom) / 2, accent);
                } else {
                    for (int i = 0; i < visible && (i + scrollOffset) < items.size(); i++) {
                        Kit k = items.get(i + scrollOffset);
                        int ry = listTop + i * rowH;
                        int catColor = ControlCraftClient.getKitManager().getCategoryColor(k.category, k.categoryColor != 0 ? k.categoryColor : accent);
                        UiRenderer.drawCard(g, contentX, ry, contentW - 8, rowH - 2, false, false, catColor);
                        ItemStack icon = resolveCachedItemIcon(k.iconItemId);
                        g.item(icon, contentX + 8, ry + 6);
                        g.text(this.font, Component.literal(k.name), contentX + 30, ry + 5, ControlTheme.TEXT_PRIMARY, false);
                        String meta = k.category + " • " + k.getTotalItemEntries() + " items" + (k.notes != null && !k.notes.isBlank() ? " • " + k.notes : "");
                        g.text(this.font, Component.literal(font.plainSubstrByWidth(meta, contentW - 270)),
                                contentX + 30, ry + 16, catColor, false);
                    }
                    UiRenderer.drawScrollbar(g, contentX + contentW - 5, listTop, listBottom - listTop, scrollOffset, visible, items.size(), accent);
                }
            }
            case ENCHANTMENTS -> {
                int profY = contentY + 178;
                List<ModConfig.EnchantmentProfile> profs = cfg.enchantments.customProfiles;
                g.text(this.font, Component.literal("Saved Enchantment Profiles (" + profs.size() + ")"), contentX, profY - 14, accent, false);
                for (int i = 0; i < Math.min(4, profs.size()); i++) {
                    ModConfig.EnchantmentProfile p = profs.get(i);
                    int ry = profY + i * 24;
                    if (ry + 22 > contentY + contentH) break;
                    UiRenderer.drawCard(g, contentX, ry, contentW - 104, 20, false, false, accent);
                    g.text(this.font, Component.literal(p.name + " (" + p.enchantments.size() + " enchantments)"),
                            contentX + 8, ry + 6, ControlTheme.TEXT_PRIMARY, false);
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
            case SMART -> {
                int listY = contentY + 144;
                var rules = cfg.smart.autoSwitchRules;
                g.text(this.font, Component.literal("Priority Auto-Switch Rules (" + rules.size() + ")"), contentX, listY - 14, accent, false);
                for (int i = 0; i < Math.min(3, rules.size()); i++) {
                    var r = rules.get(i);
                    int ry = listY + i * 24;
                    UiRenderer.drawCard(g, contentX, ry, contentW - 100, 20, false, r.enabled, accent);
                    g.text(this.font, Component.literal("P" + r.priority + " • " + r.name + " [" + r.condition + " -> " + r.targetId + "]"),
                            contentX + 8, ry + 6, ControlTheme.TEXT_PRIMARY, false);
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
                            "ControlCraft v4.0 — Major Feature & Organization Upgrade",
                            "• Vanilla Pause Menu preserved + clickable top-right ControlCraft Logo",
                            "• Complete Enchantment & Item Editor (live 26.2 registry, Lunge, compatibility, profiles)",
                            "• Dual-Mode Key Sequences (Manual + Automatic non-blocking tick scheduler, loops, conditions)",
                            "• Custom HUD Editor, Active Kit HUD, Sequence Progress HUD & Quick Kit Wheel",
                            "• Smart Suggestions, Kit Reminders, Auto Profile Switching & One-Click Setups",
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
                        g.text(this.font, Component.literal("Click 'Run Self-Tests' above to verify Profile Studio, Icon Packs, Kits, Enchantments, AI & Config."),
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
                    g.text(this.font, Component.literal(lines[i]), contentX + 12, boxY + 12 + i * 16, i == 0 ? accent : ControlTheme.TEXT_SECONDARY, false);
                }
            }
            case APPEARANCE -> {
                int boxY = contentY + 162;
                UiRenderer.drawBeveledPanel(g, contentX, boxY, contentW, Math.max(64, contentH - 166), ControlTheme.bgPanel(), ControlTheme.borderSubtle());
                IconPackManager.IconPack pack = IconPackManager.getActivePack();
                g.text(this.font, Component.literal("Icon Pack Preview (" + pack.displayName + ") — Normal, Hover, Selected & Active States:"),
                        contentX + 10, boxY + 8, accent, false);
                int ix = contentX + 12;
                int iy = boxY + 28;
                for (int i = 0; i < IconPackManager.CATEGORIES.size(); i++) {
                    String cat = IconPackManager.CATEGORIES.get(i);
                    IconPackManager.drawCategoryIcon(g, cat, ix, iy, pack, i == 1, i == 2, i == 3, i == 4, accent);
                    ix += 24;
                    if (ix + 20 > contentX + contentW - 10) {
                        ix = contentX + 12;
                        iy += 24;
                    }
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
