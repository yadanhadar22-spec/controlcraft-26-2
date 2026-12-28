package dev.controlcraft.keybind;

import com.mojang.blaze3d.platform.InputConstants;
import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.mixin.KeyMappingAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Supports assigning multiple keyboard or mouse inputs to the same action
 * (e.g. U + Left Mouse Button for Attack/Destroy).
 * Fair-play compliant: forwards manual press/release events only, never auto-clicks or repeats attacks.
 */
public class MultiKeyBindingManager {
    public List<String> getExtraBindings(String actionName) {
        if (ControlCraftClient.getConfigManager() == null || actionName == null) return List.of();
        List<String> list = ControlCraftClient.getConfigManager().getConfig().multiKeyBindings.get(actionName);
        return list == null ? List.of() : Collections.unmodifiableList(list);
    }

    public boolean addExtraBinding(String actionName, String keySaveString) {
        if (actionName == null || actionName.isBlank() || keySaveString == null || keySaveString.isBlank()) return false;
        if ("key.keyboard.unknown".equals(keySaveString)) return false;
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        List<String> list = cfg.multiKeyBindings.computeIfAbsent(actionName, k -> new ArrayList<>());
        if (list.contains(keySaveString)) return false;
        list.add(keySaveString);
        ControlCraftClient.getConfigManager().save();
        if (ControlCraftClient.getKeybindProfileManager() != null) {
            ControlCraftClient.getKeybindProfileManager().saveActiveProfileSnapshot();
        }
        return true;
    }

    public boolean removeExtraBinding(String actionName, String keySaveString) {
        if (actionName == null || keySaveString == null) return false;
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        List<String> list = cfg.multiKeyBindings.get(actionName);
        if (list == null) return false;
        boolean removed = list.remove(keySaveString);
        if (list.isEmpty()) cfg.multiKeyBindings.remove(actionName);
        if (removed) {
            ControlCraftClient.getConfigManager().save();
            if (ControlCraftClient.getKeybindProfileManager() != null) {
                ControlCraftClient.getKeybindProfileManager().saveActiveProfileSnapshot();
            }
        }
        return removed;
    }

    public int countTotalExtraBindings() {
        if (ControlCraftClient.getConfigManager() == null) return 0;
        int total = 0;
        for (List<String> l : ControlCraftClient.getConfigManager().getConfig().multiKeyBindings.values()) {
            total += l.size();
        }
        return total;
    }

    /**
     * Forwards a manual press/release event to any KeyMapping that has this input listed as an extra binding.
     * Strictly 1:1 manual forwarding — never creates repeated clicks or automated actions.
     */
    public void forwardManualInput(String keySaveString, boolean pressed, boolean isInitialPress) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.gui.screen() != null) return;
        Map<String, List<String>> map = ControlCraftClient.getConfigManager().getConfig().multiKeyBindings;
        if (map == null || map.isEmpty()) return;

        for (var entry : map.entrySet()) {
            if (!entry.getValue().contains(keySaveString)) continue;
            for (KeyMapping km : mc.options.keyMappings) {
                if (!km.getName().equals(entry.getKey())) continue;
                km.setDown(pressed);
                if (pressed && isInitialPress && km instanceof KeyMappingAccessor acc) {
                    acc.controlcraft$setClickCount(acc.controlcraft$getClickCount() + 1);
                }
                break;
            }
        }
    }

    public static String formatKeyLabel(String saveString) {
        if (saveString == null || saveString.isBlank() || "key.keyboard.unknown".equals(saveString)) {
            return "Unassigned";
        }
        try {
            return InputConstants.getKey(saveString).getDisplayName().getString();
        } catch (Exception e) {
            return saveString;
        }
    }
}
