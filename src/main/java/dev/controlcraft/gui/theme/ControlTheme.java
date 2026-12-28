package dev.controlcraft.gui.theme;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;

public final class ControlTheme {
    private ControlTheme() {}

    public static final int ACCENT_CYAN = 0xFF00E5FF;
    public static final int ACCENT_EMERALD = 0xFF10B981;
    public static final int ACCENT_VIOLET = 0xFF8B5CF6;
    public static final int ACCENT_PURPLE = 0xFF8B5CF6;
    public static final int ACCENT_AMBER = 0xFFF59E0B;
    public static final int ACCENT_ROSE = 0xFFF43F5E;
    public static final int ACCENT_ICE_BLUE = 0xFF38BDF8;
    public static final int ACCENT_CRIMSON = 0xFFEF4444;
    public static final int ACCENT_GOLD = 0xFFFACC15;
    public static final int ACCENT_MINT = 0xFF2DD4BF;
    public static final int ACCENT_CORAL = 0xFFFB7185;
    public static final int ACCENT_INDIGO = 0xFF6366F1;
    public static final int ACCENT_LIME = 0xFF84CC16;

    public static final int SUCCESS = 0xFF10B981;
    public static final int WARNING = 0xFFF59E0B;
    public static final int ERROR = 0xFFEF4444;

    public static final int TEXT_PRIMARY = 0xFFF1F5F9;
    public static final int TEXT_SECONDARY = 0xFF94A3B8;
    public static final int TEXT_MUTED = 0xFF64748B;
    public static final int TEXT_DISABLED = 0xFF475569;

    // Backwards-compatible static palette constants
    public static final int BG_MAIN = 0xFF0B111B;
    public static final int BG_SIDEBAR = 0xFF101826;
    public static final int BG_TOPBAR = 0xFF0E1522;
    public static final int BG_PANEL = 0xFF141E2E;
    public static final int BG_CARD = 0xFF1B2638;
    public static final int BG_CARD_HOVER = 0xFF23324A;
    public static final int BG_INPUT = 0xFF0D1420;
    public static final int BORDER_SUBTLE = 0xFF27364E;
    public static final int BORDER_FOCUS = 0xFF3C5275;

    // 12 curated vibrant accent presets (plus unlimited #RRGGBB custom hex)
    public static final String[] ACCENT_NAMES = {
            "CYAN", "EMERALD", "VIOLET", "AMBER", "ROSE", "ICE_BLUE",
            "CRIMSON", "GOLD", "MINT", "CORAL", "INDIGO", "LIME"
    };

    public static final ModConfig.ThemePreset[] STUDIO_THEMES = {
            ModConfig.ThemePreset.MIDNIGHT_GLASS,
            ModConfig.ThemePreset.OBSIDIAN_DARK,
            ModConfig.ThemePreset.ARCTIC_SLATE,
            ModConfig.ThemePreset.EMBER_FORGE
    };

    public static ModConfig.AppearanceConfig appearance() {
        if (ControlCraftClient.getConfigManager() == null) return new ModConfig.AppearanceConfig();
        return ControlCraftClient.getConfigManager().getConfig().appearance;
    }

    public static int bgMain() {
        return switch (appearance().themePreset) {
            case MIDNIGHT_GLASS -> 0xFF0B111B;
            case OBSIDIAN_DARK -> 0xFF090B10;
            case ARCTIC_SLATE -> 0xFF161F2B;
            case EMBER_FORGE -> 0xFF140D0B;
            case DEEP_CHARCOAL -> 0xFF0D0F14;
            case MIDNIGHT_BLUE -> 0xFF0B111E;
            case OCEAN_SLATE -> 0xFF0D171C;
            case PURPLE_DUSK -> 0xFF130F1D;
            default -> 0xFF13151B; // VANILLA_DARK
        };
    }

    public static int bgSidebar() {
        int base = switch (appearance().themePreset) {
            case MIDNIGHT_GLASS -> 0xFF101826;
            case OBSIDIAN_DARK -> 0xFF0D1017;
            case ARCTIC_SLATE -> 0xFF1E2938;
            case EMBER_FORGE -> 0xFF1B120F;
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
            case MIDNIGHT_GLASS -> 0xFF141E2E;
            case OBSIDIAN_DARK -> 0xFF11151E;
            case ARCTIC_SLATE -> 0xFF233042;
            case EMBER_FORGE -> 0xFF211612;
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
            case MIDNIGHT_GLASS -> 0xFF1B2638;
            case OBSIDIAN_DARK -> 0xFF171C28;
            case ARCTIC_SLATE -> 0xFF2B3A4F;
            case EMBER_FORGE -> 0xFF2A1C16;
            case DEEP_CHARCOAL -> 0xFF1D222D;
            case MIDNIGHT_BLUE -> 0xFF1B2740;
            case OCEAN_SLATE -> 0xFF1D3038;
            case PURPLE_DUSK -> 0xFF27203B;
            default -> 0xFF262B38;
        };
        return withAlpha(base, Math.min(1.0f, appearance().panelOpacity + 0.02f));
    }

    public static int bgCardHover() {
        return lerpColor(bgCard(), 0xFFFFFFFF, 0.09f);
    }

    public static int bgSlot() {
        return 0xFF0E1420;
    }

    public static int borderSubtle() {
        int base = switch (appearance().themePreset) {
            case MIDNIGHT_GLASS -> 0xFF27364E;
            case OBSIDIAN_DARK -> 0xFF232938;
            case ARCTIC_SLATE -> 0xFF3E516B;
            case EMBER_FORGE -> 0xFF472F24;
            case MIDNIGHT_BLUE -> 0xFF2B3B5E;
            case OCEAN_SLATE -> 0xFF2A4550;
            case PURPLE_DUSK -> 0xFF3E3259;
            default -> 0xFF384052;
        };
        float intensity = appearance().borderIntensity;
        if (intensity < 0.99f) {
            return lerpColor(bgPanel(), base, intensity);
        }
        return lerpColor(base, 0xFFFFFFFF, Math.min(0.28f, (intensity - 1.0f) * 0.42f));
    }

    public static int borderFocus() {
        return lerpColor(borderSubtle(), getAccent(), 0.42f);
    }

    public static int getAccent() {
        ModConfig.AppearanceConfig a = appearance();
        if ("CUSTOM".equalsIgnoreCase(a.accentPreset) && a.customAccentHex != null && !a.customAccentHex.isBlank()) {
            Integer parsed = parseHexColor(a.customAccentHex);
            if (parsed != null) return parsed;
        }
        return getAccent(a.accentPreset);
    }

    public static int getAccent(String preset) {
        if ("EMERALD".equalsIgnoreCase(preset)) return ACCENT_EMERALD;
        if ("VIOLET".equalsIgnoreCase(preset) || "PURPLE".equalsIgnoreCase(preset)) return ACCENT_VIOLET;
        if ("AMBER".equalsIgnoreCase(preset)) return ACCENT_AMBER;
        if ("ROSE".equalsIgnoreCase(preset)) return ACCENT_ROSE;
        if ("ICE_BLUE".equalsIgnoreCase(preset)) return ACCENT_ICE_BLUE;
        if ("CRIMSON".equalsIgnoreCase(preset)) return ACCENT_CRIMSON;
        if ("GOLD".equalsIgnoreCase(preset)) return ACCENT_GOLD;
        if ("MINT".equalsIgnoreCase(preset)) return ACCENT_MINT;
        if ("CORAL".equalsIgnoreCase(preset)) return ACCENT_CORAL;
        if ("INDIGO".equalsIgnoreCase(preset)) return ACCENT_INDIGO;
        if ("LIME".equalsIgnoreCase(preset)) return ACCENT_LIME;
        return ACCENT_CYAN;
    }

    public static String getAccentHex(String preset) {
        if ("CUSTOM".equalsIgnoreCase(preset)) {
            String h = appearance().customAccentHex;
            return (h != null && !h.isBlank()) ? (h.startsWith("#") ? h : "#" + h) : "#00E5FF";
        }
        return String.format("#%06X", (getAccent(preset) & 0x00FFFFFF));
    }

    public static String getAccentDisplayName(String preset) {
        if ("EMERALD".equalsIgnoreCase(preset)) return "Emerald";
        if ("VIOLET".equalsIgnoreCase(preset) || "PURPLE".equalsIgnoreCase(preset)) return "Violet";
        if ("AMBER".equalsIgnoreCase(preset)) return "Amber";
        if ("ROSE".equalsIgnoreCase(preset)) return "Rose";
        if ("ICE_BLUE".equalsIgnoreCase(preset)) return "Ice Blue";
        if ("CRIMSON".equalsIgnoreCase(preset)) return "Crimson";
        if ("GOLD".equalsIgnoreCase(preset)) return "Gold";
        if ("MINT".equalsIgnoreCase(preset)) return "Mint";
        if ("CORAL".equalsIgnoreCase(preset)) return "Coral";
        if ("INDIGO".equalsIgnoreCase(preset)) return "Indigo";
        if ("LIME".equalsIgnoreCase(preset)) return "Lime";
        if ("CUSTOM".equalsIgnoreCase(preset)) return "Custom";
        return "Cyan";
    }

    public static Integer parseHexColor(String raw) {
        if (raw == null) return null;
        String cleaned = raw.trim();
        if (cleaned.startsWith("#")) cleaned = cleaned.substring(1);
        if (cleaned.length() != 6) return null;
        try {
            int rgb = Integer.parseInt(cleaned, 16);
            return 0xFF000000 | rgb;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static int getSecondaryAccent() {
        String p = appearance().accentPreset;
        if ("VIOLET".equalsIgnoreCase(p) || "PURPLE".equalsIgnoreCase(p)) return ACCENT_CYAN;
        return ACCENT_VIOLET;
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

    public static int hsbToRgb(float h, float s, float b) {
        int rgb = java.awt.Color.HSBtoRGB(h, Math.max(0f, Math.min(1f, s)), Math.max(0f, Math.min(1f, b)));
        return 0xFF000000 | (rgb & 0x00FFFFFF);
    }

    public static float[] rgbToHsb(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return java.awt.Color.RGBtoHSB(r, g, b, null);
    }
}
