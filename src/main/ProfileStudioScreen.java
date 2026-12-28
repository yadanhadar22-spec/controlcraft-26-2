package dev.controlcraft.gui;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.config.UndoHistory;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.IconPackManager;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.kit.Kit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public class ProfileStudioScreen extends Screen {
    public enum Area {
        IDENTITY("1. Identity"),
        COLORS("2. Colors"),
        BACKGROUNDS("3. Backgrounds"),
        TYPOGRAPHY("4. Typography"),
        LAYOUT("5. Layout"),
        COMPONENTS("6. Components"),
        HUD("7. HUD"),
        KEYBINDS("8. Keybinds"),
        AUTOMATION("9. Automation"),
        KITS("10. Kits"),
        ENCHANTMENTS("11. Enchantments"),
        NOTIFICATIONS("12. Notifications"),
        BEHAVIOR("13. Behavior"),
        ADVANCED("14. Advanced"),
        PREVIEW("15. Live Preview"),
        IMPORT_EXPORT("16. Import & Export");

        public final String title;
        Area(String title) { this.title = title; }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Screen parent;
    private ModConfig.ProfileStudioConfig draft;
    private ModConfig.ThemePreset draftTheme;
    private String draftBgStyle;
    private final UndoHistory<String> undoHistory = new UndoHistory<>(30);
    private Area activeArea = Area.IDENTITY;

    private EditBox nameBox;
    private EditBox descBox;
    private EditBox notesBox;
    private String compareTarget = "Default";

    public ProfileStudioScreen(Screen parent) {
        super(Component.literal("Profile Customization Studio"));
        this.parent = parent;
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        this.draft = cfg.profileStudio.copy();
        this.draftTheme = cfg.appearance.themePreset;
        this.draftBgStyle = cfg.appearance.backgroundStyle;
    }

    private void pushUndo() {
        undoHistory.pushSnapshot(GSON.toJson(draft));
    }

    private void restoreFromJson(String json) {
        ModConfig.ProfileStudioConfig restored = GSON.fromJson(json, ModConfig.ProfileStudioConfig.class);
        if (restored != null) draft = restored;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int areaW = 124;
        int topH = 34;

        // Top Bar Controls
        Button undoBtn = Button.builder(Component.literal("Undo"), btn -> {
            String prev = undoHistory.undo(GSON.toJson(draft));
            if (prev != null) { restoreFromJson(prev); this.init(); }
        }).bounds(8, 7, 46, 20).build();
        undoBtn.active = undoHistory.canUndo();
        this.addRenderableWidget(undoBtn);

        Button redoBtn = Button.builder(Component.literal("Redo"), btn -> {
            String next = undoHistory.redo(GSON.toJson(draft));
            if (next != null) { restoreFromJson(next); this.init(); }
        }).bounds(58, 7, 46, 20).build();
        redoBtn.active = undoHistory.canRedo();
        this.addRenderableWidget(redoBtn);

        this.addRenderableWidget(Button.builder(Component.literal("Reset Area"), btn -> {
            pushUndo();
            resetCurrentArea();
            this.init();
        }).bounds(110, 7, 74, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Restore Defaults"), btn ->
                Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(this, "Restore Profile Defaults?",
                        "Reset draft profile settings to defaults?", () -> {
                    pushUndo();
                    draft = new ModConfig.ProfileStudioConfig();
                    draftTheme = ModConfig.ThemePreset.VANILLA_DARK;
                    draftBgStyle = "NONE";
                    this.init();
                }))
        ).bounds(188, 7, 104, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Apply & Save"), btn -> applyAndSave(false))
                .bounds(this.width - 216, 7, 94, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Save As New"), btn -> applyAndSave(true))
                .bounds(this.width - 118, 7, 74, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("X"), btn -> onClose())
                .bounds(this.width - 38, 7, 30, 20).build());

        // Left 16-area navigation
        int ay = topH + 6;
        int btnH = Math.max(15, (this.height - topH - 16) / Area.values().length - 1);
        for (Area a : Area.values()) {
            String lbl = (a == activeArea ? "> " : "") + a.title;
            this.addRenderableWidget(Button.builder(Component.literal(lbl), btn -> {
                activeArea = a;
                this.init();
            }).bounds(6, ay, areaW, btnH).build());
            ay += btnH + 1;
        }

        // Middle Editing Column
        int editX = areaW + 16;
        int editW = Math.max(180, (this.width - editX - 18) / 2);
        int editY = topH + 34;

        initAreaControls(editX, editY, editW);
    }

    private void initAreaControls(int x, int y, int w) {
        switch (activeArea) {
            case IDENTITY -> {
                nameBox = new EditBox(this.font, x, y, w, 18, Component.literal("Profile Name"));
                nameBox.setMaxLength(32);
                nameBox.setValue(draft.displayName);
                nameBox.setResponder(v -> draft.displayName = v);
                this.addRenderableWidget(nameBox);

                descBox = new EditBox(this.font, x, y + 24, w, 18, Component.literal("Description"));
                descBox.setMaxLength(64);
                descBox.setValue(draft.description);
                descBox.setResponder(v -> draft.description = v);
                this.addRenderableWidget(descBox);

                notesBox = new EditBox(this.font, x, y + 48, w, 18, Component.literal("Notes"));
                notesBox.setMaxLength(120);
                notesBox.setHint(Component.literal("Profile notes..."));
                notesBox.setValue(draft.notes);
                notesBox.setResponder(v -> draft.notes = v);
                this.addRenderableWidget(notesBox);

                addCycle(x, y + 72, w, "Icon", draft.iconKey, IconPackManager.CATEGORIES, v -> draft.iconKey = v);
                addCycle(x, y + 96, w, "Category", draft.category, List.of("General", "Combat", "Building", "Mining", "Exploration", "Creative"), v -> draft.category = v);
                addToggle(x, y + 120, w, "Favorite Profile", draft.favorite, v -> draft.favorite = v);
                addToggle(x, y + 144, w, "Visible in Switcher", draft.visibleInSwitcher, v -> draft.visibleInSwitcher = v);
            }
            case COLORS -> {
                addCycle(x, y, w, "Primary Palette", draft.primaryColorPreset, List.of("SLATE", "OBSIDIAN", "NAVY", "FOREST", "CRIMSON", "VIOLET", "GRAPHITE", "CARBON"), v -> draft.primaryColorPreset = v);
                addCycle(x, y + 24, w, "Accent Color", draft.accentColorPreset, List.of("CYAN", "PURPLE", "EMERALD", "AMBER", "ROSE", "SKY", "LIME", "CORAL"), v -> draft.accentColorPreset = v);
                addCycle(x, y + 48, w, "Theme Preset", draftTheme.name(), List.of("VANILLA_DARK", "DEEP_CHARCOAL", "MIDNIGHT_BLUE", "OCEAN_SLATE", "PURPLE_DUSK"), v -> draftTheme = ModConfig.ThemePreset.valueOf(v));
                addCycle(x, y + 72, w, "Gradient Mode", draft.gradientMode, List.of("NONE", "SUBTLE", "VIVID", "RADIAL"), v -> draft.gradientMode = v);
                addCycle(x, y + 96, w, "Border Style", draft.borderStyle, List.of("SOLID", "BEVEL", "GLOW", "MINIMAL"), v -> draft.borderStyle = v);
                addCycle(x, y + 120, w, "Shadow Level", String.valueOf(draft.shadowIntensity), List.of("0", "1", "2", "3"), v -> draft.shadowIntensity = Integer.parseInt(v));
            }
            case BACKGROUNDS -> {
                addCycle(x, y, w, "Background Style", draftBgStyle, List.of("NONE", "GRID_TECH", "NEBULA_DARK", "MINIMAL_MESH"), v -> draftBgStyle = v);
                addCycle(x, y + 24, w, "Banner Style", draft.bannerStyle, List.of("NONE", "ACCENT_BAR", "GRADIENT", "SPLIT", "MINIMAL"), v -> draft.bannerStyle = v);
                addCycle(x, y + 48, w, "Corner Style", draft.cornerStyle, List.of("SHARP", "SOFT", "CHAMFER"), v -> draft.cornerStyle = v);
                addCycle(x, y + 72, w, "Border Thickness", draft.borderThickness + "px", List.of("1px", "2px"), v -> draft.borderThickness = v.startsWith("2") ? 2 : 1);
            }
            case TYPOGRAPHY -> {
                addCycle(x, y, w, "Icon Pack", draft.iconPack, List.of("default", "cyber", "forge"), v -> draft.iconPack = v);
                addCycle(x, y + 24, w, "Icon Size", draft.iconSize + "px", List.of("16px", "20px"), v -> draft.iconSize = v.startsWith("20") ? 20 : 16);
                addCycle(x, y + 48, w, "Text Scale", draft.typographyScale, List.of("COMPACT", "STANDARD", "LARGE"), v -> draft.typographyScale = v);
                addToggle(x, y + 72, w, "Bold Headers", draft.boldHeaders, v -> draft.boldHeaders = v);
            }
            case LAYOUT -> {
                addCycle(x, y, w, "Sidebar Position", draft.sidebarPosition, List.of("LEFT", "RIGHT"), v -> draft.sidebarPosition = v);
                addToggle(x, y + 24, w, "Show Quick Actions Bar", draft.showQuickActionsBar, v -> draft.showQuickActionsBar = v);
                addToggle(x, y + 48, w, "Show Activity Panel", draft.showActivityPanel, v -> draft.showActivityPanel = v);
                addToggle(x, y + 72, w, "Favorites First", draft.showFavoritesFirst, v -> draft.showFavoritesFirst = v);
            }
            case COMPONENTS -> {
                addCycle(x, y, w, "Button Style", draft.buttonStyle, List.of("VANILLA", "PILL", "OUTLINE", "FLAT"), v -> draft.buttonStyle = v);
                addCycle(x, y + 24, w, "Hover Effect", draft.hoverStyle, List.of("BRIGHTEN", "BORDER_GLOW", "SLIDE_ACCENT"), v -> draft.hoverStyle = v);
                addCycle(x, y + 48, w, "Selected Style", draft.selectedStyle, List.of("LEFT_BAR", "FULL_FILL", "OUTLINE"), v -> draft.selectedStyle = v);
                addCycle(x, y + 72, w, "Transition", draft.transitionStyle, List.of("INSTANT", "SMOOTH", "SLIDE"), v -> draft.transitionStyle = v);
            }
            case HUD -> addCycle(x, y, w, "Linked HUD Preset", draft.linkedHudPreset, List.of("TACTICAL", "MINIMAL", "STREAMER", "CUSTOM"), v -> draft.linkedHudPreset = v);
            case KEYBINDS -> addCycle(x, y, w, "Keybind Preset", draft.linkedKeybindPreset, List.of("DEFAULT", "PVP", "BUILDER", "UTILITY"), v -> draft.linkedKeybindPreset = v);
            case AUTOMATION -> addToggle(x, y, w, "Enable Automation on Load", draft.enableAutomationOnLoad, v -> draft.enableAutomationOnLoad = v);
            case KITS -> {
                List<Kit> kits = ControlCraftClient.getKitManager().getAllKitsOrdered();
                List<String> ids = new java.util.ArrayList<>();
                ids.add("");
                for (Kit k : kits) ids.add(k.id);
                String curName = kits.stream().filter(k -> k.id.equals(draft.defaultKitId)).map(k -> k.name).findFirst().orElse("None");
                this.addRenderableWidget(Button.builder(Component.literal("Default Kit: " + curName), btn -> {
                    pushUndo();
                    int idx = ids.indexOf(draft.defaultKitId);
                    draft.defaultKitId = ids.get((idx + 1) % ids.size());
                    this.init();
                }).bounds(x, y, w, 20).build());
                addToggle(x, y + 24, w, "Auto-Equip Default Kit", draft.autoApplyDefaultKitOnLoad, v -> draft.autoApplyDefaultKitOnLoad = v);
            }
            case ENCHANTMENTS -> {
                var profs = ControlCraftClient.getConfigManager().getConfig().enchantments.customProfiles;
                String cur = profs.stream().filter(p -> p.id.equals(draft.linkedEnchantProfileId)).map(p -> p.name).findFirst().orElse("None");
                this.addRenderableWidget(Button.builder(Component.literal("Enchant Profile: " + cur), btn -> {
                    if (profs.isEmpty()) return;
                    pushUndo();
                    int idx = -1;
                    for (int i = 0; i < profs.size(); i++) if (profs.get(i).id.equals(draft.linkedEnchantProfileId)) idx = i;
                    draft.linkedEnchantProfileId = profs.get((idx + 1) % profs.size()).id;
                    this.init();
                }).bounds(x, y, w, 20).build());
            }
            case NOTIFICATIONS -> addCycle(x, y, w, "Startup Section", draft.startupSection, List.of("OVERVIEW", "KIT_MANAGER", "ENCHANTMENTS", "KEYBINDS", "HUD", "SMART"), v -> draft.startupSection = v);
            case BEHAVIOR -> {
                addToggle(x, y, w, "Auto-Apply Kit on Load", draft.autoApplyDefaultKitOnLoad, v -> draft.autoApplyDefaultKitOnLoad = v);
                addToggle(x, y + 24, w, "Enable Automation", draft.enableAutomationOnLoad, v -> draft.enableAutomationOnLoad = v);
            }
            case ADVANCED -> {
                List<String> profiles = ControlCraftClient.getConfigManager().listProfiles();
                addCycle(x, y, w, "Compare With", compareTarget, profiles, v -> compareTarget = v);
                if (!draft.versionHistory.isEmpty()) {
                    this.addRenderableWidget(Button.builder(Component.literal("Restore Last Snapshot (" + draft.versionHistory.get(0).label + ")"), btn -> {
                        pushUndo();
                        restoreFromJson(draft.versionHistory.get(0).profileJson);
                        this.init();
                    }).bounds(x, y + 28, w, 20).build());
                }
            }
            case IMPORT_EXPORT -> {
                this.addRenderableWidget(Button.builder(Component.literal("Export Draft JSON"), btn -> {
                    Minecraft.getInstance().keyboardHandler.setClipboard(GSON.toJson(draft));
                    ControlCraftClient.getNotificationManager().showSuccess("EXPORTED", "Profile Studio JSON copied.");
                }).bounds(x, y, w, 20).build());

                this.addRenderableWidget(Button.builder(Component.literal("Import Draft JSON"), btn -> {
                    try {
                        String raw = Minecraft.getInstance().keyboardHandler.getClipboard();
                        ModConfig.ProfileStudioConfig imported = GSON.fromJson(raw, ModConfig.ProfileStudioConfig.class);
                        if (imported != null && imported.displayName != null) {
                            pushUndo();
                            draft = imported;
                            ControlCraftClient.getNotificationManager().showSuccess("IMPORTED", draft.displayName);
                            this.init();
                        } else {
                            ControlCraftClient.getNotificationManager().showError("Invalid Profile Studio JSON.");
                        }
                    } catch (Exception e) {
                        ControlCraftClient.getNotificationManager().showError("Failed to parse clipboard JSON.");
                    }
                }).bounds(x, y + 26, w, 20).build());
            }
            default -> {}
        }
    }

    private void addCycle(int x, int y, int w, String label, String current, List<String> options, java.util.function.Consumer<String> setter) {
        this.addRenderableWidget(Button.builder(Component.literal(label + ": " + current), btn -> {
            if (options.isEmpty()) return;
            pushUndo();
            int idx = options.indexOf(current);
            setter.accept(options.get((idx + 1) % options.size()));
            this.init();
        }).bounds(x, y, w, 20).build());
    }

    private void addToggle(int x, int y, int w, String label, boolean val, java.util.function.Consumer<Boolean> setter) {
        this.addRenderableWidget(Button.builder(Component.literal(label + ": " + (val ? "ON" : "OFF")), btn -> {
            pushUndo();
            setter.accept(!val);
            this.init();
        }).bounds(x, y, w, 20).build());
    }

    private void resetCurrentArea() {
        ModConfig.ProfileStudioConfig def = new ModConfig.ProfileStudioConfig();
        switch (activeArea) {
            case IDENTITY -> { draft.displayName = def.displayName; draft.description = def.description; draft.iconKey = def.iconKey; draft.category = def.category; }
            case COLORS -> { draft.primaryColorPreset = def.primaryColorPreset; draft.accentColorPreset = def.accentColorPreset; draft.gradientMode = def.gradientMode; draft.borderStyle = def.borderStyle; }
            case BACKGROUNDS -> { draftBgStyle = "NONE"; draft.bannerStyle = def.bannerStyle; draft.cornerStyle = def.cornerStyle; }
            case TYPOGRAPHY -> { draft.iconPack = def.iconPack; draft.iconSize = def.iconSize; draft.typographyScale = def.typographyScale; }
            default -> {}
        }
    }

    private void applyAndSave(boolean asNew) {
        ConfigManager cm = ControlCraftClient.getConfigManager();
        ModConfig cfg = cm.getConfig();
        cfg.profileStudio = draft.copy();
        cfg.appearance.themePreset = draftTheme;
        cfg.appearance.accentPreset = draft.accentColorPreset;
        cfg.appearance.backgroundStyle = draftBgStyle;
        String targetName = asNew ? (draft.displayName + " Copy") : draft.displayName;
        if (targetName == null || targetName.isBlank()) targetName = cfg.activeProfile;
        cfg.profileStudio.displayName = targetName;
        cm.recordProfileVersion("Saved " + targetName);
        cm.saveProfile(targetName);
        ControlCraftClient.getHudOverlayManager().applyPreset(draft.linkedHudPreset);
        ControlCraftClient.getNotificationManager().showSuccess("PROFILE SAVED", targetName);
    }

    private int resolveDraftAccent() {
        return switch (draft.accentColorPreset) {
            case "PURPLE" -> 0xFF9D6BFF;
            case "EMERALD" -> 0xFF22C55E;
            case "AMBER" -> 0xFFF59E0B;
            case "ROSE" -> 0xFFF43F5E;
            case "SKY" -> 0xFF38BDF8;
            case "LIME" -> 0xFF84CC16;
            case "CORAL" -> 0xFFFB7185;
            default -> 0xFF00D4FF;
        };
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int accent = resolveDraftAccent();
        g.fill(0, 0, this.width, this.height, ControlTheme.bgMain());
        g.fill(0, 0, this.width, 34, ControlTheme.bgTopbar());
        g.fill(0, 33, this.width, 34, ControlTheme.borderSubtle());

        int editX = 140;
        int editW = Math.max(180, (this.width - editX - 18) / 2);
        int prevX = editX + editW + 10;
        int prevW = this.width - prevX - 10;

        // Area header
        String comboStr = NumberFormat.getNumberInstance(Locale.US).format(draft.computeCombinationCount());
        g.text(this.font, Component.literal(activeArea.title + " • " + comboStr + "+ Real Combinations"), editX, 44, accent, false);

        if (activeArea == Area.ADVANCED) {
            List<String> diffs = ControlCraftClient.getConfigManager().compareProfiles(ControlCraftClient.getConfigManager().getConfig().activeProfile, compareTarget);
            int dy = 132;
            for (String d : diffs) {
                if (dy > this.height - 24) break;
                g.text(this.font, Component.literal("• " + d), editX, dy, ControlTheme.TEXT_SECONDARY, false);
                dy += 14;
            }
        }

        // Right-Side Live Preview Panel (non-destructive!)
        if (prevW >= 140) {
            UiRenderer.drawBeveledPanel(g, prevX, 42, prevW, this.height - 52, ControlTheme.bgPanel(), accent);
            g.text(this.font, Component.literal("LIVE DRAFT PREVIEW (Unsaved)"), prevX + 8, 50, accent, false);

            // Mini Dashboard Mockup using draft settings
            int mx = prevX + 10;
            int my = 68;
            int mw = prevW - 20;
            int mh = this.height - 90;
            UiRenderer.drawPanel(g, mx, my, mw, mh, ControlTheme.bgMain(), accent);

            // Mini Sidebar (left or right!)
            int sbW = 36;
            int sbX = "RIGHT".equals(draft.sidebarPosition) ? (mx + mw - sbW) : mx;
            g.fill(sbX, my, sbX + sbW, my + mh, ControlTheme.bgSidebar());

            IconPackManager.IconPack pack = IconPackManager.IconPack.fromId(draft.iconPack);
            IconPackManager.drawCategoryIcon(g, draft.iconKey, sbX + 10, my + 8, pack, false, true, true, false, accent);
            IconPackManager.drawCategoryIcon(g, "kits", sbX + 10, my + 30, pack, false, false, false, false, accent);
            IconPackManager.drawCategoryIcon(g, "ai", sbX + 10, my + 52, pack, true, false, false, false, accent);

            int bodyX = "RIGHT".equals(draft.sidebarPosition) ? (mx + 8) : (mx + sbW + 8);
            int bodyW = mw - sbW - 16;
            g.text(this.font, Component.literal(font.plainSubstrByWidth(draft.displayName, bodyW)), bodyX, my + 10, ControlTheme.TEXT_PRIMARY, false);
            g.text(this.font, Component.literal(font.plainSubstrByWidth(draft.category + " • " + pack.displayName, bodyW)), bodyX, my + 22, accent, false);

            // Mini Card & HUD Preview
            UiRenderer.drawCard(g, bodyX, my + 38, bodyW, 34, false, true, accent);
            g.text(this.font, Component.literal("Button: " + draft.buttonStyle), bodyX + 6, my + 45, ControlTheme.TEXT_PRIMARY, false);
            g.text(this.font, Component.literal("HUD: " + draft.linkedHudPreset), bodyX + 6, my + 57, ControlTheme.TEXT_SECONDARY, false);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
