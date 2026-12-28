package dev.controlcraft.notification;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.gui.theme.ControlTheme;
import dev.controlcraft.gui.theme.UiRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
// Custom ControlCraftSounds used directly
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class NotificationManager {
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath(ControlCraftClient.MOD_ID, "notifications");
    private final ConfigManager configManager;

    private String titleText = "";
    private String subtitleText = "";
    private ItemStack iconStack = ItemStack.EMPTY;
    private int accentColor = ControlTheme.ACCENT_CYAN;
    private long startTimeMs = 0L;
    private long expireTimeMs = 0L;

    public NotificationManager(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public void registerHudRenderer() {
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.MISC_OVERLAYS,
                HUD_ID,
                (graphics, deltaTracker) -> render(graphics)
        );
    }

    public void showInfo(String message) {
        showToast("CONTROLCRAFT", message, ItemStack.EMPTY, ControlTheme.getAccent(), false);
    }

    public void showSuccess(String title, String message) {
        showToast(title, message, ItemStack.EMPTY, ControlTheme.SUCCESS, false);
    }

    public void showKitSwitched(String kitName, String iconItemId) {
        ItemStack stack = ItemStack.EMPTY;
        if (iconItemId != null && !iconItemId.isBlank()) {
            Identifier id = Identifier.tryParse(iconItemId);
            if (id != null) {
                Item item = BuiltInRegistries.ITEM.getValue(id);
                if (item != Items.AIR) {
                    stack = new ItemStack(item);
                }
            }
        }
        showToast("KIT SWITCHED", kitName, stack, ControlTheme.getAccent(), false);
    }

    public void showError(String message) {
        showToast("NOTICE", message, ItemStack.EMPTY, ControlTheme.ERROR, true);
    }

    private void showToast(String title, String subtitle, ItemStack icon, int accent, boolean error) {
        ModConfig.NotificationsConfig cfg = configManager.getConfig().notifications;
        if (!cfg.enabled) return;
        this.titleText = title;
        this.subtitleText = subtitle;
        this.iconStack = icon;
        this.accentColor = accent;
        this.startTimeMs = System.currentTimeMillis();
        this.expireTimeMs = this.startTimeMs + (long) (cfg.durationSeconds * 1000.0f);

        if (cfg.soundFeedback) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.getSoundManager() != null) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(
                        error ? ControlCraftSounds.ERROR_TONE : (!icon.isEmpty() ? ControlCraftSounds.KIT_SWITCH : ControlCraftSounds.UI_CLICK),
                        error ? 0.8f : 1.15f
                ));
            }
        }
    }

    public void tick() {
        if (!subtitleText.isEmpty() && System.currentTimeMillis() > expireTimeMs) {
            titleText = "";
            subtitleText = "";
            iconStack = ItemStack.EMPTY;
        }
    }

    private void render(GuiGraphicsExtractor graphics) {
        ModConfig.NotificationsConfig cfg = configManager.getConfig().notifications;
        if (!cfg.enabled || subtitleText.isEmpty()) return;

        long now = System.currentTimeMillis();
        long remaining = expireTimeMs - now;
        if (remaining <= 0) {
            subtitleText = "";
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;

        boolean compact = cfg.size == ModConfig.NotificationSize.COMPACT;
        int padX = compact ? 8 : 12;
        int padY = compact ? 5 : 8;
        int iconOffset = !iconStack.isEmpty() ? 22 : 0;

        int boxWidth = Math.max(font.width(titleText), font.width(subtitleText)) + padX * 2 + iconOffset + 6;
        int boxHeight = (compact ? font.lineHeight + 2 : font.lineHeight * 2 + 4) + padY * 2;

        float enterProgress = Math.min(1.0f, (now - startTimeMs) / 180.0f);
        float exitProgress = remaining < 300L ? Math.max(0.0f, remaining / 300.0f) : 1.0f;
        boolean animate = ControlTheme.animationsEnabled();
        float alpha = animate ? Math.min(enterProgress, exitProgress) : 1.0f;

        int slideOffset = 0;
        if (animate && cfg.animationStyle == ModConfig.NotificationAnimation.SLIDE) {
            slideOffset = (int) ((1.0f - enterProgress) * 24.0f * ControlTheme.animationSpeedFactor());
        }

        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        int x;
        int y;
        switch (cfg.position) {
            case TOP_CENTER -> {
                x = (screenW - boxWidth) / 2;
                y = 12 - slideOffset;
            }
            case BOTTOM_RIGHT -> {
                x = screenW - boxWidth - 12 + slideOffset;
                y = screenH - boxHeight - 38;
            }
            default -> {
                x = screenW - boxWidth - 12 + slideOffset;
                y = 12;
            }
        }

        UiRenderer.drawToastBox(graphics, font, x, y, boxWidth, boxHeight,
                titleText, subtitleText, iconStack, accentColor, cfg.backgroundOpacity, alpha, compact);
    }
}
