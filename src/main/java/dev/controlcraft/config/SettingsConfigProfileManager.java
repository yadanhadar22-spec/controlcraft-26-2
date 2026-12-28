package dev.controlcraft.config;

import dev.controlcraft.ControlCraftClient;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

/**
 * High-level manager for Global ControlCraft Settings Configurations.
 * Intentionally kept distinct from:
 *  - Minecraft Item Kits (KitManager)
 *  - Keybind Profiles (KeybindProfileManager)
 *  - Visual Profiles (ProfileStudioScreen)
 */
public final class SettingsConfigProfileManager {
    private SettingsConfigProfileManager() {}

    public static List<String> listAll() {
        return ControlCraftClient.getConfigManager().listProfiles();
    }

    public static String getActiveName() {
        return ControlCraftClient.getConfigManager().getConfig().activeProfile;
    }

    public static boolean saveCurrentAs(String name, String description) {
        if (name == null || name.isBlank()) return false;
        String clean = name.trim();
        ConfigManager cm = ControlCraftClient.getConfigManager();
        cm.createBackup("before_save_" + sanitize(clean));
        if (description != null && !description.isBlank()) {
            cm.getConfig().settingsProfileDescriptions.put(clean, description.trim());
        }
        return cm.saveProfile(clean);
    }

    public static boolean overwrite(String name) {
        if (name == null || name.isBlank()) return false;
        ConfigManager cm = ControlCraftClient.getConfigManager();
        cm.createBackup("before_overwrite_" + sanitize(name));
        return cm.saveProfile(name);
    }

    public static boolean load(String name) {
        if (name == null || name.isBlank()) return false;
        ConfigManager cm = ControlCraftClient.getConfigManager();
        cm.createBackup("before_load_" + sanitize(name));
        return cm.loadProfile(name);
    }

    public static boolean duplicate(String sourceName, String newName) {
        if (sourceName == null || newName == null || sourceName.isBlank() || newName.isBlank()) return false;
        ConfigManager cm = ControlCraftClient.getConfigManager();
        try {
            Path src = cm.getProfilesDir().resolve(sanitize(sourceName) + ".json");
            Path dst = cm.getProfilesDir().resolve(sanitize(newName) + ".json");
            if (!Files.exists(src)) return false;
            Files.copy(src, dst);
            String desc = cm.getConfig().settingsProfileDescriptions.get(sourceName);
            if (desc != null) {
                cm.getConfig().settingsProfileDescriptions.put(newName.trim(), desc + " (Copy)");
                cm.save();
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean rename(String oldName, String newName) {
        if (oldName == null || newName == null || oldName.isBlank() || newName.isBlank()) return false;
        if (oldName.equals(newName)) return true;
        ConfigManager cm = ControlCraftClient.getConfigManager();
        try {
            Path src = cm.getProfilesDir().resolve(sanitize(oldName) + ".json");
            Path dst = cm.getProfilesDir().resolve(sanitize(newName) + ".json");
            if (!Files.exists(src) || Files.exists(dst)) return false;
            Files.move(src, dst);
            String desc = cm.getConfig().settingsProfileDescriptions.remove(oldName);
            if (desc != null) cm.getConfig().settingsProfileDescriptions.put(newName.trim(), desc);
            if (oldName.equals(cm.getConfig().activeProfile)) {
                cm.getConfig().activeProfile = newName.trim();
            }
            cm.save();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean delete(String name) {
        if (name == null || name.isBlank()) return false;
        ConfigManager cm = ControlCraftClient.getConfigManager();
        cm.createBackup("before_delete_" + sanitize(name));
        cm.getConfig().settingsProfileDescriptions.remove(name);
        return cm.deleteProfile(name);
    }

    public static String exportBase64() {
        String json = ControlCraftClient.getConfigManager().exportConfigJson();
        return Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    public static boolean importFromJsonOrBase64(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String trimmed = raw.trim();
        String json = trimmed;
        if (!trimmed.startsWith("{")) {
            try {
                byte[] decoded = Base64.getDecoder().decode(trimmed);
                json = new String(decoded, StandardCharsets.UTF_8).trim();
            } catch (IllegalArgumentException ignored) {
                return false;
            }
        }
        if (!json.startsWith("{") || !json.endsWith("}")) return false;
        ConfigManager cm = ControlCraftClient.getConfigManager();
        cm.createBackup("before_import");
        return cm.importConfigJson(json);
    }

    public static List<String> compare(String nameA, String nameB) {
        return ControlCraftClient.getConfigManager().compareProfiles(nameA, nameB);
    }

    public static void restoreDefaults() {
        ConfigManager cm = ControlCraftClient.getConfigManager();
        cm.createBackup("before_factory_reset");
        cm.resetAll();
    }

    private static String sanitize(String raw) {
        return raw.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
