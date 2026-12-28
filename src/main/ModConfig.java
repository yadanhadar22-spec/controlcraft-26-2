package dev.controlcraft.config;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ModConfig {
    public int schemaVersion = 5;
    public List<ItemHotkeyBinding> itemHotkeys = new ArrayList<>();
    public boolean controlCraftKeysPaused = false;
    public String activeProfile = "Default";

    public PauseMenuConfig pauseMenu = new PauseMenuConfig();
    public KitSwitchingConfig kitSwitching = new KitSwitchingConfig();
    public Map<String, KeySequenceRule> keySequences = new LinkedHashMap<>();
    public KeySequenceGlobalConfig sequenceSettings = new KeySequenceGlobalConfig();
    public List<KeySequencePreset> sequencePresets = new ArrayList<>();
    public Map<String, String> activePerKeyProfile = new LinkedHashMap<>();
    public EnchantmentConfig enchantments = new EnchantmentConfig();
    public HudConfig hud = new HudConfig();
    public SmartFeaturesConfig smart = new SmartFeaturesConfig();
    public NotificationsConfig notifications = new NotificationsConfig();
    public AppearanceConfig appearance = new AppearanceConfig();
    public ProfileStudioConfig profileStudio = new ProfileStudioConfig();
    public String activeKeybindProfile = "Default";
    public Map<String, List<String>> multiKeyBindings = new LinkedHashMap<>();
    public Map<String, Boolean> enhancementStates = new LinkedHashMap<>();
    public Map<String, Integer> enhancementThresholds = new LinkedHashMap<>();
    public GeneralConfig general = new GeneralConfig();
    public AdvancedConfig advanced = new AdvancedConfig();
    public Map<String, Integer> categoryColors = new LinkedHashMap<>();
    public List<String> favoriteActions = new ArrayList<>();

    // V8: Help & Guide Center independent language & Global Settings Profile metadata
    public String helpGuideLanguage = "AUTO"; // AUTO, en_us, he_il, ru_ru
    public Map<String, String> settingsProfileDescriptions = new LinkedHashMap<>();

    public static class PauseMenuConfig {
        // Vanilla ESC menu is strictly preserved by default.
        public boolean enableCustomPauseMenu = false;
        public boolean showModSettingsButton = false;
        public boolean showTopRightLogoButton = true;
        public boolean compactRelayout = false;
        public int buttonSpacing = 24;
        public String layoutPreset = "VANILLA"; // VANILLA, COMPACT, EXPANDED, CUSTOM
        public String layoutStyle = "CLASSIC_CENTER"; // CLASSIC_CENTER, SINGLE_COLUMN
        public Map<String, Boolean> elementVisibility = new LinkedHashMap<>();
        public List<String> elementOrder = new ArrayList<>();
    }

    public enum SwitchingMode {
        LAST_USED("Switch to Last Used Kit"),
        CYCLE("Cycle Through Kits"),
        NEXT("Switch to Next Kit"),
        PREVIOUS("Switch to Previous Kit"),
        SPECIFIC_KIT("Select Specific Kit");

        private final String displayName;
        SwitchingMode(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    public static class KitSwitchingConfig {
        public SwitchingMode mode = SwitchingMode.LAST_USED;
        public String lastUsedKitId = "";
        public String specificKitId = "";
        public boolean showQuickOverlayHints = true;
        public List<String> randomizerPoolIds = new ArrayList<>();
    }

    public static class KeySequenceRule {
        public String keyId = "";
        public String keyDisplayName = "";
        public boolean enabled = true;
        public List<String> orderedActionKeys = new ArrayList<>();
        public double delaySeconds = 1.0;
        public boolean repeat = true;
        public boolean resetAfterFinal = true;
        public boolean restartOnKeyPress = false;
        public boolean holdToRepeat = false;
        public boolean advanceOnlyOnSeparatePresses = true;
        public boolean continuousCycle = false;

        // V4: Dual-mode Automatic Key Sequence & Advanced Automation
        public boolean automaticSequence = false; // false = Manual Mode (existing), true = Automatic Key Sequence
        public int delayMs = 250;
        public List<Integer> perActionDelaysMs = new ArrayList<>();
        public String speedPreset = "NORMAL"; // SLOW, NORMAL, FAST, CUSTOM
        public int maxLoops = 1; // 0 = unlimited until stopped/cancelled
        public boolean stopAfterSequence = true;
        public boolean allowInterruption = true;
        public boolean notifyOnStart = false;
        public boolean notifyOnStep = false;
        public boolean notifyOnComplete = true;
        public boolean playStepSound = true;
        public String conditionType = "ALWAYS"; // ALWAYS, HEALTH_BELOW_50, HUNGRY, IN_WATER, ON_GROUND, SNEAKING, SPRINTING, HOLDING_ITEM
        public String conditionParam = "";
        public String inputTriggerMode = "TAP"; // TAP, HOLD, DOUBLE_TAP
        public int holdThresholdMs = 250;
        public String profileTag = "Default";
    }

    public static class KeySequenceGlobalConfig {
        public boolean autoResetOnWorldExit = true;
        public boolean autoResetOnScreenOpen = true;
        public boolean globalInterruptionAllowed = true;
        public int defaultDelayMs = 250;
        public int minimumSafeDelayMs = 50;
        public boolean showStepToasts = false;
        public boolean showCompletionToasts = true;
        public boolean playSoundEffects = true;
        public boolean highlightActiveSequenceHud = true;
        public boolean validateBeforeRun = true;
        public boolean warnOnMissingKeybind = true;
        public boolean pauseOnLowFps = false;
        public boolean stopOnCancelKey = true;
        public boolean logSequenceExecution = false;
        public boolean showLoopCounterInHud = true;
    }

    public static class KeySequencePreset {
        public String id = "";
        public String name = "Preset";
        public String description = "";
        public boolean automaticSequence = true;
        public int delayMs = 250;
        public int maxLoops = 1;
        public String speedPreset = "NORMAL";
        public String conditionType = "ALWAYS";
        public String inputTriggerMode = "TAP";
        public boolean allowInterruption = true;
    }

    public static class EnchantmentProfile {
        public String id = "";
        public String name = "Custom Profile";
        public String description = "";
        public int colorArgb = 0xFF00D4FF;
        public Map<String, Integer> enchantments = new LinkedHashMap<>();
    }

    public static class EnchantmentConfig {
        // 10 QoL Enchantment Editor Settings
        public boolean rememberLastSearch = true;
        public String lastSearchQuery = "";
        public boolean showMaxLevel = true;
        public boolean showCompatibility = true;
        public boolean confirmBeforeRemove = false;
        public boolean preserveExistingOnAdd = true;
        public boolean showDescriptions = true;
        public boolean sortAlphabetically = false;
        public boolean compatibleOnlyDefault = false;
        public boolean moddedOnlyFilter = false;
        public List<String> favoriteEnchantments = new ArrayList<>();
        public List<EnchantmentProfile> customProfiles = new ArrayList<>();
    }

    public static class HudWidgetRect {
        public int x;
        public int y;
        public int width;
        public int height;
        public boolean visible;
        public float scale;

        public HudWidgetRect() {}

        public HudWidgetRect(int x, int y, int width, int height, boolean visible, float scale) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.visible = visible;
            this.scale = scale;
        }
    }

    public static class HudConfig {
        public boolean enabled = true;
        public String activePreset = "TACTICAL"; // MINIMAL, TACTICAL, STREAMER, CUSTOM
        public boolean contextualHudOnly = false;
        public HudWidgetRect activeKitWidget = new HudWidgetRect(8, 8, 160, 32, true, 1.0f);
        public HudWidgetRect sequenceProgressWidget = new HudWidgetRect(8, 46, 185, 38, true, 1.0f);
        public HudWidgetRect smartSuggestionWidget = new HudWidgetRect(8, 90, 210, 34, true, 1.0f);
        public boolean globalWidgetsHidden = false;
        public boolean showHiddenIndicator = true;
    }

    public static class AutoSwitchRule {
        public String id = "";
        public String name = "Rule";
        public int priority = 10;
        public String condition = "HOLDING_SWORD"; // HOLDING_SWORD, HOLDING_PICKAXE, LOW_HEALTH, IN_WATER, SNEAKING
        public String targetId = ""; // profile name or kit id
        public boolean isKitTarget = false;
        public boolean enabled = true;
    }

    public static class SmartFeaturesConfig {
        public boolean smartSuggestionsEnabled = true;
        public boolean kitReminderEnabled = true;
        public int reminderIntervalSeconds = 180;
        public boolean autoProfileSwitchingEnabled = false;
        public int autoSwitchCooldownMs = 3000;
        public boolean smartConflictResolverEnabled = true;
        public List<AutoSwitchRule> autoSwitchRules = new ArrayList<>();
    }

    public enum NotificationPosition {
        TOP_RIGHT("Top Right"),
        TOP_CENTER("Top Center"),
        BOTTOM_RIGHT("Bottom Right");

        private final String displayName;
        NotificationPosition(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    public enum NotificationAnimation {
        SLIDE("Slide"),
        FADE("Fade"),
        POP("Pop");

        private final String displayName;
        NotificationAnimation(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    public enum NotificationSize {
        COMPACT("Compact"),
        STANDARD("Standard");

        private final String displayName;
        NotificationSize(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    public static class NotificationsConfig {
        public boolean enabled = false; // OFF by default per user preference
        public boolean showMissingItemToast = false;
        public float durationSeconds = 2.5f;
        public boolean soundFeedback = true;
        public NotificationPosition position = NotificationPosition.TOP_RIGHT;
        public NotificationAnimation animationStyle = NotificationAnimation.SLIDE;
        public NotificationSize size = NotificationSize.STANDARD;
        public float backgroundOpacity = 0.88f;
    }

    public enum ThemePreset {
        MIDNIGHT_GLASS("Midnight Glass"),
        OBSIDIAN_DARK("Obsidian Dark"),
        ARCTIC_SLATE("Arctic Slate"),
        EMBER_FORGE("Ember Forge"),
        VANILLA_DARK("Vanilla Dark"),
        DEEP_CHARCOAL("Deep Charcoal"),
        MIDNIGHT_BLUE("Midnight Blue"),
        OCEAN_SLATE("Ocean Slate"),
        PURPLE_DUSK("Purple Dusk");

        private final String displayName;
        ThemePreset(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    public enum DensityMode {
        COMPACT("Compact"),
        NORMAL("Normal"),
        COMFORTABLE("Comfortable");

        private final String displayName;
        DensityMode(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    public enum AnimationMode {
        ENABLED("Enabled"),
        REDUCED("Reduced"),
        DISABLED("Disabled");

        private final String displayName;
        AnimationMode(String displayName) { this.displayName = displayName; }
        public String getDisplayName() { return displayName; }
    }

    public static class AppearanceConfig {
        public ThemePreset themePreset = ThemePreset.MIDNIGHT_GLASS;
        public String accentPreset = "CYAN"; // 12 presets + CUSTOM (#RRGGBB)
        public String customAccentHex = "";
        public DensityMode density = DensityMode.NORMAL;
        public AnimationMode animationMode = AnimationMode.ENABLED;
        public boolean reduceAnimations = false;
        public float panelOpacity = 0.96f;
        public float borderIntensity = 1.0f;
        public boolean highlightConflictedKeysInControls = true;
        public boolean showConflictCountBadge = true;

        // V4: Custom Backgrounds, Animated Themes, Layout Customization
        public String backgroundStyle = "NONE"; // NONE, GRID_TECH, NEBULA_DARK, MINIMAL_MESH, CUSTOM_IMAGE
        public String customBackgroundPath = "";
        public float backgroundOpacity = 0.35f;
        public String animatedThemeEffect = "PULSE"; // NONE, PULSE, SHIMMER, SCANLINE
        public int sidebarWidth = 156;
        public boolean compactCards = false;

        // V5: Appearance & Themes Live Preview Settings
        public int previewScale = 100; // 75, 100
        public boolean showChatOverlay = false;

        // V6: Full Profile Color & Component Studio
        public java.util.List<String> favoriteColors = new java.util.ArrayList<>(java.util.List.of(
                "#00E5FF", "#10B981", "#8B5CF6", "#F59E0B", "#F43F5E", "#38BDF8"));
        public String gradientEndHex = "#8B5CF6";
        public String gradientDirection = "DIAGONAL"; // VERTICAL, HORIZONTAL, DIAGONAL, OFF
        public String cornerStyle = "ROUNDED"; // SHARP, ROUNDED, PILL
        public float glowIntensity = 0.65f; // 0.0 - 1.0
        public int borderThickness = 1; // 1 or 2
        public String fontScale = "STANDARD"; // COMPACT, STANDARD, LARGE

        // V8: Independent per-element ARGB color customization & widget geometry
        public Map<String, String> customElementColors = new LinkedHashMap<>();
        public float globalColorAlpha = 1.0f; // 0.0 - 1.0
        public String buttonShape = "ROUNDED"; // RECT, ROUNDED, PILL, BORDERLESS
        public String selectionBoxStyle = "ROUNDED_GLOW"; // SHARP, ROUNDED, UNDERLINE, ROUNDED_GLOW
        public boolean selectionBoxPulse = true;
        public String backgroundMode = "SOLID"; // SOLID, LINEAR_GRADIENT, RADIAL_GRADIENT, GRID_PATTERN
        public float backgroundBrightness = 1.0f; // 0.5 - 1.5
        public float backgroundContrast = 1.0f; // 0.5 - 1.5
    }

    public static class ItemHotkeyBinding {
        public String id = java.util.UUID.randomUUID().toString();
        public String itemId = "minecraft:ender_pearl";
        public String keyName = "key.keyboard.unknown";
        public int orderIndex = 0;
        public String missingBehavior = "SILENT"; // SILENT, NOTIFY
        public boolean enabled = true;

        public ItemHotkeyBinding() {}

        public ItemHotkeyBinding(String itemId, String keyName, int orderIndex) {
            this.itemId = itemId;
            this.keyName = keyName;
            this.orderIndex = orderIndex;
        }

        public ItemHotkeyBinding copy() {
            ItemHotkeyBinding c = new ItemHotkeyBinding();
            c.id = this.id;
            c.itemId = this.itemId;
            c.keyName = this.keyName;
            c.orderIndex = this.orderIndex;
            c.missingBehavior = this.missingBehavior;
            c.enabled = this.enabled;
            return c;
        }
    }

    public static class GeneralConfig {
        public boolean confirmBeforeDeletingKit = true;
        public boolean autoBackupOnSave = false;
        public boolean sidebarCollapsedByDefault = false;
    }

    public static class AdvancedConfig {
        public boolean diagnosticLogging = false;
    }

    public static class ProfileVersionEntry {
        public long timestampMs;
        public String label = "";
        public String profileJson = "";

        public ProfileVersionEntry() {}
        public ProfileVersionEntry(long timestampMs, String label, String profileJson) {
            this.timestampMs = timestampMs;
            this.label = label;
            this.profileJson = profileJson;
        }
    }

    public static class ProfileStudioConfig {
        // 1. Identity
        public String displayName = "Default";
        public String description = "Balanced ControlCraft profile";
        public String iconKey = "profiles"; // 16 categories
        public String category = "General"; // General, Combat, Building, Mining, Exploration, Creative (6)
        public List<String> tags = new ArrayList<>();
        public boolean visibleInSwitcher = true;
        public boolean favorite = false;
        public int orderIndex = 0;
        public String notes = "";

        // 2. Colors & 3. Backgrounds
        public String primaryColorPreset = "SLATE"; // SLATE, OBSIDIAN, NAVY, FOREST, CRIMSON, VIOLET, GRAPHITE, CARBON (8)
        public String accentColorPreset = "CYAN"; // CYAN, PURPLE, EMERALD, AMBER, ROSE, SKY, LIME, CORAL (8)
        public String gradientMode = "SUBTLE"; // NONE, SUBTLE, VIVID, RADIAL (4)
        public String bannerStyle = "ACCENT_BAR"; // NONE, ACCENT_BAR, GRADIENT, SPLIT, MINIMAL (5)
        public String borderStyle = "BEVEL"; // SOLID, BEVEL, GLOW, MINIMAL (4)
        public int borderThickness = 1; // 1, 2 (2)
        public String cornerStyle = "SHARP"; // SHARP, SOFT, CHAMFER (3)
        public int shadowIntensity = 2; // 0, 1, 2, 3 (4)

        // 4. Typography & Icons
        public String typographyScale = "STANDARD"; // COMPACT, STANDARD, LARGE (3)
        public boolean boldHeaders = true; // 2
        public String iconPack = "default"; // default, cyber, forge (3)
        public int iconSize = 16; // 16, 20 (2)

        // 5. Layout & 6. Components
        public String sidebarPosition = "LEFT"; // LEFT, RIGHT (2)
        public String buttonStyle = "VANILLA"; // VANILLA, PILL, OUTLINE, FLAT (4)
        public String hoverStyle = "BRIGHTEN"; // BRIGHTEN, BORDER_GLOW, SLIDE_ACCENT (3)
        public String selectedStyle = "LEFT_BAR"; // LEFT_BAR, FULL_FILL, OUTLINE (3)
        public boolean showQuickActionsBar = true; // 2
        public boolean showActivityPanel = true; // 2
        public boolean showFavoritesFirst = true; // 2
        public List<String> sectionOrder = new ArrayList<>();
        public List<String> hiddenSections = new ArrayList<>();

        // 7-14. Behavior & Linked Presets
        public String defaultKitId = "";
        public String linkedHudPreset = "TACTICAL"; // MINIMAL, TACTICAL, STREAMER, CUSTOM (4)
        public String linkedKeybindPreset = "DEFAULT"; // DEFAULT, PVP, BUILDER, UTILITY (4)
        public String linkedEnchantProfileId = "";
        public String startupSection = "OVERVIEW"; // 10 options
        public boolean enableAutomationOnLoad = true; // 2
        public boolean autoApplyDefaultKitOnLoad = false; // 2
        public String transitionStyle = "SMOOTH"; // INSTANT, SMOOTH, SLIDE (3)
        public List<ProfileVersionEntry> versionHistory = new ArrayList<>();

        public long computeCombinationCount() {
            // Exact product of real, functional discrete choices in ProfileStudioConfig + AppearanceConfig:
            // 16 icons * 6 categories * 8 primaryColors * 8 accentColors * 4 gradients * 5 banners
            // * 4 borders * 2 thicknesses * 3 corners * 4 shadows * 3 typoScales * 2 bold
            // * 3 iconPacks * 2 iconSizes * 2 sidebarPos * 4 buttonStyles * 3 hover * 3 selected
            // * 2 quickActions * 2 activityPanel * 4 hudPresets * 4 keybindPresets * 3 transitions
            return 16L * 6 * 8 * 8 * 4 * 5 * 4 * 2 * 3 * 4 * 3 * 2 * 3 * 2 * 2 * 4 * 3 * 3 * 2 * 2 * 4 * 4 * 3;
        }

        public ProfileStudioConfig copy() {
            ProfileStudioConfig c = new ProfileStudioConfig();
            c.displayName = this.displayName;
            c.description = this.description;
            c.iconKey = this.iconKey;
            c.category = this.category;
            c.tags = new ArrayList<>(this.tags);
            c.visibleInSwitcher = this.visibleInSwitcher;
            c.favorite = this.favorite;
            c.orderIndex = this.orderIndex;
            c.notes = this.notes;
            c.primaryColorPreset = this.primaryColorPreset;
            c.accentColorPreset = this.accentColorPreset;
            c.gradientMode = this.gradientMode;
            c.bannerStyle = this.bannerStyle;
            c.borderStyle = this.borderStyle;
            c.borderThickness = this.borderThickness;
            c.cornerStyle = this.cornerStyle;
            c.shadowIntensity = this.shadowIntensity;
            c.typographyScale = this.typographyScale;
            c.boldHeaders = this.boldHeaders;
            c.iconPack = this.iconPack;
            c.iconSize = this.iconSize;
            c.sidebarPosition = this.sidebarPosition;
            c.buttonStyle = this.buttonStyle;
            c.hoverStyle = this.hoverStyle;
            c.selectedStyle = this.selectedStyle;
            c.showQuickActionsBar = this.showQuickActionsBar;
            c.showActivityPanel = this.showActivityPanel;
            c.showFavoritesFirst = this.showFavoritesFirst;
            c.sectionOrder = new ArrayList<>(this.sectionOrder);
            c.hiddenSections = new ArrayList<>(this.hiddenSections);
            c.defaultKitId = this.defaultKitId;
            c.linkedHudPreset = this.linkedHudPreset;
            c.linkedKeybindPreset = this.linkedKeybindPreset;
            c.linkedEnchantProfileId = this.linkedEnchantProfileId;
            c.startupSection = this.startupSection;
            c.enableAutomationOnLoad = this.enableAutomationOnLoad;
            c.autoApplyDefaultKitOnLoad = this.autoApplyDefaultKitOnLoad;
            c.transitionStyle = this.transitionStyle;
            c.versionHistory = new ArrayList<>(this.versionHistory);
            return c;
        }
    }

    public static class KeybindProfileData {
        public String name = "Default";
        public Map<String, String> bindings = new LinkedHashMap<>();
        public Map<String, List<String>> multiKeyBindings = new LinkedHashMap<>();
        public long createdAtMs = System.currentTimeMillis();
        public long updatedAtMs = System.currentTimeMillis();
    }

}
