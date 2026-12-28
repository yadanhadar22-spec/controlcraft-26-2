package dev.controlcraft.keybind;

import com.mojang.blaze3d.platform.InputConstants;
import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.mixin.KeyMappingAccessor;
import dev.controlcraft.notification.ControlCraftSounds;
import dev.controlcraft.notification.NotificationManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class KeySequenceManager {
    public record ActiveSequenceProgress(
            String keyDisplayName,
            String currentActionName,
            int stepIndex,
            int totalSteps,
            int currentLoop,
            int maxLoops
    ) {}

    private static class RuntimeSequenceState {
        int currentIndex = 0;
        long lastTriggerTimeMs = 0L;
        boolean keyCurrentlyHeld = false;
        boolean waitingForRelease = false;

        // Automatic sequence runner state
        boolean autoRunning = false;
        long nextStepTimeMs = 0L;
        int currentLoop = 1;
        long keyDownAtMs = 0L;
        long lastTapAtMs = 0L;
        int releaseStepAtTick = 0;
    }

    private final ConfigManager configManager;
    private final KeybindManager keybindManager;
    private final NotificationManager notificationManager;
    private final Map<String, RuntimeSequenceState> runtimeStates = new HashMap<>();

    public KeySequenceManager(ConfigManager configManager, KeybindManager keybindManager, NotificationManager notificationManager) {
        this.configManager = configManager;
        this.keybindManager = keybindManager;
        this.notificationManager = notificationManager;
    }

    public void resetAllRuntimeState() {
        for (ModConfig.KeySequenceRule rule : configManager.getConfig().keySequences.values()) {
            releaseAllInRule(rule);
        }
        runtimeStates.clear();
    }

    public void cancelAllActiveSequences(boolean notify) {
        boolean anyCancelled = false;
        for (var entry : runtimeStates.entrySet()) {
            if (entry.getValue().autoRunning) {
                entry.getValue().autoRunning = false;
                entry.getValue().currentIndex = 0;
                anyCancelled = true;
            }
        }
        for (ModConfig.KeySequenceRule rule : configManager.getConfig().keySequences.values()) {
            releaseAllInRule(rule);
        }
        if (anyCancelled && notify) {
            notificationManager.showInfo("Active key sequences cancelled.");
        }
    }

    public List<ActiveSequenceProgress> getActiveSequences() {
        List<ActiveSequenceProgress> active = new ArrayList<>();
        for (var entry : runtimeStates.entrySet()) {
            RuntimeSequenceState st = entry.getValue();
            if (!st.autoRunning) continue;
            ModConfig.KeySequenceRule rule = configManager.getConfig().keySequences.get(entry.getKey());
            if (rule == null || rule.orderedActionKeys.isEmpty()) continue;
            int idx = Math.max(0, Math.min(rule.orderedActionKeys.size() - 1, st.currentIndex));
            String actionName = Component.translatable(rule.orderedActionKeys.get(idx)).getString();
            active.add(new ActiveSequenceProgress(
                    rule.keyDisplayName,
                    actionName,
                    idx + 1,
                    rule.orderedActionKeys.size(),
                    st.currentLoop,
                    rule.maxLoops
            ));
        }
        return active;
    }

    public ModConfig.KeySequenceRule getOrCreateRule(String keyId, List<KeyMapping> assignedActions) {
        ModConfig cfg = configManager.getConfig();
        ModConfig.KeySequenceRule existing = cfg.keySequences.get(keyId);
        if (existing != null) {
            syncRuleActions(existing, assignedActions);
            return existing;
        }
        ModConfig.KeySequenceRule rule = new ModConfig.KeySequenceRule();
        rule.keyId = keyId;
        rule.delayMs = cfg.sequenceSettings.defaultDelayMs;
        rule.delaySeconds = rule.delayMs / 1000.0;
        if (!assignedActions.isEmpty()) {
            rule.keyDisplayName = assignedActions.get(0).getTranslatedKeyMessage().getString();
            for (KeyMapping km : assignedActions) rule.orderedActionKeys.add(km.getName());
        }
        cfg.keySequences.put(keyId, rule);
        configManager.save();
        return rule;
    }

    public void syncRuleActions(ModConfig.KeySequenceRule rule, List<KeyMapping> assignedActions) {
        List<String> validKeys = new ArrayList<>();
        for (KeyMapping km : assignedActions) validKeys.add(km.getName());
        rule.orderedActionKeys.removeIf(k -> !validKeys.contains(k));
        for (String k : validKeys) {
            if (!rule.orderedActionKeys.contains(k)) rule.orderedActionKeys.add(k);
        }
        if (!assignedActions.isEmpty()) rule.keyDisplayName = assignedActions.get(0).getTranslatedKeyMessage().getString();
    }

    public List<String> validateRule(ModConfig.KeySequenceRule rule) {
        List<String> issues = new ArrayList<>();
        if (rule.orderedActionKeys.size() < 2) {
            issues.add("Sequence requires at least 2 actions.");
        }
        int minDelay = configManager.getConfig().sequenceSettings.minimumSafeDelayMs;
        if (rule.delayMs < minDelay) {
            issues.add("Delay (" + rule.delayMs + "ms) is below safe minimum (" + minDelay + "ms).");
        }
        for (String key : rule.orderedActionKeys) {
            if (keybindManager.findByTranslationKey(key) == null) {
                issues.add("Missing keybind action: " + key);
            }
        }
        return issues;
    }

    public void previewRule(ModConfig.KeySequenceRule rule) {
        if (rule.orderedActionKeys.isEmpty()) {
            notificationManager.showError("No actions in sequence.");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rule.orderedActionKeys.size(); i++) {
            if (i > 0) sb.append(" -> ");
            sb.append(Component.translatable(rule.orderedActionKeys.get(i)).getString());
        }
        String mode = rule.automaticSequence ? ("AUTO " + getEffectiveDelayMs(rule, 0) + "ms") : ("MANUAL " + rule.delaySeconds + "s");
        notificationManager.showInfo("Sequence (" + mode + "): " + sb);
    }

    public boolean handleInputEvent(InputConstants.Key key, boolean isDown) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) return false;

        String keyId = key.getName();
        ModConfig.KeySequenceGlobalConfig global = configManager.getConfig().sequenceSettings;

        // Allow interruption by other keys if an automatic sequence is active
        if (isDown && global.globalInterruptionAllowed) {
            for (var entry : runtimeStates.entrySet()) {
                if (!entry.getKey().equals(keyId) && entry.getValue().autoRunning) {
                    ModConfig.KeySequenceRule otherRule = configManager.getConfig().keySequences.get(entry.getKey());
                    if (otherRule != null && otherRule.allowInterruption) {
                        entry.getValue().autoRunning = false;
                        releaseAllInRule(otherRule);
                    }
                }
            }
        }

        List<KeyMapping> assigned = keybindManager.getActionsForKeyId(keyId);
        if (assigned.size() < 2) return false;

        ModConfig.KeySequenceRule rule = configManager.getConfig().keySequences.get(keyId);
        if (rule == null || !rule.enabled) return false;
        syncRuleActions(rule, assigned);
        if (rule.orderedActionKeys.isEmpty()) return false;

        RuntimeSequenceState state = runtimeStates.computeIfAbsent(keyId, k -> new RuntimeSequenceState());
        long now = System.currentTimeMillis();
        state.keyCurrentlyHeld = isDown;

        // Branch 1: Automatic Key Sequence Mode
        if (rule.automaticSequence) {
            if (!isDown) {
                state.waitingForRelease = false;
                if ("HOLD".equalsIgnoreCase(rule.inputTriggerMode) && state.autoRunning) {
                    state.autoRunning = false;
                    releaseAllInRule(rule);
                }
                return true;
            }

            if (state.waitingForRelease) return true;
            state.waitingForRelease = true;

            if ("DOUBLE_TAP".equalsIgnoreCase(rule.inputTriggerMode)) {
                if (now - state.lastTapAtMs > 350L) {
                    state.lastTapAtMs = now;
                    return true;
                }
                state.lastTapAtMs = 0L;
            }

            if (state.autoRunning) {
                if (rule.allowInterruption) {
                    state.autoRunning = false;
                    releaseAllInRule(rule);
                    if (rule.restartOnKeyPress) {
                        startAutomaticSequence(mc, rule, state, now);
                    }
                }
                return true;
            }

            if (!checkCondition(mc, rule)) {
                return true;
            }
            if (global.validateBeforeRun && !validateRule(rule).isEmpty()) {
                if (global.warnOnMissingKeybind) {
                    notificationManager.showError("Sequence validation failed for " + rule.keyDisplayName);
                }
                return true;
            }

            startAutomaticSequence(mc, rule, state, now);
            return true;
        }

        // Branch 2: Existing Manual Mode (100% preserved)
        if (!isDown) {
            state.waitingForRelease = false;
            releaseAllInRule(rule);
            return true;
        }
        if (rule.advanceOnlyOnSeparatePresses && state.waitingForRelease) return true;

        long delayMs = (long) Math.max(50.0, rule.delaySeconds * 1000.0);
        if (state.lastTriggerTimeMs > 0 && (now - state.lastTriggerTimeMs) < delayMs) {
            if (rule.restartOnKeyPress) state.currentIndex = 0;
            else return true;
        }

        executeCurrentStep(rule, state, now, false);
        state.waitingForRelease = true;
        return true;
    }

    private void startAutomaticSequence(Minecraft mc, ModConfig.KeySequenceRule rule, RuntimeSequenceState state, long now) {
        state.autoRunning = true;
        state.currentIndex = 0;
        state.currentLoop = 1;
        if (rule.notifyOnStart) {
            notificationManager.showInfo("Started sequence: " + rule.keyDisplayName);
        }
        executeAutoStep(mc, rule, state, now);
    }

    private void executeAutoStep(Minecraft mc, ModConfig.KeySequenceRule rule, RuntimeSequenceState state, long now) {
        if (!state.autoRunning || rule.orderedActionKeys.isEmpty()) return;

        int executedIdx = state.currentIndex;
        executeCurrentStep(rule, state, now, true);
        state.releaseStepAtTick = 2;

        if (rule.playStepSound && configManager.getConfig().sequenceSettings.playSoundEffects && mc.getSoundManager() != null) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ControlCraftSounds.SEQUENCE_STEP, 1.0f));
        }
        if (rule.notifyOnStep || configManager.getConfig().sequenceSettings.showStepToasts) {
            String act = Component.translatable(rule.orderedActionKeys.get(executedIdx)).getString();
            notificationManager.showInfo("Step " + (executedIdx + 1) + "/" + rule.orderedActionKeys.size() + ": " + act);
        }

        // Check if we finished a full pass
        if (state.currentIndex == 0 || state.currentIndex >= rule.orderedActionKeys.size()) {
            boolean unlimited = rule.maxLoops <= 0;
            if (!unlimited && state.currentLoop >= rule.maxLoops && (rule.stopAfterSequence || !rule.repeat)) {
                state.autoRunning = false;
                if (rule.notifyOnComplete && configManager.getConfig().sequenceSettings.showCompletionToasts) {
                    notificationManager.showSuccess("SEQUENCE DONE", rule.keyDisplayName);
                }
                return;
            }
            state.currentLoop++;
            state.currentIndex = 0;
        }

        long stepDelay = getEffectiveDelayMs(rule, executedIdx);
        state.nextStepTimeMs = now + stepDelay;
    }

    public int getEffectiveDelayMs(ModConfig.KeySequenceRule rule, int stepIndex) {
        int minSafe = configManager.getConfig().sequenceSettings.minimumSafeDelayMs;
        if (rule.perActionDelaysMs != null && stepIndex >= 0 && stepIndex < rule.perActionDelaysMs.size()) {
            int custom = rule.perActionDelaysMs.get(stepIndex);
            if (custom > 0) return Math.max(minSafe, custom);
        }
        int base = switch (rule.speedPreset == null ? "NORMAL" : rule.speedPreset.toUpperCase(Locale.ROOT)) {
            case "SLOW" -> 600;
            case "FAST" -> 100;
            case "CUSTOM" -> rule.delayMs;
            default -> 250;
        };
        return Math.max(minSafe, base);
    }

    public boolean checkCondition(Minecraft mc, ModConfig.KeySequenceRule rule) {
        if (mc.player == null || rule.conditionType == null || "ALWAYS".equals(rule.conditionType)) return true;
        return switch (rule.conditionType) {
            case "HEALTH_BELOW_50" -> mc.player.getHealth() < (mc.player.getMaxHealth() * 0.5f);
            case "HUNGRY" -> mc.player.getFoodData().getFoodLevel() < 16;
            case "IN_WATER" -> mc.player.isInWater();
            case "ON_GROUND" -> mc.player.onGround();
            case "SNEAKING" -> mc.player.isShiftKeyDown();
            case "SPRINTING" -> mc.player.isSprinting();
            case "HOLDING_ITEM" -> !mc.player.getMainHandItem().isEmpty();
            default -> true;
        };
    }

    public void tick(Minecraft client) {
        ModConfig.KeySequenceGlobalConfig global = configManager.getConfig().sequenceSettings;
        if (global.stopOnCancelKey && KeybindManager.CANCEL_SEQUENCE_KEY != null) {
            while (KeybindManager.CANCEL_SEQUENCE_KEY.consumeClick()) {
                cancelAllActiveSequences(true);
            }
        }

        if (client.gui.screen() != null) {
            if (global.autoResetOnScreenOpen) {
                cancelAllActiveSequences(false);
            }
            return;
        }

        long now = System.currentTimeMillis();
        for (var entry : configManager.getConfig().keySequences.entrySet()) {
            ModConfig.KeySequenceRule rule = entry.getValue();
            if (!rule.enabled || rule.orderedActionKeys.isEmpty()) continue;
            RuntimeSequenceState state = runtimeStates.get(entry.getKey());
            if (state == null) continue;

            if (rule.automaticSequence) {
                if (state.releaseStepAtTick > 0) {
                    state.releaseStepAtTick--;
                    if (state.releaseStepAtTick == 0) releaseAllInRule(rule);
                }
                if (state.autoRunning && now >= state.nextStepTimeMs) {
                    executeAutoStep(client, rule, state, now);
                }
                continue;
            }

            // Manual Mode continuous/hold tick
            boolean shouldAutoStep = rule.continuousCycle || (rule.holdToRepeat && state.keyCurrentlyHeld);
            if (!shouldAutoStep) continue;
            long delayMs = (long) Math.max(50.0, rule.delaySeconds * 1000.0);
            if (now - state.lastTriggerTimeMs >= delayMs) {
                if (state.currentIndex < rule.orderedActionKeys.size() || rule.repeat) {
                    executeCurrentStep(rule, state, now, false);
                }
            }
        }
    }

    private void executeCurrentStep(ModConfig.KeySequenceRule rule, RuntimeSequenceState state, long now, boolean isAuto) {
        if (rule.orderedActionKeys.isEmpty()) return;
        if (state.currentIndex >= rule.orderedActionKeys.size()) {
            if (rule.repeat || isAuto) state.currentIndex = 0;
            else return;
        }
        releaseAllInRule(rule);
        String actionKeyName = rule.orderedActionKeys.get(state.currentIndex);
        KeyMapping targetMapping = keybindManager.findByTranslationKey(actionKeyName);
        if (targetMapping != null) {
            targetMapping.setDown(true);
            KeyMappingAccessor accessor = (KeyMappingAccessor) targetMapping;
            accessor.controlcraft$setClickCount(accessor.controlcraft$getClickCount() + 1);
            if (configManager.getConfig().advanced.diagnosticLogging || configManager.getConfig().sequenceSettings.logSequenceExecution) {
                ControlCraftClient.LOGGER.info("Sequence step {} ({}) executed for {}", state.currentIndex + 1, actionKeyName, rule.keyId);
            }
        }
        state.lastTriggerTimeMs = now;
        state.currentIndex++;
        if (!isAuto && state.currentIndex >= rule.orderedActionKeys.size()) {
            state.currentIndex = (rule.repeat || rule.resetAfterFinal) ? 0 : rule.orderedActionKeys.size();
        }
    }

    private void releaseAllInRule(ModConfig.KeySequenceRule rule) {
        for (String actionName : rule.orderedActionKeys) {
            KeyMapping km = keybindManager.findByTranslationKey(actionName);
            if (km != null) km.setDown(false);
        }
    }
}
