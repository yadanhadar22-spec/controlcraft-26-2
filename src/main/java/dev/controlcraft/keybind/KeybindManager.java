package dev.controlcraft.keybind;

import com.mojang.blaze3d.platform.InputConstants;
import dev.controlcraft.ControlCraftClient;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class KeybindManager {
    public static final KeyMapping.Category MAIN_CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(ControlCraftClient.MOD_ID, "main")
    );

    public static KeyMapping QUICK_SWITCH_KIT_KEY;
    public static KeyMapping QUICK_KIT_OVERLAY_KEY;
    public static KeyMapping QUICK_WHEEL_KEY;
    public static KeyMapping NEXT_KIT_KEY;
    public static KeyMapping PREVIOUS_KIT_KEY;
    public static KeyMapping OPEN_SETTINGS_KEY;
    public static KeyMapping CANCEL_SEQUENCE_KEY;
    public static KeyMapping HIDE_ALL_WIDGETS_KEY;

    private final Set<String> recentlyChanged = new LinkedHashSet<>();

    public void registerModKeybinds() {
        QUICK_SWITCH_KIT_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.controlcraft.quick_switch_kit", InputConstants.Type.KEYSYM, InputConstants.KEY_R, MAIN_CATEGORY));
        QUICK_KIT_OVERLAY_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.controlcraft.quick_kit_overlay", InputConstants.Type.KEYSYM, InputConstants.KEY_K, MAIN_CATEGORY));
        QUICK_WHEEL_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.controlcraft.quick_wheel", InputConstants.Type.KEYSYM, InputConstants.KEY_V, MAIN_CATEGORY));
        NEXT_KIT_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.controlcraft.next_kit", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), MAIN_CATEGORY));
        PREVIOUS_KIT_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.controlcraft.previous_kit", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), MAIN_CATEGORY));
        OPEN_SETTINGS_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.controlcraft.open_settings", InputConstants.Type.KEYSYM, InputConstants.KEY_O, MAIN_CATEGORY));
        CANCEL_SEQUENCE_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.controlcraft.cancel_sequence", InputConstants.Type.KEYSYM, InputConstants.KEY_END, MAIN_CATEGORY));
        HIDE_ALL_WIDGETS_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.controlcraft.hide_all_widgets", InputConstants.Type.KEYSYM, InputConstants.KEY_HOME, MAIN_CATEGORY));
    }

    public void markRecentlyChanged(String keyName) {
        recentlyChanged.add(keyName);
    }

    public boolean isRecentlyChanged(String keyName) {
        return recentlyChanged.contains(keyName);
    }

    public void resetKeybindToDefault(KeyMapping mapping) {
        mapping.setKey(mapping.getDefaultKey());
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        markRecentlyChanged(mapping.getName());
    }

    public List<KeyMapping> getAllKeyMappings() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options == null || mc.options.keyMappings == null) return List.of();
        return List.of(mc.options.keyMappings);
    }

    public Map<String, List<KeyMapping>> detectConflicts() {
        Map<String, List<KeyMapping>> grouped = new LinkedHashMap<>();
        for (KeyMapping mapping : getAllKeyMappings()) {
            if (mapping.isUnbound()) continue;
            grouped.computeIfAbsent(mapping.saveString(), k -> new ArrayList<>()).add(mapping);
        }
        Map<String, List<KeyMapping>> conflicts = new LinkedHashMap<>();
        for (var entry : grouped.entrySet()) {
            if (entry.getValue().size() >= 2) conflicts.put(entry.getKey(), entry.getValue());
        }
        return conflicts;
    }

    public List<KeyMapping> getActionsForKeyId(String keyId) {
        List<KeyMapping> result = new ArrayList<>();
        for (KeyMapping mapping : getAllKeyMappings()) {
            if (!mapping.isUnbound() && mapping.saveString().equals(keyId)) result.add(mapping);
        }
        return result;
    }

    public KeyMapping findByTranslationKey(String translationKey) {
        for (KeyMapping mapping : getAllKeyMappings()) {
            if (mapping.getName().equals(translationKey)) return mapping;
        }
        return null;
    }
}
