package dev.controlcraft.guide;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ModConfig;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.Locale;

/**
 * Resolves the active documentation language independently from Minecraft's
 * global client locale. Changing this setting never alters Minecraft's UI language.
 */
public final class GuideLocalization {
    private GuideLocalization() {}

    public record LanguageOption(String code, String label) {}

    public static final List<LanguageOption> SUPPORTED_LANGUAGES = List.of(
            new LanguageOption("AUTO", "Auto (Match Minecraft)"),
            new LanguageOption("en_us", "English (US) - Master"),
            new LanguageOption("he_il", "Hebrew (he_il)"),
            new LanguageOption("ru_ru", "Russian (ru_ru)")
    );

    public static String getConfiguredChoice() {
        if (ControlCraftClient.getConfigManager() == null) return "AUTO";
        ModConfig cfg = ControlCraftClient.getConfigManager().getConfig();
        if (cfg.helpGuideLanguage == null || cfg.helpGuideLanguage.isBlank()) {
            return "AUTO";
        }
        return cfg.helpGuideLanguage;
    }

    public static void setConfiguredChoice(String code) {
        if (ControlCraftClient.getConfigManager() == null) return;
        ControlCraftClient.getConfigManager().getConfig().helpGuideLanguage = (code == null || code.isBlank()) ? "AUTO" : code;
        ControlCraftClient.getConfigManager().save();
    }

    public static String cycleChoice() {
        String current = getConfiguredChoice();
        int idx = 0;
        for (int i = 0; i < SUPPORTED_LANGUAGES.size(); i++) {
            if (SUPPORTED_LANGUAGES.get(i).code().equalsIgnoreCase(current)) {
                idx = i;
                break;
            }
        }
        String next = SUPPORTED_LANGUAGES.get((idx + 1) % SUPPORTED_LANGUAGES.size()).code();
        setConfiguredChoice(next);
        return next;
    }

    public static String resolveEffectiveLocale() {
        String choice = getConfiguredChoice();
        if (!"AUTO".equalsIgnoreCase(choice)) {
            return normalizeLocale(choice);
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.getLanguageManager() != null) {
                String mcLang = mc.getLanguageManager().getSelected();
                if (mcLang != null) {
                    return normalizeLocale(mcLang);
                }
            }
        } catch (Throwable ignored) {}
        return "en_us";
    }

    public static String getDisplayLabel(String code) {
        for (LanguageOption opt : SUPPORTED_LANGUAGES) {
            if (opt.code().equalsIgnoreCase(code)) return opt.label();
        }
        return "English (US)";
    }

    private static String normalizeLocale(String raw) {
        String low = raw.toLowerCase(Locale.ROOT);
        if (low.startsWith("he")) return "he_il";
        if (low.startsWith("ru")) return "ru_ru";
        return "en_us";
    }
}
