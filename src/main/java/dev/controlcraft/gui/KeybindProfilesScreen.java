package dev.controlcraft.gui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.keybind.KeybindProfileManager;
import dev.controlcraft.keybind.MultiKeyBindingManager;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * Dedicated screen for:
 * 1. Independent Keybind Profiles (new profiles always copy Default)
 * 2. Multiple Keyboard/Mouse Bindings per Action (fair-play 1:1 manual forwarding)
 * 3. Deterministic Conflict Cleanup with Preview, Confirmation & Undo
 */
public class KeybindProfilesScreen extends Screen {
    private enum Tab { PROFILES, MULTI_KEYS, CLEANUP }

    private final Screen parent;
    private Tab activeTab = Tab.PROFILES;
    private EditBox profileNameBox;
    private EditBox actionFilterBox;
    private String capturingActionName;
    private int scrollOffset = 0;
    private List<KeybindProfileManager.CleanupAction> lastPreview = List.of();

    public KeybindProfilesScreen(Screen parent) {
        super(Component.literal("Keybind Profiles & Multi-Key Bindings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();

        // Top Tabs
        Tab[] tabs = Tab.values();
        String[] labels = {"Keybind Profiles", "Multi-Key Bindings", "Conflict Cleanup"};
        for (int i = 0; i < tabs.length; i++) {
            Tab t = tabs[i];
            String lbl = (activeTab == t ? "* " : "") + labels[i];
            this.addRenderableWidget(Button.builder(Component.literal(lbl), btn -> {
                capturingActionName = null;
                activeTab = t;
                scrollOffset = 0;
                this.init();
            }).bounds(12 + i * 136, 7, 130, 20).build());
        }

        this.addRenderableWidget(Button.builder(Component.literal("Back"), btn -> onClose())
                .bounds(this.width - 60, 7, 52, 20).build());

        switch (activeTab) {
            case PROFILES -> initProfilesTab();
            case MULTI_KEYS -> initMultiKeysTab();
            case CLEANUP -> initCleanupTab();
        }
    }

    private void initProfilesTab() {
        KeybindProfileManager kpm = ControlCraftClient.getKeybindProfileManager();
        String prevName = profileNameBox != null ? profileNameBox.getValue() : "";
        profileNameBox = new EditBox(this.font, 14, 44, 175, 20, Component.literal("Profile Name"));
        profileNameBox.setHint(Component.literal("New profile name..."));
        profileNameBox.setValue(prevName);
        this.addRenderableWidget(profileNameBox);

        this.addRenderableWidget(Button.builder(Component.literal("Create (Copy Default)"), btn -> {
            String name = profileNameBox.getValue().trim();
            if (kpm.createFromDefault(name)) {
                profileNameBox.setValue("");
                ControlCraftClient.getNotificationManager().showSuccess("PROFILE CREATED", "'" + name + "' copied from Default.");
                this.init();
            } else {
                ControlCraftClient.getNotificationManager().showError("Enter a unique non-Default profile name.");
            }
        }).bounds(195, 44, 136, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Save Current"), btn -> {
            kpm.saveActiveProfileSnapshot();
            ControlCraftClient.getNotificationManager().showSuccess("SAVED", "Updated active Keybind Profile snapshot.");
        }).bounds(337, 44, 92, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Import JSON"), btn -> {
            String json = Minecraft.getInstance().keyboardHandler.getClipboard();
            if (kpm.importProfileJson(json)) {
                ControlCraftClient.getNotificationManager().showSuccess("IMPORTED", "Validated Keybind Profile imported.");
                this.init();
            } else {
                ControlCraftClient.getNotificationManager().showError("Clipboard JSON is invalid or empty.");
            }
        }).bounds(435, 44, 88, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Restore Defaults"), btn ->
                Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(
                        this,
                        "Restore Default Keybinds?",
                        "Reset all keybinds to Minecraft defaults and clear extra multi-keys?",
                        () -> {
                            kpm.restoreDefaultBindings();
                            ControlCraftClient.getNotificationManager().showInfo("Restored all keybinds to defaults.");
                            this.init();
                        }
                ))
        ).bounds(this.width - 122, 44, 110, 20).build());

        List<String> profiles = kpm.listProfiles();
        int topY = 74;
        int rowH = 28;
        int visible = Math.max(1, (this.height - topY - 12) / rowH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, profiles.size() - visible)));

        for (int i = 0; i < visible && (i + scrollOffset) < profiles.size(); i++) {
            String name = profiles.get(i + scrollOffset);
            int ry = topY + i * rowH;
            int rx = this.width - 16;

            Button del = Button.builder(Component.literal("Del"), btn ->
                    Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(
                            this,
                            "Delete Keybind Profile?",
                            "Permanently delete profile '" + name + "'?",
                            () -> {
                                kpm.deleteProfile(name);
                                this.init();
                            }
                    ))
            ).bounds(rx - 38, ry + 3, 38, 20).build();
            del.active = !KeybindProfileManager.DEFAULT_PROFILE.equalsIgnoreCase(name);
            this.addRenderableWidget(del);

            this.addRenderableWidget(Button.builder(Component.literal("Export"), btn -> {
                Minecraft.getInstance().keyboardHandler.setClipboard(kpm.exportProfileJson(name));
                ControlCraftClient.getNotificationManager().showSuccess("EXPORTED", "Copied '" + name + "' JSON.");
            }).bounds(rx - 90, ry + 3, 48, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Dup"), btn -> {
                String copyName = name + "_copy";
                if (kpm.duplicateProfile(name, copyName)) {
                    ControlCraftClient.getNotificationManager().showSuccess("DUPLICATED", copyName);
                    this.init();
                } else {
                    ControlCraftClient.getNotificationManager().showError("Could not duplicate (name may already exist).");
                }
            }).bounds(rx - 128, ry + 3, 34, 20).build());

            this.addRenderableWidget(Button.builder(Component.literal("Use"), btn -> {
                if (kpm.switchProfile(name)) {
                    ControlCraftClient.getNotificationManager().showSuccess("PROFILE ACTIVE", name);
                    this.init();
                }
            }).bounds(rx - 168, ry + 3, 36, 20).build());
        }
    }

    private void initMultiKeysTab() {
        String prevQ = actionFilterBox != null ? actionFilterBox.getValue() : "";
        actionFilterBox = new EditBox(this.font, 14, 44, 210, 20, Component.literal("Filter actions"));
        actionFilterBox.setHint(Component.literal("Search action (e.g. Attack, Jump)..."));
        actionFilterBox.setValue(prevQ);
        actionFilterBox.setResponder(q -> {
            scrollOffset = 0;
            this.init();
        });
        this.addRenderableWidget(actionFilterBox);

        List<KeyMapping> actions = getFilteredActions();
        MultiKeyBindingManager mkm = ControlCraftClient.getMultiKeyBindingManager();
        int topY = 74;
        int rowH = 28;
        int visible = Math.max(1, (this.height - topY - 12) / rowH);
        scrollOffset = Math.max(0, Math.min(scrollOffset, Math.max(0, actions.size() - visible)));

        for (int i = 0; i < visible && (i + scrollOffset) < actions.size(); i++) {
            KeyMapping km = actions.get(i + scrollOffset);
            int ry = topY + i * rowH;
            String actName = km.getName();
            boolean isCapturing = actName.equals(capturingActionName);

            this.addRenderableWidget(Button.builder(Component.literal(isCapturing ? "Press Key/Btn..." : "+ Add Input"), btn -> {
                capturingActionName = isCapturing ? null : actName;
                this.init();
            }).bounds(this.width - 108, ry + 3, 94, 20).build());

            List<String> extras = mkm.getExtraBindings(actName);
            if (!extras.isEmpty()) {
                this.addRenderableWidget(Button.builder(Component.literal("Remove Last"), btn -> {
                    mkm.removeExtraBinding(actName, extras.get(extras.size() - 1));
                    this.init();
                }).bounds(this.width - 196, ry + 3, 84, 20).build());
            }
        }
    }

    private void initCleanupTab() {
        KeybindProfileManager kpm = ControlCraftClient.getKeybindProfileManager();

        this.addRenderableWidget(Button.builder(Component.literal("Preview Cleanup"), btn -> {
            lastPreview = kpm.buildCleanupPreview();
            if (lastPreview.isEmpty()) {
                ControlCraftClient.getNotificationManager().showInfo("No duplicate conflicting keybinds found.");
            }
            this.init();
        }).bounds(14, 44, 130, 20).build());

        Button applyBtn = Button.builder(Component.literal("Apply Cleanup"), btn -> {
            if (lastPreview.isEmpty()) return;
            Minecraft.getInstance().gui.setScreen(new ConfirmDialogScreen(
                    this,
                    "Apply Conflict Cleanup?",
                    "Move " + lastPreview.size() + " duplicate assignment(s) to Unassigned? You can Undo afterward.",
                    () -> {
                        int moved = kpm.applyCleanupPreview(lastPreview);
                        lastPreview = List.of();
                        ControlCraftClient.getNotificationManager().showSuccess("CLEANUP DONE", moved + " binding(s) set to Unassigned.");
                        this.init();
                    }
            ));
        }).bounds(150, 44, 120, 20).build();
        applyBtn.active = !lastPreview.isEmpty();
        this.addRenderableWidget(applyBtn);

        Button undoBtn = Button.builder(Component.literal("Undo Cleanup"), btn -> {
            if (kpm.undoLastCleanup()) {
                ControlCraftClient.getNotificationManager().showInfo("Restored bindings from before cleanup.");
                this.init();
            }
        }).bounds(276, 44, 114, 20).build();
        undoBtn.active = kpm.canUndoCleanup();
        this.addRenderableWidget(undoBtn);
    }

    private List<KeyMapping> getFilteredActions() {
        String q = actionFilterBox != null ? actionFilterBox.getValue().toLowerCase(Locale.ROOT).trim() : "";
        return ControlCraftClient.getKeybindManager().getAllKeyMappings().stream()
                .filter(km -> q.isEmpty()
                        || Component.translatable(km.getName()).getString().toLowerCase(Locale.ROOT).contains(q)
                        || km.getName().toLowerCase(Locale.ROOT).contains(q))
                .toList();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (capturingActionName != null) {
            InputConstants.Key key = InputConstants.getKey(event);
            ControlCraftClient.getMultiKeyBindingManager().addExtraBinding(capturingActionName, key.getName());
            ControlCraftClient.getNotificationManager().showSuccess("INPUT ADDED", MultiKeyBindingManager.formatKeyLabel(key.getName()));
            capturingActionName = null;
            this.init();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (capturingActionName != null) {
            InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(event.button());
            ControlCraftClient.getMultiKeyBindingManager().addExtraBinding(capturingActionName, key.getName());
            ControlCraftClient.getNotificationManager().showSuccess("INPUT ADDED", MultiKeyBindingManager.formatKeyLabel(key.getName()));
            capturingActionName = null;
            this.init();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        int accent = ControlTheme.getAccent();
        g.fill(0, 0, this.width, this.height, ControlTheme.bgMain());
        g.fill(0, 0, this.width, 34, ControlTheme.bgTopbar());
        g.fill(0, 33, this.width, 34, ControlTheme.borderSubtle());

        switch (activeTab) {
            case PROFILES -> {
                String active = ControlCraftClient.getConfigManager().getConfig().activeKeybindProfile;
                List<String> profiles = ControlCraftClient.getKeybindProfileManager().listProfiles();
                int topY = 74;
                int rowH = 28;
                int visible = Math.max(1, (this.height - topY - 12) / rowH);
                for (int i = 0; i < visible && (i + scrollOffset) < profiles.size(); i++) {
                    String name = profiles.get(i + scrollOffset);
                    int ry = topY + i * rowH;
                    boolean isAct = name.equalsIgnoreCase(active);
                    UiRenderer.drawCard(g, 14, ry + 1, this.width - 190, 24, false, isAct, accent);
                    g.text(this.font, Component.literal(name + (isAct ? "  [ACTIVE]" : "")
                            + (KeybindProfileManager.DEFAULT_PROFILE.equalsIgnoreCase(name) ? "  (Protected)" : "")),
                            22, ry + 9, isAct ? accent : ControlTheme.TEXT_PRIMARY, false);
                }
            }
            case MULTI_KEYS -> {
                g.text(this.font, Component.literal("1:1 manual forwarding only (no auto-click or repeated combat actions)."),
                        232, 50, ControlTheme.TEXT_MUTED, false);
                List<KeyMapping> actions = getFilteredActions();
                MultiKeyBindingManager mkm = ControlCraftClient.getMultiKeyBindingManager();
                int topY = 74;
                int rowH = 28;
                int visible = Math.max(1, (this.height - topY - 12) / rowH);
                for (int i = 0; i < visible && (i + scrollOffset) < actions.size(); i++) {
                    KeyMapping km = actions.get(i + scrollOffset);
                    int ry = topY + i * rowH;
                    List<String> extras = mkm.getExtraBindings(km.getName());
                    UiRenderer.drawCard(g, 14, ry + 1, this.width - 216, 24, false, !extras.isEmpty(), accent);
                    String title = Component.translatable(km.getName()).getString();
                    String primary = "[" + km.getTranslatedKeyMessage().getString() + "]";
                    StringBuilder sb = new StringBuilder(title).append("  ").append(primary);
                    for (String ex : extras) sb.append(" + [").append(MultiKeyBindingManager.formatKeyLabel(ex)).append("]");
                    g.text(this.font, Component.literal(this.font.plainSubstrByWidth(sb.toString(), Math.max(100, this.width - 232))),
                            22, ry + 9, ControlTheme.TEXT_PRIMARY, false);
                }
            }
            case CLEANUP -> {
                UiRenderer.drawBeveledPanel(g, 14, 74, this.width - 28, this.height - 88, ControlTheme.bgPanel(), accent);
                if (lastPreview.isEmpty()) {
                    g.text(this.font, Component.literal("Click 'Preview Cleanup' to inspect duplicate key assignments."),
                            24, 86, ControlTheme.TEXT_SECONDARY, false);
                    g.text(this.font, Component.literal("Cleanup keeps the first action on each shared key and sets duplicates to Unassigned."),
                            24, 102, ControlTheme.TEXT_MUTED, false);
                } else {
                    g.text(this.font, Component.literal("Preview: " + lastPreview.size() + " conflicting binding(s) will become Unassigned:"),
                            24, 86, ControlTheme.WARNING, false);
                    int y = 104;
                    for (var act : lastPreview) {
                        if (y + 14 > this.height - 20) break;
                        String label = Component.translatable(act.actionName()).getString();
                        g.text(this.font, Component.literal("• " + label + " : " + MultiKeyBindingManager.formatKeyLabel(act.oldKey()) + " -> Unassigned"),
                                26, y, ControlTheme.TEXT_PRIMARY, false);
                        y += 14;
                    }
                }
            }
        }

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (activeTab != Tab.CLEANUP) {
            scrollOffset = Math.max(0, scrollOffset - (int) Math.signum(scrollY) * 2);
            this.init();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
