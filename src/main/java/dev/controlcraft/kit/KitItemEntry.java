package dev.controlcraft.kit;

import java.util.LinkedHashMap;
import java.util.Map;

public class KitItemEntry {
    public int slot;
    public String itemId = "minecraft:air";
    public int count = 1;
    public String customName = "";
    public Map<String, Integer> enchantments = new LinkedHashMap<>();

    public KitItemEntry() {}

    public KitItemEntry(int slot, String itemId, int count) {
        this.slot = slot;
        this.itemId = itemId;
        this.count = count;
    }

    public KitItemEntry copy() {
        KitItemEntry copy = new KitItemEntry();
        copy.slot = this.slot;
        copy.itemId = this.itemId;
        copy.count = this.count;
        copy.customName = this.customName;
        copy.enchantments = new LinkedHashMap<>(this.enchantments);
        return copy;
    }
}
