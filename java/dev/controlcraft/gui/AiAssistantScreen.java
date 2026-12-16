package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.ai.AiActionExecutor;
import dev.controlcraft.ai.AiActionExecutor.AiAction;
import dev.controlcraft.ai.AiActionExecutor.ProfileDraft;
import dev.controlcraft.ai.AiProviderClient;
import dev.controlcraft.ai.AiProviderClient.AiResponse;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.IconPackManager;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.kit.Kit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class AiAssistantScreen extends Screen {
    public record ChatMessage(String sender, String body, boolean isError) {}

    private static final List<ChatMessage> SHARED_HISTORY = new ArrayList<>();
    private static final List<String> RAW_HISTORY = new ArrayList<>();

    private final Screen parent;
    private final AiProviderClient aiClient = new AiProviderClient();

    private boolean settingsMode = false;
    private boolean waitingForReply = false;
    private CompletableFuture<AiResponse> inFlightFuture;

    private Kit pendingKitDraft;
    private ProfileDraft pendingProfileDraft;
    private List<AiAction> lastActions = List.of();

    private EditBox inputBox;
    private EditBox endpointBox;
    private EditBox modelBox;
    private EditBox apiKeyBox;

    private int scrollOffsetLines = 0;
    private final List<RenderedLine> cachedLines = new ArrayList<>();
    private int cachedWrapWidth = -1;

    private record RenderedLine(FormattedCharSequence seq, int color) {}

    private static final String[] SUGGESTED_PROMPTS = {
            "Create a PvP Kit",
            "Create a Dark Cyan Profile",
            "How do Key Sequences work?",
            "Check my Keybind Conflicts",
            "How does Enchantment Editor work?",
            "How do Icon Packs & Profile Studio work?"
    };

    public AiAssistantScreen(Screen parent) {
        super(Component.literal("ControlCraft AI Assistant"));
        this.parent = parent;
        if (SHARED_HISTORY.isEmpty()) {
            SHARED_HISTORY.add(new ChatMessage(
                    "AI",
                    "Welcome to ControlCraft AI Assistant!\n" +
                            "Ask how any feature works, request a Kit or Profile draft (e.g. 'Create a PvP Kit' or 'Create a dark cyan profile'), " +
                            "or diagnose keybind conflicts and config issues.\n" +
                            "Nothing is saved without your explicit confirmation.",
                    false
            ));
        }
    }

    @Override
    protected void init() {
        this.clearWidgets();
        ModConfig.AiConfig aiCfg = ControlCraftClient.getConfigManager().getConfig().ai;
        cachedWrapWidth = -1; // force re-wrap for new dimensions

        // Top bar
        this.addRenderableWidget(Button.builder(Component.literal(settingsMode ? "Back to Chat" : "AI Provider Settings"), btn -> {
            settingsMode = !settingsMode;
            this.init();
        }).bounds(this.width - 270, 7, 130, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("New Chat"), btn -> {
            cancelPending();
            SHARED_HISTORY.clear();
            RAW_HISTORY.clear();
            pendingKitDraft = null;
            pendingProfileDraft = null;
            lastActions = List.of();
            SHARED_HISTORY.add(new ChatMessage("AI", "Started a new conversation. How can I help with ControlCraft?", false));
            scrollOffsetLines = 0;
            this.init();
        }).bounds(this.width - 134, 7, 68, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Back"), btn -> onClose())
                .bounds(this.width - 60, 7, 52, 20).build());

        if (settingsMode) {
            initSettingsWidgets(aiCfg);
        } else {
            initChatWidgets();
        }
    }

    private void initChatWidgets() {
        int leftW = Math.min(180, Math.max(135, this.width / 4));
        int chatX = leftW + 16;
        int chatW = this.width - chatX - 12;

        // Left panel: Suggested Questions & Utilities
        int sy = 56;
        for (String prompt : SUGGESTED_PROMPTS) {
            String shortLabel = this.font.plainSubstrByWidth(prompt, leftW - 12);
            this.addRenderableWidget(Button.builder(Component.literal(shortLabel), btn -> sendPrompt(prompt))
                    .bounds(10, sy, leftW, 20).build());
            sy += 23;
        }

        this.addRenderableWidget(Button.builder(Component.literal("Copy Last Reply"), btn -> {
            for (int i = SHARED_HISTORY.size() - 1; i >= 0; i--) {
                if ("AI".equals(SHARED_HISTORY.get(i).sender())) {
                    Minecraft.getInstance().keyboardHandler.setClipboard(SHARED_HISTORY.get(i).body());
                    ControlCraftClient.getNotificationManager().showSuccess("COPIED", "AI response copied to clipboard.");
                    break;
                }
            }
        }).bounds(10, sy + 8, leftW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Clear History"), btn -> {
            cancelPending();
            SHARED_HISTORY.clear();
            RAW_HISTORY.clear();
            lastActions = List.of();
            SHARED_HISTORY.add(new ChatMessage("AI", "Conversation history cleared.", false));
            scrollOffsetLines = 0;
            this.init();
        }).bounds(10, sy + 32, leftW, 20).build());

        // Action buttons row above input box
        int inputY = this.height - 30;
        if (!lastActions.isEmpty()) {
            int ax = chatX;
            int actionY = inputY - 26;
            for (AiAction act : lastActions) {
                int aw = Math.min(165, Math.max(110, this.font.width(act.label()) + 16));
                if (ax + aw > chatX + chatW) break;
                this.addRenderableWidget(Button.builder(Component.literal(act.label()), btn -> triggerAiAction(act))
                        .bounds(ax, actionY, aw, 20).build());
                ax += aw + 6;
            }
        }

        // Bottom Input Box + Send / Cancel
        int btnW = waitingForReply ? 70 : 62;
        String prevText = inputBox != null ? inputBox.getValue() : "";
        inputBox = new EditBox(this.font, chatX, inputY, chatW - btnW - 6, 20, Component.literal("Ask ControlCraft AI"));
        inputBox.setMaxLength(400);
        inputBox.setHint(Component.literal("Ask anything about ControlCraft, or request a Kit / Profile..."));
        inputBox.setValue(prevText);
        this.addRenderableWidget(inputBox);

        if (waitingForReply) {
            this.addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> {
                cancelPending();
                SHARED_HISTORY.add(new ChatMessage("SYSTEM", "Request cancelled by user.", false));
                this.init();
            }).bounds(chatX + chatW - btnW, inputY, btnW, 20).build());
        } else {
            this.addRenderableWidget(Button.builder(Component.literal("Send"), btn -> {
                String txt = inputBox.getValue().trim();
                if (!txt.isEmpty()) {
                    inputBox.setValue("");
                    sendPrompt(txt);
                }
            }).bounds(chatX + chatW - btnW, inputY, btnW, 20).build());
        }
    }

    private void initSettingsWidgets(ModConfig.AiConfig aiCfg) {
        int x = 24;
        int y = 52;
        int colW = Math.min(260, (this.width - 60) / 2);

        this.addRenderableWidget(Button.builder(Component.literal("AI Assistant: " + (aiCfg.enabled ? "ENABLED" : "DISABLED")), btn -> {
            aiCfg.enabled = !aiCfg.enabled;
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(x, y, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Provider: " + ("REMOTE_OPENAI_COMPAT".equals(aiCfg.providerMode) ? "Remote API" : "Local Offline")), btn -> {
            aiCfg.providerMode = "REMOTE_OPENAI_COMPAT".equals(aiCfg.providerMode) ? "LOCAL_OFFLINE" : "REMOTE_OPENAI_COMPAT";
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(x + colW + 12, y, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Minimal Context: " + (aiCfg.includeMinimalContext ? "ON" : "OFF")), btn -> {
            aiCfg.includeMinimalContext = !aiCfg.includeMinimalContext;
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(x, y + 26, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Timeout: " + aiCfg.timeoutSeconds + "s"), btn -> {
            int[] opts = {10, 20, 30, 45};
            int idx = 0;
            for (int i = 0; i < opts.length; i++) if (opts[i] == aiCfg.timeoutSeconds) { idx = (i + 1) % opts.length; break; }
            aiCfg.timeoutSeconds = opts[idx];
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(x + colW + 12, y + 26, colW, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Persist Chat History: " + (aiCfg.persistHistory ? "ON" : "OFF")), btn -> {
            aiCfg.persistHistory = !aiCfg.persistHistory;
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(x, y + 52, colW, 20).build());

        int fy = y + 90;
        endpointBox = new EditBox(this.font, x, fy, colW * 2 + 12, 18, Component.literal("Endpoint URL"));
        endpointBox.setMaxLength(256);
        endpointBox.setValue(aiCfg.endpointUrl);
        this.addRenderableWidget(endpointBox);

        modelBox = new EditBox(this.font, x, fy + 38, colW, 18, Component.literal("Model Name"));
        modelBox.setMaxLength(96);
        modelBox.setValue(aiCfg.modelName);
        this.addRenderableWidget(modelBox);

        apiKeyBox = new EditBox(this.font, x + colW + 12, fy + 38, colW, 18, Component.literal("API Key"));
        apiKeyBox.setMaxLength(256);
        apiKeyBox.setHint(Component.literal(ControlCraftClient.getConfigManager().loadAiApiKey().isBlank()
                ? "Enter API key (stored in ai_secrets.json)" : "Key saved (enter new key to replace)"));
        this.addRenderableWidget(apiKeyBox);

        this.addRenderableWidget(Button.builder(Component.literal("Save Provider Settings"), btn -> {
            aiCfg.endpointUrl = endpointBox.getValue().trim();
            aiCfg.modelName = modelBox.getValue().trim();
            ControlCraftClient.getConfigManager().save();
            String keyVal = apiKeyBox.getValue().trim();
            if (!keyVal.isEmpty()) {
                ControlCraftClient.getConfigManager().saveAiApiKey(keyVal);
                apiKeyBox.setValue("");
            }
            ControlCraftClient.getNotificationManager().showSuccess("AI SETTINGS SAVED", "Saved provider config locally.");
            this.init();
        }).bounds(x, fy + 68, 175, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Clear Saved API Key"), btn -> {
            ControlCraftClient.getConfigManager().saveAiApiKey("");
            ControlCraftClient.getNotificationManager().showInfo("KEY CLEARED", "Removed API key from ai_secrets.json.");
            this.init();
        }).bounds(x + 183, fy + 68, 155, 20).build());
    }

    private void sendPrompt(String prompt) {
        ModConfig.AiConfig aiCfg = ControlCraftClient.getConfigManager().getConfig().ai;
        if (!aiCfg.enabled) {
            SHARED_HISTORY.add(new ChatMessage("SYSTEM", "AI Assistant is currently disabled in AI Provider Settings.", true));
            cachedWrapWidth = -1;
            this.init();
            return;
        }
        cancelPending();
        SHARED_HISTORY.add(new ChatMessage("USER", prompt, false));
        RAW_HISTORY.add(prompt);
        waitingForReply = true;
        cachedWrapWidth = -1;
        this.init();

        CompletableFuture<AiResponse> future = aiClient.askAsync(prompt, List.copyOf(RAW_HISTORY), pendingKitDraft, pendingProfileDraft);
        this.inFlightFuture = future;
        future.whenComplete((resp, err) -> Minecraft.getInstance().execute(() -> {
            if (inFlightFuture != future) return;
            waitingForReply = false;
            inFlightFuture = null;
            if (err != null || resp == null) {
                SHARED_HISTORY.add(new ChatMessage("AI", "Unexpected AI error: " + (err != null ? err.getMessage() : "Unknown"), true));
            } else {
                SHARED_HISTORY.add(new ChatMessage("AI", resp.text(), resp.isError()));
                RAW_HISTORY.add(resp.text());
                if (resp.updatedKitDraft() != null) pendingKitDraft = resp.updatedKitDraft();
                if (resp.updatedProfileDraft() != null) pendingProfileDraft = resp.updatedProfileDraft();
                lastActions = resp.actions() != null ? resp.actions() : List.of();
            }
            cachedWrapWidth = -1;
            scrollOffsetLines = Integer.MAX_VALUE; // auto-scroll to bottom
            if (Minecraft.getInstance().screen == this) {
                this.init();
            }
        }));
    }

    private void triggerAiAction(AiAction act) {
        if (act.requiresConfirmation()) {
            Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(
                    this,
                    "Confirm AI Action",
                    "Apply '" + act.label() + "'? Existing kits and profiles will not be overwritten.",
                    () -> {
                        String result = AiActionExecutor.executeAction(this, act, pendingKitDraft, pendingProfileDraft);
                        SHARED_HISTORY.add(new ChatMessage("SYSTEM", result, false));
                        cachedWrapWidth = -1;
                        scrollOffsetLines = Integer.MAX_VALUE;
                    }
            ));
        } else {
            AiActionExecutor.executeAction(this, act, pendingKitDraft, pendingProfileDraft);
        }
    }

    private void cancelPending() {
        if (inFlightFuture != null) {
            inFlightFuture.cancel(true);
            inFlightFuture = null;
        }
        waitingForReply = false;
    }

    private void rebuildWrappedLines(int wrapW) {
        cachedLines.clear();
        cachedWrapWidth = wrapW;
        for (ChatMessage msg : SHARED_HISTORY) {
            int headerColor = "USER".equals(msg.sender()) ? ControlTheme.ACCENT_CYAN
                    : (msg.isError() ? ControlTheme.ERROR : ("SYSTEM".equals(msg.sender()) ? ControlTheme.ACCENT_EMERALD : ControlTheme.ACCENT_PURPLE));
            String prefix = "USER".equals(msg.sender()) ? "You:" : ("SYSTEM".equals(msg.sender()) ? "System:" : "ControlCraft AI:");
            for (FormattedCharSequence s : this.font.split(Component.literal(prefix), wrapW)) {
                cachedLines.add(new RenderedLine(s, headerColor));
            }
            String[] paras = msg.body().split("\n", -1);
            for (String p : paras) {
                if (p.isEmpty()) {
                    cachedLines.add(new RenderedLine(FormattedCharSequence.EMPTY, ControlTheme.TEXT_PRIMARY));
                    continue;
                }
                int lineCol = msg.isError() ? ControlTheme.ERROR
                        : (p.startsWith("- ") ? ControlTheme.TEXT_PRIMARY : ControlTheme.TEXT_SECONDARY);
                for (FormattedCharSequence s : this.font.split(Component.literal(p), wrapW)) {
                    cachedLines.add(new RenderedLine(s, lineCol));
                }
            }
            cachedLines.add(new RenderedLine(FormattedCharSequence.EMPTY, ControlTheme.TEXT_PRIMARY));
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int accent = ControlTheme.getAccent();
        g.fill(0, 0, this.width, this.height, ControlTheme.bgMain());

        // Top Bar
        g.fill(0, 0, this.width, 34, ControlTheme.bgTopbar());
        g.fill(0, 33, this.width, 34, ControlTheme.borderSubtle());
        IconPackManager.drawCategoryIcon(g, "ai", 10, 9, false, true, waitingForReply, false, accent);
        g.text(this.font, Component.literal("CONTROLCRAFT AI ASSISTANT"), 32, 13, accent, false);

        ModConfig.AiConfig aiCfg = ControlCraftClient.getConfigManager().getConfig().ai;
        String modeLabel = "REMOTE_OPENAI_COMPAT".equals(aiCfg.providerMode) ? "Remote API" : "Local Offline";
        UiRenderer.drawBadge(g, this.font, modeLabel, 200, 10, ControlTheme.withAlpha(accent, 0.22f), accent);

        if (settingsMode) {
            UiRenderer.drawBeveledPanel(g, 14, 42, this.width - 28, this.height - 56, ControlTheme.bgPanel(), accent);
            g.text(this.font, Component.literal("Endpoint URL (OpenAI-Compatible Chat Completions)"), 24, 130, ControlTheme.TEXT_SECONDARY, false);
            g.text(this.font, Component.literal("Model Name"), 24, 168, ControlTheme.TEXT_SECONDARY, false);
            int colW = Math.min(260, (this.width - 60) / 2);
            g.text(this.font, Component.literal("API Key (Saved ONLY in ai_secrets.json, never exported)"), 24 + colW + 12, 168, ControlTheme.TEXT_SECONDARY, false);
            g.text(this.font, Component.literal("Local Offline mode works with zero internet or API keys. Remote mode is strictly opt-in."),
                    24, this.height - 34, ControlTheme.TEXT_MUTED, false);
        } else {
            int leftW = Math.min(180, Math.max(135, this.width / 4));
            int chatX = leftW + 16;
            int chatW = this.width - chatX - 12;
            int chatTop = 42;
            int chatBottom = this.height - (lastActions.isEmpty() ? 38 : 64);
            int chatH = Math.max(60, chatBottom - chatTop);

            g.text(this.font, Component.literal("Suggested Questions"), 10, 42, accent, false);
            UiRenderer.drawBeveledPanel(g, chatX, chatTop, chatW, chatH, ControlTheme.bgPanel(), ControlTheme.borderSubtle());

            int wrapW = Math.max(120, chatW - 22);
            if (cachedWrapWidth != wrapW) {
                rebuildWrappedLines(wrapW);
            }

            int lineH = 11;
            int visibleLines = Math.max(1, (chatH - 14) / lineH);
            int maxScroll = Math.max(0, cachedLines.size() - visibleLines);
            scrollOffsetLines = Math.max(0, Math.min(scrollOffsetLines, maxScroll));

            int ly = chatTop + 8;
            for (int i = scrollOffsetLines; i < cachedLines.size() && (i - scrollOffsetLines) < visibleLines; i++) {
                RenderedLine rl = cachedLines.get(i);
                g.text(this.font, rl.seq(), chatX + 8, ly, rl.color(), false);
                ly += lineH;
            }

            if (waitingForReply) {
                UiRenderer.drawBadge(g, this.font, "Thinking...", chatX + chatW - 84, chatTop + 6,
                        ControlTheme.withAlpha(ControlTheme.ACCENT_PURPLE, 0.30f), ControlTheme.ACCENT_PURPLE);
            }
            UiRenderer.drawScrollbar(g, chatX + chatW - 5, chatTop + 4, chatH - 8, scrollOffsetLines, visibleLines, cachedLines.size(), accent);
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!settingsMode && !waitingForReply && inputBox != null && inputBox.isFocused()) {
            int key = event.key();
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                String txt = inputBox.getValue().trim();
                if (!txt.isEmpty()) {
                    inputBox.setValue("");
                    sendPrompt(txt);
                    return true;
                }
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!settingsMode) {
            scrollOffsetLines = Math.max(0, scrollOffsetLines - (int) Math.signum(scrollY) * 3);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        cancelPending();
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
