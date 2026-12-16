package dev.controlcraft.gui;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ConfirmDialogScreen extends Screen {
    private final Screen parent;
    private final Component message;
    private final Runnable onConfirm;

    public ConfirmDialogScreen(Screen parent, String title, String message, Runnable onConfirm) {
        this(parent, Component.literal(title), Component.literal(message), onConfirm);
    }

    public ConfirmDialogScreen(Screen parent, Component title, Component message, Runnable onConfirm) {
        super(title);
        this.parent = parent;
        this.message = message;
        this.onConfirm = onConfirm;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int cy = this.height / 2;
        this.addRenderableWidget(Button.builder(Component.literal("Confirm"), btn -> {
            onConfirm.run();
            Minecraft.getInstance().gui.setScreen(parent);
        }).bounds(cx - 104, cy + 18, 98, 20).build());

        this.addRenderableWidget(Button.builder(Component.literal("Cancel"), btn -> onClose())
                .bounds(cx + 6, cy + 18, 98, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        int cx = this.width / 2;
        int cy = this.height / 2;
        int boxW = 300;
        int boxH = 110;
        int accent = ControlTheme.getAccent(ControlCraftClient.getConfigManager().getConfig().appearance.accentPreset);

        graphics.fill(0, 0, this.width, this.height, 0xAA07090D);
        UiRenderer.drawPanel(graphics, cx - boxW / 2, cy - boxH / 2, boxW, boxH, ControlTheme.BG_PANEL, accent);
        graphics.fill(cx - boxW / 2, cy - boxH / 2, cx + boxW / 2, cy - boxH / 2 + 3, accent);

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        graphics.centeredText(this.font, this.title, cx, cy - 36, ControlTheme.TEXT_PRIMARY);
        graphics.centeredText(this.font, this.message, cx, cy - 16, ControlTheme.TEXT_SECONDARY);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
