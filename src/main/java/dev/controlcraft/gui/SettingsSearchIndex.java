package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.enchantment.EnchantmentManager;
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
    public enum Section {
        OVERVIEW("Dashboard", Items.COMPASS, "dashboard", "Active config, Active Kit, Favorite Actions, Activity & Quick Controls"),
        KIT_MANAGER("Kit Manager", Items.CHEST, "kits", "Kits, Favorites, Clone, Comparison, Randomizer, Notes & Switching"),
        ENCHANTMENTS("Enchant & Item", Items.ENCHANTED_BOOK, "enchant", "Enchantment Editor, Profiles, Favorites & 10 QoL Settings"),
        KEYBINDS("Keybinds & Auto", Items.REPEATER, "keybinds", "Keybind Profiles, Multi-Key, Conflict Cleanup & Arbitrary Delays"),
        ENHANCEMENTS("Enhancements", Items.NETHER_STAR, "enhancements", "20 Fair-Play Categories (Collapsed & OFF by Default) + Audit"),
        HUD("HUD & Interface", Items.BELL, "hud", "Global Hide/Restore, Custom HUD Editor, Presets, Kit Wheel & Toasts"),
        SMART("Smart Features", Items.REDSTONE_TORCH, "smart", "Suggestions, Reminders, Auto-Switching, Conflict Resolver & Setups"),
        PROFILES("Profiles & Config", Items.WRITABLE_BOOK, "profiles", "Profile Studio (2M+ Combos), Backups, Pause Menu & Import/Export"),
        APPEARANCE("Themes & Visuals", Items.PAINTING, "appearance", "Icon Packs, Custom Backgrounds, Animated Themes, Layout & Sharing"),
        TOOLS("Info & Tools", Items.SPYGLASS, "tools", "Search Everywhere, Change Log, Dependencies & Self-Test Suite");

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
            new SearchEntry("Create / Edit / Clone / Compare Kits", "Manage Kits, Favorites filter, Randomizer, Notes & Category Colors", Section.KIT_MANAGER, "Kits"),
            new SearchEntry("Kit Switching Mode & Quick Overlay", "Last Used, Cycle, Next, Previous, Specific Kit & Hotkeys", Section.KIT_MANAGER, "Kits"),
            new SearchEntry("Enchantment & Item Editor", "Live registry search (e.g. Lunge), max levels, compatibility & item names", Section.ENCHANTMENTS, "Enchantments"),
            new SearchEntry("Enchantment Profiles & Favorites", "Reusable enchantment presets and 10 Enchantment QoL settings", Section.ENCHANTMENTS, "Enchantments"),
            new SearchEntry("Keybind Profiles (Copy Default)", "Independent unlimited Keybind Profiles, duplicate, export, import & restore", Section.KEYBINDS, "Keybinds"),
            new SearchEntry("Multiple Keys for One Action", "Assign extra keyboard/mouse inputs to any action (1:1 manual forwarding)", Section.KEYBINDS, "Keybinds"),
            new SearchEntry("Conflict Detection & Cleanup Preview", "Preview moving duplicate keybinds to Unassigned with confirmation & undo", Section.KEYBINDS, "Keybinds"),
            new SearchEntry("Key Sequence Arbitrary Delays", "Custom numeric millisecond delays (e.g. 125ms, 375ms, 725ms, 1000ms)", Section.KEYBINDS, "Automation"),
            new SearchEntry("Enhancements (20 Fair-Play Categories)", "Modular accordion enhancements, all collapsed & OFF by default", Section.ENHANCEMENTS, "Enhancements"),
            new SearchEntry("Fair-Play & Anti-Cheat Exclusion Audit", "View excluded cheat/automation features and safe alternatives", Section.ENHANCEMENTS, "Fair-Play"),
            new SearchEntry("Global Hide / Restore All Widgets", "One hotkey (Home) or button to hide/restore every ControlCraft widget", Section.HUD, "HUD"),
            new SearchEntry("Custom HUD Editor & Presets", "Drag/resize Active Kit HUD, Sequence Progress HUD & Quick Kit Wheel", Section.HUD, "HUD"),
            new SearchEntry("Notifications & Toast Appearance", "Position, duration, size, opacity, animations & custom sounds", Section.HUD, "Notifications"),
            new SearchEntry("Smart Suggestions & Kit Reminders", "Non-intrusive context suggestions, reminders & Auto Profile Switching", Section.SMART, "Smart"),
            new SearchEntry("One-Click Configuration & Automation", "PvP Ready, Builder Setup, Miner Setup, Clean Vanilla & Rule Manager", Section.SMART, "Smart"),
            new SearchEntry("Profile Customization Studio (2M+ Combos)", "16-area studio with live preview, undo/redo, compare & version history", Section.PROFILES, "Profiles"),
            new SearchEntry("Pause Menu Logo & Vanilla Preservation", "Top-right logo button and optional ESC menu layout controls", Section.PROFILES, "Pause Menu"),
            new SearchEntry("Global Profiles & Config Backups", "Switch Default/PvP/Survival profiles, backup & JSON import/export", Section.PROFILES, "Profiles"),
            new SearchEntry("Category Icon Packs & Styles", "Switch Classic, Cyber Neon, and Molten Forge icon packs with state badges", Section.APPEARANCE, "Icons"),
            new SearchEntry("Custom Backgrounds & Animated Themes", "Grid/Nebula/Custom PNG backgrounds, Pulse/Shimmer & Theme Sharing", Section.APPEARANCE, "Appearance"),
            new SearchEntry("UI Layout Editor & Density", "Customize sidebar width, card compactness, opacity & border intensity", Section.APPEARANCE, "Appearance"),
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

        if (ControlCraftClient.getEnchantmentManager() != null) {
            List<EnchantmentManager.EnchantmentInfo> enchs = ControlCraftClient.getEnchantmentManager()
                    .queryEnchantments(q, net.minecraft.world.item.ItemStack.EMPTY, null, false, false, false, true);
            int addedEnch = 0;
            for (var e : enchs) {
                matches.add(new SearchEntry("Enchant: " + e.displayName(), "Max " + EnchantmentManager.toRoman(e.maxLevel()) + " • " + e.id(), Section.ENCHANTMENTS, "Enchant"));
                if (++addedEnch >= 6) break;
            }
        }

        return matches;
    }
}
