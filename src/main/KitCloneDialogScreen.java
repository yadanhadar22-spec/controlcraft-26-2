package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import dev.controlcraft.kit.Kit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class KitCloneDialogScreen extends Screen {
    private final Screen parent;
    private final Kit sourceKit;
    private final Runnable onCloned;
    private EditBox nameBox;

    public KitCloneDialogScreen(Screen parent, Kit sourceKit, Runnable onCloned) {
        super(Component.literal("Clone Kit"));
        this.parent = parent;
        this.sourceKit = sourceKit;
        this.onCloned = onCloned;
    }

    @Override
    protected void init() {
        this.clearWidgets();
        int boxW = 300;
        int boxH = 128;
        int left = (this.width - boxW) / 2;
        int top = (this.height - boxH) / 2;

        String prev = nameBox != null ? nameBox.getValue() : (sourceKit.name + " Copy");
        nameBox = new EditBox(this.font, left + 16, top + 52, boxW - 32, 20, Component.literal("New Kit Name"));
        nameBox.setMaxLength(40);
        nameBox.setValue(prev);
        this.addRenderableWidget(nameBox);

        this.addRenderableWidget(Button.builder(Component.literal("Clone Kit"), btn -> {
            String name = nameBox.getValue().trim();
            if (name.isEmpty()) {
                ControlCraftClient.getNotificationManager().showError("Enter a name for the cloned Kit.");
                return;
            }
            ControlCraftClient.getKitManager().cloneKit(sourceKit.id, name).ifPresent(cloned -> {
                ControlCraftClient.getNotificationManager().showSuccess("KIT CLONED", cloned.name);
                if (onCloned != null) onCloned.run();
            });
            onClose();
        }).bounds(left + 16, top + 88, 130, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> onClose())
                .bounds(left + boxW - 146, top + 88, 130, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, this.width, this.height, 0x99000000);
        int boxW = 300;
        int boxH = 128;
        int left = (this.width - boxW) / 2;
        int top = (this.height - boxH) / 2;
        UiRenderer.drawBeveledPanel(g, left, top, boxW, boxH, ControlTheme.bgPanel(), ControlTheme.getAccent());
        g.text(this.font, Component.literal("Clone Kit: " + sourceKit.name), left + 16, top + 14, ControlTheme.TEXT_PRIMARY, false);
        g.text(this.font, Component.literal("New Kit Name (independent copy):"), left + 16, top + 36, ControlTheme.TEXT_SECONDARY, false);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
