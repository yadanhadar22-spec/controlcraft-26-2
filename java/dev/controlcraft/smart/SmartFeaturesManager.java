package dev.controlcraft.smart;

import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.kit.Kit;
import dev.controlcraft.kit.KitManager;
import dev.controlcraft.kit.KitSwitchingManager;
import dev.controlcraft.notification.NotificationManager;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class SmartFeaturesManager {
    private final ConfigManager configManager;
    private final KitManager kitManager;
    private final KitSwitchingManager kitSwitchingManager;
    private final NotificationManager notificationManager;

    private String currentSuggestionText = "";
    private String suggestedKitId = "";
    private boolean suggestionDismissed = false;
    private long lastSuggestionCheckMs = 0L;
    private long lastReminderMs = System.currentTimeMillis();
    private long lastAutoSwitchMs = 0L;
    private String lastAutoRuleId = "";

    public SmartFeaturesManager(ConfigManager configManager, KitManager kitManager,
                                KitSwitchingManager kitSwitchingManager, NotificationManager notificationManager) {
        this.configManager = configManager;
        this.kitManager = kitManager;
        this.kitSwitchingManager = kitSwitchingManager;
        this.notificationManager = notificationManager;
    }

    public String getCurrentSuggestionText() {
        return suggestionDismissed ? "" : currentSuggestionText;
    }

    public String getSuggestedKitId() {
        return suggestedKitId;
    }

    public void dismissSuggestion() {
        suggestionDismissed = true;
    }

    public void acceptSuggestion() {
        if (suggestedKitId.isEmpty()) return;
        kitManager.getKit(suggestedKitId).ifPresent(kit -> {
            kitSwitchingManager.applyKit(kit);
            suggestionDismissed = true;
            currentSuggestionText = "";
        });
    }

    public void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        long now = System.currentTimeMillis();
        ModConfig.SmartFeaturesConfig cfg = configManager.getConfig().smart;

        // 1. Smart Kit Suggestions (every 3 seconds, non-intrusive, never auto-equips)
        if (cfg.smartSuggestionsEnabled && now - lastSuggestionCheckMs >= 3000L) {
            lastSuggestionCheckMs = now;
            evaluateSmartSuggestion(mc);
        }

        // 2. Automatic Kit Reminder
        if (cfg.kitReminderEnabled && cfg.reminderIntervalSeconds >= 30) {
            if (now - lastReminderMs >= cfg.reminderIntervalSeconds * 1000L) {
                lastReminderMs = now;
                if (!kitManager.getAllKitsOrdered().isEmpty() && configManager.getConfig().kitSwitching.lastUsedKitId.isEmpty()) {
                    notificationManager.showInfo("Tip: Press Quick Switch or Open Kit Wheel to equip a Kit.");
                }
            }
        }

        // 3. Automatic Profile / Kit Switching (priority-sorted with cooldown & anti-loop)
        if (cfg.autoProfileSwitchingEnabled && !cfg.autoSwitchRules.isEmpty()) {
            if (now - lastAutoSwitchMs >= Math.max(1000, cfg.autoSwitchCooldownMs)) {
                evaluateAutoSwitchRules(mc, now, cfg.autoSwitchRules);
            }
        }
    }

    private void evaluateSmartSuggestion(Minecraft mc) {
        if (mc.player == null) return;
        ItemStack held = mc.player.getMainHandItem();
        if (held.isEmpty()) return;
        String itemId = held.getItem().toString().toLowerCase(Locale.ROOT);
        String activeKitId = configManager.getConfig().kitSwitching.lastUsedKitId;

        String desiredCategory = null;
        if (itemId.contains("pickaxe") || itemId.contains("shovel")) desiredCategory = "Mining";
        else if (itemId.contains("sword") || itemId.contains("spear") || itemId.contains("mace")) desiredCategory = "PvP";
        else if (itemId.contains("redstone") || itemId.contains("repeater") || itemId.contains("piston")) desiredCategory = "Redstone";

        if (desiredCategory == null) return;
        for (Kit k : kitManager.getAllKitsOrdered()) {
            if (k.category != null && k.category.equalsIgnoreCase(desiredCategory)) {
                if (!k.id.equals(activeKitId) && !k.id.equals(suggestedKitId)) {
                    suggestedKitId = k.id;
                    currentSuggestionText = "Suggested Kit: " + k.name + " (" + desiredCategory + ")";
                    suggestionDismissed = false;
                }
                return;
            }
        }
    }

    private void evaluateAutoSwitchRules(Minecraft mc, long now, List<ModConfig.AutoSwitchRule> rules) {
        List<ModConfig.AutoSwitchRule> sorted = rules.stream()
                .filter(r -> r.enabled && r.targetId != null && !r.targetId.isBlank())
                .sorted(Comparator.comparingInt(r -> r.priority))
                .toList();

        for (ModConfig.AutoSwitchRule rule : sorted) {
            if (!matchesCondition(mc, rule.condition)) continue;
            if (rule.id.equals(lastAutoRuleId)) return; // anti-loop: do not re-trigger same rule continuously
            lastAutoRuleId = rule.id;
            lastAutoSwitchMs = now;

            if (rule.isKitTarget) {
                kitManager.getKit(rule.targetId).ifPresent(kit -> {
                    kitSwitchingManager.applyKit(kit);
                    configManager.getActivityLog().record("Auto-Switch", "Rule '" + rule.name + "' equipped Kit '" + kit.name + "'");
                });
            } else {
                if (configManager.loadProfile(rule.targetId)) {
                    notificationManager.showInfo("Auto-switched profile: " + rule.targetId);
                    configManager.getActivityLog().record("Auto-Switch", "Rule '" + rule.name + "' loaded profile '" + rule.targetId + "'");
                }
            }
            return;
        }
    }

    private boolean matchesCondition(Minecraft mc, String condition) {
        if (mc.player == null || condition == null) return false;
        String held = mc.player.getMainHandItem().getItem().toString().toLowerCase(Locale.ROOT);
        return switch (condition) {
            case "HOLDING_SWORD" -> held.contains("sword") || held.contains("spear") || held.contains("mace");
            case "HOLDING_PICKAXE" -> held.contains("pickaxe");
            case "LOW_HEALTH" -> mc.player.getHealth() < (mc.player.getMaxHealth() * 0.4f);
            case "IN_WATER" -> mc.player.isInWater();
            case "SNEAKING" -> mc.player.isShiftKeyDown();
            default -> false;
        };
    }

    public void applyOneClickSetup(String presetName) {
        ModConfig cfg = configManager.getConfig();
        switch (presetName) {
            case "PVP_READY" -> {
                cfg.hud.enabled = true;
                cfg.hud.activePreset = "TACTICAL";
                cfg.smart.smartSuggestionsEnabled = true;
                cfg.sequenceSettings.defaultDelayMs = 100;
                cfg.appearance.themePreset = ModConfig.ThemePreset.DEEP_CHARCOAL;
                cfg.appearance.accentPreset = "AMBER";
            }
            case "BUILDER_SETUP" -> {
                cfg.hud.enabled = true;
                cfg.hud.activePreset = "MINIMAL";
                cfg.smart.smartSuggestionsEnabled = true;
                cfg.sequenceSettings.defaultDelayMs = 250;
                cfg.appearance.themePreset = ModConfig.ThemePreset.OCEAN_SLATE;
                cfg.appearance.accentPreset = "CYAN";
            }
            case "MINER_SETUP" -> {
                cfg.hud.enabled = true;
                cfg.hud.activePreset = "TACTICAL";
                cfg.smart.kitReminderEnabled = true;
                cfg.appearance.themePreset = ModConfig.ThemePreset.MIDNIGHT_BLUE;
                cfg.appearance.accentPreset = "EMERALD";
            }
            default -> {
                cfg.hud.activePreset = "MINIMAL";
                cfg.smart.autoProfileSwitchingEnabled = false;
                cfg.appearance.themePreset = ModConfig.ThemePreset.VANILLA_DARK;
                cfg.appearance.accentPreset = "CYAN";
            }
        }
        configManager.save();
        configManager.getActivityLog().record("Smart Setup", "Applied One-Click setup: " + presetName);
        notificationManager.showSuccess("SETUP APPLIED", presetName.replace('_', ' '));
    }
}
