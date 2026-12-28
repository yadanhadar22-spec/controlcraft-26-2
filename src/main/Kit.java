package dev.controlcraft.kit;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class Kit {
    public String id = UUID.randomUUID().toString();
    public String name = "New Kit";
    public String description = "";
    public String notes = "";
    public String category = "General";
    public int categoryColor = 0; // 0 = use category default or accent
    public String iconItemId = "minecraft:chest";
    public boolean favorite = false;
    public List<String> tags = new ArrayList<>();
    public int orderIndex = 0;
    public String kitType = "INVENTORY_LOADOUT";
    public List<KitItemEntry> hotbar = new ArrayList<>();
    public List<KitItemEntry> mainInventory = new ArrayList<>();
    public List<KitItemEntry> armor = new ArrayList<>();
    public KitItemEntry offhand = null;
    public long updatedAt = System.currentTimeMillis();

    public Kit copyWithNewId(String newName, int newOrderIndex) {
        Kit copy = new Kit();
        copy.id = UUID.randomUUID().toString();
        copy.name = newName;
        copy.description = this.description;
        copy.notes = this.notes;
        copy.category = this.category;
        copy.categoryColor = this.categoryColor;
        copy.iconItemId = this.iconItemId;
        copy.favorite = this.favorite;
        copy.tags = new ArrayList<>(this.tags);
        copy.orderIndex = newOrderIndex;
        copy.kitType = this.kitType;
        copy.updatedAt = System.currentTimeMillis();
        for (KitItemEntry e : this.hotbar) copy.hotbar.add(e.copy());
        for (KitItemEntry e : this.mainInventory) copy.mainInventory.add(e.copy());
        for (KitItemEntry e : this.armor) copy.armor.add(e.copy());
        copy.offhand = this.offhand != null ? this.offhand.copy() : null;
        return copy;
    }

    public int getTotalItemEntries() {
        return hotbar.size() + mainInventory.size() + armor.size() + (offhand != null ? 1 : 0);
    }
}
