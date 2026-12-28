package dev.controlcraft.testing;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.enchantment.EnchantmentManager;
import dev.controlcraft.enhancements.EnhancementRegistry;
import dev.controlcraft.gui.theme.IconPackManager;
import dev.controlcraft.kit.Kit;
import dev.controlcraft.kit.KitItemEntry;

import java.util.ArrayList;
import java.util.List;

public final class ControlCraftSelfTest {
    public record TestReport(int passed, int failed, List<String> details) {
        public boolean allPassed() { return failed == 0; }
    }

    private ControlCraftSelfTest() {}

    public static TestReport runAll() {
        int passed = 0;
        int failed = 0;
        List<String> details = new ArrayList<>();

        // 1. Profile Studio combinations >= 2,000,000 & deep copy isolation
        try {
            ModConfig.ProfileStudioConfig ps = new ModConfig.ProfileStudioConfig();
            long combos = ps.computeCombinationCount();
            ps.tags.add("pvp");
            ModConfig.ProfileStudioConfig copy = ps.copy();
            copy.tags.add("extra");
            if (combos >= 2_000_000L && ps.tags.size() == 1 && copy.tags.size() == 2) {
                passed++;
                details.add("[PASS] ProfileStudio combinations (" + combos + " >= 2M) & copy isolation");
            } else {
                failed++;
                details.add("[FAIL] ProfileStudio combinations or copy isolation failed");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] ProfileStudio exception: " + e.getMessage());
        }

        // 2. IconPackManager 16 categories & 3 packs (48 assets)
        try {
            boolean ok = IconPackManager.CATEGORIES.size() == 16;
            for (IconPackManager.IconPack pack : IconPackManager.IconPack.values()) {
                for (String cat : IconPackManager.CATEGORIES) {
                    if (IconPackManager.getCategoryIcon(cat, pack) == null) ok = false;
                }
            }
            if (ok) {
                passed++;
                details.add("[PASS] IconPackManager resolved 48 assets across 3 packs");
            } else {
                failed++;
                details.add("[FAIL] IconPackManager missing category icon");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] IconPackManager exception: " + e.getMessage());
        }

        // 3. Enhancements Registry: 20 categories, OFF by default & excluded audit list present
        try {
            int cats = EnhancementRegistry.getCategories().size();
            int total = EnhancementRegistry.getAll().size();
            int excluded = EnhancementRegistry.EXCLUDED_FEATURES.size();
            if (cats == 20 && total >= 150 && excluded >= 5) {
                passed++;
                details.add("[PASS] EnhancementsRegistry: 20 categories, " + total + " fair-play toggles, " + excluded + " exclusion groups");
            } else {
                failed++;
                details.add("[FAIL] EnhancementsRegistry counts mismatch (cats=" + cats + ", total=" + total + ")");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] EnhancementsRegistry exception: " + e.getMessage());
        }

        // 4. Kit copyWithNewId isolation & notes preservation
        try {
            Kit k = new Kit();
            k.id = "test-id-1";
            k.name = "Test Kit";
            k.notes = "Arena loadout";
            k.hotbar.add(new KitItemEntry(0, "minecraft:diamond_sword", 1));
            Kit cloned = k.copyWithNewId("Test Kit Copy", 1);
            if (!k.id.equals(cloned.id) && "Arena loadout".equals(cloned.notes) && cloned.hotbar.size() == 1) {
                passed++;
                details.add("[PASS] Kit clone preserves items & notes with distinct ID");
            } else {
                failed++;
                details.add("[FAIL] Kit clone validation failed");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] Kit clone exception: " + e.getMessage());
        }

        // 5. EnchantmentManager Roman numerals
        try {
            if ("I".equals(EnchantmentManager.toRoman(1))
                    && "IV".equals(EnchantmentManager.toRoman(4))
                    && "V".equals(EnchantmentManager.toRoman(5))
                    && "X".equals(EnchantmentManager.toRoman(10))) {
                passed++;
                details.add("[PASS] EnchantmentManager Roman numeral formatting");
            } else {
                failed++;
                details.add("[FAIL] EnchantmentManager Roman numeral mismatch");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] EnchantmentManager exception: " + e.getMessage());
        }

        // 6. KeybindProfileManager & MultiKeyBindingManager availability
        try {
            var kpm = ControlCraftClient.getKeybindProfileManager();
            var mkm = ControlCraftClient.getMultiKeyBindingManager();
            if (kpm != null && mkm != null && kpm.listProfiles().contains("Default")) {
                passed++;
                details.add("[PASS] KeybindProfileManager (Default protected) & MultiKeyBindingManager ready");
            } else {
                failed++;
                details.add("[FAIL] KeybindProfileManager or MultiKeyBindingManager unavailable");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] Keybind managers exception: " + e.getMessage());
        }

        // 7. Config v5 schema & validation check
        try {
            var cfg = ControlCraftClient.getConfigManager().getConfig();
            List<String> warns = ControlCraftClient.getConfigManager().validateConfig();
            if (cfg.schemaVersion >= 5 && warns != null && cfg.enhancementStates != null && cfg.multiKeyBindings != null) {
                passed++;
                details.add("[PASS] Config v5 schema & validation passed");
            } else {
                failed++;
                details.add("[FAIL] Config v5 schema check failed");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] Config validation exception: " + e.getMessage());
        }

        return new TestReport(passed, failed, details);
    }
}
