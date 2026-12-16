package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.enchantment.EnchantmentManager;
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
        OVERVIEW("Command Center", Items.COMPASS, "dashboard", "Active config, Active Kit, Favorite Actions, Activity & Notifications"),
        KIT_MANAGER("Kit Manager", Items.CHEST, "kits", "Kits, Favorites, Clone, Comparison, Randomizer, Notes & Switching"),
        ENCHANTMENTS("Enchant & Item", Items.ENCHANTED_BOOK, "enchant", "Enchantment Editor, Profiles, Favorites & 10 QoL Settings"),
        KEYBINDS("Keybinds & Auto", Items.REPEATER, "keybinds", "Visual Keybind Map, Sequences, Presets, Profiles & 15 QoL Settings"),
        HUD("HUD & Interface", Items.BELL, "hud", "Custom HUD Editor, Presets, Kit Wheel, Contextual HUD & Toasts"),
        SMART("Smart Features", Items.REDSTONE_TORCH, "smart", "Suggestions, Reminders, Auto-Switching, Conflict Resolver & Setups"),
        AI_ASSISTANT("AI Assistant", Items.NETHER_STAR, "ai", "ControlCraft AI: Guides, Kit & Profile Drafting, Diagnostics & Provider Config"),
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
            new SearchEntry("Command Center & Quick Actions", "Overview of active profile, kit, conflicts, and favorite actions", Section.OVERVIEW, "Dashboard"),
            new SearchEntry("Create / Edit / Clone / Compare Kits", "Manage Kits, Favorites filter, Randomizer, Notes & Category Colors", Section.KIT_MANAGER, "Kits"),
            new SearchEntry("Kit Switching Mode & Quick Overlay", "Last Used, Cycle, Next, Previous, Specific Kit & Hotkeys", Section.KIT_MANAGER, "Kits"),
            new SearchEntry("Enchantment & Item Editor", "Live registry search (e.g. Lunge), max levels, compatibility & item names", Section.ENCHANTMENTS, "Enchantments"),
            new SearchEntry("Enchantment Profiles & Favorites", "Reusable enchantment presets and 10 Enchantment QoL settings", Section.ENCHANTMENTS, "Enchantments"),
            new SearchEntry("Automatic Key Sequence & Timeline", "Dual-mode Manual/Automatic execution, speed presets, loops & conditions", Section.KEYBINDS, "Automation"),
            new SearchEntry("Visual Keybind Map & Conflict Resolver", "Inspect shared keys, Per-Key Profiles, 15 QoL settings & Import/Export", Section.KEYBINDS, "Keybinds"),
            new SearchEntry("Custom HUD Editor & Presets", "Drag/resize Active Kit HUD, Sequence Progress HUD & Quick Kit Wheel", Section.HUD, "HUD"),
            new SearchEntry("Notifications & Toast Appearance", "Position, duration, size, opacity, animations & custom sounds", Section.HUD, "Notifications"),
            new SearchEntry("Smart Suggestions & Kit Reminders", "Non-intrusive context suggestions, reminders & Auto Profile Switching", Section.SMART, "Smart"),
            new SearchEntry("One-Click Configuration & Automation", "PvP Ready, Builder Setup, Miner Setup, Clean Vanilla & Rule Manager", Section.SMART, "Smart"),
            new SearchEntry("ControlCraft AI Assistant", "Interactive AI helper, Kit/Profile drafter, troubleshooting & provider settings", Section.AI_ASSISTANT, "AI"),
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
