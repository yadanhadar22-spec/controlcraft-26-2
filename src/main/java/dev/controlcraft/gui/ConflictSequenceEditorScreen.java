package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.config.UndoHistory;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public class ConflictSequenceEditorScreen extends Screen {
    private static final double[] PRESET_DELAYS = { 0.1, 0.25, 0.5, 1.0, 2.0, 3.0, 5.0 };

    private record SequenceSnapshot(
            List<String> order,
            double delay,
            boolean enabled,
            boolean repeat,
            boolean resetAfterFinal,
            boolean holdToRepeat,
            boolean separatePresses,
            boolean continuousCycle
    ) {}

    private final Screen parent;
    private final ModConfig.KeySequenceRule rule;
    private final List<KeyMapping> assignedActions;
    private final UndoHistory<SequenceSnapshot> undoHistory = new UndoHistory<>(25);

    private EditBox customDelayBox;
    private boolean showAdvanced = false;
    private int dragIndex = -1;

    public ConflictSequenceEditorScreen(Screen parent, ModConfig.KeySequenceRule rule, List<KeyMapping> assignedActions) {
        super(Component.literal("Sequence Editor"));
        this.parent = parent;
        this.rule = rule;
        this.assignedActions = assignedActions;
    }

    private SequenceSnapshot captureSnapshot() {
        return new SequenceSnapshot(
                new ArrayList<>(rule.orderedActionKeys),
                rule.delaySeconds,
                rule.enabled,
                rule.repeat,
                rule.resetAfterFinal,
                rule.holdToRepeat,
                rule.advanceOnlyOnSeparatePresses,
                rule.continuousCycle
        );
    }

    private void restoreSnapshot(SequenceSnapshot s) {
        rule.orderedActionKeys.clear();
        rule.orderedActionKeys.addAll(s.order);
        rule.delaySeconds = s.delay;
        rule.enabled = s.enabled;
        rule.repeat = s.repeat;
        rule.resetAfterFinal = s.resetAfterFinal;
        rule.holdToRepeat = s.holdToRepeat;
        rule.advanceOnlyOnSeparatePresses = s.separatePresses;
        rule.continuousCycle = s.continuousCycle;
        ControlCraftClient.getConfigManager().save();
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int cx = this.width / 2;
        int leftX = Math.max(18, cx - 260);
        int rightX = cx + 28;

        // Left: Timeline movable action cards
        int startY = 82;
        int rowStep = 40;
        for (int i = 0; i < rule.orderedActionKeys.size(); i++) {
            final int idx = i;
            int y = startY + i * rowStep;
            if (y + 26 > this.height - 46) break;

            this.addRenderableWidget(Button.builder(Component.literal("^"), btn -> {
                if (idx > 0) {
                    undoHistory.pushSnapshot(captureSnapshot());
                    String item = rule.orderedActionKeys.remove(idx);
                    rule.orderedActionKeys.add(idx - 1, item);
                    ControlCraftClient.getConfigManager().save();
                    ControlCraftClient.getConfigManager().getActivityLog().record("Sequence", "Reordered " + rule.keyDisplayName + " sequence");
                    this.init();
                }
            }).bounds(leftX + 188, y + 3, 20, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("v"), btn -> {
                if (idx < rule.orderedActionKeys.size() - 1) {
                    undoHistory.pushSnapshot(captureSnapshot());
                    String item = rule.orderedActionKeys.remove(idx);
                    rule.orderedActionKeys.add(idx + 1, item);
                    ControlCraftClient.getConfigManager().save();
                    ControlCraftClient.getConfigManager().getActivityLog().record("Sequence", "Reordered " + rule.keyDisplayName + " sequence");
                    this.init();
                }
            }).bounds(leftX + 210, y + 3, 20, 18).build());

            Button remBtn = Button.builder(Component.literal("x"), btn -> {
                if (rule.orderedActionKeys.size() > 1) {
                    undoHistory.pushSnapshot(captureSnapshot());
                    rule.orderedActionKeys.remove(idx);
                    ControlCraftClient.getConfigManager().save();
                    this.init();
                } else {
                    ControlCraftClient.getNotificationManager().showError("At least 1 action must remain.");
                }
            }).bounds(leftX + 232, y + 3, 20, 18).build();
            remBtn.active = rule.orderedActionKeys.size() > 1;
            this.addRenderableWidget(remBtn);
        }

        // Right: Delay & Behavior controls
        this.addRenderableWidget(Button.builder(Component.literal("Delay Preset: " + rule.delaySeconds + "s"), btn -> {
            undoHistory.pushSnapshot(captureSnapshot());
            int nextIdx = 0;
            for (int i = 0; i < PRESET_DELAYS.length; i++) {
                if (Math.abs(PRESET_DELAYS[i] - rule.delaySeconds) < 0.01) {
                    nextIdx = (i + 1) % PRESET_DELAYS.length;
                    break;
                }
            }
            rule.delaySeconds = PRESET_DELAYS[nextIdx];
            rule.delayMs = (int) Math.round(rule.delaySeconds * 1000.0);
            rule.speedPreset = "CUSTOM";
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(rightX, 74, 214, 20).build());

        customDelayBox = new EditBox(this.font, rightX, 100, 98, 18, Component.literal("Custom Delay"));
        customDelayBox.setHint(Component.literal("ms or sec"));
        customDelayBox.setValue(rule.delayMs + "ms");
        this.addRenderableWidget(customDelayBox);

        this.addRenderableWidget(Button.builder(Component.literal("Apply Delay"), btn -> {
            try {
                String raw = customDelayBox.getValue().trim().toLowerCase(java.util.Locale.ROOT);
                int ms;
                if (raw.endsWith("ms")) {
                    ms = Integer.parseInt(raw.substring(0, raw.length() - 2).trim());
                } else if (raw.endsWith("s")) {
                    ms = (int) Math.round(Double.parseDouble(raw.substring(0, raw.length() - 1).trim()) * 1000.0);
                } else {
                    double parsed = Double.parseDouble(raw);
                    // Whole numbers >= 50 are treated directly as milliseconds (e.g. 125, 250, 375, 725, 1000)
                    ms = (!raw.contains(".") && parsed >= 50.0) ? (int) Math.round(parsed) : (int) Math.round(parsed * 1000.0);
                }
                if (ms < 50 || ms > 60000) {
                    ControlCraftClient.getNotificationManager().showError("Invalid delay (50 - 60000ms).");
                    return;
                }
                undoHistory.pushSnapshot(captureSnapshot());
                rule.delayMs = ms;
                rule.delaySeconds = ms / 1000.0;
                rule.speedPreset = "CUSTOM";
                ControlCraftClient.getConfigManager().save();
                ControlCraftClient.getConfigManager().getActivityLog().record("Sequence", "Set " + rule.keyDisplayName + " delay to " + ms + "ms");
                ControlCraftClient.getNotificationManager().showSuccess("DELAY SAVED", ms + "ms");
                this.init();
            } catch (NumberFormatException e) {
                ControlCraftClient.getNotificationManager().showError("Enter e.g. 125ms, 375, or 0.5s.");
            }
        }).bounds(rightX + 104, 99, 110, 20).build());

        addToggle(rightX, 124, 214, "Sequence Enabled", rule.enabled, v -> rule.enabled = v);
        addToggle(rightX, 146, 214, "Automatic Key Sequence", rule.automaticSequence, v -> rule.automaticSequence = v);

        if (rule.automaticSequence) {
            this.addRenderableWidget(Button.builder(Component.literal("Speed: " + rule.speedPreset + " (" + ControlCraftClient.getKeySequenceManager().getEffectiveDelayMs(rule, 0) + "ms)"), btn -> {
                String[] speeds = {"SLOW", "NORMAL", "FAST", "CUSTOM"};
                int idx = 0;
                for (int i = 0; i < speeds.length; i++) if (speeds[i].equals(rule.speedPreset)) { idx = (i + 1) % speeds.length; break; }
                rule.speedPreset = speeds[idx];
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(rightX, 168, 214, 18).build());

            String loopLabel = rule.maxLoops <= 0 ? "Unlimited" : (rule.maxLoops + "x");
            this.addRenderableWidget(Button.builder(Component.literal("Loops: " + loopLabel), btn -> {
                int[] loops = {1, 2, 3, 5, 0};
                int idx = 0;
                for (int i = 0; i < loops.length; i++) if (loops[i] == rule.maxLoops) { idx = (i + 1) % loops.length; break; }
                rule.maxLoops = loops[idx];
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(rightX, 188, 105, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("Input: " + rule.inputTriggerMode), btn -> {
                String[] modes = {"TAP", "HOLD", "DOUBLE_TAP"};
                int idx = 0;
                for (int i = 0; i < modes.length; i++) if (modes[i].equals(rule.inputTriggerMode)) { idx = (i + 1) % modes.length; break; }
                rule.inputTriggerMode = modes[idx];
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(rightX + 109, 188, 105, 18).build());

            this.addRenderableWidget(Button.builder(Component.literal("Condition: " + rule.conditionType), btn -> {
                String[] conds = {"ALWAYS", "HEALTH_BELOW_50", "HUNGRY", "IN_WATER", "ON_GROUND", "SNEAKING", "SPRINTING", "HOLDING_ITEM"};
                int idx = 0;
                for (int i = 0; i < conds.length; i++) if (conds[i].equals(rule.conditionType)) { idx = (i + 1) % conds.length; break; }
                rule.conditionType = conds[idx];
                ControlCraftClient.getConfigManager().save();
                this.init();
            }).bounds(rightX, 208, 214, 18).build());

            addToggle(rightX, 228, 214, "Allow Interruption", rule.allowInterruption, v -> rule.allowInterruption = v);
            addToggle(rightX, 250, 214, "Step Sound", rule.playStepSound, v -> rule.playStepSound = v);
        } else {
            addToggle(rightX, 168, 214, "Repeat Sequence", rule.repeat, v -> rule.repeat = v);
            this.addRenderableWidget(Button.builder(Component.literal(showAdvanced ? "Hide Advanced Rules" : "Show Advanced Rules"), btn -> {
                showAdvanced = !showAdvanced;
                this.init();
            }).bounds(rightX, 190, 214, 20).build());

            if (showAdvanced) {
                addToggle(rightX, 214, 214, "Reset After Final", rule.resetAfterFinal, v -> rule.resetAfterFinal = v);
                addToggle(rightX, 236, 214, "Hold to Repeat", rule.holdToRepeat, v -> rule.holdToRepeat = v);
                addToggle(rightX, 258, 214, "Separate Presses Only", rule.advanceOnlyOnSeparatePresses, v -> rule.advanceOnlyOnSeparatePresses = v);
                addToggle(rightX, 280, 214, "Continuous Cycle", rule.continuousCycle, v -> rule.continuousCycle = v);
            }
        }

        // Bottom bar: Undo / Redo / Preview / Reset / Done
        Button undoBtn = Button.builder(Component.literal("Undo"), btn -> {
            SequenceSnapshot prev = undoHistory.undo(captureSnapshot());
            if (prev != null) { restoreSnapshot(prev); this.init(); }
        }).bounds(cx - 250, this.height - 32, 60, 20).build();
        undoBtn.active = undoHistory.canUndo();
        this.addRenderableWidget(undoBtn);

        Button redoBtn = Button.builder(Component.literal("Redo"), btn -> {
            SequenceSnapshot next = undoHistory.redo(captureSnapshot());
            if (next != null) { restoreSnapshot(next); this.init(); }
        }).bounds(cx - 184, this.height - 32, 60, 20).build();
        redoBtn.active = undoHistory.canRedo();
        this.addRenderableWidget(redoBtn);

        this.addRenderableWidget(Button.builder(Component.literal("Preview Sequence"), btn ->
                ControlCraftClient.getKeySequenceManager().previewRule(rule)
        ).bounds(cx - 114, this.height - 32, 118, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Restore Actions"), btn -> {
            undoHistory.pushSnapshot(captureSnapshot());
            rule.orderedActionKeys.clear();
            ControlCraftClient.getKeySequenceManager().syncRuleActions(rule, assignedActions);
            rule.delaySeconds = 1.0;
            ControlCraftClient.getConfigManager().save();
            this.init();
        }).bounds(cx + 10, this.height - 32, 116, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Done"), btn -> onClose())
                .bounds(cx + 132, this.height - 32, 110, 20).build());
    }

    private void addToggle(int x, int y, int w, String label, boolean current, java.util.function.Consumer<Boolean> setter) {
        this.addRenderableWidget(Button.builder(
                Component.literal(label + ": " + (current ? "ON" : "OFF")),
                btn -> {
                    undoHistory.pushSnapshot(captureSnapshot());
                    setter.accept(!current);
                    ControlCraftClient.getConfigManager().save();
                    this.init();
                }
        ).bounds(x, y, w, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int accent = ControlTheme.getAccent();
        int purple = ControlTheme.ACCENT_PURPLE;
        int cx = this.width / 2;
        int leftX = Math.max(18, cx - 260);

        graphics.fill(0, 0, this.width, this.height, ControlTheme.bgMain());
        graphics.fill(0, 0, this.width, 48, ControlTheme.bgTopbar());
        graphics.fill(0, 47, this.width, 48, ControlTheme.borderSubtle());

        graphics.centeredText(this.font, Component.literal("KEY [ " + rule.keyDisplayName + " ]  -  Multiple actions share this key"),
                cx, 10, ControlTheme.WARNING);
        graphics.centeredText(this.font, Component.literal("Drag action nodes or use arrows to set execution order"),
                cx, 27, ControlTheme.TEXT_PRIMARY);

        UiRenderer.drawBeveledPanel(graphics, leftX - 10, 56, 272, this.height - 98, ControlTheme.bgPanel(), ControlTheme.borderSubtle());
        UiRenderer.drawSectionHeader(graphics, this.font, Items.REPEATER, "EXECUTION TIMELINE",
                rule.orderedActionKeys.size() + " steps configured", leftX, 60, 252, purple);

        int startY = 82;
        int rowStep = 40;
        for (int i = 0; i < rule.orderedActionKeys.size(); i++) {
            int y = startY + i * rowStep;
            if (y + 26 > this.height - 46) break;
            boolean hov = UiRenderer.isInside(mouseX, mouseY, leftX, y, 184, 24);
            boolean dragged = (dragIndex == i);
            UiRenderer.drawCard(graphics, leftX, y, 184, 24, hov, i == 0 || dragged, dragged ? accent : purple);

            String stepTag = "#" + (i + 1);
            UiRenderer.drawBadge(graphics, this.font, stepTag, leftX + 6, y + 5,
                    ControlTheme.withAlpha(purple, 0.28f), purple);
            String label = Component.translatable(rule.orderedActionKeys.get(i)).getString();
            graphics.text(this.font, Component.literal(this.font.plainSubstrByWidth(label, 146)),
                    leftX + 32, y + 8, ControlTheme.TEXT_PRIMARY, false);

            if (i < rule.orderedActionKeys.size() - 1) {
                int lineX = leftX + 18;
                graphics.fill(lineX, y + 24, lineX + 2, y + rowStep, purple);
                graphics.text(this.font, Component.literal("v  " + rule.delaySeconds + "s delay"),
                        lineX + 8, y + 27, accent, false);
            }
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            int cx = this.width / 2;
            int leftX = Math.max(18, cx - 260);
            int startY = 82;
            int rowStep = 40;
            for (int i = 0; i < rule.orderedActionKeys.size(); i++) {
                int y = startY + i * rowStep;
                if (UiRenderer.isInside(event.x(), event.y(), leftX, y, 184, 24)) {
                    dragIndex = i;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragIndex >= 0 && event.button() == 0) {
            int cx = this.width / 2;
            int leftX = Math.max(18, cx - 260);
            int startY = 82;
            int rowStep = 40;
            for (int i = 0; i < rule.orderedActionKeys.size(); i++) {
                int y = startY + i * rowStep;
                if (UiRenderer.isInside(event.x(), event.y(), leftX, y, 184, 24) && i != dragIndex) {
                    undoHistory.pushSnapshot(captureSnapshot());
                    String moved = rule.orderedActionKeys.remove(dragIndex);
                    rule.orderedActionKeys.add(i, moved);
                    ControlCraftClient.getConfigManager().save();
                    ControlCraftClient.getConfigManager().getActivityLog().record("Sequence", "Reordered " + rule.keyDisplayName + " sequence");
                    dragIndex = -1;
                    this.init();
                    return true;
                }
            }
            dragIndex = -1;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
