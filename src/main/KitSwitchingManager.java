package dev.controlcraft.kit;

import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.ControlDashboardScreen;
import dev.controlcraft.gui.KitQuickOverlayScreen;
import dev.controlcraft.gui.KitWheelScreen;
import dev.controlcraft.keybind.KeybindManager;
import dev.controlcraft.notification.NotificationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.List;
import java.util.Optional;

public class KitSwitchingManager {
    private final ConfigManager configManager;
    private final KitManager kitManager;
    private final NotificationManager notificationManager;

    public KitSwitchingManager(ConfigManager configManager, KitManager kitManager, NotificationManager notificationManager) {
        this.configManager = configManager;
        this.kitManager = kitManager;
        this.notificationManager = notificationManager;
    }

    public void handleKeybinds(Minecraft client) {
        if (client.player == null) return;
        while (KeybindManager.OPEN_SETTINGS_KEY.consumeClick()) {
            client.gui.setScreen(new ControlDashboardScreen(client.gui.screen()));
        }
        while (KeybindManager.QUICK_KIT_OVERLAY_KEY.consumeClick()) {
            client.gui.setScreen(new KitQuickOverlayScreen(client.gui.screen()));
        }
        while (KeybindManager.QUICK_WHEEL_KEY.consumeClick()) {
            client.gui.setScreen(new KitWheelScreen(client.gui.screen()));
        }
        while (KeybindManager.QUICK_SWITCH_KIT_KEY.consumeClick()) {
            triggerQuickSwitch();
        }
        while (KeybindManager.NEXT_KIT_KEY.consumeClick()) {
            switchRelative(1);
        }
        while (KeybindManager.PREVIOUS_KIT_KEY.consumeClick()) {
            switchRelative(-1);
        }
    }

    public void triggerQuickSwitch() {
        List<Kit> kits = kitManager.getAllKitsOrdered();
        if (kits.isEmpty()) {
            notificationManager.showError("Kit not found.");
            return;
        }
        ModConfig.KitSwitchingConfig cfg = configManager.getConfig().kitSwitching;
        switch (cfg.mode) {
            case LAST_USED -> {
                Optional<Kit> last = kitManager.getKit(cfg.lastUsedKitId);
                if (last.isPresent()) applyKit(last.get());
                else notificationManager.showError("Kit not found.");
            }
            case SPECIFIC_KIT -> {
                Optional<Kit> specific = kitManager.getKit(cfg.specificKitId);
                if (specific.isPresent()) applyKit(specific.get());
                else notificationManager.showError("Kit not found.");
            }
            case CYCLE, NEXT -> switchRelative(1);
            case PREVIOUS -> switchRelative(-1);
        }
    }

    public void switchRelative(int delta) {
        List<Kit> kits = kitManager.getAllKitsOrdered();
        if (kits.isEmpty()) {
            notificationManager.showError("Kit not found.");
            return;
        }
        ModConfig.KitSwitchingConfig cfg = configManager.getConfig().kitSwitching;
        int currentIndex = -1;
        for (int i = 0; i < kits.size(); i++) {
            if (kits.get(i).id.equals(cfg.lastUsedKitId)) { currentIndex = i; break; }
        }
        int nextIndex = currentIndex < 0
                ? (delta >= 0 ? 0 : kits.size() - 1)
                : Math.floorMod(currentIndex + delta, kits.size());
        applyKit(kits.get(nextIndex));
    }

    public boolean applyKit(Kit kit) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return false;

        if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) {
            MinecraftServer server = mc.getSingleplayerServer();
            server.execute(() -> {
                ServerPlayer serverPlayer = server.getPlayerList().getPlayer(mc.player.getUUID());
                if (serverPlayer != null) applyToServerPlayer(serverPlayer, kit);
            });
            configManager.getConfig().kitSwitching.lastUsedKitId = kit.id;
            configManager.save();
            notificationManager.showKitSwitched(kit.name, kit.iconItemId);
            return true;
        }

        if (mc.player.isCreative() && mc.gameMode != null) {
            applyCreativeMultiplayer(mc, kit);
            configManager.getConfig().kitSwitching.lastUsedKitId = kit.id;
            configManager.save();
            notificationManager.showKitSwitched(kit.name, kit.iconItemId);
            return true;
        }

        notificationManager.showError("Kit switching is not supported on multiplayer Survival servers.");
        return false;
    }

    private void applyToServerPlayer(ServerPlayer player, Kit kit) {
        Inventory inv = player.getInventory();
        inv.clearContent();
        for (KitItemEntry entry : kit.hotbar) {
            if (entry.slot >= 0 && entry.slot < 9) inv.setItem(entry.slot, buildItemStack(player, entry));
        }
        for (KitItemEntry entry : kit.mainInventory) {
            if (entry.slot >= 9 && entry.slot < 36) inv.setItem(entry.slot, buildItemStack(player, entry));
        }
        EquipmentSlot[] armorSlots = { EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD };
        for (KitItemEntry entry : kit.armor) {
            if (entry.slot >= 0 && entry.slot < armorSlots.length) player.setItemSlot(armorSlots[entry.slot], buildItemStack(player, entry));
        }
        if (kit.offhand != null) player.setItemSlot(EquipmentSlot.OFFHAND, buildItemStack(player, kit.offhand));
        player.containerMenu.broadcastChanges();
    }

    private void applyCreativeMultiplayer(Minecraft mc, Kit kit) {
        if (mc.gameMode == null || mc.player == null) return;
        for (int i = 0; i < 36; i++) {
            mc.gameMode.handleCreativeModeItemAdd(ItemStack.EMPTY, i < 9 ? 36 + i : i);
        }
        for (int slot = 5; slot <= 8; slot++) {
            mc.gameMode.handleCreativeModeItemAdd(ItemStack.EMPTY, slot);
        }
        mc.gameMode.handleCreativeModeItemAdd(ItemStack.EMPTY, 45);
        for (KitItemEntry entry : kit.hotbar) {
            if (entry.slot >= 0 && entry.slot < 9) mc.gameMode.handleCreativeModeItemAdd(buildItemStack(mc.player, entry), 36 + entry.slot);
        }
        for (KitItemEntry entry : kit.mainInventory) {
            if (entry.slot >= 9 && entry.slot < 36) mc.gameMode.handleCreativeModeItemAdd(buildItemStack(mc.player, entry), entry.slot);
        }
        for (KitItemEntry entry : kit.armor) {
            if (entry.slot >= 0 && entry.slot < 4) mc.gameMode.handleCreativeModeItemAdd(buildItemStack(mc.player, entry), 8 - entry.slot);
        }
        if (kit.offhand != null) mc.gameMode.handleCreativeModeItemAdd(buildItemStack(mc.player, kit.offhand), 45);
    }

    public static ItemStack buildPreviewStack(KitItemEntry entry) {
        Identifier id = Identifier.tryParse(entry.itemId);
        Item item = id != null ? BuiltInRegistries.ITEM.getValue(id) : Items.AIR;
        if (item == Items.AIR) return ItemStack.EMPTY;
        int count = Math.max(1, Math.min(item.getDefaultMaxStackSize(), entry.count));
        ItemStack stack = new ItemStack(item, count);
        if (entry.customName != null && !entry.customName.isBlank()) {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(entry.customName));
        }
        return stack;
    }

    private ItemStack buildItemStack(Player player, KitItemEntry entry) {
        ItemStack stack = buildPreviewStack(entry);
        if (stack.isEmpty()) return stack;
        if (entry.enchantments != null && !entry.enchantments.isEmpty()) {
            var registryLookup = player.level().registryAccess().lookup(Registries.ENCHANTMENT);
            if (registryLookup.isPresent()) {
                var enchRegistry = registryLookup.get();
                for (var e : entry.enchantments.entrySet()) {
                    Identifier enchId = Identifier.tryParse(e.getKey());
                    if (enchId != null) {
                        Optional<Holder.Reference<Enchantment>> holder = enchRegistry.get(ResourceKey.create(Registries.ENCHANTMENT, enchId));
                        holder.ifPresent(h -> stack.enchant(h, Math.max(1, e.getValue())));
                    }
                }
            }
        }
        return stack;
    }
}
