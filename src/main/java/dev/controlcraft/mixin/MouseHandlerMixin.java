package dev.controlcraft.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.controlcraft.ControlCraftClient;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public class MouseHandlerMixin {
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void controlcraft$onMousePress(long window, MouseButtonInfo buttonInfo, int action, CallbackInfo ci) {
        if (ControlCraftClient.getKeySequenceManager() == null) return;
        if (ControlCraftClient.getConfigManager() != null && ControlCraftClient.getConfigManager().getConfig().controlCraftKeysPaused) return;
        if (action == GLFW.GLFW_PRESS || action == GLFW.GLFW_RELEASE) {
            InputConstants.Key key = InputConstants.Type.MOUSE.getOrCreate(buttonInfo.button());
            boolean isDown = action == GLFW.GLFW_PRESS;
            if (ControlCraftClient.getKeySequenceManager().handleInputEvent(key, isDown)) {
                ci.cancel();
            } else {
                if (isDown && ControlCraftClient.getItemHotkeyManager() != null) {
                    ControlCraftClient.getItemHotkeyManager().handleManualPress(key.getName());
                }
                if (ControlCraftClient.getMultiKeyBindingManager() != null) {
                    ControlCraftClient.getMultiKeyBindingManager().forwardManualInput(key.getName(), isDown, isDown);
                }
            }
        }
    }
}
