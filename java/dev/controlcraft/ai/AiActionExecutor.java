package dev.controlcraft.ai;

import dev.controlcraft.ControlCraftClient;
import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.enchantment.EnchantmentManager;
import dev.controlcraft.gui.ControlDashboardScreen;
import dev.controlcraft.gui.HudEditorScreen;
import dev.controlcraft.gui.ProfileStudioScreen;
import dev.controlcraft.gui.SettingsSearchIndex;
import dev.controlcraft.kit.Kit;
import dev.controlcraft.kit.KitItemEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

public final class AiActionExecutor {
    public enum ActionType {
        NAVIGATE_SECTION,
        OPEN_PROFILE_STUDIO,
        OPEN_HUD_EDITOR,
        SAVE_KIT_DRAFT,
        SAVE_PROFILE_DRAFT,
        ACTIVATE_PROFILE_DRAFT
    }

    public record AiAction(
            ActionType type,
            String label,
            String targetParam,
            boolean requiresConfirmation
    ) {}

    public static class ProfileDraft {
        public ModConfig.ProfileStudioConfig studio = new ModConfig.ProfileStudioConfig();
        public ModConfig.ThemePreset themePreset = ModConfig.ThemePreset.VANILLA_DARK;
        public String backgroundStyle = "NONE";
        public String hudPreset = "TACTICAL";
        public boolean enableAutomation = true;
    }

    private AiActionExecutor() {}

    public static boolean isValidItemId(String itemId) {
        if (itemId == null || itemId.isBlank()) return false;
        Identifier id = Identifier.tryParse(itemId);
        if (id == null) return false;
        Item item = BuiltInRegistries.ITEM.getValue(id);
        return item != null && item != Items.AIR;
    }

    public static void addValidatedItemToKit(Kit draft, int slot, String itemId, int count, String... enchantsAndLevels) {
        if (!isValidItemId(itemId)) return;
        KitItemEntry entry = new KitItemEntry(slot, itemId, Math.max(1, count));
        EnchantmentManager em = ControlCraftClient.getEnchantmentManager();
        for (int i = 0; i + 1 < enchantsAndLevels.length; i += 2) {
            String enchId = enchantsAndLevels[i];
            int lvl = Integer.parseInt(enchantsAndLevels[i + 1]);
            int max = em != null ? em.getMaxLevelFor(enchId) : lvl;
            entry.enchantments.put(enchId, Math.max(1, Math.min(max, lvl)));
        }
        draft.hotbar.removeIf(e -> e.slot == slot);
        draft.hotbar.add(entry);
    }

    public static String executeAction(Screen currentScreen, AiAction action, Kit pendingKitDraft, ProfileDraft pendingProfileDraft) {
        Minecraft mc = Minecraft.getInstance();
        switch (action.type()) {
            case NAVIGATE_SECTION -> {
                SettingsSearchIndex.Section sec = SettingsSearchIndex.Section.OVERVIEW;
                for (SettingsSearchIndex.Section s : SettingsSearchIndex.Section.values()) {
                    if (s.name().equalsIgnoreCase(action.targetParam())) { sec = s; break; }
                }
                mc.gui.setScreen(new ControlDashboardScreen(currentScreen, sec));
                return "Opened " + sec.title + ".";
            }
            case OPEN_PROFILE_STUDIO -> {
                mc.gui.setScreen(new ProfileStudioScreen(currentScreen));
                return "Opened Profile Customization Studio.";
            }
            case OPEN_HUD_EDITOR -> {
                mc.gui.setScreen(new HudEditorScreen(currentScreen));
                return "Opened Custom HUD Editor.";
            }
            case SAVE_KIT_DRAFT -> {
                if (pendingKitDraft == null) return "No Kit draft is ready to save.";
                Kit saved = pendingKitDraft.copyWithNewId(pendingKitDraft.name, ControlCraftClient.getKitManager().getAllKitsOrdered().size());
                if (ControlCraftClient.getKitManager().saveKit(saved)) {
                    ControlCraftClient.getNotificationManager().showSuccess("AI KIT SAVED", saved.name);
                    return "Saved new Kit '" + saved.name + "' (" + saved.getTotalItemEntries() + " items).";
                }
                return "Failed to save Kit '" + saved.name + "' to disk.";
            }
            case SAVE_PROFILE_DRAFT, ACTIVATE_PROFILE_DRAFT -> {
                if (pendingProfileDraft == null) return "No Profile draft is ready to save.";
                ConfigManager cm = ControlCraftClient.getConfigManager();
                ModConfig cfg = cm.getConfig();
                boolean activate = action.type() == ActionType.ACTIVATE_PROFILE_DRAFT;
                ModConfig.ProfileStudioConfig prevStudio = cfg.profileStudio.copy();
                ModConfig.ThemePreset prevTheme = cfg.appearance.themePreset;
                String prevBg = cfg.appearance.backgroundStyle;
                String prevActive = cfg.activeProfile;

                cfg.profileStudio = pendingProfileDraft.studio.copy();
                cfg.appearance.themePreset = pendingProfileDraft.themePreset;
                cfg.appearance.accentPreset = pendingProfileDraft.studio.accentColorPreset;
                cfg.appearance.backgroundStyle = pendingProfileDraft.backgroundStyle;
                String profileName = pendingProfileDraft.studio.displayName;
                boolean ok = cm.saveProfile(profileName);

                if (!activate) {
                    cfg.profileStudio = prevStudio;
                    cfg.appearance.themePreset = prevTheme;
                    cfg.appearance.backgroundStyle = prevBg;
                    cfg.activeProfile = prevActive;
                    cm.save();
                } else {
                    ControlCraftClient.getHudOverlayManager().applyPreset(pendingProfileDraft.hudPreset);
                }
                if (ok) {
                    ControlCraftClient.getNotificationManager().showSuccess(activate ? "PROFILE ACTIVATED" : "PROFILE SAVED", profileName);
                    return (activate ? "Saved and activated" : "Saved") + " profile '" + profileName + "' without overwriting existing profiles.";
                }
                return "Failed to save profile '" + profileName + "'.";
            }
        }
        return "Action completed.";
    }

    public static String describeKitDraft(Kit k) {
        if (k == null) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("Kit Preview: ").append(k.name).append(" (Category: ").append(k.category).append(")\n");
        for (KitItemEntry e : k.hotbar) {
            sb.append(" - Slot ").append(e.slot + 1).append(": ").append(e.itemId).append(" x").append(e.count);
            if (!e.enchantments.isEmpty()) sb.append(" ").append(e.enchantments);
            sb.append("\n");
        }
        for (KitItemEntry e : k.armor) {
            sb.append(" - Armor #").append(e.slot + 1).append(": ").append(e.itemId).append("\n");
        }
        if (k.notes != null && !k.notes.isBlank()) {
            sb.append(" - Notes: ").append(k.notes).append("\n");
        }
        return sb.toString();
    }
}
