package dev.controlcraft.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import dev.controlcraft.ControlCraftClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

public class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path configDir;
    private final Path configFile;
    private final Path kitsDir;
    private final Path templatesDir;
    private final Path profilesDir;
    private final Path backupDir;
    private final Path backgroundsDir;
    private final Path aiSecretsFile;
    private final ActivityLog activityLog = new ActivityLog();
    private ModConfig config = new ModConfig();
    private long lastSavedAtMs = 0L;
    private boolean hasUnsavedChanges = false;
    private String lastError = "";

    public ConfigManager() {
        this.configDir = FabricLoader.getInstance().getConfigDir().resolve(ControlCraftClient.MOD_ID);
        this.configFile = configDir.resolve("config.json");
        this.kitsDir = configDir.resolve("kits");
        this.templatesDir = configDir.resolve("templates");
        this.profilesDir = configDir.resolve("profiles");
        this.backupDir = configDir.resolve("backups");
        this.backgroundsDir = configDir.resolve("backgrounds");
        this.aiSecretsFile = configDir.resolve("ai_secrets.json");
    }

    public Path getConfigDir() { return configDir; }
    public Path getKitsDir() { return kitsDir; }
    public Path getTemplatesDir() { return templatesDir; }
    public Path getProfilesDir() { return profilesDir; }
    public Path getBackupDir() { return backupDir; }
    public Path getBackgroundsDir() { return backgroundsDir; }
    public ActivityLog getActivityLog() { return activityLog; }
    public ModConfig getConfig() { return config; }
    public long getLastSavedAtMs() { return lastSavedAtMs; }
    public boolean hasUnsavedChanges() { return hasUnsavedChanges; }
    public String getLastError() { return lastError; }

    public void markDirty() {
        this.hasUnsavedChanges = true;
    }

    public synchronized void load() {
        try {
            Files.createDirectories(configDir);
            Files.createDirectories(kitsDir);
            Files.createDirectories(templatesDir);
            Files.createDirectories(profilesDir);
            Files.createDirectories(backupDir);
            Files.createDirectories(backgroundsDir);
        } catch (IOException e) {
            lastError = "Unable to initialize config directories.";
            ControlCraftClient.LOGGER.error("Failed to create config directories", e);
            return;
        }

        if (!Files.exists(configFile)) {
            config = new ModConfig();
            save();
            return;
        }

        try {
            String raw = Files.readString(configFile, StandardCharsets.UTF_8);
            ModConfig loaded = GSON.fromJson(raw, ModConfig.class);
            if (loaded != null) {
                migrateAndValidate(loaded);
                config = loaded;
                lastSavedAtMs = System.currentTimeMillis();
                hasUnsavedChanges = false;
                lastError = "";
            } else {
                config = new ModConfig();
                save();
            }
        } catch (IOException | JsonSyntaxException e) {
            lastError = "Recovered from invalid config.json (backup created).";
            ControlCraftClient.LOGGER.error("Corrupted config.json; backing up and resetting to defaults.", e);
            createBackup("corrupted");
            config = new ModConfig();
            save();
        }
    }

    private void migrateAndValidate(ModConfig cfg) {
        if (cfg.activeProfile == null || cfg.activeProfile.isBlank()) cfg.activeProfile = "Default";

        if (cfg.pauseMenu == null) cfg.pauseMenu = new ModConfig.PauseMenuConfig();
        if (cfg.pauseMenu.elementVisibility == null) cfg.pauseMenu.elementVisibility = new java.util.LinkedHashMap<>();
        if (cfg.pauseMenu.elementOrder == null) cfg.pauseMenu.elementOrder = new ArrayList<>();
        if (cfg.pauseMenu.buttonSpacing < 20 || cfg.pauseMenu.buttonSpacing > 34) cfg.pauseMenu.buttonSpacing = 24;
        if (cfg.pauseMenu.layoutStyle == null) cfg.pauseMenu.layoutStyle = "CLASSIC_CENTER";
        if (cfg.pauseMenu.layoutPreset == null) cfg.pauseMenu.layoutPreset = "VANILLA";

        if (cfg.schemaVersion < 3) {
            // Ensure vanilla pause menu default on upgrade if user hadn't hidden anything.
            if (cfg.pauseMenu.elementVisibility.isEmpty() && cfg.pauseMenu.elementOrder.isEmpty()) {
                cfg.pauseMenu.enableCustomPauseMenu = false;
                cfg.pauseMenu.showModSettingsButton = false;
                cfg.pauseMenu.compactRelayout = false;
                cfg.pauseMenu.layoutPreset = "VANILLA";
            } else {
                cfg.pauseMenu.enableCustomPauseMenu = true;
            }
        }

        if (cfg.kitSwitching == null) cfg.kitSwitching = new ModConfig.KitSwitchingConfig();
        if (cfg.kitSwitching.mode == null) cfg.kitSwitching.mode = ModConfig.SwitchingMode.LAST_USED;
        if (cfg.keySequences == null) cfg.keySequences = new java.util.LinkedHashMap<>();

        if (cfg.notifications == null) cfg.notifications = new ModConfig.NotificationsConfig();
        if (cfg.notifications.position == null) cfg.notifications.position = ModConfig.NotificationPosition.TOP_RIGHT;
        if (cfg.notifications.animationStyle == null) cfg.notifications.animationStyle = ModConfig.NotificationAnimation.SLIDE;
        if (cfg.notifications.size == null) cfg.notifications.size = ModConfig.NotificationSize.STANDARD;
        if (cfg.notifications.durationSeconds < 0.5f || cfg.notifications.durationSeconds > 15.0f) cfg.notifications.durationSeconds = 2.5f;
        if (cfg.notifications.backgroundOpacity < 0.2f || cfg.notifications.backgroundOpacity > 1.0f) cfg.notifications.backgroundOpacity = 0.88f;

        if (cfg.appearance == null) cfg.appearance = new ModConfig.AppearanceConfig();
        if (cfg.appearance.themePreset == null) cfg.appearance.themePreset = ModConfig.ThemePreset.VANILLA_DARK;
        if (cfg.appearance.accentPreset == null) cfg.appearance.accentPreset = "CYAN";
        if (cfg.appearance.density == null) cfg.appearance.density = ModConfig.DensityMode.NORMAL;
        if (cfg.appearance.animationMode == null) {
            cfg.appearance.animationMode = cfg.appearance.reduceAnimations
                    ? ModConfig.AnimationMode.REDUCED
                    : ModConfig.AnimationMode.ENABLED;
        }
        if (cfg.appearance.panelOpacity < 0.5f || cfg.appearance.panelOpacity > 1.0f) cfg.appearance.panelOpacity = 0.96f;
        if (cfg.appearance.borderIntensity < 0.3f || cfg.appearance.borderIntensity > 1.5f) cfg.appearance.borderIntensity = 1.0f;

        if (cfg.general == null) cfg.general = new ModConfig.GeneralConfig();
        if (cfg.advanced == null) cfg.advanced = new ModConfig.AdvancedConfig();

        if (cfg.kitSwitching.randomizerPoolIds == null) cfg.kitSwitching.randomizerPoolIds = new ArrayList<>();
        if (cfg.sequenceSettings == null) cfg.sequenceSettings = new ModConfig.KeySequenceGlobalConfig();
        if (cfg.sequencePresets == null) cfg.sequencePresets = new ArrayList<>();
        if (cfg.activePerKeyProfile == null) cfg.activePerKeyProfile = new java.util.LinkedHashMap<>();
        if (cfg.enchantments == null) cfg.enchantments = new ModConfig.EnchantmentConfig();
        if (cfg.enchantments.favoriteEnchantments == null) cfg.enchantments.favoriteEnchantments = new ArrayList<>();
        if (cfg.enchantments.customProfiles == null) cfg.enchantments.customProfiles = new ArrayList<>();
        if (cfg.enchantments.lastSearchQuery == null) cfg.enchantments.lastSearchQuery = "";
        if (cfg.hud == null) cfg.hud = new ModConfig.HudConfig();
        if (cfg.hud.activeKitWidget == null) cfg.hud.activeKitWidget = new ModConfig.HudWidgetRect(8, 8, 160, 32, true, 1.0f);
        if (cfg.hud.sequenceProgressWidget == null) cfg.hud.sequenceProgressWidget = new ModConfig.HudWidgetRect(8, 46, 185, 38, true, 1.0f);
        if (cfg.hud.smartSuggestionWidget == null) cfg.hud.smartSuggestionWidget = new ModConfig.HudWidgetRect(8, 90, 210, 34, true, 1.0f);
        if (cfg.smart == null) cfg.smart = new ModConfig.SmartFeaturesConfig();
        if (cfg.smart.autoSwitchRules == null) cfg.smart.autoSwitchRules = new ArrayList<>();
        if (cfg.categoryColors == null) cfg.categoryColors = new java.util.LinkedHashMap<>();
        if (cfg.favoriteActions == null) cfg.favoriteActions = new ArrayList<>();
        if (cfg.appearance.backgroundStyle == null) cfg.appearance.backgroundStyle = "NONE";
        if (cfg.appearance.customBackgroundPath == null) cfg.appearance.customBackgroundPath = "";
        if (cfg.appearance.animatedThemeEffect == null) cfg.appearance.animatedThemeEffect = "PULSE";
        if (cfg.appearance.sidebarWidth < 110 || cfg.appearance.sidebarWidth > 220) cfg.appearance.sidebarWidth = 148;
        for (ModConfig.KeySequenceRule r : cfg.keySequences.values()) {
            if (r.orderedActionKeys == null) r.orderedActionKeys = new ArrayList<>();
            if (r.perActionDelaysMs == null) r.perActionDelaysMs = new ArrayList<>();
            if (r.speedPreset == null) r.speedPreset = "NORMAL";
            if (r.conditionType == null) r.conditionType = "ALWAYS";
            if (r.conditionParam == null) r.conditionParam = "";
            if (r.inputTriggerMode == null) r.inputTriggerMode = "TAP";
            if (r.profileTag == null) r.profileTag = "Default";
            if (r.delayMs <= 0) r.delayMs = Math.max(50, (int) Math.round(r.delaySeconds * 1000.0));
        }

        if (cfg.profileStudio == null) cfg.profileStudio = new ModConfig.ProfileStudioConfig();
        if (cfg.profileStudio.tags == null) cfg.profileStudio.tags = new ArrayList<>();
        if (cfg.profileStudio.sectionOrder == null) cfg.profileStudio.sectionOrder = new ArrayList<>();
        if (cfg.profileStudio.hiddenSections == null) cfg.profileStudio.hiddenSections = new ArrayList<>();
        if (cfg.profileStudio.versionHistory == null) cfg.profileStudio.versionHistory = new ArrayList<>();
        if (cfg.profileStudio.iconPack == null) cfg.profileStudio.iconPack = "default";
        if (cfg.ai == null) cfg.ai = new ModConfig.AiConfig();
        if (cfg.ai.providerMode == null) cfg.ai.providerMode = "LOCAL_OFFLINE";
        if (cfg.ai.endpointUrl == null) cfg.ai.endpointUrl = "https://api.openai.com/v1/chat/completions";
        if (cfg.ai.modelName == null) cfg.ai.modelName = "gpt-4o-mini";
        if (cfg.ai.timeoutSeconds < 5 || cfg.ai.timeoutSeconds > 60) cfg.ai.timeoutSeconds = 20;
        cfg.schemaVersion = 4;

    }

    public List<String> validateConfig() {
        List<String> warnings = new ArrayList<>();
        if (config.pauseMenu.enableCustomPauseMenu) {
            boolean anyVisible = true;
            if (!config.pauseMenu.elementVisibility.isEmpty()) {
                anyVisible = config.pauseMenu.elementVisibility.values().stream().anyMatch(Boolean::booleanValue);
            }
            if (!anyVisible && !config.pauseMenu.showModSettingsButton) {
                warnings.add("All Pause Menu buttons are hidden; ESC menu may appear empty.");
            }
        }
        for (var entry : config.keySequences.entrySet()) {
            if (entry.getValue().orderedActionKeys.size() < 2) {
                warnings.add("Sequence for " + entry.getValue().keyDisplayName + " has fewer than 2 actions.");
            }
        }
        return warnings;
    }

    public synchronized boolean createBackup(String tag) {
        try {
            if (!Files.exists(configFile)) return false;
            Files.createDirectories(backupDir);
            Files.createDirectories(backgroundsDir);
            Path backup = backupDir.resolve("config-" + tag + "-" + System.currentTimeMillis() + ".json");
            Files.copy(configFile, backup, StandardCopyOption.REPLACE_EXISTING);
            pruneOldBackups(25);
            activityLog.record("Backup", "Created backup (" + tag + ")");
            return true;
        } catch (IOException e) {
            lastError = "Failed to create configuration backup.";
            return false;
        }
    }

    public synchronized boolean save() {
        try {
            Files.createDirectories(configDir);
            if (config.general != null && config.general.autoBackupOnSave && Files.exists(configFile)) {
                createBackup("auto");
            }
            Path tempFile = configDir.resolve("config.json.tmp");
            Files.writeString(tempFile, GSON.toJson(config), StandardCharsets.UTF_8);
            try {
                Files.move(tempFile, configFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, configFile, StandardCopyOption.REPLACE_EXISTING);
            }
            lastSavedAtMs = System.currentTimeMillis();
            hasUnsavedChanges = false;
            lastError = "";
            return true;
        } catch (IOException e) {
            lastError = "Failed to save config.json.";
            ControlCraftClient.LOGGER.error("Failed to save config.json", e);
            return false;
        }
    }

    public synchronized List<String> listProfiles() {
        Set<String> names = new LinkedHashSet<>();
        names.add("Default");
        try {
            Files.createDirectories(profilesDir);
            try (Stream<Path> s = Files.list(profilesDir)) {
                s.filter(p -> p.toString().endsWith(".json"))
                        .map(p -> p.getFileName().toString().replaceFirst("\\.json$", ""))
                        .sorted()
                        .forEach(names::add);
            }
        } catch (IOException ignored) {}
        return new ArrayList<>(names);
    }

    public synchronized boolean saveProfile(String profileName) {
        if (profileName == null || profileName.isBlank()) return false;
        String safe = profileName.trim().replaceAll("[^a-zA-Z0-9_\\- ]", "_");
        if (safe.isEmpty()) return false;
        try {
            Files.createDirectories(profilesDir);
            config.activeProfile = safe;
            Path target = profilesDir.resolve(safe + ".json");
            Files.writeString(target, GSON.toJson(config), StandardCharsets.UTF_8);
            save();
            activityLog.record("Profile", "Saved profile '" + safe + "'");
            return true;
        } catch (IOException e) {
            lastError = "Unable to save profile.";
            return false;
        }
    }

    public synchronized boolean loadProfile(String profileName) {
        if (profileName == null || profileName.isBlank()) return false;
        if ("Default".equalsIgnoreCase(profileName) && !Files.exists(profilesDir.resolve("Default.json"))) {
            config.activeProfile = "Default";
            save();
            activityLog.record("Profile", "Switched to Default profile");
            return true;
        }
        Path target = profilesDir.resolve(profileName + ".json");
        if (!Files.exists(target)) return false;
        try {
            ModConfig loaded = GSON.fromJson(Files.readString(target, StandardCharsets.UTF_8), ModConfig.class);
            if (loaded == null) return false;
            migrateAndValidate(loaded);
            loaded.activeProfile = profileName;
            this.config = loaded;
            save();
            activityLog.record("Profile", "Loaded profile '" + profileName + "'");
            return true;
        } catch (IOException | JsonSyntaxException e) {
            lastError = "Unable to load profile '" + profileName + "'.";
            return false;
        }
    }

    public synchronized boolean deleteProfile(String profileName) {
        if (profileName == null || "Default".equalsIgnoreCase(profileName)) return false;
        try {
            boolean deleted = Files.deleteIfExists(profilesDir.resolve(profileName + ".json"));
            if (deleted) {
                if (profileName.equals(config.activeProfile)) {
                    config.activeProfile = "Default";
                    save();
                }
                activityLog.record("Profile", "Deleted profile '" + profileName + "'");
            }
            return deleted;
        } catch (IOException e) {
            return false;
        }
    }

    public String exportConfigJson() {
        return GSON.toJson(config);
    }

    public synchronized boolean importConfigJson(String json) {
        try {
            ModConfig imported = GSON.fromJson(json, ModConfig.class);
            if (imported == null) return false;
            migrateAndValidate(imported);
            this.config = imported;
            boolean ok = save();
            if (ok) activityLog.record("Config", "Imported configuration from clipboard");
            return ok;
        } catch (JsonSyntaxException e) {
            return false;
        }
    }


    public String exportThemeJson() {
        return GSON.toJson(config.appearance);
    }

    public synchronized boolean importThemeJson(String json) {
        try {
            ModConfig.AppearanceConfig imported = GSON.fromJson(json, ModConfig.AppearanceConfig.class);
            if (imported == null || imported.themePreset == null) return false;
            createBackup("pre-theme-import");
            config.appearance = imported;
            migrateAndValidate(config);
            boolean ok = save();
            if (ok) activityLog.record("Theme", "Imported theme preset from clipboard");
            return ok;
        } catch (JsonSyntaxException e) {
            return false;
        }
    }

    public String exportKeySequencesJson() {
        return GSON.toJson(config.keySequences);
    }

    public synchronized boolean importKeySequencesJson(String json) {
        try {
            java.lang.reflect.Type type = new com.google.gson.reflect.TypeToken<java.util.LinkedHashMap<String, ModConfig.KeySequenceRule>>(){}.getType();
            java.util.Map<String, ModConfig.KeySequenceRule> imported = GSON.fromJson(json, type);
            if (imported == null) return false;
            createBackup("pre-keyseq-import");
            config.keySequences.clear();
            config.keySequences.putAll(imported);
            migrateAndValidate(config);
            boolean ok = save();
            if (ok) activityLog.record("Keybinds", "Imported " + imported.size() + " key sequence rules");
            return ok;
        } catch (Exception e) {
            return false;
        }
    }


    private void pruneOldBackups(int maxBackups) {
        try (Stream<Path> s = Files.list(backupDir)) {
            List<Path> backups = s.filter(f -> f.toString().endsWith(".json"))
                    .sorted((a, b) -> {
                        try { return Files.getLastModifiedTime(b).compareTo(Files.getLastModifiedTime(a)); }
                        catch (IOException e) { return 0; }
                    }).toList();
            for (int i = maxBackups; i < backups.size(); i++) {
                Files.deleteIfExists(backups.get(i));
            }
        } catch (IOException ignored) {}
    }

    public synchronized void recordProfileVersion(String label) {
        ModConfig.ProfileStudioConfig ps = config.profileStudio;
        if (ps == null) return;
        ps.versionHistory.add(0, new ModConfig.ProfileVersionEntry(
                System.currentTimeMillis(),
                label,
                GSON.toJson(ps)
        ));
        while (ps.versionHistory.size() > 10) {
            ps.versionHistory.remove(ps.versionHistory.size() - 1);
        }
        save();
    }

    public synchronized List<String> compareProfiles(String nameA, String nameB) {
        List<String> diffs = new ArrayList<>();
        ModConfig a = loadProfileSnapshot(nameA);
        ModConfig b = loadProfileSnapshot(nameB);
        if (a == null || b == null) {
            diffs.add("Could not load one or both profiles for comparison.");
            return diffs;
        }
        if (a.appearance.themePreset != b.appearance.themePreset)
            diffs.add("Theme: " + a.appearance.themePreset.getDisplayName() + " -> " + b.appearance.themePreset.getDisplayName());
        if (!a.appearance.accentPreset.equals(b.appearance.accentPreset))
            diffs.add("Accent: " + a.appearance.accentPreset + " -> " + b.appearance.accentPreset);
        if (!a.profileStudio.iconPack.equals(b.profileStudio.iconPack))
            diffs.add("Icon Pack: " + a.profileStudio.iconPack + " -> " + b.profileStudio.iconPack);
        if (!a.profileStudio.buttonStyle.equals(b.profileStudio.buttonStyle))
            diffs.add("Button Style: " + a.profileStudio.buttonStyle + " -> " + b.profileStudio.buttonStyle);
        if (!a.profileStudio.sidebarPosition.equals(b.profileStudio.sidebarPosition))
            diffs.add("Sidebar: " + a.profileStudio.sidebarPosition + " -> " + b.profileStudio.sidebarPosition);
        if (!a.hud.activePreset.equals(b.hud.activePreset))
            diffs.add("HUD Preset: " + a.hud.activePreset + " -> " + b.hud.activePreset);
        if (a.keySequences.size() != b.keySequences.size())
            diffs.add("Key Sequences: " + a.keySequences.size() + " -> " + b.keySequences.size());
        if (diffs.isEmpty()) diffs.add("No major differences between '" + nameA + "' and '" + nameB + "'.");
        return diffs;
    }

    private ModConfig loadProfileSnapshot(String name) {
        if (name == null || name.isBlank()) return null;
        if (name.equalsIgnoreCase(config.activeProfile)) return config;
        Path target = profilesDir.resolve(name + ".json");
        if (!Files.exists(target)) return null;
        try {
            ModConfig loaded = GSON.fromJson(Files.readString(target, StandardCharsets.UTF_8), ModConfig.class);
            if (loaded != null) migrateAndValidate(loaded);
            return loaded;
        } catch (Exception e) {
            return null;
        }
    }

    public String loadAiApiKey() {
        try {
            if (!Files.exists(aiSecretsFile)) return "";
            var map = GSON.fromJson(Files.readString(aiSecretsFile, StandardCharsets.UTF_8), java.util.Map.class);
            if (map != null && map.get("apiKey") != null) return String.valueOf(map.get("apiKey")).trim();
        } catch (Exception ignored) {}
        return "";
    }

    public synchronized boolean saveAiApiKey(String apiKey) {
        try {
            Files.createDirectories(configDir);
            java.util.Map<String, String> map = new java.util.LinkedHashMap<>();
            map.put("apiKey", apiKey == null ? "" : apiKey.trim());
            Files.writeString(aiSecretsFile, GSON.toJson(map), StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public synchronized void resetAll() {
        createBackup("pre-reset");
        config = new ModConfig();
        save();
        activityLog.record("Config", "Restored all settings to defaults");
    }
}
