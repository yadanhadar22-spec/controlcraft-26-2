package dev.controlcraft.guide;

import dev.controlcraft.gui.SettingsSearchIndex;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Immutable internal URI route identifiers for bidirectional navigation
 * between the Help & Guide Center and exact ControlCraft settings screens.
 *
 * Route IDs are language-independent so deep links work identically across
 * English, Hebrew, Russian, and any future translation bundle.
 */
public final class GuideRoute {
    private GuideRoute() {}

    public record Target(
            String id,
            String displayPath,
            SettingsSearchIndex.Section section,
            String subTarget,
            int defaultChapter
    ) {}

    private static final Map<String, Target> ROUTES = new LinkedHashMap<>();

    public static final String DASHBOARD = register(
            "route:dashboard", "Dashboard → Overview", SettingsSearchIndex.Section.OVERVIEW, "overview", 2);
    public static final String KIT_MANAGER = register(
            "route:kits.manager", "Kit Manager → Item Loadouts", SettingsSearchIndex.Section.KIT_MANAGER, "kits", 3);
    public static final String SETTINGS_PROFILES = register(
            "route:config.profiles", "Profiles & Config → Global Settings Profiles", SettingsSearchIndex.Section.PROFILES, "settings_profiles", 3);
    public static final String PROFILE_STUDIO = register(
            "route:profiles.studio", "Profiles & Config → Profile Studio", SettingsSearchIndex.Section.PROFILES, "studio", 8);
    public static final String KEYBINDS_PROFILES = register(
            "route:keybinds.profiles", "Keybinds & Auto → Keybind Profiles", SettingsSearchIndex.Section.KEYBINDS, "keybind_profiles", 4);
    public static final String KEYBINDS_CONFLICTS = register(
            "route:keybinds.conflicts", "Keybinds & Auto → Conflicts & Cleanup", SettingsSearchIndex.Section.KEYBINDS, "conflicts", 4);
    public static final String KEYBINDS_SEQUENCES = register(
            "route:keybinds.sequences", "Keybinds & Auto → Key Sequences & Delays", SettingsSearchIndex.Section.KEYBINDS, "sequences", 4);
    public static final String ITEM_HOTKEYS = register(
            "route:keybinds.item_hotkeys", "Keybinds & Auto → Item Hotkeys (Fair-Play)", SettingsSearchIndex.Section.KEYBINDS, "item_hotkeys", 5);
    public static final String ENHANCEMENTS_ALL = register(
            "route:enhancements.all", "Enhancements → 20 Categories (OFF by default)", SettingsSearchIndex.Section.ENHANCEMENTS, "enhancements", 6);
    public static final String HUD_EDITOR = register(
            "route:hud.editor", "HUD & Interface → Widget Position Editor", SettingsSearchIndex.Section.HUD, "hud_editor", 7);
    public static final String HUD_NOTIFICATIONS = register(
            "route:hud.notifications", "HUD & Interface → Notifications (OFF by default)", SettingsSearchIndex.Section.HUD, "notifications", 7);
    public static final String APPEARANCE_COLOR_WHEEL = register(
            "route:appearance.color_wheel", "Appearance & Themes → Circular Color Wheel", SettingsSearchIndex.Section.APPEARANCE, "color_wheel", 8);
    public static final String APPEARANCE_BACKGROUNDS = register(
            "route:appearance.backgrounds", "Appearance & Themes → Backgrounds & Effects", SettingsSearchIndex.Section.APPEARANCE, "backgrounds", 9);
    public static final String APPEARANCE_BUTTONS = register(
            "route:appearance.buttons", "Appearance & Themes → Buttons & Corner Geometry", SettingsSearchIndex.Section.APPEARANCE, "buttons", 9);
    public static final String APPEARANCE_SELECTION = register(
            "route:appearance.selection", "Appearance & Themes → Selection Box & Glow", SettingsSearchIndex.Section.APPEARANCE, "selection", 9);
    public static final String TOOLS_DIAGNOSTICS = register(
            "route:tools.diagnostics", "Info & Tools → Diagnostics & Self-Test", SettingsSearchIndex.Section.TOOLS, "diagnostics", 12);
    public static final String HELP_CENTER = register(
            "route:help.center", "Help & Guide Center", SettingsSearchIndex.Section.TOOLS, "help", 1);

    private static String register(String id, String path, SettingsSearchIndex.Section section, String subTarget, int chapter) {
        ROUTES.put(id, new Target(id, path, section, subTarget, chapter));
        return id;
    }

    public static Optional<Target> resolve(String routeId) {
        if (routeId == null || routeId.isBlank()) return Optional.empty();
        return Optional.ofNullable(ROUTES.get(routeId.trim()));
    }

    public static Map<String, Target> all() {
        return Map.copyOf(ROUTES);
    }

    public static int chapterForSection(SettingsSearchIndex.Section section) {
        if (section == null) return 1;
        return switch (section) {
            case OVERVIEW -> 2;
            case KIT_MANAGER -> 3;
            case KEYBINDS -> 4;
            case ENHANCEMENTS -> 6;
            case HUD -> 7;
            case PROFILES -> 3;
            case APPEARANCE -> 8;
            case TOOLS -> 12;
        };
    }
}
