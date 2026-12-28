package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.enhancements.EnhancementRegistry;
import dev.controlcraft.kit.Kit;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SettingsSearchIndex {
    /**
     * Clean 8-tab navigation matching the approved ControlCraft redesign.
     * Enchantments and AI tabs have been intentionally removed.
     */
    public enum Section {
        OVERVIEW("Dashboard", Items.COMPASS, "dashboard", "Active profile, active kit, quick actions & recent activity"),
        KIT_MANAGER("Kit Manager", Items.CHEST, "kits", "Manage kits, categories, notes, loadout preview & switching"),
        KEYBINDS("Keybinds & Auto", Items.REPEATER, "keybinds", "Keybind profiles, multi-key bindings, delays & conflict cleanup"),
        ENHANCEMENTS("Enhancements", Items.NETHER_STAR, "enhancements", "20 fair-play accordion categories (all OFF by default) & audit"),
        HUD("HUD & Interface", Items.BELL, "hud", "Global hide/restore, custom HUD editor, presets, wheel & toasts"),
        PROFILES("Profiles & Config", Items.WRITABLE_BOOK, "profiles", "Profile Studio, backups, pause menu & import/export"),
        APPEARANCE("Appearance & Themes", Items.PAINTING, "appearance", "Theme presets, accent colors, icon packs & live preview"),
        TOOLS("Info & Tools", Items.SPYGLASS, "tools", "Search everywhere, changelog, dependencies & self-test suite");

        public final String title;
        public final Item iconItem;
        public final String iconKey;
        public final String description;

        Section(String title, Item iconItem, String iconKey, String description) {
            this.title = title;
            this.iconItem = iconItem;
            this.iconKey = iconKey;
            this.description = description;
        }
    }

    public record SearchEntry(String label, String description, Section section, String categoryTag) {}

    private static final List<SearchEntry> ENTRIES = List.of(
            new SearchEntry("Dashboard & Quick Actions", "Overview of active profile, keybind profile, kit, conflicts & quick toggles", Section.OVERVIEW, "Dashboard"),
            new SearchEntry("Create / Edit / Clone / Compare Kits", "Manage kits, live loadout preview, favorites filter, randomizer & notes", Section.KIT_MANAGER, "Kits"),
            new SearchEntry("Kit Switching Mode & Quick Overlay", "Last Used, Cycle, Next, Previous, Specific Kit & hotkeys", Section.KIT_MANAGER, "Kits"),
            new SearchEntry("Keybind Profiles (Copy Default)", "Independent unlimited Keybind Profiles, duplicate, export, import & restore", Section.KEYBINDS, "Keybinds"),
            new SearchEntry("Item Hotkeys (Search Any Item)", "Search live item registry & bind keys to select hotbar items (fair-play only)", Section.KEYBINDS, "Items"),
            new SearchEntry("Multiple Keys for One Action", "Assign extra keyboard/mouse inputs to any action (1:1 manual forwarding)", Section.KEYBINDS, "Keybinds"),
            new SearchEntry("Conflict Detection & Cleanup Preview", "Preview moving duplicate keybinds to Unassigned with confirmation & undo", Section.KEYBINDS, "Keybinds"),
            new SearchEntry("Key Sequence Arbitrary Delays", "Custom numeric millisecond delays (e.g. 125ms, 250ms, 500ms, 1000ms)", Section.KEYBINDS, "Timing"),
            new SearchEntry("Enhancements (20 Fair-Play Categories)", "Modular accordion enhancements, all collapsed & OFF by default", Section.ENHANCEMENTS, "Enhancements"),
            new SearchEntry("Fair-Play & Anti-Cheat Exclusion Audit", "View excluded cheat/automation features and safe alternatives", Section.ENHANCEMENTS, "Fair-Play"),
            new SearchEntry("Global Hide / Restore All Widgets", "One hotkey (Home) or button to hide/restore every ControlCraft widget", Section.HUD, "HUD"),
            new SearchEntry("Custom HUD Editor & Presets", "Drag/resize Active Kit HUD, Sequence Progress HUD & Quick Kit Wheel", Section.HUD, "HUD"),
            new SearchEntry("Notifications & Toast Appearance", "Position, duration, size, opacity, animations & custom sounds", Section.HUD, "Notifications"),
            new SearchEntry("Profile Customization Studio", "Full multi-area studio with live preview, undo/redo, compare & history", Section.PROFILES, "Profiles"),
            new SearchEntry("Pause Menu Logo & Vanilla Preservation", "Top-right logo button and optional ESC menu layout controls", Section.PROFILES, "Pause Menu"),
            new SearchEntry("Global Profiles & Config Backups", "Switch Default/PvP/Survival profiles, backup & JSON import/export", Section.PROFILES, "Profiles"),
            new SearchEntry("Theme Presets & Accent Colors", "Midnight Glass, Obsidian Dark, Arctic Slate, Ember Forge & 6 accents", Section.APPEARANCE, "Appearance"),
            new SearchEntry("Category Icon Packs & Live Preview", "Switch Classic, Cyber Neon, and Molten Forge icon packs with live preview", Section.APPEARANCE, "Icons"),
            new SearchEntry("Custom Backgrounds & Animated Themes", "Grid/Nebula/Mesh backgrounds, Pulse/Shimmer & theme sharing", Section.APPEARANCE, "Appearance"),
            new SearchEntry("Help & Guide Center (12 Chapters)", "10,000+ word deep-linked manual with independent language selector", Section.TOOLS, "Help"),
            new SearchEntry("Circular 360° Color Wheel Studio", "Hue/Saturation wheel, Value & Alpha bars, RGBA steppers & swatches", Section.APPEARANCE, "Appearance"),
            new SearchEntry("Global Settings Configurations", "Save/Load/Compare/Export full mod configs separate from Item Kits", Section.PROFILES, "Config"),
            new SearchEntry("Self-Test Suite & Diagnostics", "Run built-in regression tests, validate config, backups & full reset", Section.TOOLS, "Tools"),
            new SearchEntry("In-Mod Change Log & Dependency Viewer", "Version history, active rule dependencies, validation & full reset", Section.TOOLS, "Tools")
    );

    public static List<SearchEntry> search(String query) {
        if (query == null || query.isBlank()) return List.of();
        String q = query.toLowerCase(Locale.ROOT).trim();
        List<SearchEntry> matches = new ArrayList<>();

        for (SearchEntry entry : ENTRIES) {
            if (entry.label().toLowerCase(Locale.ROOT).contains(q)
                    || entry.description().toLowerCase(Locale.ROOT).contains(q)
                    || entry.section().title.toLowerCase(Locale.ROOT).contains(q)
                    || entry.categoryTag().toLowerCase(Locale.ROOT).contains(q)) {
                matches.add(entry);
            }
        }

        // Dynamic Search: Enhancements
        int addedEnh = 0;
        for (var e : EnhancementRegistry.search(q)) {
            matches.add(new SearchEntry("Enhancement: " + e.name(), e.description(), Section.ENHANCEMENTS, "Enhancement"));
            if (++addedEnh >= 8) break;
        }

        if (ControlCraftClient.getKitManager() != null) {
            for (Kit k : ControlCraftClient.getKitManager().getAllKitsOrdered()) {
                if (k.name.toLowerCase(Locale.ROOT).contains(q) || k.category.toLowerCase(Locale.ROOT).contains(q)) {
                    matches.add(new SearchEntry("Kit: " + k.name, k.category + " • " + k.getTotalItemEntries() + " items", Section.KIT_MANAGER, "Kit"));
                }
            }
        }

        if (ControlCraftClient.getKeybindManager() != null) {
            int addedKeys = 0;
            for (KeyMapping km : ControlCraftClient.getKeybindManager().getAllKeyMappings()) {
                String name = Component.translatable(km.getName()).getString();
                if (name.toLowerCase(Locale.ROOT).contains(q) || km.getTranslatedKeyMessage().getString().toLowerCase(Locale.ROOT).contains(q)) {
                    matches.add(new SearchEntry("Keybind: " + name, "Bound to [" + km.getTranslatedKeyMessage().getString() + "]", Section.KEYBINDS, "Keybind"));
                    if (++addedKeys >= 8) break;
                }
            }
        }

        return matches;
    }
}
