package dev.controlcraft.mixin;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.ControlDashboardScreen;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.ResourceAssets;
import dev.controlcraft.gui.theme.UiRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    protected PauseScreenMixin(Component title) { super(title); }

    @Inject(method = "init", at = @At("TAIL"))
    private void controlcraft$customizePauseMenu(CallbackInfo ci) {
        if (ControlCraftClient.getConfigManager() == null || ControlCraftClient.getPauseMenuModule() == null) {
            return;
        }
        ModConfig.PauseMenuConfig cfg = ControlCraftClient.getConfigManager().getConfig().pauseMenu;
        PauseScreen self = (PauseScreen) (Object) this;

        // Top-right ControlCraft logo button on the vanilla Pause Menu (non-intrusive, preserves all vanilla buttons)
        if (cfg.showTopRightLogoButton) {
            int btnSize = 22;
            int bx = this.width - btnSize - 6;
            int by = 6;
            AbstractWidget logoBtn = new AbstractWidget(bx, by, btnSize, btnSize, Component.literal("ControlCraft")) {
                @Override
                protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
                    boolean hovered = this.isHovered();
                    int bg = hovered ? ControlTheme.bgCardHover() : 0xCC141822;
                    int border = hovered ? ControlTheme.getAccent() : ControlTheme.borderSubtle();
                    UiRenderer.drawBeveledPanel(g, this.getX(), this.getY(), this.getWidth(), this.getHeight(), bg, border);
                    ResourceAssets.drawIcon(g, ResourceAssets.LOGO, this.getX() + 3, this.getY() + 3);
                }

                @Override
                public void onClick(net.minecraft.client.input.MouseButtonEvent event, boolean isDoubleClick) {
                    Minecraft.getInstance().gui.setScreen(new ControlDashboardScreen(self));
                }

                @Override
                protected void updateWidgetNarration(NarrationElementOutput narration) {
                    this.defaultButtonNarrationText(narration);
                }
            };
            logoBtn.setTooltip(Tooltip.create(Component.literal("Open ControlCraft Dashboard")));
            this.addRenderableWidget(logoBtn);
        }

        // Strict Vanilla-First Policy: leave ESC pause buttons untouched unless user opts in.
        if (!cfg.enableCustomPauseMenu && !cfg.showModSettingsButton) {
            return;
        }

        List<AbstractWidget> existingWidgets = new ArrayList<>();
        for (GuiEventListener child : this.children()) {
            if (child instanceof AbstractWidget widget) existingWidgets.add(widget);
        }

        Button modSettingsButton = null;
        if (cfg.showModSettingsButton) {
            modSettingsButton = Button.builder(
                    Component.translatable("controlcraft.pause.mod_settings_button"),
                    btn -> Minecraft.getInstance().gui.setScreen(new ControlDashboardScreen(self))
            ).bounds(this.width / 2 - 102, this.height / 4 + 144, 204, 20).build();
            this.addRenderableWidget(modSettingsButton);
        }

        ControlCraftClient.getPauseMenuModule().applyToPauseScreen(self, existingWidgets, modSettingsButton);
    }
}
