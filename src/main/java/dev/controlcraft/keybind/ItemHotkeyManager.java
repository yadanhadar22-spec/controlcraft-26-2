package dev.controlcraft.keybind;

import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.notification.NotificationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Fair-play Item Hotkey Manager.
 * Searches the live Minecraft item registry (including modded items) and binds
 * keyboard/mouse inputs to select an EXISTING item already in the player's Hotbar (slots 0..8).
 *
 * Strictly fair-play:
 *  - NEVER automatically uses, throws, eats, places, or attacks with items.
 *  - NEVER moves items from main inventory into the hotbar.
 *  - Supports multiple items per key (manual sequential cycle) and multiple keys per item.
 */
public class ItemHotkeyManager {
    public record RegistryItemInfo(String id, String namespace, String displayName, Item item) {}

    private final ConfigManager configManager;
    private final NotificationManager notificationManager;
    private final Map<String, Integer> cycleIndexByKey = new HashMap<>();
    private List<RegistryItemInfo> cachedRegistry = null;

    public ItemHotkeyManager(ConfigManager configManager, NotificationManager notificationManager) {
        this.configManager = configManager;
        this.notificationManager = notificationManager;
    }

    public List<RegistryItemInfo> getAllRegisteredItems() {
        if (cachedRegistry != null && !cachedRegistry.isEmpty()) return cachedRegistry;
        List<RegistryItemInfo> list = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (id == null) continue;
            String displayName = new ItemStack(item).getHoverName().getString();
            list.add(new RegistryItemInfo(id.toString(), id.getNamespace(), displayName, item));
        }
        list.sort(Comparator.comparing(RegistryItemInfo::displayName, String.CASE_INSENSITIVE_ORDER));
        cachedRegistry = list;
        return cachedRegistry;
    }

    public List<RegistryItemInfo> searchItems(String query, int limit) {
        List<RegistryItemInfo> all = getAllRegisteredItems();
        if (query == null || query.isBlank()) {
            return all.subList(0, Math.min(limit, all.size()));
        }
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<RegistryItemInfo> matches = new ArrayList<>();
        for (RegistryItemInfo info : all) {
            if (info.displayName().toLowerCase(Locale.ROOT).contains(q)
                    || info.id().toLowerCase(Locale.ROOT).contains(q)
                    || info.namespace().toLowerCase(Locale.ROOT).contains(q)) {
                matches.add(info);
                if (matches.size() >= limit) break;
            }
        }
        return matches;
    }

    public List<ModConfig.ItemHotkeyBinding> getAllBindings() {
        List<ModConfig.ItemHotkeyBinding> list = configManager.getConfig().itemHotkeys;
        if (list == null) {
            configManager.getConfig().itemHotkeys = new ArrayList<>();
            return configManager.getConfig().itemHotkeys;
        }
        return list;
    }

    public List<ModConfig.ItemHotkeyBinding> getBindingsForKey(String keyName) {
        List<ModConfig.ItemHotkeyBinding> result = new ArrayList<>();
        for (ModConfig.ItemHotkeyBinding b : getAllBindings()) {
            if (b.enabled && keyName.equals(b.keyName)) {
                result.add(b);
            }
        }
        result.sort(Comparator.comparingInt(b -> b.orderIndex));
        return result;
    }

    public void addBinding(String itemId, String keyName, String missingBehavior) {
        if (itemId == null || itemId.isBlank() || keyName == null || keyName.isBlank()) return;
        int nextOrder = getBindingsForKey(keyName).size();
        ModConfig.ItemHotkeyBinding b = new ModConfig.ItemHotkeyBinding(itemId, keyName, nextOrder);
        b.missingBehavior = "NOTIFY".equalsIgnoreCase(missingBehavior) ? "NOTIFY" : "SILENT";
        getAllBindings().add(b);
        configManager.save();
    }

    public void removeBinding(String id) {
        getAllBindings().removeIf(b -> b.id.equals(id));
        normalizeOrders();
        configManager.save();
    }

    public void moveBinding(String id, int delta) {
        List<ModConfig.ItemHotkeyBinding> all = getAllBindings();
        ModConfig.ItemHotkeyBinding target = null;
        for (ModConfig.ItemHotkeyBinding b : all) {
            if (b.id.equals(id)) { target = b; break; }
        }
        if (target == null) return;
        List<ModConfig.ItemHotkeyBinding> group = getBindingsForKey(target.keyName);
        int idx = -1;
        for (int i = 0; i < group.size(); i++) {
            if (group.get(i).id.equals(id)) { idx = i; break; }
        }
        int newIdx = idx + delta;
        if (idx < 0 || newIdx < 0 || newIdx >= group.size()) return;
        ModConfig.ItemHotkeyBinding other = group.get(newIdx);
        int tmp = target.orderIndex;
        target.orderIndex = other.orderIndex;
        other.orderIndex = tmp;
        if (target.orderIndex == other.orderIndex) {
            target.orderIndex = newIdx;
            other.orderIndex = idx;
        }
        configManager.save();
    }

    public void toggleMissingBehavior(String id) {
        for (ModConfig.ItemHotkeyBinding b : getAllBindings()) {
            if (b.id.equals(id)) {
                b.missingBehavior = "NOTIFY".equalsIgnoreCase(b.missingBehavior) ? "SILENT" : "NOTIFY";
                configManager.save();
                return;
            }
        }
    }

    private void normalizeOrders() {
        Map<String, Integer> counters = new HashMap<>();
        List<ModConfig.ItemHotkeyBinding> all = new ArrayList<>(getAllBindings());
        all.sort(Comparator.comparingInt(b -> b.orderIndex));
        for (ModConfig.ItemHotkeyBinding b : all) {
            int next = counters.getOrDefault(b.keyName, 0);
            b.orderIndex = next;
            counters.put(b.keyName, next + 1);
        }
    }

    /**
     * Handles a single manual key or mouse button press.
     * Selects the matching item in the player's Hotbar (slots 0..8) without using/throwing it.
     */
    public boolean handleManualPress(String keyName) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null) return false;
        List<ModConfig.ItemHotkeyBinding> bindings = getBindingsForKey(keyName);
        if (bindings.isEmpty()) return false;

        int idx = cycleIndexByKey.getOrDefault(keyName, 0) % bindings.size();
        ModConfig.ItemHotkeyBinding chosen = bindings.get(idx);
        cycleIndexByKey.put(keyName, (idx + 1) % bindings.size());

        return selectHotbarItem(mc, chosen);
    }

    private boolean selectHotbarItem(Minecraft mc, ModConfig.ItemHotkeyBinding binding) {
        if (mc.player == null) return false;
        Identifier targetId = Identifier.tryParse(binding.itemId);
        if (targetId == null) return false;
        Item targetItem = BuiltInRegistries.ITEM.getValue(targetId);
        if (targetItem == Items.AIR) return false;

        Inventory inv = mc.player.getInventory();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack st = inv.getItem(slot);
            if (!st.isEmpty() && st.getItem() == targetItem) {
                inv.setSelectedSlot(slot);
                return true;
            }
        }

        // Item not found in Hotbar — never move inventory items, never pick wrong slot
        boolean notify = "NOTIFY".equalsIgnoreCase(binding.missingBehavior)
                || configManager.getConfig().notifications.showMissingItemToast;
        if (notify && notificationManager != null) {
            String name = new ItemStack(targetItem).getHoverName().getString();
            notificationManager.showInfo("Not in hotbar: " + name);
        }
        return false;
    }

    public void resetCycleState() {
        cycleIndexByKey.clear();
    }

    public static String prettifyKeyName(String keyName) {
        if (keyName == null || keyName.isBlank()) return "Unassigned";
        return keyName
                .replace("key.keyboard.", "")
                .replace("key.mouse.", "MOUSE ")
                .toUpperCase(Locale.ROOT);
    }
}
