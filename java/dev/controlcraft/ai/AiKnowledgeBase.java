package dev.controlcraft.ai;

import dev.controlcraft.gui.SettingsSearchIndex;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AiKnowledgeBase {
    public record KnowledgeTopic(
            String id,
            String title,
            SettingsSearchIndex.Section section,
            String keywords,
            String summary,
            String howTo
    ) {}

    private static final List<KnowledgeTopic> TOPICS = List.of(
            new KnowledgeTopic("command_center", "Command Center (Overview)", SettingsSearchIndex.Section.OVERVIEW,
                    "dashboard overview home active kit quick actions activity notifications",
                    "Central screen showing active profile, active Kit, key conflicts, recent activity, and quick action shortcuts.",
                    "Open Dashboard -> Command Center. Use Quick Actions for + New Kit, Kit Wheel, Enchant Editor, or HUD Editor."),
            new KnowledgeTopic("kit_manager", "Kit Manager & Kit Operations", SettingsSearchIndex.Section.KIT_MANAGER,
                    "kit kits create clone duplicate compare diff randomizer favorites notes category color equip survival",
                    "Create, edit, clone (with new name), visually compare two Kits, filter Favorites, pick a random Kit, and attach notes/category colors.",
                    "Open Kit Manager. Note: Equipping Kits works in Singleplayer or Creative multiplayer; Survival multiplayer servers block client-side item spawning."),
            new KnowledgeTopic("enchantments", "Enchantment & Item Editor", SettingsSearchIndex.Section.ENCHANTMENTS,
                    "enchant enchantment lunge spear sharpness level max compatibility profile favorite item name",
                    "Live Minecraft registry search (including Lunge and modded enchantments), compatibility checking, max-level bounds, item custom names, favorites, saved profiles, and 10 QoL settings.",
                    "Open Kit Manager -> Edit a Kit -> select a slot -> click 'Enchantments' (or open Enchant & Item in the sidebar)."),
            new KnowledgeTopic("key_sequences", "Keybinds & Automatic Key Sequences", SettingsSearchIndex.Section.KEYBINDS,
                    "keybind sequence automatic manual delay speed loop interruption cancel condition hold tap import export",
                    "Supports both Manual Mode (advance per press) and Automatic Key Sequence (tick-scheduled steps with global/per-action delays, speed presets, finite/unlimited loops, conditions, and End cancel key).",
                    "Open Keybinds & Auto -> filter Conflicting/Shared keys -> click 'Sequence' -> toggle 'Automatic Key Sequence: ON'. Set 'Allow Interruption: OFF' if mouse clicks should not stop the loop."),
            new KnowledgeTopic("hud_interface", "HUD Editor & Quick Kit Wheel", SettingsSearchIndex.Section.HUD,
                    "hud overlay widget drag resize preset tactical minimal streamer contextual wheel toast notification",
                    "Drag-and-drop HUD Editor for Active Kit Display, Key Sequence Progress HUD, and Smart Suggestion Banner, plus Quick Kit Wheel (V) and Toast Notification settings.",
                    "Open HUD & Interface -> 'Open Custom HUD Editor' to drag/resize widgets, or switch between TACTICAL, MINIMAL, and STREAMER presets."),
            new KnowledgeTopic("smart_features", "Smart Features & Auto-Switching", SettingsSearchIndex.Section.SMART,
                    "smart suggestion reminder auto switch profile rule priority conflict resolver one click setup",
                    "Non-intrusive dismissible Kit suggestions, periodic reminders, priority-based auto-switching with anti-loop cooldown, and One-Click Setups (PvP Ready, Builder, Miner, Clean Vanilla).",
                    "Open Smart Features to toggle suggestions, add priority auto-switch rules, or apply a One-Click setup."),
            new KnowledgeTopic("profile_studio", "Profile Customization Studio", SettingsSearchIndex.Section.PROFILES,
                    "profile studio theme color background icon pack layout sidebar button typography preview undo redo",
                    "16-area Profile Customization Studio with non-destructive Live Preview, Undo/Redo, Version History, Profile Comparison, and over 140 million real customization combinations.",
                    "Open Profiles & Config -> click 'Open Profile Studio' (or 'Open Profile Studio' from AI Assistant)."),
            new KnowledgeTopic("pause_menu", "Pause Menu & Top-Right Logo", SettingsSearchIndex.Section.PROFILES,
                    "pause menu esc vanilla logo button top right",
                    "Preserves the vanilla Minecraft ESC menu by default while adding an optional small ControlCraft logo button in the top-right corner.",
                    "Open Profiles & Config -> toggle 'Pause Top-Right Logo' or click 'Restore Vanilla Pause Menu'."),
            new KnowledgeTopic("themes_icons", "Themes, Backgrounds & Icon Packs", SettingsSearchIndex.Section.APPEARANCE,
                    "theme background grid nebula icon pack cyber forge animation opacity density share export import",
                    "Choose Theme Presets, Accent Colors, Tech Grid / Nebula backgrounds, Animated FX, Icon Packs (Classic, Cyber Neon, Molten Forge), and clipboard Theme Sharing.",
                    "Open Themes & Visuals (or Profile Studio -> Colors / Typography) to customize and share themes."),
            new KnowledgeTopic("tools", "Search Everywhere, Change Log & Self-Tests", SettingsSearchIndex.Section.TOOLS,
                    "search changelog dependency viewer validate backup reset test",
                    "Unified Search Everywhere, In-Mod Change Log, Configuration Dependency Viewer, Config Validation, Backups, and Self-Test runner.",
                    "Use the top-right 'Search everywhere...' bar on any Dashboard tab, or open Info & Tools.")
    );

    private AiKnowledgeBase() {}

    public static List<KnowledgeTopic> search(String query) {
        if (query == null || query.isBlank()) return List.of();
        String q = query.toLowerCase(Locale.ROOT).trim();
        String[] tokens = q.split("\\s+");
        List<KnowledgeTopic> scored = new ArrayList<>();
        for (KnowledgeTopic t : TOPICS) {
            String hay = (t.title() + " " + t.keywords() + " " + t.summary()).toLowerCase(Locale.ROOT);
            int hits = 0;
            for (String tok : tokens) {
                if (tok.length() >= 2 && hay.contains(tok)) hits++;
            }
            if (hits > 0) scored.add(t);
        }
        return scored;
    }

    public static List<KnowledgeTopic> getAllTopics() {
        return TOPICS;
    }

    public static String buildCompactSystemPrompt() {
        StringBuilder sb = new StringBuilder();
        sb.append("You are the ControlCraft AI Assistant inside a Fabric 26.2 Minecraft mod. ");
        sb.append("Be concise, honest, and grounded ONLY in actual ControlCraft features:\n");
        for (KnowledgeTopic t : TOPICS) {
            sb.append("- ").append(t.title()).append(": ").append(t.summary()).append(" (").append(t.howTo()).append(")\n");
        }
        sb.append("Never invent nonexistent features or claim an item/profile was saved unless confirmed.");
        return sb.toString();
    }
}
