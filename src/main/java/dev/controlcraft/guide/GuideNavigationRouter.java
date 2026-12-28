package dev.controlcraft.guide;

import dev.controlcraft.gui.ColorPickerScreen;
import dev.controlcraft.gui.ControlDashboardScreen;
import dev.controlcraft.gui.EnhancementsScreen;
import dev.controlcraft.gui.HudEditorScreen;
import dev.controlcraft.gui.ItemHotkeysScreen;
import dev.controlcraft.gui.KeybindProfilesScreen;
import dev.controlcraft.gui.ProfileStudioScreen;
import dev.controlcraft.gui.SettingsProfilesScreen;
import dev.controlcraft.gui.SettingsSearchIndex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.Optional;

/**
 * Bidirectional router connecting Help & Guide Center chapters to exact
 * ControlCraft settings screens and vice versa via immutable route IDs.
 */
public final class GuideNavigationRouter {
    private static String lastArrivalLabel = "";
    private static long lastArrivalTimeMs = 0L;

    private GuideNavigationRouter() {}

    public static void openGuideChapter(Screen parent, int chapterNumber) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gui != null) {
            mc.gui.setScreen(new HelpGuideScreen(parent, chapterNumber));
        }
    }

    public static void openRoute(Screen parent, String routeId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gui == null) return;

        Optional<GuideRoute.Target> opt = GuideRoute.resolve(routeId);
        if (opt.isEmpty()) {
            mc.gui.setScreen(new ControlDashboardScreen(parent, SettingsSearchIndex.Section.OVERVIEW));
            return;
        }

        GuideRoute.Target target = opt.get();
        lastArrivalLabel = target.displayPath();
        lastArrivalTimeMs = System.currentTimeMillis();

        switch (target.id()) {
            case GuideRoute.APPEARANCE_COLOR_WHEEL -> mc.gui.setScreen(new ColorPickerScreen(parent));
            case GuideRoute.SETTINGS_PROFILES -> mc.gui.setScreen(new SettingsProfilesScreen(parent));
            case GuideRoute.PROFILE_STUDIO -> mc.gui.setScreen(new ProfileStudioScreen(parent));
            case GuideRoute.KEYBINDS_PROFILES -> mc.gui.setScreen(new KeybindProfilesScreen(parent));
            case GuideRoute.ITEM_HOTKEYS -> mc.gui.setScreen(new ItemHotkeysScreen(parent));
            case GuideRoute.ENHANCEMENTS_ALL -> mc.gui.setScreen(new EnhancementsScreen(parent));
            case GuideRoute.HUD_EDITOR -> mc.gui.setScreen(new HudEditorScreen(parent));
            case GuideRoute.HELP_CENTER -> mc.gui.setScreen(new HelpGuideScreen(parent, 1));
            default -> mc.gui.setScreen(new ControlDashboardScreen(parent, target.section()));
        }
    }

    public static String getActiveArrivalBanner() {
        if (lastArrivalLabel.isEmpty()) return "";
        long age = System.currentTimeMillis() - lastArrivalTimeMs;
        if (age > 4500L) {
            lastArrivalLabel = "";
            return "";
        }
        return lastArrivalLabel;
    }

    public static void clearArrivalBanner() {
        lastArrivalLabel = "";
    }
}
