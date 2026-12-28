package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.SettingsConfigProfileManager;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.guide.GuideNavigationRouter;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Dedicated screen for managing complete ControlCraft Settings Configurations.
 * Clearly separates Global Settings Configurations from Item Kits, Keybind Profiles,
 * and Visual Profiles while supporting save, load, duplicate, rename, delete, compare,
 * JSON/Base64 export/import, backup, and safe defaults restore.
 */
public class SettingsProfilesScreen extends Screen {
    private record ClickRegion(int x, int y, int w, int h, Runnable action) {}

    private final Screen parent;
    private final List<ClickRegion> regions = new ArrayList<>();
    private List<String> profiles = new ArrayList<>();
    private String selectedProfile = "";
    private String compareTarget = "";
    private List<String> compareDiff = List.of();
    private String statusMessage = "Ready. Backups are created automatically before load, overwrite, or delete.";

    private EditBox nameBox;
    private int panelX, panelY, panelW, panelH;

    public SettingsProfilesScreen(Screen parent) {
        super(Component.literal("Global Settings Configurations"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        panelW = Math.min(this.width - 24, 820);
        panelH = Math.min(this.height - 24, 470);
        panelX = (this.width - panelW) / 2;
        panelY = (this.height - panelH) / 2;

        refreshProfiles();

        this.addRenderableWidget(Button.builder(Component.literal("? Guide"), btn ->
                GuideNavigationRouter.openGuideChapter(this, 3))
                .bounds(panelX + panelW - 146, panelY + 11, 68, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Done"), btn -> this.onClose())
                .bounds(panelX + panelW - 72, panelY + 11, 60, 20).build());

        int rightX = panelX + 276;
        nameBox = new EditBox(this.font, rightX, panelY + 112, 220, 20, Component.literal("Configuration Name"));
        nameBox.setMaxLength(40);
        nameBox.setHint(Component.literal("e.g. PvP Interface"));
        this.addRenderableWidget(nameBox);

        this.addRenderableWidget(Button.builder(Component.literal("Save As New"), btn -> {
            String n = nameBox.getValue().trim();
            if (n.isEmpty()) {
                statusMessage = "Enter a profile name before saving.";
                return;
            }
            if (SettingsConfigProfileManager.saveCurrentAs(n, "Global ControlCraft snapshot")) {
                selectedProfile = n;
                statusMessage = "Saved configuration \"" + n + "\" with automatic backup.";
                refreshProfiles();
            } else {
                statusMessage = "Could not save configuration.";
            }
        }).bounds(rightX + 226, panelY + 112, 102, 20).build());

        int row1Y = panelY + 144;
        this.addRenderableWidget(Button.builder(Component.literal("Load Selected"), btn -> {
            if (selectedProfile.isEmpty()) return;
            if (SettingsConfigProfileManager.load(selectedProfile)) {
                statusMessage = "Loaded \"" + selectedProfile + "\" (previous state backed up).";
            } else {
                statusMessage = "Failed to load \"" + selectedProfile + "\".";
            }
        }).bounds(rightX, row1Y, 104, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Overwrite"), btn -> {
            if (selectedProfile.isEmpty()) return;
            final String target = selectedProfile;
            this.minecraft.gui.setScreen(new ConfirmDialogScreen(this,
                    "Overwrite Configuration?",
                    "Replace \"" + target + "\" with your current settings? A backup will be created.",
                    () -> {
                        SettingsConfigProfileManager.overwrite(target);
                        statusMessage = "Overwrote \"" + target + "\".";
                        refreshProfiles();
                    }));
        }).bounds(rightX + 110, row1Y, 90, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Duplicate"), btn -> {
            if (selectedProfile.isEmpty()) return;
            String copyName = nameBox.getValue().trim().isEmpty() ? selectedProfile + "_Copy" : nameBox.getValue().trim();
            if (SettingsConfigProfileManager.duplicate(selectedProfile, copyName)) {
                selectedProfile = copyName;
                statusMessage = "Duplicated into \"" + copyName + "\".";
                refreshProfiles();
            } else {
                statusMessage = "Duplicate failed (target name may already exist).";
            }
        }).bounds(rightX + 206, row1Y, 86, 20).build());

        int row2Y = panelY + 170;
        this.addRenderableWidget(Button.builder(Component.literal("Rename"), btn -> {
            String newName = nameBox.getValue().trim();
            if (selectedProfile.isEmpty() || newName.isEmpty()) {
                statusMessage = "Select a profile and type the new name first.";
                return;
            }
            if (SettingsConfigProfileManager.rename(selectedProfile, newName)) {
                selectedProfile = newName;
                statusMessage = "Renamed profile to \"" + newName + "\".";
                refreshProfiles();
            } else {
                statusMessage = "Rename failed.";
            }
        }).bounds(rightX, row2Y, 86, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Delete"), btn -> {
            if (selectedProfile.isEmpty()) return;
            final String target = selectedProfile;
            this.minecraft.gui.setScreen(new ConfirmDialogScreen(this,
                    "Delete Configuration?",
                    "Delete \"" + target + "\" permanently? A backup copy is saved automatically.",
                    () -> {
                        SettingsConfigProfileManager.delete(target);
                        statusMessage = "Deleted \"" + target + "\".";
                        selectedProfile = "";
                        refreshProfiles();
                    }));
        }).bounds(rightX + 92, row2Y, 76, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Compare"), btn -> {
            if (profiles.size() < 2 || selectedProfile.isEmpty()) {
                statusMessage = "Save at least 2 configurations to compare.";
                return;
            }
            compareTarget = profiles.get(0).equals(selectedProfile) ? profiles.get(1) : profiles.get(0);
            compareDiff = SettingsConfigProfileManager.compare(selectedProfile, compareTarget);
            statusMessage = "Comparing \"" + selectedProfile + "\" vs \"" + compareTarget + "\" (" + compareDiff.size() + " differences).";
        }).bounds(rightX + 174, row2Y, 84, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Reset All"), btn ->
                this.minecraft.gui.setScreen(new ConfirmDialogScreen(this,
                        "Restore Factory Defaults?",
                        "Reset all ControlCraft settings to defaults? Your current config is backed up first.",
                        () -> {
                            SettingsConfigProfileManager.restoreDefaults();
                            statusMessage = "Restored defaults (previous config backed up).";
                            refreshProfiles();
                        })))
                .bounds(rightX + 264, row2Y, 80, 20).build());

        int row3Y = panelY + 202;
        this.addRenderableWidget(Button.builder(Component.literal("Copy JSON Export"), btn -> {
            String json = ControlCraftClient.getConfigManager().exportConfigJson();
            this.minecraft.keyboardHandler.setClipboard(json);
            statusMessage = "Exported JSON configuration to clipboard (" + json.length() + " chars).";
        }).bounds(rightX, row3Y, 128, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Copy Base64"), btn -> {
            String b64 = SettingsConfigProfileManager.exportBase64();
            this.minecraft.keyboardHandler.setClipboard(b64);
            statusMessage = "Exported Base64 configuration to clipboard.";
        }).bounds(rightX + 134, row3Y, 102, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Import Clipboard"), btn -> {
            String clip = this.minecraft.keyboardHandler.getClipboard();
            if (SettingsConfigProfileManager.importFromJsonOrBase64(clip)) {
                statusMessage = "Imported configuration successfully from clipboard.";
                refreshProfiles();
            } else {
                statusMessage = "Clipboard does not contain a valid JSON or Base64 config.";
            }
        }).bounds(rightX + 242, row3Y, 118, 20).build());
    }

    private void refreshProfiles() {
        this.profiles = new ArrayList<>(SettingsConfigProfileManager.listAll());
        if (selectedProfile.isEmpty() && !profiles.isEmpty()) {
            selectedProfile = profiles.get(0);
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        regions.clear();
        int accent = ControlTheme.getAccent();
        g.fill(0, 0, this.width, this.height, 0xCC06090F);
        UiRenderer.drawRoundedPanel(g, panelX, panelY, panelW, panelH, ControlTheme.bgPanel(), ControlTheme.borderFocus());

        g.text(this.font, Component.literal("Global Settings Configurations"), panelX + 14, panelY + 12, ControlTheme.TEXT_PRIMARY, false);
        g.text(this.font, Component.literal("Active: " + SettingsConfigProfileManager.getActiveName()
                + "  •  Separate from Item Kits, Keybind Profiles & Visual Themes"),
                panelX + 14, panelY + 25, ControlTheme.TEXT_MUTED, false);

        // Domain separation legend banner
        UiRenderer.drawPanel(g, panelX + 14, panelY + 42, panelW - 28, 28, ControlTheme.withAlpha(accent, 0.10f), ControlTheme.BORDER_SUBTLE);
        g.text(this.font, Component.literal("System Isolation:  [Item Kits = Inventory Loadouts]   [Keybind Profiles = Hotkeys]   [Settings Configs = Full Mod State]"),
                panelX + 22, panelY + 52, ControlTheme.TEXT_SECONDARY, false);

        // Left list of saved Settings Configurations
        int listX = panelX + 14;
        int listY = panelY + 80;
        int listW = 248;
        int listH = panelH - 116;
        UiRenderer.drawRoundedPanel(g, listX, listY, listW, listH, ControlTheme.bgSidebar(), ControlTheme.BORDER_SUBTLE);
        g.text(this.font, Component.literal("SAVED CONFIGURATIONS (" + profiles.size() + ")"), listX + 10, listY + 8, ControlTheme.TEXT_MUTED, false);

        if (profiles.isEmpty()) {
            g.text(this.font, Component.literal("No Saved Configurations"), listX + 14, listY + 42, ControlTheme.TEXT_PRIMARY, false);
            g.text(this.font, Component.literal("Type a name on the right and"), listX + 14, listY + 56, ControlTheme.TEXT_MUTED, false);
            g.text(this.font, Component.literal("click Save As New to create one."), listX + 14, listY + 68, ControlTheme.TEXT_MUTED, false);
        } else {
            int ry = listY + 24;
            for (String p : profiles) {
                if (ry + 24 > listY + listH - 6) break;
                boolean sel = p.equals(selectedProfile);
                boolean hov = UiRenderer.isInside(mouseX, mouseY, listX + 6, ry, listW - 12, 22);
                UiRenderer.drawPanel(g, listX + 6, ry, listW - 12, 22,
                        sel ? ControlTheme.withAlpha(accent, 0.24f) : (hov ? ControlTheme.bgCardHover() : ControlTheme.bgCard()),
                        sel ? accent : ControlTheme.BORDER_SUBTLE);
                g.text(this.font, Component.literal(this.font.plainSubstrByWidth(p, listW - 28)),
                        listX + 12, ry + 7, sel ? ControlTheme.TEXT_PRIMARY : ControlTheme.TEXT_SECONDARY, false);
                final String prof = p;
                regions.add(new ClickRegion(listX + 6, ry, listW - 12, 22, () -> selectedProfile = prof));
                ry += 25;
            }
        }

        // Right panel labels & comparison view
        int rightX = panelX + 276;
        g.text(this.font, Component.literal("Selected: " + (selectedProfile.isEmpty() ? "(none)" : selectedProfile)),
                rightX, panelY + 84, ControlTheme.TEXT_PRIMARY, false);
        g.text(this.font, Component.literal("Name for Save As New / Rename / Duplicate:"),
                rightX, panelY + 98, ControlTheme.TEXT_SECONDARY, false);

        // Side-by-side Diff Panel
        int diffY = panelY + 236;
        int diffW = panelX + panelW - 14 - rightX;
        int diffH = panelH - (diffY - panelY) - 36;
        UiRenderer.drawRoundedPanel(g, rightX, diffY, diffW, diffH, ControlTheme.bgMain(), ControlTheme.BORDER_SUBTLE);
        g.text(this.font, Component.literal(compareTarget.isEmpty()
                ? "CONFIGURATION COMPARISON (Click Compare above)"
                : "DIFF: " + selectedProfile + "  vs  " + compareTarget),
                rightX + 10, diffY + 8, accent, false);
        int dy = diffY + 24;
        if (compareDiff.isEmpty()) {
            g.text(this.font, Component.literal("Select a profile and press Compare to inspect differences."),
                    rightX + 10, dy, ControlTheme.TEXT_MUTED, false);
        } else {
            for (String line : compareDiff) {
                if (dy + 12 > diffY + diffH - 8) break;
                g.text(this.font, Component.literal(this.font.plainSubstrByWidth(line, diffW - 20)),
                        rightX + 10, dy, ControlTheme.TEXT_SECONDARY, false);
                dy += 12;
            }
        }

        // Status footer bar
        g.text(this.font, Component.literal(this.font.plainSubstrByWidth(statusMessage, panelW - 28)),
                panelX + 14, panelY + panelH - 22, ControlTheme.ACCENT_ICE_BLUE, false);

        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
        for (ClickRegion r : regions) {
            if (UiRenderer.isInside(event.x(), event.y(), r.x(), r.y(), r.w(), r.h())) {
                r.action().run();
                return true;
            }
        }
        return super.mouseClicked(event, isDoubleClick);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null && this.minecraft.gui != null) {
            this.minecraft.gui.setScreen(parent);
        }
    }
}
