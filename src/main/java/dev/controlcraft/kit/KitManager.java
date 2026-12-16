package dev.controlcraft.kit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ConfigManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

public class KitManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final ConfigManager configManager;
    private final Map<String, Kit> kitsById = new LinkedHashMap<>();
    private final Map<String, Kit> templatesById = new LinkedHashMap<>();

    public KitManager(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public synchronized void loadAllKits() {
        kitsById.clear();
        templatesById.clear();
        loadDir(configManager.getKitsDir(), kitsById);
        loadDir(configManager.getTemplatesDir(), templatesById);
        normalizeOrderIndices();
    }

    private void loadDir(Path dir, Map<String, Kit> targetMap) {
        try {
            Files.createDirectories(dir);
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(p -> p.toString().endsWith(".json")).forEach(f -> loadSingleKitFile(f, targetMap));
            }
        } catch (IOException e) {
            ControlCraftClient.LOGGER.error("Failed to list directory: {}", dir, e);
        }
    }

    private void loadSingleKitFile(Path file, Map<String, Kit> targetMap) {
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            Kit kit = GSON.fromJson(raw, Kit.class);
            if (kit == null || kit.id == null || kit.id.isBlank()) return;
            if (kit.name == null || kit.name.isBlank()) kit.name = "Unnamed Kit";
            if (kit.description == null) kit.description = "";
            if (kit.notes == null) kit.notes = "";
            if (kit.category == null || kit.category.isBlank()) kit.category = "General";
            if (kit.iconItemId == null || kit.iconItemId.isBlank()) kit.iconItemId = "minecraft:chest";
            if (kit.tags == null) kit.tags = new ArrayList<>();
            if (kit.hotbar == null) kit.hotbar = new ArrayList<>();
            if (kit.mainInventory == null) kit.mainInventory = new ArrayList<>();
            if (kit.armor == null) kit.armor = new ArrayList<>();
            targetMap.put(kit.id, kit);
        } catch (IOException | JsonSyntaxException e) {
            ControlCraftClient.LOGGER.error("Corrupted kit file skipped safely: {}", file.getFileName(), e);
        }
    }

    public synchronized List<Kit> getAllKitsOrdered() {
        List<Kit> list = new ArrayList<>(kitsById.values());
        list.sort(Comparator.comparingInt((Kit k) -> k.orderIndex).thenComparing(k -> k.name));
        return list;
    }

    public synchronized List<Kit> getAllTemplatesOrdered() {
        List<Kit> list = new ArrayList<>(templatesById.values());
        list.sort(Comparator.comparing(k -> k.name));
        return list;
    }

    public synchronized List<String> getAllCategories() {
        Set<String> cats = new LinkedHashSet<>();
        cats.add("All");
        cats.add("Favorites");
        for (Kit k : getAllKitsOrdered()) {
            if (k.category != null && !k.category.isBlank()) {
                cats.add(k.category);
            }
        }
        return new ArrayList<>(cats);
    }

    public synchronized Optional<Kit> getKit(String id) {
        if (id == null || id.isBlank()) return Optional.empty();
        return Optional.ofNullable(kitsById.get(id));
    }

    public synchronized Kit createKit(String name) {
        Kit kit = new Kit();
        kit.id = UUID.randomUUID().toString();
        kit.name = (name == null || name.isBlank()) ? "Kit " + (kitsById.size() + 1) : name.trim();
        kit.orderIndex = kitsById.size();
        kit.updatedAt = System.currentTimeMillis();
        kitsById.put(kit.id, kit);
        saveKit(kit);
        configManager.getActivityLog().record("Kit", "Created Kit '" + kit.name + "'");
        return kit;
    }

    public synchronized Optional<Kit> createKitFromPlayerInventory(String name) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return Optional.empty();
        Kit kit = createKit(name);
        Inventory inv = player.getInventory();

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (!stack.isEmpty()) {
                kit.hotbar.add(toEntry(slot, stack));
                if (kit.iconItemId.equals("minecraft:chest")) {
                    kit.iconItemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                }
            }
        }
        for (int slot = 9; slot < 36; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (!stack.isEmpty()) kit.mainInventory.add(toEntry(slot, stack));
        }
        EquipmentSlot[] armorSlots = { EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD };
        for (int i = 0; i < armorSlots.length; i++) {
            ItemStack stack = player.getItemBySlot(armorSlots[i]);
            if (!stack.isEmpty()) kit.armor.add(toEntry(i, stack));
        }
        ItemStack offhandStack = player.getOffhandItem();
        if (!offhandStack.isEmpty()) kit.offhand = toEntry(0, offhandStack);

        return saveKit(kit) ? Optional.of(kit) : Optional.empty();
    }

    public synchronized Optional<Kit> saveAsTemplate(String kitId) {
        Kit src = kitsById.get(kitId);
        if (src == null) return Optional.empty();
        Kit tpl = src.copyWithNewId(src.name + " Template", 0);
        tpl.kitType = "TEMPLATE";
        templatesById.put(tpl.id, tpl);
        if (writeKitToDir(configManager.getTemplatesDir(), tpl)) {
            configManager.getActivityLog().record("Template", "Saved template '" + tpl.name + "'");
            return Optional.of(tpl);
        }
        return Optional.empty();
    }

    public synchronized Optional<Kit> createKitFromTemplate(String templateId) {
        Kit tpl = templatesById.get(templateId);
        if (tpl == null) return Optional.empty();
        String baseName = tpl.name.replace(" Template", "").trim();
        Kit kit = tpl.copyWithNewId(baseName + " #" + (kitsById.size() + 1), kitsById.size());
        kit.kitType = "INVENTORY_LOADOUT";
        kitsById.put(kit.id, kit);
        if (saveKit(kit)) {
            configManager.getActivityLog().record("Kit", "Created '" + kit.name + "' from template");
            return Optional.of(kit);
        }
        return Optional.empty();
    }

    public synchronized boolean deleteTemplate(String templateId) {
        Kit removed = templatesById.remove(templateId);
        if (removed == null) return false;
        try {
            Files.deleteIfExists(configManager.getTemplatesDir().resolve(templateId + ".json"));
        } catch (IOException ignored) {}
        configManager.getActivityLog().record("Template", "Deleted template '" + removed.name + "'");
        return true;
    }

    private KitItemEntry toEntry(int slot, ItemStack stack) {
        KitItemEntry entry = new KitItemEntry();
        entry.slot = slot;
        entry.itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        entry.count = stack.getCount();
        if (stack.has(DataComponents.CUSTOM_NAME)) {
            entry.customName = stack.getHoverName().getString();
        }
        ItemEnchantments enchants = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (var objEntry : enchants.entrySet()) {
            Holder<Enchantment> holder = objEntry.getKey();
            holder.unwrapKey().ifPresent(key -> entry.enchantments.put(key.identifier().toString(), objEntry.getIntValue()));
        }
        return entry;
    }

    public synchronized boolean saveKit(Kit kit) {
        if (kit == null || kit.id == null || kit.id.isBlank()) return false;
        kit.updatedAt = System.currentTimeMillis();
        kitsById.put(kit.id, kit);
        return writeKitToDir(configManager.getKitsDir(), kit);
    }

    private boolean writeKitToDir(Path dir, Kit kit) {
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(kit.id + ".json");
            Path temp = dir.resolve(kit.id + ".json.tmp");
            Files.writeString(temp, GSON.toJson(kit), StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            ControlCraftClient.LOGGER.error("Unable to save Kit: {}", kit.name, e);
            return false;
        }
    }

    public synchronized boolean deleteKit(String id) {
        Kit removed = kitsById.remove(id);
        if (removed == null) return false;
        try {
            Files.deleteIfExists(configManager.getKitsDir().resolve(id + ".json"));
        } catch (IOException ignored) {}
        if (id.equals(configManager.getConfig().kitSwitching.lastUsedKitId)) {
            configManager.getConfig().kitSwitching.lastUsedKitId = "";
            configManager.save();
        }
        if (id.equals(configManager.getConfig().kitSwitching.specificKitId)) {
            configManager.getConfig().kitSwitching.specificKitId = "";
            configManager.save();
        }
        normalizeOrderIndices();
        configManager.getActivityLog().record("Kit", "Deleted Kit '" + removed.name + "'");
        return true;
    }


    public synchronized Optional<Kit> cloneKit(String id, String newName) {
        Kit source = kitsById.get(id);
        if (source == null) return Optional.empty();
        String finalName = (newName == null || newName.isBlank()) ? (source.name + " (Clone)") : newName.trim();
        Kit copy = source.copyWithNewId(finalName, kitsById.size());
        if (saveKit(copy)) {
            configManager.getActivityLog().record("Kit", "Cloned Kit '" + source.name + "' as '" + finalName + "'");
            return Optional.of(copy);
        }
        return Optional.empty();
    }

    public synchronized Optional<Kit> pickRandomKit() {
        List<Kit> all = getAllKitsOrdered();
        if (all.isEmpty()) return Optional.empty();
        List<String> poolIds = configManager.getConfig().kitSwitching.randomizerPoolIds;
        List<Kit> pool = new ArrayList<>();
        if (poolIds != null && !poolIds.isEmpty()) {
            for (Kit k : all) {
                if (poolIds.contains(k.id)) pool.add(k);
            }
        }
        if (pool.isEmpty()) pool = all;
        int idx = new java.util.Random().nextInt(pool.size());
        return Optional.of(pool.get(idx));
    }

    public void setCategoryColor(String category, int colorArgb) {
        if (category == null || category.isBlank()) return;
        if (colorArgb == 0) configManager.getConfig().categoryColors.remove(category);
        else configManager.getConfig().categoryColors.put(category, colorArgb);
        configManager.save();
    }

    public int getCategoryColor(String category, int fallbackAccent) {
        if (category == null) return fallbackAccent;
        return configManager.getConfig().categoryColors.getOrDefault(category, fallbackAccent);
    }

    public synchronized Optional<Kit> duplicateKit(String id) {
        Kit source = kitsById.get(id);
        if (source == null) return Optional.empty();
        Kit copy = source.copyWithNewId(source.name + " (Copy)", kitsById.size());
        if (saveKit(copy)) {
            configManager.getActivityLog().record("Kit", "Duplicated Kit '" + source.name + "'");
            return Optional.of(copy);
        }
        return Optional.empty();
    }

    public synchronized Optional<Kit> importKitFromJson(String json) {
        try {
            Kit imported = GSON.fromJson(json, Kit.class);
            if (imported == null || imported.name == null || imported.name.isBlank()) return Optional.empty();
            imported.id = UUID.randomUUID().toString();
            imported.orderIndex = kitsById.size();
            if (imported.hotbar == null) imported.hotbar = new ArrayList<>();
            if (imported.mainInventory == null) imported.mainInventory = new ArrayList<>();
            if (imported.armor == null) imported.armor = new ArrayList<>();
            if (saveKit(imported)) {
                configManager.getActivityLog().record("Kit", "Imported Kit '" + imported.name + "'");
                return Optional.of(imported);
            }
            return Optional.empty();
        } catch (JsonSyntaxException e) {
            return Optional.empty();
        }
    }

    public String exportKitToJson(Kit kit) {
        return GSON.toJson(kit);
    }

    public synchronized void moveKit(String id, int delta) {
        List<Kit> ordered = getAllKitsOrdered();
        int idx = -1;
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).id.equals(id)) { idx = i; break; }
        }
        if (idx < 0) return;
        int targetIdx = idx + delta;
        if (targetIdx < 0 || targetIdx >= ordered.size()) return;
        Kit moved = ordered.remove(idx);
        ordered.add(targetIdx, moved);
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).orderIndex = i;
            saveKit(ordered.get(i));
        }
    }

    private void normalizeOrderIndices() {
        List<Kit> ordered = getAllKitsOrdered();
        for (int i = 0; i < ordered.size(); i++) ordered.get(i).orderIndex = i;
    }
}
