package dev.controlcraft.gui.theme;

import dev.controlcraft.ControlCraftClient;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class IconPackManager {
    public enum IconPack {
        DEFAULT("default", "ControlCraft Classic"),
        CYBER("cyber", "Cyber Neon"),
        FORGE("forge", "Molten Forge");

        public final String folder;
        public final String displayName;

        IconPack(String folder, String displayName) {
            this.folder = folder;
            this.displayName = displayName;
        }

        public static IconPack fromId(String id) {
            if (id == null) return DEFAULT;
            for (IconPack p : values()) {
                if (p.name().equalsIgnoreCase(id) || p.folder.equalsIgnoreCase(id)) return p;
            }
            return DEFAULT;
        }
    }

    public static final List<String> CATEGORIES = List.of(
            "dashboard", "kits", "enchant", "keybinds", "automation", "hud",
            "profiles", "smart", "enhancements", "appearance", "config", "search",
            "favorites", "backup", "tools", "changelog"
    );

    private static final Map<String, Identifier> CACHE = new LinkedHashMap<>();

    private IconPackManager() {}

    public static IconPack getActivePack() {
        if (ControlCraftClient.getConfigManager() == null) return IconPack.DEFAULT;
        return IconPack.fromId(ControlCraftClient.getConfigManager().getConfig().profileStudio.iconPack);
    }

    public static Identifier getCategoryIcon(String categoryKey, IconPack pack) {
        String safeCat = CATEGORIES.contains(categoryKey) ? categoryKey : "dashboard";
        String cacheKey = pack.folder + ":" + safeCat;
        return CACHE.computeIfAbsent(cacheKey, k ->
                Identifier.fromNamespaceAndPath(ControlCraftClient.MOD_ID,
                        "textures/icons/packs/" + pack.folder + "/" + safeCat + ".png"));
    }

    public static void drawCategoryIcon(GuiGraphicsExtractor g, String categoryKey, int x, int y,
                                        boolean hovered, boolean selected, boolean active, boolean disabled, int accent) {
        drawCategoryIcon(g, categoryKey, x, y, getActivePack(), hovered, selected, active, disabled, accent);
    }

    public static void drawCategoryIcon(GuiGraphicsExtractor g, String categoryKey, int x, int y, IconPack pack,
                                        boolean hovered, boolean selected, boolean active, boolean disabled, int accent) {
        if (selected) {
            g.fill(x - 2, y - 2, x + 18, y + 18, ControlTheme.withAlpha(accent, 0.25f));
            g.fill(x - 2, y - 2, x + 18, y - 1, accent);
        } else if (hovered) {
            g.fill(x - 2, y - 2, x + 18, y + 18, ControlTheme.withAlpha(0xFFFFFFFF, 0.10f));
        }

        Identifier tex = getCategoryIcon(categoryKey, pack);
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0f, 0.0f, 16, 16, 16, 16);

        if (disabled) {
            g.fill(x, y, x + 16, y + 16, 0x99000000);
        } else if (active) {
            g.fill(x + 12, y + 12, x + 16, y + 16, ControlTheme.SUCCESS);
        }
    }

    public static String getIconDisplayLabel(String categoryKey) {
        if (categoryKey == null || categoryKey.isBlank()) return "Dashboard";
        return categoryKey.substring(0, 1).toUpperCase(Locale.ROOT) + categoryKey.substring(1);
    }
}
