package dev.controlcraft;

import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.enchantment.EnchantmentManager;
import dev.controlcraft.gui.ControlDashboardScreen;
import dev.controlcraft.gui.SettingsSearchIndex;
import dev.controlcraft.hud.HudOverlayManager;
import dev.controlcraft.keybind.ItemHotkeyManager;
import dev.controlcraft.keybind.KeySequenceManager;
import dev.controlcraft.keybind.KeybindManager;
import dev.controlcraft.keybind.KeybindProfileManager;
import dev.controlcraft.keybind.MultiKeyBindingManager;
import dev.controlcraft.kit.KitManager;
import dev.controlcraft.kit.KitSwitchingManager;
import dev.controlcraft.notification.ControlCraftSounds;
import dev.controlcraft.notification.NotificationManager;
import dev.controlcraft.pause.PauseMenuModule;
import dev.controlcraft.smart.SmartFeaturesManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ControlCraftClient implements ClientModInitializer {
    public static final String MOD_ID = "controlcraft";
    public static final Logger LOGGER = LoggerFactory.getLogger("ControlCraft");

    private static ConfigManager configManager;
    private static PauseMenuModule pauseMenuModule;
    private static KitManager kitManager;
    private static KitSwitchingManager kitSwitchingManager;
    private static KeybindManager keybindManager;
    private static KeybindProfileManager keybindProfileManager;
    private static MultiKeyBindingManager multiKeyBindingManager;
    private static ItemHotkeyManager itemHotkeyManager;
    private static KeySequenceManager keySequenceManager;
    private static NotificationManager notificationManager;
    private static EnchantmentManager enchantmentManager;
    private static HudOverlayManager hudOverlayManager;
    private static SmartFeaturesManager smartFeaturesManager;

    @Override
    public void onInitializeClient() {
        LOGGER.info("Initializing ControlCraft 6.0 for Minecraft 26.2");

        ControlCraftSounds.initialize();
        configManager = new ConfigManager();
        configManager.load();

        notificationManager = new NotificationManager(configManager);
        pauseMenuModule = new PauseMenuModule(configManager);
        kitManager = new KitManager(configManager);
        kitManager.loadAllKits();

        enchantmentManager = new EnchantmentManager(configManager);
        kitSwitchingManager = new KitSwitchingManager(configManager, kitManager, notificationManager);
        keybindManager = new KeybindManager();
        keybindProfileManager = new KeybindProfileManager(configManager.getKeybindProfilesDir());
        multiKeyBindingManager = new MultiKeyBindingManager();
        itemHotkeyManager = new ItemHotkeyManager(configManager, notificationManager);
        keySequenceManager = new KeySequenceManager(configManager, keybindManager, notificationManager);
        hudOverlayManager = new HudOverlayManager(configManager, kitManager);
        smartFeaturesManager = new SmartFeaturesManager(configManager, kitManager, kitSwitchingManager, notificationManager);

        keybindManager.registerModKeybinds();
        notificationManager.registerHudRenderer();
        hudOverlayManager.registerHudRenderer();

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof KeyBindsScreen) {
                int conflicts = keybindManager.detectConflicts().size();
                String label = conflicts > 0
                        ? "ControlCraft Sequences (" + conflicts + " Shared)"
                        : "ControlCraft Sequences";
                Button seqButton = Button.builder(
                        Component.literal(label),
                        btn -> client.gui.setScreen(new ControlDashboardScreen(screen, SettingsSearchIndex.Section.KEYBINDS))
                ).bounds(8, 8, 185, 20).build();
                Screens.getWidgets(screen).add(seqButton);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (configManager.getConfig().sequenceSettings.autoResetOnWorldExit) {
                keySequenceManager.resetAllRuntimeState();
            }
            if (itemHotkeyManager != null) {
                itemHotkeyManager.resetCycleState();
            }
        });
    }

    private void onClientTick(Minecraft client) {
        notificationManager.tick();
        keySequenceManager.tick(client);
        kitSwitchingManager.handleKeybinds(client);
        smartFeaturesManager.tick(client);
        while (KeybindManager.HIDE_ALL_WIDGETS_KEY != null && KeybindManager.HIDE_ALL_WIDGETS_KEY.consumeClick()) {
            var hud = configManager.getConfig().hud;
            hud.globalWidgetsHidden = !hud.globalWidgetsHidden;
            configManager.save();
            notificationManager.showInfo(hud.globalWidgetsHidden
                    ? "All ControlCraft widgets hidden."
                    : "ControlCraft widgets restored.");
        }
    }

    public static ConfigManager getConfigManager() { return configManager; }
    public static PauseMenuModule getPauseMenuModule() { return pauseMenuModule; }
    public static KitManager getKitManager() { return kitManager; }
    public static KitSwitchingManager getKitSwitchingManager() { return kitSwitchingManager; }
    public static KeybindManager getKeybindManager() { return keybindManager; }
    public static KeybindProfileManager getKeybindProfileManager() { return keybindProfileManager; }
    public static MultiKeyBindingManager getMultiKeyBindingManager() { return multiKeyBindingManager; }
    public static ItemHotkeyManager getItemHotkeyManager() { return itemHotkeyManager; }
    public static KeySequenceManager getKeySequenceManager() { return keySequenceManager; }
    public static NotificationManager getNotificationManager() { return notificationManager; }
    public static EnchantmentManager getEnchantmentManager() { return enchantmentManager; }
    public static HudOverlayManager getHudOverlayManager() { return hudOverlayManager; }
    public static SmartFeaturesManager getSmartFeaturesManager() { return smartFeaturesManager; }
}
