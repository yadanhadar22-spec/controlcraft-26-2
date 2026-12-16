package dev.controlcraft.ai;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.ai.AiActionExecutor.ActionType;
import dev.controlcraft.ai.AiActionExecutor.AiAction;
import dev.controlcraft.ai.AiActionExecutor.ProfileDraft;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.SettingsSearchIndex;
import dev.controlcraft.kit.Kit;
import dev.controlcraft.kit.KitItemEntry;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

public class AiProviderClient {
    public record AiResponse(
            String text,
            List<AiAction> actions,
            Kit updatedKitDraft,
            ProfileDraft updatedProfileDraft,
            boolean isError
    ) {}

    private static final Gson GSON = new Gson();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public CompletableFuture<AiResponse> askAsync(
            String userMessage,
            List<String> conversationHistory,
            Kit currentKitDraft,
            ProfileDraft currentProfileDraft
    ) {
        ModConfig.AiConfig aiCfg = ControlCraftClient.getConfigManager().getConfig().ai;
        AiContextCollector.ContextSnapshot ctx = AiContextCollector.capture();

        if ("REMOTE_OPENAI_COMPAT".equals(aiCfg.providerMode)) {
            String apiKey = ControlCraftClient.getConfigManager().loadAiApiKey();
            if (apiKey.isBlank()) {
                return CompletableFuture.completedFuture(new AiResponse(
                        "Remote AI Provider is selected, but no API key is configured.\n\n" +
                                "Open 'AI Provider Settings' to enter your API key (stored locally in ai_secrets.json, never exported), " +
                                "or switch to 'Local Offline Assistant' for immediate built-in help.",
                        List.of(), currentKitDraft, currentProfileDraft, true
                ));
            }
            return callRemoteOpenAiCompat(userMessage, conversationHistory, ctx, aiCfg, apiKey, currentKitDraft, currentProfileDraft);
        }

        return CompletableFuture.supplyAsync(() ->
                respondLocally(userMessage, conversationHistory, ctx, currentKitDraft, currentProfileDraft));
    }

    private CompletableFuture<AiResponse> callRemoteOpenAiCompat(
            String userMessage,
            List<String> conversationHistory,
            AiContextCollector.ContextSnapshot ctx,
            ModConfig.AiConfig aiCfg,
            String apiKey,
            Kit currentKitDraft,
            ProfileDraft currentProfileDraft
    ) {
        try {
            JsonObject body = new JsonObject();
            body.addProperty("model", aiCfg.modelName);
            JsonArray messages = new JsonArray();

            JsonObject sys = new JsonObject();
            sys.addProperty("role", "system");
            sys.addProperty("content", AiKnowledgeBase.buildCompactSystemPrompt() +
                    (aiCfg.includeMinimalContext
                            ? "\nContext: profile=" + ctx.activeProfile() + ", kit=" + ctx.activeKitName()
                            + ", conflicts=" + ctx.sharedKeyConflicts() + ", hud=" + ctx.hudPreset()
                            : ""));
            messages.add(sys);

            int start = Math.max(0, conversationHistory.size() - 6);
            for (int i = start; i < conversationHistory.size(); i++) {
                JsonObject m = new JsonObject();
                m.addProperty("role", i % 2 == 0 ? "user" : "assistant");
                m.addProperty("content", conversationHistory.get(i));
                messages.add(m);
            }

            JsonObject usr = new JsonObject();
            usr.addProperty("role", "user");
            usr.addProperty("content", userMessage);
            messages.add(usr);
            body.add("messages", messages);

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(aiCfg.endpointUrl))
                    .timeout(Duration.ofSeconds(Math.max(5, aiCfg.timeoutSeconds)))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body)))
                    .build();

            return httpClient.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                    .thenApply(resp -> {
                        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                            return new AiResponse(
                                    "Remote AI request failed (HTTP " + resp.statusCode() + ").\n" +
                                            "No configuration changes were made. Check your endpoint/API key or switch to Local Offline Assistant.",
                                    List.of(), currentKitDraft, currentProfileDraft, true
                            );
                        }
                        JsonObject json = GSON.fromJson(resp.body(), JsonObject.class);
                        String content = json.getAsJsonArray("choices")
                                .get(0).getAsJsonObject()
                                .getAsJsonObject("message")
                                .get("content").getAsString();
                        if (content.length() > aiCfg.maxResponseChars) {
                            content = content.substring(0, aiCfg.maxResponseChars) + "...";
                        }
                        List<AiAction> suggested = inferSafeNavigationActions(userMessage + " " + content);
                        return new AiResponse(content, suggested, currentKitDraft, currentProfileDraft, false);
                    })
                    .exceptionally(ex -> new AiResponse(
                            "Remote AI connection failed: " + ex.getMessage() + "\nNo changes were made.",
                            List.of(), currentKitDraft, currentProfileDraft, true
                    ));
        } catch (Exception e) {
            return CompletableFuture.completedFuture(new AiResponse(
                    "Invalid AI endpoint configuration: " + e.getMessage(),
                    List.of(), currentKitDraft, currentProfileDraft, true
            ));
        }
    }

    private AiResponse respondLocally(
            String rawMsg,
            List<String> history,
            AiContextCollector.ContextSnapshot ctx,
            Kit kitDraft,
            ProfileDraft profileDraft
    ) {
        String q = rawMsg == null ? "" : rawMsg.toLowerCase(Locale.ROOT).trim();
        List<AiAction> actions = new ArrayList<>();

        // 1. Natural Language Editing of an existing Kit Draft
        if (kitDraft != null && (q.contains("add ") || q.contains("remove ") || q.contains("rename") || q.contains("note") || q.contains("enchant"))) {
            Kit edited = kitDraft.copyWithNewId(kitDraft.name, kitDraft.orderIndex);
            StringBuilder changes = new StringBuilder("Updated Kit Draft '" + edited.name + "':\n");
            if (q.contains("pickaxe")) {
                AiActionExecutor.addValidatedItemToKit(edited, edited.hotbar.size(), "minecraft:diamond_pickaxe", 1, "minecraft:efficiency", "5", "minecraft:unbreaking", "3");
                changes.append("- Added Diamond Pickaxe (Efficiency V, Unbreaking III)\n");
            } else if (q.contains("remove") && q.contains("shield")) {
                edited.offhand = null;
                edited.hotbar.removeIf(e -> e.itemId.contains("shield"));
                changes.append("- Removed Shield from Kit draft\n");
            } else if (q.contains("note")) {
                edited.notes = rawMsg.replaceFirst("(?i).*note[: ]*", "").trim();
                changes.append("- Updated Kit note: ").append(edited.notes).append("\n");
            } else if (q.contains("lunge") || q.contains("spear")) {
                AiActionExecutor.addValidatedItemToKit(edited, 0, "minecraft:iron_spear", 1, "minecraft:lunge", "3");
                changes.append("- Added Iron Spear with Lunge III\n");
            } else {
                changes.append("- Preserved all existing items. Specify item (e.g. 'add pickaxe', 'remove shield', 'add note ...').\n");
            }
            changes.append("\n").append(AiActionExecutor.describeKitDraft(edited));
            actions.add(new AiAction(ActionType.SAVE_KIT_DRAFT, "Confirm & Save Kit", "", true));
            return new AiResponse(changes.toString(), actions, edited, profileDraft, false);
        }

        // 2. Natural Language Editing of an existing Profile Draft
        if (profileDraft != null && (q.contains("darker") || q.contains("cyan") || q.contains("purple") || q.contains("amber") || q.contains("compact") || q.contains("cyber") || q.contains("forge") || q.contains("hide"))) {
            if (q.contains("darker")) profileDraft.themePreset = ModConfig.ThemePreset.DEEP_CHARCOAL;
            if (q.contains("cyan") || q.contains("blue")) profileDraft.studio.accentColorPreset = "CYAN";
            if (q.contains("purple")) profileDraft.studio.accentColorPreset = "PURPLE";
            if (q.contains("amber")) profileDraft.studio.accentColorPreset = "AMBER";
            if (q.contains("cyber")) profileDraft.studio.iconPack = "cyber";
            if (q.contains("forge")) profileDraft.studio.iconPack = "forge";
            if (q.contains("compact")) profileDraft.hudPreset = "MINIMAL";
            if (q.contains("hide")) profileDraft.studio.showActivityPanel = false;

            actions.add(new AiAction(ActionType.SAVE_PROFILE_DRAFT, "Confirm & Save Profile", "", true));
            actions.add(new AiAction(ActionType.ACTIVATE_PROFILE_DRAFT, "Save & Activate Profile", "", true));
            return new AiResponse(
                    "Updated Profile Draft '" + profileDraft.studio.displayName + "':\n" +
                            "- Theme: " + profileDraft.themePreset.getDisplayName() + "\n" +
                            "- Accent: " + profileDraft.studio.accentColorPreset + "\n" +
                            "- Icon Pack: " + profileDraft.studio.iconPack + "\n" +
                            "- HUD Preset: " + profileDraft.hudPreset + "\n\n" +
                            "Click a confirmation button below when ready to save.",
                    actions, kitDraft, profileDraft, false
            );
        }

        // 3. Create a New Kit Proposal
        if (q.contains("kit") && (q.contains("create") || q.contains("make") || q.contains("build") || q.contains("combat") || q.contains("mining") || q.contains("survival") || q.contains("mobility"))) {
            Kit draft = new Kit();
            if (q.contains("mining")) {
                draft.name = "Miner Pro";
                draft.category = "Mining";
                draft.iconItemId = "minecraft:diamond_pickaxe";
                AiActionExecutor.addValidatedItemToKit(draft, 0, "minecraft:diamond_pickaxe", 1, "minecraft:efficiency", "5", "minecraft:unbreaking", "3");
                AiActionExecutor.addValidatedItemToKit(draft, 1, "minecraft:torch", 64);
                AiActionExecutor.addValidatedItemToKit(draft, 2, "minecraft:cooked_beef", 32);
            } else if (q.contains("combat") || q.contains("pvp") || q.contains("mobility")) {
                draft.name = q.contains("mobility") ? "Mobility Spear Kit" : "Combat Loadout";
                draft.category = "PvP";
                draft.iconItemId = "minecraft:diamond_sword";
                AiActionExecutor.addValidatedItemToKit(draft, 0, "minecraft:diamond_sword", 1, "minecraft:sharpness", "5", "minecraft:unbreaking", "3");
                AiActionExecutor.addValidatedItemToKit(draft, 1, "minecraft:iron_spear", 1, "minecraft:lunge", "3");
                AiActionExecutor.addValidatedItemToKit(draft, 2, "minecraft:ender_pearl", 16);
                AiActionExecutor.addValidatedItemToKit(draft, 3, "minecraft:golden_apple", 8);
                draft.offhand = new KitItemEntry(0, "minecraft:shield", 1);
            } else {
                draft.name = "Survival Essentials";
                draft.category = "General";
                draft.iconItemId = "minecraft:iron_sword";
                AiActionExecutor.addValidatedItemToKit(draft, 0, "minecraft:iron_sword", 1, "minecraft:sharpness", "3");
                AiActionExecutor.addValidatedItemToKit(draft, 1, "minecraft:iron_pickaxe", 1, "minecraft:efficiency", "3");
                AiActionExecutor.addValidatedItemToKit(draft, 2, "minecraft:cooked_beef", 32);
                AiActionExecutor.addValidatedItemToKit(draft, 3, "minecraft:torch", 32);
            }
            actions.add(new AiAction(ActionType.SAVE_KIT_DRAFT, "Confirm & Save Kit", "", true));
            actions.add(new AiAction(ActionType.NAVIGATE_SECTION, "Open Kit Manager", "KIT_MANAGER", false));
            return new AiResponse(
                    "Prepared a validated Kit Proposal (not saved yet):\n\n" +
                            AiActionExecutor.describeKitDraft(draft) +
                            "\nYou can ask me to modify it (e.g. 'add pickaxe', 'remove shield', 'add note...') or click 'Confirm & Save Kit'.",
                    actions, draft, profileDraft, false
            );
        }

        // 4. Create a New Profile Proposal
        if (q.contains("profile") && (q.contains("create") || q.contains("make") || q.contains("combat") || q.contains("minimal") || q.contains("clean") || q.contains("dark") || q.contains("colorful") || q.contains("exploration"))) {
            ProfileDraft pd = new ProfileDraft();
            if (q.contains("combat")) {
                pd.studio.displayName = "Combat Tactician";
                pd.studio.category = "Combat";
                pd.studio.accentColorPreset = "AMBER";
                pd.studio.iconPack = "forge";
                pd.themePreset = ModConfig.ThemePreset.DEEP_CHARCOAL;
                pd.hudPreset = "TACTICAL";
            } else if (q.contains("minimal") || q.contains("clean")) {
                pd.studio.displayName = "Clean Minimal";
                pd.studio.category = "General";
                pd.studio.accentColorPreset = "CYAN";
                pd.studio.iconPack = "default";
                pd.themePreset = ModConfig.ThemePreset.VANILLA_DARK;
                pd.hudPreset = "MINIMAL";
            } else if (q.contains("colorful") || q.contains("cyber")) {
                pd.studio.displayName = "Neon Cyber";
                pd.studio.category = "Creative";
                pd.studio.accentColorPreset = "PURPLE";
                pd.studio.iconPack = "cyber";
                pd.themePreset = ModConfig.ThemePreset.PURPLE_DUSK;
                pd.backgroundStyle = "NEBULA_DARK";
                pd.hudPreset = "STREAMER";
            } else {
                pd.studio.displayName = "Explorer Setup";
                pd.studio.category = "Exploration";
                pd.studio.accentColorPreset = "EMERALD";
                pd.themePreset = ModConfig.ThemePreset.OCEAN_SLATE;
                pd.hudPreset = "TACTICAL";
            }
            actions.add(new AiAction(ActionType.SAVE_PROFILE_DRAFT, "Confirm & Save Profile", "", true));
            actions.add(new AiAction(ActionType.ACTIVATE_PROFILE_DRAFT, "Save & Activate Profile", "", true));
            actions.add(new AiAction(ActionType.OPEN_PROFILE_STUDIO, "Open Profile Studio", "", false));
            return new AiResponse(
                    "Prepared a Profile Proposal (no active profile was modified):\n" +
                            "- Name: " + pd.studio.displayName + " (" + pd.studio.category + ")\n" +
                            "- Theme: " + pd.themePreset.getDisplayName() + " • Accent: " + pd.studio.accentColorPreset + "\n" +
                            "- Icon Pack: " + pd.studio.iconPack + " • HUD: " + pd.hudPreset + "\n\n" +
                            "You can ask to tweak colors/layout or confirm saving below.",
                    actions, kitDraft, pd, false
            );
        }

        // 5. Troubleshooting
        if (q.contains("not working") || q.contains("not appearing") || q.contains("not saving") || q.contains("fix") || q.contains("why") || q.contains("problem") || q.contains("conflict")) {
            StringBuilder diag = new StringBuilder("Diagnostics based on your current ControlCraft state:\n");
            diag.append("- Active Profile: ").append(ctx.activeProfile()).append(" | Active Kit: ").append(ctx.activeKitName()).append("\n");
            diag.append("- Shared Key Conflicts: ").append(ctx.sharedKeyConflicts()).append(" | Key Sequences: ").append(ctx.configuredSequences()).append("\n");
            diag.append("- HUD Enabled: ").append(ctx.hudEnabled() ? "ON" : "OFF").append(" (Preset: ").append(ctx.hudPreset()).append(")\n\n");
            if (q.contains("keybind") || q.contains("sequence") || q.contains("loop")) {
                diag.append("Likely fixes:\n1. Check Keybinds & Auto -> filter CONFLICTING -> open Sequence.\n2. Ensure 'Sequence Enabled: ON' and 'Automatic Key Sequence: ON'.\n3. If mouse clicks stop your loop, set 'Allow Interruption: OFF'.\n");
                actions.add(new AiAction(ActionType.NAVIGATE_SECTION, "Open Keybinds & Auto", "KEYBINDS", false));
            } else if (q.contains("hud")) {
                diag.append("Likely fixes:\n1. Ensure 'HUD Widgets Enabled: ON' in HUD & Interface.\n2. If 'Contextual HUD Only' is ON, widgets hide when no Kit/Sequence is active.\n");
                actions.add(new AiAction(ActionType.OPEN_HUD_EDITOR, "Open HUD Editor", "", false));
            } else {
                diag.append("Recommended steps:\n1. Run 'Validate Config' in Info & Tools.\n2. Note that equipping Kits works in Singleplayer or Creative multiplayer (not Survival servers).\n");
                actions.add(new AiAction(ActionType.NAVIGATE_SECTION, "Open Info & Tools", "TOOLS", false));
            }
            return new AiResponse(diag.toString(), actions, kitDraft, profileDraft, false);
        }

        // 6. Natural-Language Knowledge & Settings Search
        List<AiKnowledgeBase.KnowledgeTopic> topics = AiKnowledgeBase.search(q);
        List<SettingsSearchIndex.SearchEntry> entries = SettingsSearchIndex.search(q);
        if (!topics.isEmpty() || !entries.isEmpty()) {
            StringBuilder sb = new StringBuilder("Here is what I found in ControlCraft:\n\n");
            for (int i = 0; i < Math.min(3, topics.size()); i++) {
                var t = topics.get(i);
                sb.append("• ").append(t.title()).append(": ").append(t.summary()).append("\n  How: ").append(t.howTo()).append("\n");
                actions.add(new AiAction(ActionType.NAVIGATE_SECTION, "Open " + t.section().title, t.section().name(), false));
            }
            for (int i = 0; i < Math.min(3, entries.size()); i++) {
                var e = entries.get(i);
                sb.append("- ").append(e.label()).append(" (").append(e.section().title).append(")\n");
            }
            return new AiResponse(sb.toString(), actions, kitDraft, profileDraft, false);
        }

        // 7. Honest Fallback Help
        actions.add(new AiAction(ActionType.OPEN_PROFILE_STUDIO, "Open Profile Studio", "", false));
        actions.add(new AiAction(ActionType.NAVIGATE_SECTION, "Open Kit Manager", "KIT_MANAGER", false));
        return new AiResponse(
                "I'm running in Local Offline Assistant mode (no remote API key required).\n" +
                        "Ask me to:\n" +
                        "1. Create or edit a Kit (e.g. 'Create a combat Kit with a spear')\n" +
                        "2. Create or customize a Profile (e.g. 'Create a minimal dark profile')\n" +
                        "3. Find any setting or troubleshoot keybinds, HUD, or enchantments.",
                actions, kitDraft, profileDraft, false
        );
    }

    private List<AiAction> inferSafeNavigationActions(String text) {
        List<AiAction> list = new ArrayList<>();
        String low = text.toLowerCase(Locale.ROOT);
        if (low.contains("profile studio")) list.add(new AiAction(ActionType.OPEN_PROFILE_STUDIO, "Open Profile Studio", "", false));
        if (low.contains("hud")) list.add(new AiAction(ActionType.OPEN_HUD_EDITOR, "Open HUD Editor", "", false));
        if (low.contains("kit")) list.add(new AiAction(ActionType.NAVIGATE_SECTION, "Open Kit Manager", "KIT_MANAGER", false));
        if (low.contains("enchant")) list.add(new AiAction(ActionType.NAVIGATE_SECTION, "Open Enchant & Item", "ENCHANTMENTS", false));
        if (low.contains("sequence") || low.contains("keybind")) list.add(new AiAction(ActionType.NAVIGATE_SECTION, "Open Keybinds & Auto", "KEYBINDS", false));
        return list;
    }
}
