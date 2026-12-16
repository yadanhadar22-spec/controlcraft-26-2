package dev.controlcraft.pause;

import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.config.UndoHistory;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class PauseMenuModule {
    public record PauseElementInfo(String id, String displayName, String iconSymbol, boolean defaultVisible) {}

    private record PauseSnapshot(
            boolean enableCustom,
            boolean showModButton,
            boolean compactRelayout,
            int buttonSpacing,
            String layoutPreset,
            String layoutStyle,
            Map<String, Boolean> visibility,
            List<String> order
    ) {}

    private final ConfigManager configManager;
    private final Map<String, PauseElementInfo> discoveredElements = new LinkedHashMap<>();
    private final UndoHistory<PauseSnapshot> undoHistory = new UndoHistory<>(20);

    public PauseMenuModule(ConfigManager configManager) {
        this.configManager = configManager;
        registerDefaultKnownElements();
    }

    private void registerDefaultKnownElements() {
        registerElement("back_to_game", "Back to Game", ">", true);
        registerElement("advancements", "Advancements", "*", true);
        registerElement("statistics", "Statistics", "#", true);
        registerElement("give_feedback", "Give Feedback", "!", true);
        registerElement("report_bugs", "Report Bugs", "?", true);
        registerElement("options", "Options", "=", true);
        registerElement("open_to_lan", "Open to LAN", "@", true);
        registerElement("save_and_quit_to_title", "Save and Quit to Title", "X", true);
    }

    private void registerElement(String id, String displayName, String icon, boolean defaultVisible) {
        discoveredElements.putIfAbsent(id, new PauseElementInfo(id, displayName, icon, defaultVisible));
    }

    private PauseSnapshot captureSnapshot() {
        ModConfig.PauseMenuConfig cfg = configManager.getConfig().pauseMenu;
        return new PauseSnapshot(
                cfg.enableCustomPauseMenu,
                cfg.showModSettingsButton,
                cfg.compactRelayout,
                cfg.buttonSpacing,
                cfg.layoutPreset,
                cfg.layoutStyle,
                new LinkedHashMap<>(cfg.elementVisibility),
                new ArrayList<>(cfg.elementOrder)
        );
    }

    private void applySnapshot(PauseSnapshot snap) {
        ModConfig.PauseMenuConfig cfg = configManager.getConfig().pauseMenu;
        cfg.enableCustomPauseMenu = snap.enableCustom;
        cfg.showModSettingsButton = snap.showModButton;
        cfg.compactRelayout = snap.compactRelayout;
        cfg.buttonSpacing = snap.buttonSpacing;
        cfg.layoutPreset = snap.layoutPreset;
        cfg.layoutStyle = snap.layoutStyle;
        cfg.elementVisibility = new LinkedHashMap<>(snap.visibility);
        cfg.elementOrder = new ArrayList<>(snap.order);
        configManager.save();
    }

    public boolean canUndo() { return undoHistory.canUndo(); }
    public boolean canRedo() { return undoHistory.canRedo(); }

    public void undo() {
        PauseSnapshot prev = undoHistory.undo(captureSnapshot());
        if (prev != null) {
            applySnapshot(prev);
            configManager.getActivityLog().record("Pause Menu", "Undid pause menu edit");
        }
    }

    public void redo() {
        PauseSnapshot next = undoHistory.redo(captureSnapshot());
        if (next != null) {
            applySnapshot(next);
            configManager.getActivityLog().record("Pause Menu", "Redid pause menu edit");
        }
    }

    public List<PauseElementInfo> getOrderedElements() {
        List<String> order = configManager.getConfig().pauseMenu.elementOrder;
        List<PauseElementInfo> result = new ArrayList<>();
        for (String id : order) {
            PauseElementInfo info = discoveredElements.get(id);
            if (info != null) result.add(info);
        }
        for (PauseElementInfo info : discoveredElements.values()) {
            if (!result.contains(info)) result.add(info);
        }
        return result;
    }

    public int countHiddenElements() {
        if (!configManager.getConfig().pauseMenu.enableCustomPauseMenu) return 0;
        int count = 0;
        for (PauseElementInfo info : getOrderedElements()) {
            if (!isElementVisible(info.id())) count++;
        }
        return count;
    }

    public boolean isElementVisible(String elementId) {
        return configManager.getConfig().pauseMenu.elementVisibility.getOrDefault(elementId, true);
    }

    public void setCustomPauseEnabled(boolean enabled) {
        undoHistory.pushSnapshot(captureSnapshot());
        configManager.getConfig().pauseMenu.enableCustomPauseMenu = enabled;
        configManager.save();
        configManager.getActivityLog().record("Pause Menu", (enabled ? "Enabled" : "Disabled") + " custom pause menu");
    }

    public void setElementVisible(String elementId, boolean visible) {
        undoHistory.pushSnapshot(captureSnapshot());
        ModConfig.PauseMenuConfig cfg = configManager.getConfig().pauseMenu;
        cfg.enableCustomPauseMenu = true;
        cfg.layoutPreset = "CUSTOM";
        cfg.elementVisibility.put(elementId, visible);
        configManager.save();
        configManager.getActivityLog().record("Pause Menu", (visible ? "Shown '" : "Hidden '") + elementId + "'");
    }

    public void moveElement(String elementId, int delta) {
        List<PauseElementInfo> ordered = getOrderedElements();
        List<String> ids = new ArrayList<>();
        for (PauseElementInfo info : ordered) ids.add(info.id());
        int idx = ids.indexOf(elementId);
        if (idx < 0) return;
        int target = idx + delta;
        if (target < 0 || target >= ids.size()) return;
        undoHistory.pushSnapshot(captureSnapshot());
        String moved = ids.remove(idx);
        ids.add(target, moved);
        ModConfig.PauseMenuConfig cfg = configManager.getConfig().pauseMenu;
        cfg.enableCustomPauseMenu = true;
        cfg.layoutPreset = "CUSTOM";
        cfg.elementOrder = ids;
        configManager.save();
        configManager.getActivityLog().record("Pause Menu", "Reordered '" + elementId + "'");
    }

    public void restoreElementDefault(String elementId) {
        undoHistory.pushSnapshot(captureSnapshot());
        PauseElementInfo info = discoveredElements.get(elementId);
        configManager.getConfig().pauseMenu.elementVisibility.put(elementId, info == null || info.defaultVisible());
        configManager.save();
    }

    public void applyPreset(String preset) {
        undoHistory.pushSnapshot(captureSnapshot());
        ModConfig.PauseMenuConfig cfg = configManager.getConfig().pauseMenu;
        cfg.layoutPreset = preset;
        switch (preset) {
            case "VANILLA" -> {
                cfg.enableCustomPauseMenu = false;
                cfg.compactRelayout = false;
                cfg.buttonSpacing = 24;
                cfg.layoutStyle = "CLASSIC_CENTER";
                cfg.elementVisibility.clear();
                cfg.elementOrder.clear();
            }
            case "COMPACT" -> {
                cfg.enableCustomPauseMenu = true;
                cfg.compactRelayout = true;
                cfg.buttonSpacing = 22;
                cfg.layoutStyle = "CLASSIC_CENTER";
            }
            case "EXPANDED" -> {
                cfg.enableCustomPauseMenu = true;
                cfg.compactRelayout = true;
                cfg.buttonSpacing = 28;
                cfg.layoutStyle = "SINGLE_COLUMN";
            }
            default -> cfg.enableCustomPauseMenu = true;
        }
        configManager.save();
        configManager.getActivityLog().record("Pause Menu", "Applied preset: " + preset);
    }

    public void restoreAllDefaults() {
        undoHistory.pushSnapshot(captureSnapshot());
        ModConfig.PauseMenuConfig cfg = configManager.getConfig().pauseMenu;
        cfg.enableCustomPauseMenu = false;
        cfg.showModSettingsButton = false;
        cfg.elementVisibility.clear();
        cfg.elementOrder.clear();
        cfg.compactRelayout = false;
        cfg.buttonSpacing = 24;
        cfg.layoutPreset = "VANILLA";
        cfg.layoutStyle = "CLASSIC_CENTER";
        configManager.save();
        configManager.getActivityLog().record("Pause Menu", "Restored Vanilla Pause Menu");
    }

    public void applyToPauseScreen(PauseScreen screen, List<AbstractWidget> widgets, AbstractWidget modSettingsButton) {
        ModConfig.PauseMenuConfig cfg = configManager.getConfig().pauseMenu;
        if (!cfg.enableCustomPauseMenu) {
            // Only position the optional ControlCraft button cleanly below vanilla buttons if enabled.
            if (modSettingsButton != null && cfg.showModSettingsButton) {
                modSettingsButton.setX(screen.width / 2 - 102);
                modSettingsButton.setY(findBottomY(widgets, modSettingsButton) + 24);
            }
            return;
        }

        Map<String, AbstractWidget> byId = new LinkedHashMap<>();
        List<AbstractWidget> managedButtons = new ArrayList<>();

        for (AbstractWidget widget : widgets) {
            if (widget == modSettingsButton || !(widget instanceof Button)) continue;
            String label = widget.getMessage().getString().trim();
            if (label.isEmpty()) continue;

            String id = normalizeElementId(label);
            registerElement(id, label, "+", true);
            managedButtons.add(widget);
            byId.putIfAbsent(id, widget);

            boolean visible = isElementVisible(id);
            widget.visible = visible;
            widget.active = visible;
        }

        if (modSettingsButton != null) {
            modSettingsButton.visible = cfg.showModSettingsButton;
            modSettingsButton.active = cfg.showModSettingsButton;
        }

        if (cfg.compactRelayout) {
            repackVisibleButtons(screen, managedButtons, byId, modSettingsButton, cfg);
        } else if (modSettingsButton != null && cfg.showModSettingsButton) {
            modSettingsButton.setX(screen.width / 2 - 102);
            modSettingsButton.setY(findBottomY(managedButtons, modSettingsButton) + cfg.buttonSpacing);
        }
    }

    private void repackVisibleButtons(Screen screen, List<AbstractWidget> originalButtons, Map<String, AbstractWidget> byId,
                                      AbstractWidget modSettingsButton, ModConfig.PauseMenuConfig cfg) {
        List<AbstractWidget> visible = new ArrayList<>();
        if (!cfg.elementOrder.isEmpty()) {
            for (String id : cfg.elementOrder) {
                AbstractWidget w = byId.get(id);
                if (w != null && w.visible) visible.add(w);
            }
            for (AbstractWidget w : originalButtons) {
                if (w.visible && !visible.contains(w)) visible.add(w);
            }
        } else {
            for (AbstractWidget w : originalButtons) {
                if (w.visible) visible.add(w);
            }
            visible.sort(Comparator.comparingInt(AbstractWidget::getY).thenComparingInt(AbstractWidget::getX));
        }

        int centerX = screen.width / 2;
        int currentY = visible.isEmpty() ? screen.height / 4 + 24 : Math.max(44, visible.get(0).getY());
        int fullWidth = 204;
        int halfWidth = 98;
        int rowHeight = cfg.buttonSpacing;
        boolean singleCol = "SINGLE_COLUMN".equals(cfg.layoutStyle);

        int i = 0;
        while (i < visible.size()) {
            AbstractWidget current = visible.get(i);
            boolean isHalf = !singleCol && current.getWidth() <= 110;
            if (isHalf && i + 1 < visible.size() && visible.get(i + 1).getWidth() <= 110) {
                AbstractWidget next = visible.get(i + 1);
                current.setWidth(halfWidth);
                next.setWidth(halfWidth);
                current.setX(centerX - 102);
                current.setY(currentY);
                next.setX(centerX + 4);
                next.setY(currentY);
                i += 2;
            } else {
                current.setWidth(fullWidth);
                current.setX(centerX - 102);
                current.setY(currentY);
                i += 1;
            }
            currentY += rowHeight;
        }

        if (modSettingsButton != null && modSettingsButton.visible) {
            modSettingsButton.setWidth(fullWidth);
            modSettingsButton.setX(centerX - 102);
            modSettingsButton.setY(currentY);
        }
    }

    private int findBottomY(List<AbstractWidget> widgets, AbstractWidget ignore) {
        int maxY = 120;
        for (AbstractWidget w : widgets) {
            if (w != ignore && w.visible && w.getY() > maxY) maxY = w.getY();
        }
        return maxY;
    }

    public static String normalizeElementId(String label) {
        String clean = label.toLowerCase(Locale.ROOT)
                .replace("...", "")
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (clean.equals("save_and_quit") || clean.equals("disconnect")) return "save_and_quit_to_title";
        return clean.isEmpty() ? "unknown_element" : clean;
    }
}
