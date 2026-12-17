package dev.controlcraft.hud;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.keybind.KeySequenceManager;
import dev.controlcraft.kit.Kit;
import dev.controlcraft.kit.KitManager;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class HudOverlayManager {
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath(ControlCraftClient.MOD_ID, "hud_widgets");
    private static ItemStack defaultChestIcon;

private static ItemStack getDefaultChestIcon() {
    if (defaultChestIcon == null) {
        defaultChestIcon = new ItemStack(Items.CHEST);
    }
    return defaultChestIcon;
}
    private static final Map<String, ItemStack> ICON_STACK_CACHE = new HashMap<>();

    private final ConfigManager configManager;
    private final KitManager kitManager;

    public HudOverlayManager(ConfigManager configManager, KitManager kitManager) {
        this.configManager = configManager;
        this.kitManager = kitManager;
    }

    public void registerHudRenderer() {
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS,
                HUD_ID,
                (graphics, deltaTracker) -> render(graphics)
        );
    }

    private static ItemStack resolveCachedIcon(String itemId) {
        if (itemId == null || itemId.isBlank()) return getDefaultChestIcon();
        if (ICON_STACK_CACHE.size() > 128) ICON_STACK_CACHE.clear();
        return ICON_STACK_CACHE.computeIfAbsent(itemId, key -> {
            Identifier id = Identifier.tryParse(key);
            if (id != null) {
                Item item = BuiltInRegistries.ITEM.getValue(id);
                if (item != Items.AIR) return new ItemStack(item);
            }
            return getDefaultChestIcon();
        });
    }

    public void applyPreset(String preset) {
        ModConfig.HudConfig hud = configManager.getConfig().hud;
        hud.activePreset = preset;
        switch (preset) {
            case "MINIMAL" -> {
                hud.enabled = true;
                hud.contextualHudOnly = true;
                hud.activeKitWidget = new ModConfig.HudWidgetRect(8, 8, 145, 28, true, 1.0f);
                hud.sequenceProgressWidget = new ModConfig.HudWidgetRect(8, 40, 165, 32, true, 1.0f);
                hud.smartSuggestionWidget = new ModConfig.HudWidgetRect(8, 76, 185, 28, false, 1.0f);
            }
            case "STREAMER" -> {
                hud.enabled = true;
                hud.contextualHudOnly = false;
                hud.activeKitWidget = new ModConfig.HudWidgetRect(10, 10, 175, 34, true, 1.0f);
                hud.sequenceProgressWidget = new ModConfig.HudWidgetRect(10, 50, 195, 38, true, 1.0f);
                hud.smartSuggestionWidget = new ModConfig.HudWidgetRect(10, 94, 210, 32, true, 1.0f);
            }
            default -> { // TACTICAL
                hud.enabled = true;
                hud.contextualHudOnly = false;
                hud.activeKitWidget = new ModConfig.HudWidgetRect(8, 8, 160, 32, true, 1.0f);
                hud.sequenceProgressWidget = new ModConfig.HudWidgetRect(8, 46, 185, 38, true, 1.0f);
                hud.smartSuggestionWidget = new ModConfig.HudWidgetRect(8, 90, 210, 34, true, 1.0f);
            }
        }
        configManager.save();
    }

    private void render(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null) return;
        ModConfig.HudConfig hud = configManager.getConfig().hud;
        if (!hud.enabled) return;

        Font font = mc.font;
        int accent = ControlTheme.getAccent();

        // 1. Active Kit Display HUD
        if (hud.activeKitWidget.visible) {
            String activeId = configManager.getConfig().kitSwitching.lastUsedKitId;
            Optional<Kit> activeKit = kitManager.getKit(activeId);
            if (activeKit.isPresent() || !hud.contextualHudOnly) {
                renderActiveKitWidget(g, font, hud.activeKitWidget, activeKit.orElse(null), accent);
            }
        }

        // 2. Key Sequence Progress HUD
        if (hud.sequenceProgressWidget.visible && configManager.getConfig().sequenceSettings.highlightActiveSequenceHud) {
            List<KeySequenceManager.ActiveSequenceProgress> active = ControlCraftClient.getKeySequenceManager().getActiveSequences();
            if (!active.isEmpty()) {
                renderSequenceWidget(g, font, hud.sequenceProgressWidget, active.get(0), accent);
            }
        }

        // 3. Smart Suggestion Banner HUD
        if (hud.smartSuggestionWidget.visible && ControlCraftClient.getSmartFeaturesManager() != null) {
            String sug = ControlCraftClient.getSmartFeaturesManager().getCurrentSuggestionText();
            if (!sug.isEmpty()) {
                renderSuggestionWidget(g, font, hud.smartSuggestionWidget, sug, accent);
            }
        }
    }

    public static void renderActiveKitWidget(GuiGraphicsExtractor g, Font font, ModConfig.HudWidgetRect rect, Kit kit, int accent) {
        int catColor = kit != null && kit.categoryColor != 0 ? kit.categoryColor : accent;
        UiRenderer.drawBeveledPanel(g, rect.x, rect.y, rect.width, rect.height, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.85f), catColor);
        g.fill(rect.x + 1, rect.y + 1, rect.x + 4, rect.y + rect.height - 1, catColor);

        ItemStack icon = kit != null ? resolveCachedIcon(kit.iconItemId) : getDefaultChestIcon();
        g.item(icon, rect.x + 8, rect.y + (rect.height - 16) / 2);

        String title = kit != null ? kit.name : "No Active Kit";
        String sub = kit != null ? (kit.category + " • " + kit.getTotalItemEntries() + " items") : "Press R or V to equip";
        g.text(font, Component.literal(font.plainSubstrByWidth(title, rect.width - 34)), rect.x + 28, rect.y + 5, ControlTheme.TEXT_PRIMARY, false);
        g.text(font, Component.literal(font.plainSubstrByWidth(sub, rect.width - 34)), rect.x + 28, rect.y + 17, ControlTheme.TEXT_SECONDARY, false);
    }

    public static void renderSequenceWidget(GuiGraphicsExtractor g, Font font, ModConfig.HudWidgetRect rect,
                                            KeySequenceManager.ActiveSequenceProgress prog, int accent) {
        UiRenderer.drawBeveledPanel(g, rect.x, rect.y, rect.width, rect.height, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.88f), ControlTheme.ACCENT_PURPLE);
        String loopStr = prog.maxLoops() <= 0 ? ("Loop " + prog.currentLoop() + "/∞") : ("Loop " + prog.currentLoop() + "/" + prog.maxLoops());
        String header = "[" + prog.keyDisplayName() + "] Step " + prog.stepIndex() + "/" + prog.totalSteps() + " • " + loopStr;
        g.text(font, Component.literal(font.plainSubstrByWidth(header, rect.width - 12)), rect.x + 6, rect.y + 5, ControlTheme.ACCENT_PURPLE, false);
        g.text(font, Component.literal(font.plainSubstrByWidth(prog.currentActionName(), rect.width - 12)), rect.x + 6, rect.y + 16, ControlTheme.TEXT_PRIMARY, false);

        int barX = rect.x + 6;
        int barY = rect.y + rect.height - 7;
        int barW = rect.width - 12;
        g.fill(barX, barY, barX + barW, barY + 3, 0xFF10131A);
        int fillW = (int) (barW * (prog.stepIndex() / (double) Math.max(1, prog.totalSteps())));
        g.fill(barX, barY, barX + fillW, barY + 3, accent);
    }

    public static void renderSuggestionWidget(GuiGraphicsExtractor g, Font font, ModConfig.HudWidgetRect rect, String text, int accent) {
        UiRenderer.drawBeveledPanel(g, rect.x, rect.y, rect.width, rect.height, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.88f), ControlTheme.ACCENT_EMERALD);
        g.text(font, Component.literal("SMART SUGGESTION"), rect.x + 6, rect.y + 5, ControlTheme.ACCENT_EMERALD, false);
        g.text(font, Component.literal(font.plainSubstrByWidth(text, rect.width - 12)), rect.x + 6, rect.y + 17, ControlTheme.TEXT_PRIMARY, false);
    }
}
