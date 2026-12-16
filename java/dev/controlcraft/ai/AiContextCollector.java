package dev.controlcraft.ai;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.kit.Kit;

public final class AiContextCollector {
    public record ContextSnapshot(
            String activeProfile,
            String activeKitName,
            int totalKits,
            int sharedKeyConflicts,
            int configuredSequences,
            boolean hudEnabled,
            String hudPreset,
            String iconPack,
            boolean remoteAiConfigured
    ) {}

    private AiContextCollector() {}

    public static ContextSnapshot capture() {
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        String activeKitName = ControlCraftClient.getKitManager()
                .getKit(cfg.kitSwitching.lastUsedKitId)
                .map(k -> k.name)
                .orElse("None");
        int totalKits = ControlCraftClient.getKitManager().getAllKitsOrdered().size();
        int conflicts = ControlCraftClient.getKeybindManager().detectConflicts().size();
        String apiKey = ControlCraftClient.getConfigManager().loadAiApiKey();
        boolean remoteReady = "REMOTE_OPENAI_COMPAT".equals(cfg.ai.providerMode) && !apiKey.isBlank();

        return new ContextSnapshot(
                cfg.activeProfile,
                activeKitName,
                totalKits,
                conflicts,
                cfg.keySequences.size(),
                cfg.hud.enabled,
                cfg.hud.activePreset,
                cfg.profileStudio.iconPack,
                remoteReady
        );
    }
}
