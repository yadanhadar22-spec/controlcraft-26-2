package dev.controlcraft.gui.theme;

import dev.controlcraft.ControlCraftClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class ResourceAssets {
    private ResourceAssets() {}

    public static final Identifier LOGO = tex("textures/icons/logo.png");
    public static final Identifier DASHBOARD_HEADER = tex("textures/gui/dashboard_header.png");
    public static final Identifier PANEL_FRAME = tex("textures/gui/panel_frame.png");
    public static final Identifier SLOT_FRAME = tex("textures/gui/slot_frame.png");
    public static final Identifier TIMELINE_NODE = tex("textures/gui/timeline_node.png");
    public static final Identifier TOAST_FRAME = tex("textures/gui/toast_frame.png");

    public static final Identifier BG_GRID = tex("textures/backgrounds/bg_grid.png");
    public static final Identifier BG_NEBULA = tex("textures/backgrounds/bg_nebula.png");
    public static final Identifier HUD_WIDGET_FRAME = tex("textures/gui/hud_widget_frame.png");
    public static final Identifier WHEEL_RING = tex("textures/gui/wheel_ring.png");
    public static final Identifier ICON_ENCHANT = tex("textures/icons/icon_enchant.png");
    public static final Identifier ICON_HUD = tex("textures/icons/icon_hud.png");
    public static final Identifier ICON_SMART = tex("textures/icons/icon_smart.png");
    public static final Identifier ICON_TOOLS = tex("textures/icons/icon_tools.png");
    public static final Identifier PULSE_STRIP = tex("textures/animations/pulse_strip.png");

    public static final Identifier ICON_OVERVIEW = tex("textures/icons/icon_overview.png");
    public static final Identifier ICON_PAUSE = tex("textures/icons/icon_pause.png");
    public static final Identifier ICON_KITS = tex("textures/icons/icon_kits.png");
    public static final Identifier ICON_SWITCHING = tex("textures/icons/icon_switching.png");
    public static final Identifier ICON_KEYBINDS = tex("textures/icons/icon_keybinds.png");
    public static final Identifier ICON_SEQUENCES = tex("textures/icons/icon_sequences.png");
    public static final Identifier ICON_NOTIFICATIONS = tex("textures/icons/icon_notifications.png");
    public static final Identifier ICON_APPEARANCE = tex("textures/icons/icon_appearance.png");
    public static final Identifier ICON_PROFILES = tex("textures/icons/icon_profiles.png");
    public static final Identifier ICON_ADVANCED = tex("textures/icons/icon_advanced.png");

    public static final Identifier ICON_STAR = tex("textures/icons/icon_star.png");
    public static final Identifier ICON_WARNING = tex("textures/icons/icon_warning.png");
    public static final Identifier ICON_CHECK = tex("textures/icons/icon_check.png");

    public static final Identifier KIT_PVP = tex("textures/kits/kit_pvp.png");
    public static final Identifier KIT_BUILDER = tex("textures/kits/kit_builder.png");
    public static final Identifier KIT_MINER = tex("textures/kits/kit_miner.png");
    public static final Identifier KIT_EXPLORER = tex("textures/kits/kit_explorer.png");
    public static final Identifier KIT_REDSTONE = tex("textures/kits/kit_redstone.png");
    public static final Identifier KIT_SURVIVAL = tex("textures/kits/kit_survival.png");

    private static Identifier tex(String path) {
        return Identifier.fromNamespaceAndPath(ControlCraftClient.MOD_ID, path);
    }

    public static void drawIcon(GuiGraphicsExtractor g, Identifier texture, int x, int y) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0f, 0.0f, 16, 16, 16, 16);
    }

    public static void drawTexture(GuiGraphicsExtractor g, Identifier texture, int x, int y, int w, int h, int texW, int texH) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0f, 0.0f, w, h, texW, texH);
    }

    public static void drawAnimatedPulse(GuiGraphicsExtractor g, int x, int y) {
        int frame = ControlTheme.animationsEnabled()
                ? (int) ((System.currentTimeMillis() / 220L) % 4L)
                : 0;
        g.blit(RenderPipelines.GUI_TEXTURED, PULSE_STRIP, x, y, 0.0f, frame * 16.0f, 16, 16, 16, 64);
    }

    public static Identifier resolveCategoryBadge(String category) {
        if (category == null) return KIT_SURVIVAL;
        return switch (category.toLowerCase()) {
            case "pvp", "combat" -> KIT_PVP;
            case "building" -> KIT_BUILDER;
            case "mining" -> KIT_MINER;
            case "redstone" -> KIT_REDSTONE;
            case "explorer", "nether" -> KIT_EXPLORER;
            default -> KIT_SURVIVAL;
        };
    }
}
