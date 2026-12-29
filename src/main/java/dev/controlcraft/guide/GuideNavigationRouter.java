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

        String id = target.id();
        if (GuideRoute.APPEARANCE_COLOR_WHEEL.equals(id)) {
            mc.gui.setScreen(new ColorPickerScreen(parent));
        } else if (GuideRoute.SETTINGS_PROFILES.equals(id)) {
            mc.gui.setScreen(new SettingsProfilesScreen(parent));
        } else if (GuideRoute.PROFILE_STUDIO.equals(id)) {
            mc.gui.setScreen(new ProfileStudioScreen(parent));
        } else if (GuideRoute.KEYBINDS_PROFILES.equals(id)) {
            mc.gui.setScreen(new KeybindProfilesScreen(parent));
        } else if (GuideRoute.ITEM_HOTKEYS.equals(id)) {
            mc.gui.setScreen(new ItemHotkeysScreen(parent));
        } else if (GuideRoute.ENHANCEMENTS_ALL.equals(id)) {
            mc.gui.setScreen(new EnhancementsScreen(parent));
        } else if (GuideRoute.HUD_EDITOR.equals(id)) {
            mc.gui.setScreen(new HudEditorScreen(parent));
        } else if (GuideRoute.HELP_CENTER.equals(id)) {
            mc.gui.setScreen(new HelpGuideScreen(parent, 1));
        } else {
            mc.gui.setScreen(new ControlDashboardScreen(parent, target.section()));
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
