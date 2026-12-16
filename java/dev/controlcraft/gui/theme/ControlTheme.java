package dev.controlcraft.gui.theme;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;

public final class ControlTheme {
    private ControlTheme() {}

    public static final int ACCENT_CYAN = 0xFF00D4FF;
    public static final int ACCENT_PURPLE = 0xFF9D6BFF;
    public static final int ACCENT_EMERALD = 0xFF22C55E;
    public static final int ACCENT_AMBER = 0xFFF59E0B;

    public static final int SUCCESS = 0xFF22C55E;
    public static final int WARNING = 0xFFF59E0B;
    public static final int ERROR = 0xFFEF4444;

    public static final int TEXT_PRIMARY = 0xFFF1F5F9;
    public static final int TEXT_SECONDARY = 0xFF94A3B8;
    public static final int TEXT_MUTED = 0xFF64748B;
    public static final int TEXT_DISABLED = 0xFF475569;

    // Backwards-compatible static palette constants (used as defaults when config is not yet loaded)
    public static final int BG_MAIN = 0xFF10131A;
    public static final int BG_SIDEBAR = 0xFF141821;
    public static final int BG_TOPBAR = 0xFF171C27;
    public static final int BG_PANEL = 0xFF1C222F;
    public static final int BG_CARD = 0xFF222938;
    public static final int BG_CARD_HOVER = 0xFF2A3346;
    public static final int BG_INPUT = 0xFF12161F;
    public static final int BORDER_SUBTLE = 0xFF333D52;
    public static final int BORDER_FOCUS = 0xFF4E5D78;

    public static ModConfig.AppearanceConfig appearance() {
        if (ControlCraftClient.getConfigManager() == null) return new ModConfig.AppearanceConfig();
        return ControlCraftClient.getConfigManager().getConfig().appearance;
    }

    public static int bgMain() {
        int base = switch (appearance().themePreset) {
            case DEEP_CHARCOAL -> 0xFF0D0F14;
            case MIDNIGHT_BLUE -> 0xFF0B111E;
            case OCEAN_SLATE -> 0xFF0D171C;
            case PURPLE_DUSK -> 0xFF130F1D;
            default -> 0xFF13151B; // VANILLA_DARK
        };
        return base;
    }

    public static int bgSidebar() {
        int base = switch (appearance().themePreset) {
            case DEEP_CHARCOAL -> 0xFF12151C;
            case MIDNIGHT_BLUE -> 0xFF101829;
            case OCEAN_SLATE -> 0xFF122026;
            case PURPLE_DUSK -> 0xFF191426;
            default -> 0xFF191C24;
        };
        return withAlpha(base, appearance().panelOpacity);
    }

    public static int bgTopbar() {
        return bgSidebar();
    }

    public static int bgPanel() {
        int base = switch (appearance().themePreset) {
            case DEEP_CHARCOAL -> 0xFF171B24;
            case MIDNIGHT_BLUE -> 0xFF151F33;
            case OCEAN_SLATE -> 0xFF17272E;
            case PURPLE_DUSK -> 0xFF201A30;
            default -> 0xFF1F232E;
        };
        return withAlpha(base, appearance().panelOpacity);
    }

    public static int bgCard() {
        int base = switch (appearance().themePreset) {
            case DEEP_CHARCOAL -> 0xFF1D222D;
            case MIDNIGHT_BLUE -> 0xFF1B2740;
            case OCEAN_SLATE -> 0xFF1D3038;
            case PURPLE_DUSK -> 0xFF27203B;
            default -> 0xFF262B38;
        };
        return withAlpha(base, Math.min(1.0f, appearance().panelOpacity + 0.03f));
    }

    public static int bgCardHover() {
        return lerpColor(bgCard(), 0xFFFFFFFF, 0.08f);
    }

    public static int bgSlot() {
        return 0xFF12151C;
    }

    public static int borderSubtle() {
        int base = switch (appearance().themePreset) {
            case MIDNIGHT_BLUE -> 0xFF2B3B5E;
            case OCEAN_SLATE -> 0xFF2A4550;
            case PURPLE_DUSK -> 0xFF3E3259;
            default -> 0xFF384052;
        };
        float intensity = appearance().borderIntensity;
        if (intensity < 0.99f) {
            return lerpColor(bgPanel(), base, intensity);
        }
        return lerpColor(base, 0xFFFFFFFF, Math.min(0.25f, (intensity - 1.0f) * 0.4f));
    }

    public static int borderFocus() {
        return lerpColor(borderSubtle(), 0xFFFFFFFF, 0.22f);
    }

    public static int getAccent() {
        return getAccent(appearance().accentPreset);
    }

    public static int getAccent(String preset) {
        if ("PURPLE".equalsIgnoreCase(preset)) return ACCENT_PURPLE;
        if ("EMERALD".equalsIgnoreCase(preset)) return ACCENT_EMERALD;
        if ("AMBER".equalsIgnoreCase(preset)) return ACCENT_AMBER;
        return ACCENT_CYAN;
    }

    public static int getSecondaryAccent() {
        String p = appearance().accentPreset;
        if ("PURPLE".equalsIgnoreCase(p)) return ACCENT_CYAN;
        return ACCENT_PURPLE;
    }

    public static boolean animationsEnabled() {
        ModConfig.AppearanceConfig a = appearance();
        if (a.reduceAnimations || a.animationMode == ModConfig.AnimationMode.DISABLED) return false;
        return true;
    }

    public static float animationSpeedFactor() {
        ModConfig.AppearanceConfig a = appearance();
        if (a.reduceAnimations || a.animationMode == ModConfig.AnimationMode.DISABLED) return 0.0f;
        if (a.animationMode == ModConfig.AnimationMode.REDUCED) return 0.5f;
        return 1.0f;
    }

    public static int densityPad() {
        return switch (appearance().density) {
            case COMPACT -> 4;
            case COMFORTABLE -> 10;
            default -> 6;
        };
    }

    public static int densityRowGap() {
        return switch (appearance().density) {
            case COMPACT -> 3;
            case COMFORTABLE -> 8;
            default -> 5;
        };
    }

    public static int withAlpha(int argb, float alpha) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255.0f)));
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    public static int lerpColor(int c1, int c2, float t) {
        t = Math.max(0.0f, Math.min(1.0f, t));
        int a1 = (c1 >> 24) & 0xFF, r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >> 24) & 0xFF, r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = (int) (a1 + (a2 - a1) * t);
        int r = (int) (r1 + (r2 - r1) * t);
        int g = (int) (g1 + (g2 - g1) * t);
        int b = (int) (b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
