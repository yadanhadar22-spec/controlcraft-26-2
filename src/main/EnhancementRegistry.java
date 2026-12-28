package dev.controlcraft.enhancements;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Central registry for ControlCraft's 20 modular fair-play Enhancement categories.
 * Every enhancement defaults to OFF and complies strictly with the anti-cheat policy:
 * no cursor assists, no auto-equip/auto-select/auto-use, no enemy/container/entity tracking.
 */
public final class EnhancementRegistry {
    public record CategoryDef(String id, String name, String iconKey, String description) {}

    public record EnhancementDef(
            String id,
            String categoryId,
            String name,
            String description,
            boolean hasThreshold,
            int defaultThreshold,
            int minThreshold,
            int maxThreshold,
            String thresholdUnit
    ) {
        public EnhancementDef(String id, String categoryId, String name, String description) {
            this(id, categoryId, name, description, false, 0, 0, 0, "");
        }
    }

    public record ExcludedFeature(String category, String featureName, String reason, String fairAlternative) {}

    private static final List<CategoryDef> CATEGORIES = List.of(
            new CategoryDef("cat_inv_improve", "1. Inventory Improvements", "kits", "Passive inventory priority tags & highlights (cursor assists excluded)"),
            new CategoryDef("cat_inv_manage", "2. Inventory Management", "kits", "Manual sorting helpers, slot finder, duplicates & stack counters"),
            new CategoryDef("cat_hotbar", "3. Hotbar Improvements", "dashboard", "Passive hotbar highlights, warnings, layouts & suggestions"),
            new CategoryDef("cat_combat", "4. Combat Information", "favorites", "Informational weapon, totem, armor & health indicators"),
            new CategoryDef("cat_movement", "5. Movement Information", "hud", "Passive sprint, sneak, speed, fall & elytra status HUD"),
            new CategoryDef("cat_items", "6. Item Management", "search", "Item favorites, tags, labels, usage counters & notes"),
            new CategoryDef("cat_armor", "7. Armor Information", "kits", "Informational armor durability, set & enchantment display"),
            new CategoryDef("cat_tools", "8. Tool Information", "tools", "Tool durability HUD, availability warnings & enchantment info"),
            new CategoryDef("cat_blocks", "9. Block Improvements", "dashboard", "Block counters, favorites, search & building reminders"),
            new CategoryDef("cat_potions", "10. Potion Information", "hud", "Potion inventory counts, duration HUD & warnings"),
            new CategoryDef("cat_enchants", "11. Enchantment Improvements", "enchant", "Display, conflict warnings, favorites, search & presets"),
            new CategoryDef("cat_durability", "12. Durability Improvements", "backup", "Custom percentage thresholds, warnings & low-durability glow"),
            new CategoryDef("cat_quick", "13. Quick Actions", "keybinds", "Player-triggered shortcuts for kits, profiles & UI controls"),
            new CategoryDef("cat_visual", "14. Visual Improvements", "appearance", "Slot borders, rarity colors, custom tooltips & glow accents"),
            new CategoryDef("cat_notify", "15. Notifications", "hud", "Informational alerts for totem count, health, food & durability"),
            new CategoryDef("cat_world", "16. World Awareness", "dashboard", "Legitimate biome, dimension, coordinates, light, weather & time"),
            new CategoryDef("cat_building", "17. Building Improvements", "profiles", "Building mode profile, material counter & tool reminders"),
            new CategoryDef("cat_explore", "18. Exploration Improvements", "search", "Exploration HUD, coordinates reminder & food/gear alerts"),
            new CategoryDef("cat_hud", "19. Interface & HUD", "hud", "Global hide/restore, transparency, minimal & contextual HUD"),
            new CategoryDef("cat_control", "20. Advanced Controls", "keybinds", "Multi-key bindings, keybind profiles & conflict cleanup preview")
    );

    private static final List<EnhancementDef> ENHANCEMENTS = buildEnhancements();
    private static final Map<String, EnhancementDef> BY_ID = buildById();
    private static final Map<String, List<EnhancementDef>> BY_CATEGORY = buildByCategory();

    public static final List<ExcludedFeature> EXCLUDED_FEATURES = List.of(
            new ExcludedFeature("Inventory Improvements", "Totem / Block / Wind Charge / Pearl / Gapple / Potion / Shield / Water / Food Cursor Assists",
                    "Automated cursor snapping toward combat items grants an unfair PvP advantage.",
                    "Passive inventory highlighting and custom item priority labels."),
            new ExcludedFeature("Hotbar Improvements", "Auto Select Blocks / Weapon / Food / Healing Items",
                    "Automatically changing hotbar slots replaces player combat/gameplay decisions.",
                    "Passive hotbar slot indicators and empty-slot warnings."),
            new ExcludedFeature("Combat Improvements", "Enemy Distance Display",
                    "Reveals precise opponent range beyond normal vanilla HUD feedback.",
                    "Player-side weapon, shield, totem count, and low-health indicators."),
            new ExcludedFeature("Movement Improvements", "Jump Timing Indicator",
                    "Timing cues aimed at automating/optimizing frame-perfect movement exploits are excluded.",
                    "Informational sprint, sneak, speed, fall-distance, and elytra HUD."),
            new ExcludedFeature("World Awareness", "Nearby Container Indicator, Nearby Entity Counter & Nearby Portal Reminder",
                    "Can reveal hidden containers, entities, or structures behind walls (ESP/radar risk).",
                    "Legitimate biome, dimension, coordinates, light level, weather, and time HUD.")
    );

    private EnhancementRegistry() {}

    private static List<EnhancementDef> buildEnhancements() {
        List<EnhancementDef> list = new ArrayList<>();

        // 1. Inventory Improvements (fair-play alternative: priority marker only; cursor assists excluded)
        list.add(new EnhancementDef("inv_smart_priority", "cat_inv_improve", "Smart Item Priority Markers", "Displays priority order badges inside inventory view (no cursor movement)."));

        // 2. Inventory Management
        list.add(new EnhancementDef("inv_sort_manual", "cat_inv_manage", "Manual Sort Inventory Helper", "Sorts inventory only when explicitly triggered by player button."));
        list.add(new EnhancementDef("inv_sort_hotbar", "cat_inv_manage", "Manual Sort Hotbar Helper", "Sorts hotbar slots according to your custom category rules."));
        list.add(new EnhancementDef("inv_empty_finder", "cat_inv_manage", "Empty Slot Finder", "Highlights available empty slots when organizing inventory."));
        list.add(new EnhancementDef("inv_dup_highlight", "cat_inv_manage", "Duplicate Item Highlighter", "Highlights matching item stacks for easier manual cleanup."));
        list.add(new EnhancementDef("inv_important_highlight", "cat_inv_manage", "Important Item Highlight", "Adds a subtle border around favorited items."));
        list.add(new EnhancementDef("inv_stack_counter", "cat_inv_manage", "Stack Counter", "Shows total item counts across all visible inventory slots."));
        list.add(new EnhancementDef("inv_search_highlight", "cat_inv_manage", "Item Search Highlight", "Dims non-matching items when filtering inventory."));
        list.add(new EnhancementDef("inv_cleanup_preview", "cat_inv_manage", "Quick Inventory Cleanup Preview", "Highlights low-value clutter candidates without deleting items."));
        list.add(new EnhancementDef("inv_full_warning", "cat_inv_manage", "Inventory Full Warning", "Shows a passive HUD badge when zero empty slots remain."));
        list.add(new EnhancementDef("inv_custom_sort", "cat_inv_manage", "Custom Item Sorting Rules", "Applies user-defined category ordering during manual sorts."));

        // 3. Hotbar Improvements (auto-select excluded)
        list.add(new EnhancementDef("hb_smart_hints", "cat_hotbar", "Smart Hotbar Hints", "Passive hint icons for missing essentials on the hotbar."));
        list.add(new EnhancementDef("hb_item_highlight", "cat_hotbar", "Hotbar Item Highlight", "Highlights favorited items in your hotbar."));
        list.add(new EnhancementDef("hb_empty_warn", "cat_hotbar", "Empty Hotbar Slot Warning", "Warns passively if hotbar slots are left empty."));
        list.add(new EnhancementDef("hb_custom_layouts", "cat_hotbar", "Custom Hotbar Layouts", "Saves named hotbar layout guides linked to Kits."));
        list.add(new EnhancementDef("hb_profile_switch", "cat_hotbar", "Hotbar Profile Switching", "Switches hotbar reference presets with your active Profile."));
        list.add(new EnhancementDef("hb_slot_suggestions", "cat_hotbar", "Smart Slot Suggestions", "Displays passive slot organization tips on screen."));

        // 4. Combat Information (enemy distance excluded)
        list.add(new EnhancementDef("cmb_weapon_ind", "cat_combat", "Weapon Availability Indicator", "Shows whether a sword/axe/mace is present in your hotbar."));
        list.add(new EnhancementDef("cmb_totem_warn", "cat_combat", "Totem Count Warning", "Displays how many Totems are visible in your inventory (zero auto-swap)."));
        list.add(new EnhancementDef("cmb_armor_warn", "cat_combat", "Armor Durability Warning", "Alerts when any equipped armor piece drops below threshold.", true, 25, 5, 75, "%"));
        list.add(new EnhancementDef("cmb_shield_ind", "cat_combat", "Shield Status Indicator", "Shows shield presence and durability percentage."));
        list.add(new EnhancementDef("cmb_item_rem", "cat_combat", "Combat Item Reminder", "Passive checklist reminder before entering combat."));
        list.add(new EnhancementDef("cmb_low_hp", "cat_combat", "Low Health Warning", "Shows a passive visual indicator when health drops below threshold.", true, 35, 10, 80, "%"));
        list.add(new EnhancementDef("cmb_hud_preset", "cat_combat", "Combat HUD Preset", "Switches ControlCraft widgets to a compact tactical layout."));
        list.add(new EnhancementDef("cmb_inv_rem", "cat_combat", "Combat Inventory Reminder", "Reminds you if food or repair items are missing."));
        list.add(new EnhancementDef("cmb_cfg_switch", "cat_combat", "Combat Config Switching", "Manual shortcut to activate your Combat profile."));

        // 5. Movement Information (jump timing excluded)
        list.add(new EnhancementDef("mov_sprint", "cat_movement", "Sprint Status Indicator", "Shows whether sprint state is currently active."));
        list.add(new EnhancementDef("mov_keys", "cat_movement", "Movement Key Indicator", "Displays pressed WASD / Space / Shift key states cleanly."));
        list.add(new EnhancementDef("mov_sneak", "cat_movement", "Sneak Status Indicator", "Shows a subtle badge while sneaking."));
        list.add(new EnhancementDef("mov_speed", "cat_movement", "Speed Display (m/s)", "Shows your current horizontal movement speed in blocks/sec."));
        list.add(new EnhancementDef("mov_fall", "cat_movement", "Fall Distance Indicator", "Displays current fall distance while airborne."));
        list.add(new EnhancementDef("mov_profile", "cat_movement", "Movement Profile Switching", "Manual shortcut to switch to a travel/movement profile."));
        list.add(new EnhancementDef("mov_dir", "cat_movement", "Direction / Facing Indicator", "Displays N/S/E/W compass heading in HUD."));
        list.add(new EnhancementDef("mov_elytra", "cat_movement", "Elytra Status Reminder", "Reminds you when equipped Elytra durability is low.", true, 20, 5, 60, "%"));
        list.add(new EnhancementDef("mov_hud_cust", "cat_movement", "Movement HUD Customization", "Allows compact single-line rendering of movement info."));

        // 6. Item Management
        list.add(new EnhancementDef("itm_fav", "cat_items", "Important Item Favorites", "Pin key items as favorites across ControlCraft screens."));
        list.add(new EnhancementDef("itm_tags", "cat_items", "Item Category Tags", "Organize items with tags (Combat, Building, Utility, Food)."));
        list.add(new EnhancementDef("itm_labels", "cat_items", "Custom Item Labels", "Display custom reminder labels on configured items."));
        list.add(new EnhancementDef("itm_usage", "cat_items", "Item Usage Counter", "Tracks local session item selection counts."));
        list.add(new EnhancementDef("itm_dur", "cat_items", "Item Durability Display", "Shows exact durability numbers on damaged items."));
        list.add(new EnhancementDef("itm_cmp", "cat_items", "Item Comparison", "Side-by-side stat view in Kit Comparison & Editor."));
        list.add(new EnhancementDef("itm_search", "cat_items", "Item Quick Search", "Include item notes/tags inside global Search Everywhere."));
        list.add(new EnhancementDef("itm_presets", "cat_items", "Item Presets", "Save reusable item configurations for Kits."));
        list.add(new EnhancementDef("itm_notes", "cat_items", "Item Notes", "Attach personal notes to Kit items."));
        list.add(new EnhancementDef("itm_prio", "cat_items", "Item Priority Settings", "Assign visual priority tiers (High/Normal/Low)."));

        // 7. Armor Information
        list.add(new EnhancementDef("arm_dur_hud", "cat_armor", "Armor Durability HUD", "Shows remaining durability for all 4 armor slots."));
        list.add(new EnhancementDef("arm_low_warn", "cat_armor", "Low Durability Warning", "Highlights armor slots below warning threshold.", true, 25, 5, 75, "%"));
        list.add(new EnhancementDef("arm_set_ind", "cat_armor", "Armor Set Indicator", "Displays whether you are wearing a matching armor tier."));
        list.add(new EnhancementDef("arm_missing", "cat_armor", "Missing Armor Warning", "Shows a passive reminder when an armor slot is empty."));
        list.add(new EnhancementDef("arm_cmp", "cat_armor", "Armor Comparison", "Compare armor values between Kits in Comparison view."));
        list.add(new EnhancementDef("arm_presets", "cat_armor", "Armor Presets", "Save armor loadouts as reusable Kit templates."));
        list.add(new EnhancementDef("arm_ench_disp", "cat_armor", "Armor Enchantment Display", "Lists active enchantments on equipped armor in HUD."));
        list.add(new EnhancementDef("arm_repair", "cat_armor", "Armor Repair Reminder", "Reminds you when equipped armor should be repaired."));
        list.add(new EnhancementDef("arm_profile", "cat_armor", "Armor Profile Switching", "Links armor presets to ControlCraft profiles."));
        list.add(new EnhancementDef("arm_stats", "cat_armor", "Armor Statistics Panel", "Shows total armor & toughness summary in HUD."));

        // 8. Tool Information
        list.add(new EnhancementDef("tl_dur_hud", "cat_tools", "Tool Durability HUD", "Shows remaining durability of the held tool."));
        list.add(new EnhancementDef("tl_best_rem", "cat_tools", "Best Tool Reminder", "Shows a passive text reminder for matching tool types."));
        list.add(new EnhancementDef("tl_pick_warn", "cat_tools", "Pickaxe Availability Warning", "Reminds you if no pickaxe is in your inventory."));
        list.add(new EnhancementDef("tl_shov_warn", "cat_tools", "Shovel Availability Warning", "Reminds you if no shovel is in your inventory."));
        list.add(new EnhancementDef("tl_axe_warn", "cat_tools", "Axe Availability Warning", "Reminds you if no axe is in your inventory."));
        list.add(new EnhancementDef("tl_ench_disp", "cat_tools", "Tool Enchantment Display", "Shows held tool enchantments concisely."));
        list.add(new EnhancementDef("tl_presets", "cat_tools", "Tool Presets", "Save reusable tool sets for mining/building Kits."));
        list.add(new EnhancementDef("tl_cmp", "cat_tools", "Tool Comparison", "Compare tool enchantment stats inside Kit Editor."));
        list.add(new EnhancementDef("tl_broken_warn", "cat_tools", "Almost-Broken Tool Warning", "Alerts before a held tool breaks completely.", true, 10, 2, 30, "%"));
        list.add(new EnhancementDef("tl_prio", "cat_tools", "Tool Priority Configuration", "Set preferred tool order for manual inventory sorting."));

        // 9. Block Improvements
        list.add(new EnhancementDef("blk_avail", "cat_blocks", "Block Availability Indicator", "Shows held block stack count clearly."));
        list.add(new EnhancementDef("blk_counter", "cat_blocks", "Block Stack Counter", "Counts total stacks of the held block in inventory."));
        list.add(new EnhancementDef("blk_fav", "cat_blocks", "Building Block Favorites", "Bookmark frequently used building blocks."));
        list.add(new EnhancementDef("blk_quick", "cat_blocks", "Block Quick Reference", "Shows favorite block counts in HUD."));
        list.add(new EnhancementDef("blk_sort", "cat_blocks", "Block Category Sorting", "Groups building blocks first during manual sorting."));
        list.add(new EnhancementDef("blk_qty_warn", "cat_blocks", "Block Quantity Warning", "Alerts when your held block stack runs low.", true, 16, 4, 48, " items"));
        list.add(new EnhancementDef("blk_presets", "cat_blocks", "Block Presets", "Save block palette templates for Building Kits."));
        list.add(new EnhancementDef("blk_search", "cat_blocks", "Block Search", "Filter building blocks quickly in Kit Editor."));
        list.add(new EnhancementDef("blk_mat_rem", "cat_blocks", "Building Material Reminder", "Passive reminder when building blocks run out."));
        list.add(new EnhancementDef("blk_prio", "cat_blocks", "Block Selection Priority", "Highlights preferred block tiers in your inventory."));

        // 10. Potion Information
        list.add(new EnhancementDef("pot_inv_ind", "cat_potions", "Potion Inventory Indicator", "Shows total potion count in your inventory."));
        list.add(new EnhancementDef("pot_dur_disp", "cat_potions", "Potion Duration Display", "Displays active effect timers in a clean list."));
        list.add(new EnhancementDef("pot_hud", "cat_potions", "Potion Effect HUD", "Compact active potion effect summary widget."));
        list.add(new EnhancementDef("pot_low_warn", "cat_potions", "Low Potion Warning", "Alerts when an active effect has few seconds left.", true, 10, 3, 30, "s"));
        list.add(new EnhancementDef("pot_fav", "cat_potions", "Potion Favorites", "Highlight preferred potion types."));
        list.add(new EnhancementDef("pot_sort", "cat_potions", "Potion Sorting", "Groups potions together during manual sorting."));
        list.add(new EnhancementDef("pot_presets", "cat_potions", "Potion Presets", "Save potion groups in Kit templates."));
        list.add(new EnhancementDef("pot_search", "cat_potions", "Potion Search", "Search potion types in Kit Editor."));
        list.add(new EnhancementDef("pot_cmp", "cat_potions", "Potion Comparison", "Compare potion durations in Kit Comparison."));
        list.add(new EnhancementDef("pot_prio", "cat_potions", "Potion Priority Settings", "Custom sort order for potion categories."));

        // 11. Enchantment Improvements
        list.add(new EnhancementDef("enc_disp", "cat_enchants", "Enchantment Display", "Enhanced readable formatting in ControlCraft menus."));
        list.add(new EnhancementDef("enc_conflict", "cat_enchants", "Enchantment Conflict Warning", "Flags incompatible enchantments inside Enchantment Editor."));
        list.add(new EnhancementDef("enc_level", "cat_enchants", "Enchantment Level Display", "Shows Roman & max-level bounds clearly."));
        list.add(new EnhancementDef("enc_missing", "cat_enchants", "Missing Enchantment Warning", "Hints when key armor/tool pieces are unenchanted."));
        list.add(new EnhancementDef("enc_fav", "cat_enchants", "Enchantment Favorites", "Pin favorite enchantments at the top of lists."));
        list.add(new EnhancementDef("enc_search", "cat_enchants", "Enchantment Search", "Fast substring filtering across MC 26.2 registry."));
        list.add(new EnhancementDef("enc_cmp", "cat_enchants", "Enchantment Comparison", "Diffs enchantments side-by-side in Kit Comparison."));
        list.add(new EnhancementDef("enc_sugg", "cat_enchants", "Enchantment Item Suggestions", "Shows valid target items for each enchantment."));
        list.add(new EnhancementDef("enc_presets", "cat_enchants", "Enchantment Presets", "Quickly apply saved Enchantment Profiles."));
        list.add(new EnhancementDef("enc_prio", "cat_enchants", "Custom Enchantment Priority", "Sort Enchantment Editor lists by personal priority."));

        // 12. Durability Improvements
        list.add(new EnhancementDef("dur_armor", "cat_durability", "Armor Durability Warning", "Global warning threshold for worn armor.", true, 25, 5, 75, "%"));
        list.add(new EnhancementDef("dur_weapon", "cat_durability", "Weapon Durability Warning", "Warning when held weapon drops below threshold.", true, 20, 5, 75, "%"));
        list.add(new EnhancementDef("dur_tool", "cat_durability", "Tool Durability Warning", "Warning when held tool drops below threshold.", true, 15, 5, 60, "%"));
        list.add(new EnhancementDef("dur_elytra", "cat_durability", "Elytra Durability Warning", "Warning when Elytra drops below threshold.", true, 20, 5, 60, "%"));
        list.add(new EnhancementDef("dur_shield", "cat_durability", "Shield Durability Warning", "Warning when Shield drops below threshold.", true, 20, 5, 60, "%"));
        list.add(new EnhancementDef("dur_pct", "cat_durability", "Durability Percentage Display", "Shows exact % instead of only raw numbers."));
        list.add(new EnhancementDef("dur_thresh", "cat_durability", "Custom Warning Thresholds", "Enable per-category durability threshold tuning."));
        list.add(new EnhancementDef("dur_hud", "cat_durability", "Durability HUD Panel", "Compact HUD readout of active gear durability."));
        list.add(new EnhancementDef("dur_sort", "cat_durability", "Durability Sorting", "Sorts damaged items first when requested manually."));
        list.add(new EnhancementDef("dur_glow", "cat_durability", "Low Durability Item Highlight", "Subtle warning border around low-durability gear."));

        // 13. Quick Actions (explicitly player-triggered)
        list.add(new EnhancementDef("qa_kit", "cat_quick", "Quick Kit Switch Shortcut", "Enables one-tap player Kit switching from dashboard."));
        list.add(new EnhancementDef("qa_profile", "cat_quick", "Quick Profile Switch Shortcut", "Fast profile selector bar in Command Center."));
        list.add(new EnhancementDef("qa_search", "cat_quick", "Quick Item Search Shortcut", "Focuses Search Everywhere immediately on open."));
        list.add(new EnhancementDef("qa_inv", "cat_quick", "Quick Inventory Reference", "Adds inventory summary shortcut inside dashboard."));
        list.add(new EnhancementDef("qa_fav", "cat_quick", "Quick Favorite Actions", "Pins your favorite buttons on the Overview screen."));
        list.add(new EnhancementDef("qa_hud", "cat_quick", "Quick HUD Toggle", "Shows global Hide/Restore Widgets shortcut button."));
        list.add(new EnhancementDef("qa_theme", "cat_quick", "Quick Theme Switch", "Cycles themes from the Overview bar."));
        list.add(new EnhancementDef("qa_reset", "cat_quick", "Quick Config Reset Button", "Accessible confirmed reset shortcut in Tools."));
        list.add(new EnhancementDef("qa_shot", "cat_quick", "Quick Screenshot Hint", "Shows clean UI hint before screenshots."));
        list.add(new EnhancementDef("qa_menu", "cat_quick", "Custom Quick Action Menu", "Shows condensed action bar across dashboard tabs."));

        // 14. Visual Improvements
        list.add(new EnhancementDef("vis_glow", "cat_visual", "Important Item Glow", "Draws a soft accent glow behind favorited Kit icons."));
        list.add(new EnhancementDef("vis_hl", "cat_visual", "Custom Item Highlights", "Uses your active profile accent color on selected cards."));
        list.add(new EnhancementDef("vis_slot_hl", "cat_visual", "Inventory Slot Highlight", "Crisp focus border on hovered UI item slots."));
        list.add(new EnhancementDef("vis_sel_ind", "cat_visual", "Selected Item Indicator", "Shows clear active marker on chosen Kit/Profile items."));
        list.add(new EnhancementDef("vis_borders", "cat_visual", "Custom Slot Borders", "Applies beveled borders from your Profile Studio theme."));
        list.add(new EnhancementDef("vis_bg", "cat_visual", "Custom Inventory Background", "Uses subtle panel tinting for ControlCraft item grids."));
        list.add(new EnhancementDef("vis_rarity", "cat_visual", "Item Rarity Colors", "Colors item names by Minecraft rarity in editors."));
        list.add(new EnhancementDef("vis_tooltip", "cat_visual", "Custom Tooltip Style", "Consistent dark-slate styling on mod tooltips."));
        list.add(new EnhancementDef("vis_anim", "cat_visual", "Animated Item Selection", "Subtle pulse effect on selected GUI items (respects Reduced Motion)."));
        list.add(new EnhancementDef("vis_presets", "cat_visual", "Inventory Visual Presets", "Switch visual border/highlight presets quickly."));

        // 15. Notifications
        list.add(new EnhancementDef("ntf_totem", "cat_notify", "Totem Count Alert", "Toast alert when visible Totem count drops low."));
        list.add(new EnhancementDef("ntf_hp", "cat_notify", "Low Health Notification", "Informational toast when health crosses threshold."));
        list.add(new EnhancementDef("ntf_dur", "cat_notify", "Low Durability Notification", "Informational toast when gear durability runs low."));
        list.add(new EnhancementDef("ntf_full", "cat_notify", "Inventory Full Notification", "Informational toast when your inventory fills up."));
        list.add(new EnhancementDef("ntf_food", "cat_notify", "Low Food Notification", "Informational toast when hunger drops below threshold.", true, 8, 2, 16, " pts"));
        list.add(new EnhancementDef("ntf_missing", "cat_notify", "Missing Item Notification", "Toast reminder when a tracked Kit item is missing."));
        list.add(new EnhancementDef("ntf_rem", "cat_notify", "Important Item Reminder", "Periodic reminder for favorited inventory essentials."));
        list.add(new EnhancementDef("ntf_kit", "cat_notify", "Kit Change Notification", "Toast confirmation when switching Kits."));
        list.add(new EnhancementDef("ntf_prof", "cat_notify", "Profile Change Notification", "Toast confirmation when switching Profiles."));
        list.add(new EnhancementDef("ntf_custom", "cat_notify", "Custom Notification Rules", "Honors per-category toast filtering rules."));

        // 16. World Awareness (hidden containers/entities/portals excluded)
        list.add(new EnhancementDef("wld_biome", "cat_world", "Biome Indicator", "Displays the current biome name in HUD."));
        list.add(new EnhancementDef("wld_dim", "cat_world", "Dimension Indicator", "Displays Overworld / Nether / End badge."));
        list.add(new EnhancementDef("wld_coords", "cat_world", "Coordinates HUD", "Shows X / Y / Z coordinates cleanly on screen."));
        list.add(new EnhancementDef("wld_light", "cat_world", "Light Level Display", "Shows current block/sky light level at your feet."));
        list.add(new EnhancementDef("wld_weather", "cat_world", "Weather Indicator", "Shows Clear / Rain / Thunder status."));
        list.add(new EnhancementDef("wld_time", "cat_world", "Time of Day Display", "Displays in-game clock time (Day/Night & HH:MM)."));
        list.add(new EnhancementDef("wld_widget", "cat_world", "Custom World Info Widget", "Combines enabled world readouts into one compact card."));

        // 17. Building Improvements
        list.add(new EnhancementDef("bld_prof", "cat_building", "Building Mode Profile", "Manual shortcut to activate your Building profile."));
        list.add(new EnhancementDef("bld_fav", "cat_building", "Building Block Favorites", "Tracks favorite building materials inside Kit Manager."));
        list.add(new EnhancementDef("bld_cnt", "cat_building", "Building Material Counter", "Displays total count of your held building block."));
        list.add(new EnhancementDef("bld_assist", "cat_building", "Block Selection Notes", "Shows palette notes for your active Building Kit."));
        list.add(new EnhancementDef("bld_presets", "cat_building", "Building Presets", "Reusable Building Kit presets."));
        list.add(new EnhancementDef("bld_mode", "cat_building", "Placement Mode Indicator", "Shows current facing direction and crouch state."));
        list.add(new EnhancementDef("bld_inv_rem", "cat_building", "Building Inventory Reminder", "Warns when held building block drops low."));
        list.add(new EnhancementDef("bld_hud", "cat_building", "Building HUD", "Compact readout for blocks, direction & coordinates."));
        list.add(new EnhancementDef("bld_tool_rem", "cat_building", "Building Tool Reminder", "Reminds you if pickaxe/axe is missing in hotbar."));
        list.add(new EnhancementDef("bld_shortcuts", "cat_building", "Custom Building Shortcuts", "Quick links to Building Kits & HUD editor."));

        // 18. Exploration Improvements
        list.add(new EnhancementDef("exp_prof", "cat_explore", "Exploration Profile", "Manual shortcut to activate your Exploration profile."));
        list.add(new EnhancementDef("exp_hud", "cat_explore", "Exploration HUD", "Compact biome, direction, time & coordinates readout."));
        list.add(new EnhancementDef("exp_coords", "cat_explore", "Coordinates Reminder", "Keeps coordinates visible while exploring."));
        list.add(new EnhancementDef("exp_food", "cat_explore", "Food Availability Warning", "Alerts when total food count in inventory is low.", true, 8, 2, 32, " items"));
        list.add(new EnhancementDef("exp_gear", "cat_explore", "Equipment Reminder", "Reminds you if core survival tools are missing."));
        list.add(new EnhancementDef("exp_fav", "cat_explore", "Exploration Item Favorites", "Highlights torches, food, compass & pearls."));
        list.add(new EnhancementDef("exp_dim_ntf", "cat_explore", "Dimension Change Notification", "Toast alert when entering a new dimension."));
        list.add(new EnhancementDef("exp_kit", "cat_explore", "Exploration Kit Shortcut", "Pins an Exploration Kit button on Overview."));
        list.add(new EnhancementDef("exp_prio", "cat_explore", "Travel Item Priority", "Orders food/torches/blocks first in manual sort."));
        list.add(new EnhancementDef("exp_panel", "cat_explore", "Exploration Status Panel", "Combined travel readiness panel in HUD."));

        // 19. Interface & HUD Improvements
        list.add(new EnhancementDef("hud_hide_all", "cat_hud", "Hide All ControlCraft Widgets", "Globally hides every ControlCraft overlay (preserves layout)."));
        list.add(new EnhancementDef("hud_restore", "cat_hud", "Restore All Widgets Hint", "Shows a tiny badge when widgets are globally hidden."));
        list.add(new EnhancementDef("hud_pos", "cat_hud", "Custom Widget Positions", "Unlocks drag-positioning in HUD Editor."));
        list.add(new EnhancementDef("hud_size", "cat_hud", "Custom Widget Sizes", "Unlocks resizing controls in HUD Editor."));
        list.add(new EnhancementDef("hud_alpha", "cat_hud", "Widget Transparency", "Applies softer panel opacity to HUD widgets."));
        list.add(new EnhancementDef("hud_rules", "cat_hud", "Widget Visibility Rules", "Hides widgets automatically when not relevant."));
        list.add(new EnhancementDef("hud_presets", "cat_hud", "HUD Presets", "Quickly switch Minimal / Tactical / Streamer HUD."));
        list.add(new EnhancementDef("hud_minimal", "cat_hud", "Minimal HUD Mode", "Reduces widget padding and removes subtitles."));
        list.add(new EnhancementDef("hud_context", "cat_hud", "Contextual HUD", "Only shows Sequence/Kit widgets while active."));
        list.add(new EnhancementDef("hud_reset", "cat_hud", "HUD Reset Button", "Exposes quick reset button in HUD settings."));

        // 20. Advanced Control Improvements
        list.add(new EnhancementDef("ctl_prio", "cat_control", "Custom Action Priority", "Order action execution priority inside manual sequences."));
        list.add(new EnhancementDef("ctl_multikey", "cat_control", "Multiple Key Assignments", "Allow extra keyboard/mouse inputs bound to one action."));
        list.add(new EnhancementDef("ctl_detect", "cat_control", "Smart Keybind Conflict Detection", "Detects shared key assignments across all categories."));
        list.add(new EnhancementDef("ctl_cleanup", "cat_control", "Keybind Conflict Cleanup Preview", "Preview & undo moving duplicate keys to Unassigned."));
        list.add(new EnhancementDef("ctl_delays", "cat_control", "Custom Arbitrary Action Delays", "Allow custom ms delays (50-10000ms) in Key Sequences."));
        list.add(new EnhancementDef("ctl_profiles", "cat_control", "Keybind Profile Switching", "Maintain multiple independent Keybind Profiles."));
        list.add(new EnhancementDef("ctl_status", "cat_control", "Keybind Status Display", "Show active Keybind Profile name on Overview."));
        list.add(new EnhancementDef("ctl_notify", "cat_control", "Action Execution Notifications", "Notify on Keybind Profile switches & cleanups."));
        list.add(new EnhancementDef("ctl_rules", "cat_control", "Custom Input Rules", "Allow per-action input trigger configuration."));
        list.add(new EnhancementDef("ctl_presets", "cat_control", "Keybind Configuration Presets", "Export & import validated Keybind Profile JSON."));

        return Collections.unmodifiableList(list);
    }

    private static Map<String, EnhancementDef> buildById() {
        Map<String, EnhancementDef> map = new LinkedHashMap<>();
        for (EnhancementDef d : ENHANCEMENTS) map.put(d.id(), d);
        return map;
    }

    private static Map<String, List<EnhancementDef>> buildByCategory() {
        Map<String, List<EnhancementDef>> map = new LinkedHashMap<>();
        for (CategoryDef c : CATEGORIES) map.put(c.id(), new ArrayList<>());
        for (EnhancementDef d : ENHANCEMENTS) {
            map.computeIfAbsent(d.categoryId(), k -> new ArrayList<>()).add(d);
        }
        return map;
    }

    public static List<CategoryDef> getCategories() { return CATEGORIES; }
    public static List<EnhancementDef> getAll() { return ENHANCEMENTS; }
    public static List<EnhancementDef> getByCategory(String categoryId) {
        return BY_CATEGORY.getOrDefault(categoryId, List.of());
    }
    public static EnhancementDef get(String id) { return BY_ID.get(id); }

    public static boolean isEnabled(String id) {
        if (ControlCraftClient.getConfigManager() == null) return false;
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        if (cfg.enhancementStates == null) return false;
        // Strictly OFF by default!
        return Boolean.TRUE.equals(cfg.enhancementStates.get(id));
    }

    public static void setEnabled(String id, boolean value) {
        if (ControlCraftClient.getConfigManager() == null) return;
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        cfg.enhancementStates.put(id, value);
        ControlCraftClient.getConfigManager().save();
    }

    public static int getThreshold(String id) {
        EnhancementDef d = BY_ID.get(id);
        if (d == null) return 0;
        if (ControlCraftClient.getConfigManager() == null) return d.defaultThreshold();
        Integer stored = ControlCraftClient.getConfigManager().getConfig().enhancementThresholds.get(id);
        if (stored == null) return d.defaultThreshold();
        return Math.max(d.minThreshold(), Math.min(d.maxThreshold(), stored));
    }

    public static void setThreshold(String id, int value) {
        EnhancementDef d = BY_ID.get(id);
        if (d == null || ControlCraftClient.getConfigManager() == null) return;
        int clamped = Math.max(d.minThreshold(), Math.min(d.maxThreshold(), value));
        ControlCraftClient.getConfigManager().getConfig().enhancementThresholds.put(id, clamped);
        ControlCraftClient.getConfigManager().save();
    }

    public static int countEnabled() {
        int c = 0;
        for (EnhancementDef d : ENHANCEMENTS) if (isEnabled(d.id())) c++;
        return c;
    }

    public static void disableAll() {
        if (ControlCraftClient.getConfigManager() == null) return;
        ControlCraftClient.getConfigManager().getConfig().enhancementStates.clear();
        ControlCraftClient.getConfigManager().save();
    }

    public static List<EnhancementDef> search(String query) {
        if (query == null || query.isBlank()) return ENHANCEMENTS;
        String q = query.toLowerCase(Locale.ROOT).trim();
        List<EnhancementDef> res = new ArrayList<>();
        for (EnhancementDef d : ENHANCEMENTS) {
            if (d.name().toLowerCase(Locale.ROOT).contains(q)
                    || d.description().toLowerCase(Locale.ROOT).contains(q)
                    || d.id().toLowerCase(Locale.ROOT).contains(q)) {
                res.add(d);
            }
        }
        return res;
    }
}
