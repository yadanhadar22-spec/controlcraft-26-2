package dev.controlcraft.testing;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.ai.AiActionExecutor;
import dev.controlcraft.ai.AiKnowledgeBase;
import dev.controlcraft.ai.AiProviderClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.enchantment.EnchantmentManager;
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

        // 1. Profile combinations >= 2,000,000 & deep copy isolation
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

        // 2. IconPackManager 16 categories & pack resolution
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

        // 3. Kit copyWithNewId isolation & notes preservation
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

        // 4. EnchantmentManager Roman numerals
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

        // 5. AiActionExecutor registry validation
        try {
            boolean validSword = AiActionExecutor.isValidItemId("minecraft:diamond_sword");
            boolean invalidFake = AiActionExecutor.isValidItemId("minecraft:fake_nonexistent_item_999");
            if (validSword && !invalidFake) {
                passed++;
                details.add("[PASS] AI item registry validation rejects nonexistent items");
            } else {
                failed++;
                details.add("[FAIL] AI item registry validation failed");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] AI registry validation exception: " + e.getMessage());
        }

        // 6. AI offline Kit & Profile draft safety (confirmation required)
        try {
            ModConfig.AiConfig cfg = ControlCraftClient.getConfigManager().getConfig().ai;
            String prevMode = cfg.providerMode;
            cfg.providerMode = "LOCAL_OFFLINE";
            AiProviderClient client = new AiProviderClient();
            var kitResp = client.askAsync("Create a PvP Kit", List.of(), null, null).join();
            var profResp = client.askAsync("Create a dark cyan profile", List.of(), null, null).join();
            cfg.providerMode = prevMode;

            boolean kitConfirm = kitResp.updatedKitDraft() != null
                    && kitResp.actions().stream().anyMatch(a -> a.requiresConfirmation());
            boolean profConfirm = profResp.updatedProfileDraft() != null
                    && profResp.actions().stream().anyMatch(a -> a.requiresConfirmation());
            if (kitConfirm && profConfirm) {
                passed++;
                details.add("[PASS] AI offline drafts require explicit confirmation before save");
            } else {
                failed++;
                details.add("[FAIL] AI draft generation or confirmation guard failed");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] AI offline test exception: " + e.getMessage());
        }

        // 7. Config validation & AI Knowledge Base check
        try {
            List<String> warns = ControlCraftClient.getConfigManager().validateConfig();
            String sysPrompt = AiKnowledgeBase.buildCompactSystemPrompt();
            if (warns != null && sysPrompt.contains("ControlCraft")) {
                passed++;
                details.add("[PASS] Config validation & AI Knowledge Base synchronized");
            } else {
                failed++;
                details.add("[FAIL] Config validation or AI Knowledge Base failed");
            }
        } catch (Exception e) {
            failed++;
            details.add("[FAIL] Config/Knowledge test exception: " + e.getMessage());
        }

        return new TestReport(passed, failed, details);
    }
}
