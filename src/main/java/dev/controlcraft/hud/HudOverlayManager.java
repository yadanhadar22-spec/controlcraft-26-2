package dev.controlcraft.hud;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.enhancements.EnhancementRegistry;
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
        Font font = mc.font;
        int accent = ControlTheme.getAccent();

        if (hud.globalWidgetsHidden) {
            if (hud.showHiddenIndicator) {
                g.fill(6, 6, 66, 18, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
                g.text(font, Component.literal("CC Hidden"), 10, 8, ControlTheme.TEXT_MUTED, false);
            }
            return;
        }
        if (!hud.enabled) return;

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

        // 4. Lightweight Fair-Play Informational Enhancement Readouts (only when toggled ON)
        renderInfoEnhancementHud(g, mc, font, accent);
    }

    private void renderInfoEnhancementHud(GuiGraphicsExtractor g, Minecraft mc, Font font, int accent) {
        if (mc.player == null || mc.level == null) return;
        int y = 8;
        int x = mc.getWindow().getGuiScaledWidth() - 152;
        if (EnhancementRegistry.isEnabled("wld_coords")) {
            String txt = String.format("XYZ: %.0f / %.0f / %.0f", mc.player.getX(), mc.player.getY(), mc.player.getZ());
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal(txt), x + 4, y + 3, ControlTheme.TEXT_PRIMARY, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("wld_dim")) {
            String dim = mc.level.dimension().identifier().getPath().toUpperCase(java.util.Locale.ROOT);
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal("DIM: " + dim), x + 4, y + 3, accent, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("wld_light")) {
            int light = mc.level.getMaxLocalRawBrightness(mc.player.blockPosition());
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal("Light: " + light), x + 4, y + 3, ControlTheme.TEXT_SECONDARY, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("wld_weather")) {
            String w = mc.level.isThundering() ? "Thunder" : (mc.level.isRaining() ? "Rain" : "Clear");
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal("Weather: " + w), x + 4, y + 3, ControlTheme.TEXT_SECONDARY, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("wld_time")) {
            long t = mc.level.getOverworldClockTime() % 24000L;
            String phase = (t < 12541L || t > 23460L) ? "Day" : "Night";
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal("Time: " + phase + " (" + t + ")"), x + 4, y + 3, ControlTheme.TEXT_SECONDARY, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("mov_sprint") && mc.player.isSprinting()) {
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal("State: SPRINTING"), x + 4, y + 3, ControlTheme.SUCCESS, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("mov_sneak") && mc.player.isShiftKeyDown()) {
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal("State: SNEAKING"), x + 4, y + 3, ControlTheme.WARNING, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("mov_dir")) {
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal("Facing: " + mc.player.getDirection().getName().toUpperCase(java.util.Locale.ROOT)), x + 4, y + 3, accent, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("cmb_totem_warn")) {
            int totems = 0;
            for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
                var st = mc.player.getInventory().getItem(i);
                if (st.is(Items.TOTEM_OF_UNDYING)) totems += st.getCount();
            }
            g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.bgPanel(), 0.72f));
            g.text(font, Component.literal("Totems: " + totems), x + 4, y + 3, totems > 0 ? ControlTheme.SUCCESS : ControlTheme.ERROR, false);
            y += 15;
        }
        if (EnhancementRegistry.isEnabled("cmb_low_hp")) {
            float pct = (mc.player.getHealth() / Math.max(1.0f, mc.player.getMaxHealth())) * 100.0f;
            if (pct <= EnhancementRegistry.getThreshold("cmb_low_hp")) {
                g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.ERROR, 0.35f));
                g.text(font, Component.literal(String.format("LOW HP: %.0f%%", pct)), x + 4, y + 3, ControlTheme.ERROR, false);
                y += 15;
            }
        }
        if (EnhancementRegistry.isEnabled("inv_full_warning")) {
            int free = mc.player.getInventory().getFreeSlot();
            if (free == -1) {
                g.fill(x, y, x + 144, y + 13, ControlTheme.withAlpha(ControlTheme.WARNING, 0.35f));
                g.text(font, Component.literal("Inventory Full!"), x + 4, y + 3, ControlTheme.WARNING, false);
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
