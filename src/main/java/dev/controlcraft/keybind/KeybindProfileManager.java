package dev.controlcraft.keybind;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;
import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Manages unlimited independent Keybind Profiles.
 * Default always exists and cannot be deleted; new profiles always start as a full copy of Default.
 * Includes deterministic Conflict Cleanup Preview + Confirmation + Undo.
 */
public class KeybindProfileManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    public static final String DEFAULT_PROFILE = "Default";

    public record CleanupAction(String actionName, String oldKey, String newKey) {}

    private final Path profilesDir;
    private Map<String, String> lastCleanupUndoSnapshot;

    public KeybindProfileManager(Path profilesDir) {
        this.profilesDir = profilesDir;
    }

    private String sanitize(String name) {
        if (name == null) return "";
        return name.trim().replaceAll("[^a-zA-Z0-9_\\- ]", "_");
    }

    public void ensureDefaultProfileExists() {
        try {
            Files.createDirectories(profilesDir);
            Path defFile = profilesDir.resolve(DEFAULT_PROFILE + ".json");
            if (!Files.exists(defFile)) {
                ModConfig.KeybindProfileData data = captureCurrentBindings(DEFAULT_PROFILE);
                Files.writeString(defFile, GSON.toJson(data), StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {}
    }

    public List<String> listProfiles() {
        ensureDefaultProfileExists();
        Set<String> names = new LinkedHashSet<>();
        names.add(DEFAULT_PROFILE);
        try (Stream<Path> s = Files.list(profilesDir)) {
            s.filter(p -> p.toString().endsWith(".json"))
                    .map(p -> p.getFileName().toString().replaceFirst("\\.json$", ""))
                    .sorted()
                    .forEach(names::add);
        } catch (IOException ignored) {}
        return new ArrayList<>(names);
    }

    public ModConfig.KeybindProfileData captureCurrentBindings(String name) {
        ModConfig.KeybindProfileData data = new ModConfig.KeybindProfileData();
        data.name = sanitize(name).isEmpty() ? DEFAULT_PROFILE : sanitize(name);
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && mc.options.keyMappings != null) {
            for (KeyMapping km : mc.options.keyMappings) {
                data.bindings.put(km.getName(), km.saveString());
            }
        }
        if (ControlCraftClient.getConfigManager() != null) {
            Map<String, List<String>> extras = ControlCraftClient.getConfigManager().getConfig().multiKeyBindings;
            if (extras != null) {
                for (var e : extras.entrySet()) {
                    data.multiKeyBindings.put(e.getKey(), new ArrayList<>(e.getValue()));
                }
            }
        }
        data.updatedAtMs = System.currentTimeMillis();
        return data;
    }

    public ModConfig.KeybindProfileData loadProfileData(String name) {
        ensureDefaultProfileExists();
        String safe = sanitize(name);
        if (safe.isEmpty()) safe = DEFAULT_PROFILE;
        Path file = profilesDir.resolve(safe + ".json");
        if (!Files.exists(file)) return null;
        try {
            ModConfig.KeybindProfileData data = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), ModConfig.KeybindProfileData.class);
            if (data != null) {
                if (data.bindings == null) data.bindings = new LinkedHashMap<>();
                if (data.multiKeyBindings == null) data.multiKeyBindings = new LinkedHashMap<>();
                if (data.name == null || data.name.isBlank()) data.name = safe;
            }
            return data;
        } catch (Exception e) {
            return null;
        }
    }

    public boolean saveProfileData(ModConfig.KeybindProfileData data) {
        if (data == null) return false;
        String safe = sanitize(data.name);
        if (safe.isEmpty()) return false;
        data.name = safe;
        data.updatedAtMs = System.currentTimeMillis();
        try {
            Files.createDirectories(profilesDir);
            Files.writeString(profilesDir.resolve(safe + ".json"), GSON.toJson(data), StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Creates a new profile that ALWAYS starts as a complete copy of Default. */
    public boolean createFromDefault(String newName) {
        ensureDefaultProfileExists();
        String safe = sanitize(newName);
        if (safe.isEmpty() || safe.equalsIgnoreCase(DEFAULT_PROFILE)) return false;
        if (Files.exists(profilesDir.resolve(safe + ".json"))) return false;

        ModConfig.KeybindProfileData base = loadProfileData(DEFAULT_PROFILE);
        if (base == null || base.bindings.isEmpty()) {
            base = captureCurrentBindings(DEFAULT_PROFILE);
            saveProfileData(base);
        }
        ModConfig.KeybindProfileData copy = new ModConfig.KeybindProfileData();
        copy.name = safe;
        copy.bindings = new LinkedHashMap<>(base.bindings);
        for (var e : base.multiKeyBindings.entrySet()) {
            copy.multiKeyBindings.put(e.getKey(), new ArrayList<>(e.getValue()));
        }
        copy.createdAtMs = System.currentTimeMillis();
        copy.updatedAtMs = copy.createdAtMs;
        return saveProfileData(copy);
    }

    public boolean duplicateProfile(String sourceName, String targetName) {
        String safeTarget = sanitize(targetName);
        if (safeTarget.isEmpty() || Files.exists(profilesDir.resolve(safeTarget + ".json"))) return false;
        ModConfig.KeybindProfileData src = loadProfileData(sourceName);
        if (src == null) return false;
        src.name = safeTarget;
        src.createdAtMs = System.currentTimeMillis();
        return saveProfileData(src);
    }

    public boolean renameProfile(String oldName, String newName) {
        String safeOld = sanitize(oldName);
        String safeNew = sanitize(newName);
        if (safeOld.equalsIgnoreCase(DEFAULT_PROFILE) || safeNew.isEmpty() || safeNew.equalsIgnoreCase(DEFAULT_PROFILE)) {
            return false;
        }
        Path oldFile = profilesDir.resolve(safeOld + ".json");
        Path newFile = profilesDir.resolve(safeNew + ".json");
        if (!Files.exists(oldFile) || Files.exists(newFile)) return false;
        ModConfig.KeybindProfileData data = loadProfileData(safeOld);
        if (data == null) return false;
        data.name = safeNew;
        if (!saveProfileData(data)) return false;
        try { Files.deleteIfExists(oldFile); } catch (IOException ignored) {}
        if (ControlCraftClient.getConfigManager().getConfig().activeKeybindProfile.equalsIgnoreCase(safeOld)) {
            ControlCraftClient.getConfigManager().getConfig().activeKeybindProfile = safeNew;
            ControlCraftClient.getConfigManager().save();
        }
        return true;
    }

    public boolean deleteProfile(String name) {
        String safe = sanitize(name);
        if (safe.isEmpty() || safe.equalsIgnoreCase(DEFAULT_PROFILE)) return false;
        try {
            boolean deleted = Files.deleteIfExists(profilesDir.resolve(safe + ".json"));
            if (deleted && ControlCraftClient.getConfigManager().getConfig().activeKeybindProfile.equalsIgnoreCase(safe)) {
                switchProfile(DEFAULT_PROFILE);
            }
            return deleted;
        } catch (IOException e) {
            return false;
        }
    }

    public boolean switchProfile(String targetName) {
        ModConfig.KeybindProfileData data = loadProfileData(targetName);
        if (data == null) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && mc.options.keyMappings != null) {
            for (KeyMapping km : mc.options.keyMappings) {
                String savedKey = data.bindings.get(km.getName());
                if (savedKey != null && !savedKey.isBlank()) {
                    try {
                        km.setKey(InputConstants.getKey(savedKey));
                    } catch (Exception ignored) {}
                }
            }
            KeyMapping.resetMapping();
            mc.options.save();
        }
        if (ControlCraftClient.getConfigManager() != null) {
            ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
            cfg.activeKeybindProfile = data.name;
            cfg.multiKeyBindings = new LinkedHashMap<>();
            for (var e : data.multiKeyBindings.entrySet()) {
                cfg.multiKeyBindings.put(e.getKey(), new ArrayList<>(e.getValue()));
            }
            ControlCraftClient.getConfigManager().save();
        }
        return true;
    }

    public void saveActiveProfileSnapshot() {
        String active = ControlCraftClient.getConfigManager().getConfig().activeKeybindProfile;
        saveProfileData(captureCurrentBindings(active));
    }

    public void restoreDefaultBindings() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.options.keyMappings == null) return;
        for (KeyMapping km : mc.options.keyMappings) {
            km.setKey(km.getDefaultKey());
        }
        KeyMapping.resetMapping();
        mc.options.save();
        ControlCraftClient.getConfigManager().getConfig().multiKeyBindings.clear();
        ControlCraftClient.getConfigManager().getConfig().activeKeybindProfile = DEFAULT_PROFILE;
        ControlCraftClient.getConfigManager().save();
        saveProfileData(captureCurrentBindings(DEFAULT_PROFILE));
    }

    public String exportProfileJson(String name) {
        ModConfig.KeybindProfileData data = loadProfileData(name);
        return data == null ? "" : GSON.toJson(data);
    }

    public boolean importProfileJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) return false;
        try {
            ModConfig.KeybindProfileData parsed = GSON.fromJson(rawJson, ModConfig.KeybindProfileData.class);
            if (parsed == null || parsed.name == null || parsed.name.isBlank() || parsed.bindings == null || parsed.bindings.isEmpty()) {
                return false;
            }
            if (parsed.multiKeyBindings == null) parsed.multiKeyBindings = new LinkedHashMap<>();
            String safe = sanitize(parsed.name);
            if (safe.equalsIgnoreCase(DEFAULT_PROFILE)) safe = "Imported_" + System.currentTimeMillis() % 10000;
            parsed.name = safe;
            return saveProfileData(parsed);
        } catch (Exception e) {
            return false;
        }
    }

    /** Computes a deterministic conflict cleanup preview (keeps the first binding on each shared key, marks duplicates Unassigned). */
    public List<CleanupAction> buildCleanupPreview() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.options.keyMappings == null) return List.of();
        Map<String, List<KeyMapping>> grouped = new LinkedHashMap<>();
        for (KeyMapping km : mc.options.keyMappings) {
            if (km.isUnbound()) continue;
            grouped.computeIfAbsent(km.saveString(), k -> new ArrayList<>()).add(km);
        }
        List<CleanupAction> actions = new ArrayList<>();
        for (var e : grouped.entrySet()) {
            List<KeyMapping> list = e.getValue();
            if (list.size() < 2) continue;
            // Keep the first action bound; move duplicate/conflicting assignments to Unassigned
            for (int i = 1; i < list.size(); i++) {
                KeyMapping km = list.get(i);
                actions.add(new CleanupAction(km.getName(), e.getKey(), "Unassigned"));
            }
        }
        return actions;
    }

    public int applyCleanupPreview(List<CleanupAction> actions) {
        if (actions == null || actions.isEmpty()) return 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.options.keyMappings == null) return 0;

        // Capture undo snapshot first
        lastCleanupUndoSnapshot = new LinkedHashMap<>();
        for (KeyMapping km : mc.options.keyMappings) {
            lastCleanupUndoSnapshot.put(km.getName(), km.saveString());
        }

        Set<String> toUnbind = new LinkedHashSet<>();
        for (CleanupAction a : actions) toUnbind.add(a.actionName());

        int count = 0;
        for (KeyMapping km : mc.options.keyMappings) {
            if (toUnbind.contains(km.getName())) {
                km.setKey(InputConstants.UNKNOWN);
                count++;
            }
        }
        KeyMapping.resetMapping();
        mc.options.save();
        saveActiveProfileSnapshot();
        return count;
    }

    public boolean canUndoCleanup() {
        return lastCleanupUndoSnapshot != null && !lastCleanupUndoSnapshot.isEmpty();
    }

    public boolean undoLastCleanup() {
        if (!canUndoCleanup()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.options.keyMappings == null) return false;
        for (KeyMapping km : mc.options.keyMappings) {
            String prev = lastCleanupUndoSnapshot.get(km.getName());
            if (prev != null) {
                try {
                    km.setKey(InputConstants.getKey(prev));
                } catch (Exception ignored) {}
            }
        }
        KeyMapping.resetMapping();
        mc.options.save();
        lastCleanupUndoSnapshot = null;
        saveActiveProfileSnapshot();
        return true;
    }
}
