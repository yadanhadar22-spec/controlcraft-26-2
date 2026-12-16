package dev.controlcraft.enchantment;

import dev.controlcraft.config.ConfigManager;
import dev.controlcraft.config.ModConfig;
import dev.controlcraft.kit.KitItemEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public class EnchantmentManager {
    public record EnchantmentInfo(
            String id,
            String displayName,
            int maxLevel,
            boolean compatibleWithItem,
            boolean modded,
            String description,
            List<String> conflictsWithApplied
    ) {}

    private record FallbackDef(String id, String name, int maxLevel, String category, String description) {}

    private static final List<FallbackDef> FALLBACK_DEFS = List.of(
            new FallbackDef("minecraft:lunge", "Lunge", 3, "SPEAR", "Propels the user forward on thrust attacks."),
            new FallbackDef("minecraft:sharpness", "Sharpness", 5, "WEAPON", "Increases melee attack damage."),
            new FallbackDef("minecraft:smite", "Smite", 5, "WEAPON", "Increases damage against undead mobs."),
            new FallbackDef("minecraft:bane_of_arthropods", "Bane of Arthropods", 5, "WEAPON", "Increases damage against arthropods."),
            new FallbackDef("minecraft:knockback", "Knockback", 2, "SWORD", "Increases knockback dealt on melee hits."),
            new FallbackDef("minecraft:fire_aspect", "Fire Aspect", 2, "SWORD", "Sets targets on fire on melee hits."),
            new FallbackDef("minecraft:looting", "Looting", 3, "SWORD", "Increases mob loot drops."),
            new FallbackDef("minecraft:sweeping_edge", "Sweeping Edge", 3, "SWORD", "Increases sweeping attack damage."),
            new FallbackDef("minecraft:density", "Density", 5, "MACE", "Increases mace smash damage per block fallen."),
            new FallbackDef("minecraft:breach", "Breach", 4, "MACE", "Reduces effectiveness of target armor."),
            new FallbackDef("minecraft:wind_burst", "Wind Burst", 3, "MACE", "Launches the user upward after a smash attack."),
            new FallbackDef("minecraft:efficiency", "Efficiency", 5, "DIGGER", "Increases mining speed."),
            new FallbackDef("minecraft:silk_touch", "Silk Touch", 1, "DIGGER", "Mined blocks drop themselves."),
            new FallbackDef("minecraft:fortune", "Fortune", 3, "DIGGER", "Increases block drop rates."),
            new FallbackDef("minecraft:unbreaking", "Unbreaking", 3, "DURABLE", "Reduces durability loss."),
            new FallbackDef("minecraft:mending", "Mending", 1, "DURABLE", "Repairs item durability using XP orbs."),
            new FallbackDef("minecraft:protection", "Protection", 4, "ARMOR", "Reduces most types of damage."),
            new FallbackDef("minecraft:fire_protection", "Fire Protection", 4, "ARMOR", "Reduces fire damage and burn time."),
            new FallbackDef("minecraft:feather_falling", "Feather Falling", 4, "BOOTS", "Reduces fall damage."),
            new FallbackDef("minecraft:blast_protection", "Blast Protection", 4, "ARMOR", "Reduces explosion damage and knockback."),
            new FallbackDef("minecraft:projectile_protection", "Projectile Protection", 4, "ARMOR", "Reduces projectile damage."),
            new FallbackDef("minecraft:respiration", "Respiration", 3, "HELMET", "Extends underwater breathing time."),
            new FallbackDef("minecraft:aqua_affinity", "Aqua Affinity", 1, "HELMET", "Restores normal mining speed underwater."),
            new FallbackDef("minecraft:thorns", "Thorns", 3, "ARMOR", "Deals damage back to attackers."),
            new FallbackDef("minecraft:depth_strider", "Depth Strider", 3, "BOOTS", "Increases underwater movement speed."),
            new FallbackDef("minecraft:frost_walker", "Frost Walker", 2, "BOOTS", "Freezes water beneath feet into frosted ice."),
            new FallbackDef("minecraft:soul_speed", "Soul Speed", 3, "BOOTS", "Increases movement speed on soul sand and soil."),
            new FallbackDef("minecraft:swift_sneak", "Swift Sneak", 3, "LEGGINGS", "Increases movement speed while sneaking."),
            new FallbackDef("minecraft:power", "Power", 5, "BOW", "Increases bow arrow damage."),
            new FallbackDef("minecraft:punch", "Punch", 2, "BOW", "Increases bow arrow knockback."),
            new FallbackDef("minecraft:flame", "Flame", 1, "BOW", "Shoots flaming arrows."),
            new FallbackDef("minecraft:infinity", "Infinity", 1, "BOW", "Prevents consuming regular arrows."),
            new FallbackDef("minecraft:multishot", "Multishot", 1, "CROSSBOW", "Shoots three projectiles per shot."),
            new FallbackDef("minecraft:quick_charge", "Quick Charge", 3, "CROSSBOW", "Decreases crossbow reload time."),
            new FallbackDef("minecraft:piercing", "Piercing", 4, "CROSSBOW", "Arrows pass through multiple entities."),
            new FallbackDef("minecraft:loyalty", "Loyalty", 3, "TRIDENT", "Trident returns after being thrown."),
            new FallbackDef("minecraft:impaling", "Impaling", 5, "TRIDENT", "Increases damage to aquatic mobs."),
            new FallbackDef("minecraft:riptide", "Riptide", 3, "TRIDENT", "Propels user when thrown in water or rain."),
            new FallbackDef("minecraft:channeling", "Channeling", 1, "TRIDENT", "Summons lightning during thunderstorms."),
            new FallbackDef("minecraft:luck_of_the_sea", "Luck of the Sea", 3, "FISHING", "Increases fishing treasure chance."),
            new FallbackDef("minecraft:lure", "Lure", 3, "FISHING", "Decreases wait time while fishing."),
            new FallbackDef("minecraft:binding_curse", "Curse of Binding", 1, "ARMOR", "Prevents removing equipped armor."),
            new FallbackDef("minecraft:vanishing_curse", "Curse of Vanishing", 1, "ALL", "Destroys item on death.")
    );

    private final ConfigManager configManager;
    private final Map<String, EnchantmentInfo> cachedRegistry = new LinkedHashMap<>();

    public EnchantmentManager(ConfigManager configManager) {
        this.configManager = configManager;
    }

    public List<EnchantmentInfo> queryEnchantments(String searchQuery, ItemStack targetStack,
                                                   Map<String, Integer> appliedEnchantments,
                                                   boolean compatibleOnly, boolean moddedOnly,
                                                   boolean favoritesOnly, boolean sortAlphabetically) {
        Minecraft mc = Minecraft.getInstance();
        List<EnchantmentInfo> all = new ArrayList<>();

        Optional<Registry<Enchantment>> regOpt = (mc.level != null)
                ? mc.level.registryAccess().lookup(Registries.ENCHANTMENT)
                : Optional.empty();

        if (regOpt.isPresent()) {
            Registry<Enchantment> reg = regOpt.get();
            cachedRegistry.clear();
            for (Holder.Reference<Enchantment> candidate : reg.listElements().toList()) {
                Identifier id = candidate.key().identifier();
                String idStr = id.toString();
                Enchantment ench = candidate.value();

                String name = ench.description().getString();
                if (name == null || name.isBlank()) name = formatIdName(id.getPath());
                int maxLvl = Math.max(1, ench.getMaxLevel());
                boolean compatible = targetStack == null || targetStack.isEmpty() || ench.canEnchant(targetStack);
                boolean modded = !"minecraft".equals(id.getNamespace());
                String desc = buildRegistryDescription(ench, idStr, maxLvl);

                List<String> conflicts = new ArrayList<>();
                if (appliedEnchantments != null) {
                    for (String appliedId : appliedEnchantments.keySet()) {
                        if (appliedId.equals(idStr)) continue;
                        Identifier appIdent = Identifier.tryParse(appliedId);
                        if (appIdent == null) continue;
                        Optional<Holder.Reference<Enchantment>> otherHolder = reg.get(ResourceKey.create(Registries.ENCHANTMENT, appIdent));
                        if (otherHolder.isPresent() && !Enchantment.areCompatible(candidate, otherHolder.get())) {
                            conflicts.add(otherHolder.get().value().description().getString());
                        }
                    }
                }

                EnchantmentInfo info = new EnchantmentInfo(idStr, name, maxLvl, compatible, modded, desc, conflicts);
                cachedRegistry.put(idStr, info);
                all.add(info);
            }
        } else if (!cachedRegistry.isEmpty()) {
            all.addAll(cachedRegistry.values());
        } else {
            for (FallbackDef def : FALLBACK_DEFS) {
                boolean compatible = isFallbackCompatible(def, targetStack);
                all.add(new EnchantmentInfo(def.id(), def.name(), def.maxLevel(), compatible, false, def.description(), List.of()));
            }
        }

        String q = searchQuery == null ? "" : searchQuery.toLowerCase(Locale.ROOT).trim();
        List<String> favs = configManager.getConfig().enchantments.favoriteEnchantments;

        List<EnchantmentInfo> filtered = new ArrayList<>();
        for (EnchantmentInfo info : all) {
            if (compatibleOnly && !info.compatibleWithItem()) continue;
            if (moddedOnly && !info.modded()) continue;
            if (favoritesOnly && !favs.contains(info.id())) continue;
            if (!q.isEmpty()) {
                boolean match = info.displayName().toLowerCase(Locale.ROOT).contains(q)
                        || info.id().toLowerCase(Locale.ROOT).contains(q)
                        || info.description().toLowerCase(Locale.ROOT).contains(q);
                if (!match) continue;
            }
            filtered.add(info);
        }

        if (sortAlphabetically) {
            filtered.sort(Comparator.comparing(EnchantmentInfo::displayName, String.CASE_INSENSITIVE_ORDER));
        } else {
            // Favorites first, then compatible items, then name
            filtered.sort((a, b) -> {
                boolean fa = favs.contains(a.id());
                boolean fb = favs.contains(b.id());
                if (fa != fb) return fa ? -1 : 1;
                if (a.compatibleWithItem() != b.compatibleWithItem()) return a.compatibleWithItem() ? -1 : 1;
                return a.displayName().compareToIgnoreCase(b.displayName());
            });
        }
        return filtered;
    }

    public int getMaxLevelFor(String enchantmentId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            var regOpt = mc.level.registryAccess().lookup(Registries.ENCHANTMENT);
            Identifier id = Identifier.tryParse(enchantmentId);
            if (regOpt.isPresent() && id != null) {
                var holder = regOpt.get().get(ResourceKey.create(Registries.ENCHANTMENT, id));
                if (holder.isPresent()) return Math.max(1, holder.get().value().getMaxLevel());
            }
        }
        EnchantmentInfo cached = cachedRegistry.get(enchantmentId);
        if (cached != null) return cached.maxLevel();
        for (FallbackDef def : FALLBACK_DEFS) {
            if (def.id().equals(enchantmentId)) return def.maxLevel();
        }
        return 5;
    }

    public String getDisplayNameFor(String enchantmentId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            var regOpt = mc.level.registryAccess().lookup(Registries.ENCHANTMENT);
            Identifier id = Identifier.tryParse(enchantmentId);
            if (regOpt.isPresent() && id != null) {
                var holder = regOpt.get().get(ResourceKey.create(Registries.ENCHANTMENT, id));
                if (holder.isPresent()) return holder.get().value().description().getString();
            }
        }
        EnchantmentInfo cached = cachedRegistry.get(enchantmentId);
        if (cached != null) return cached.displayName();
        for (FallbackDef def : FALLBACK_DEFS) {
            if (def.id().equals(enchantmentId)) return def.name();
        }
        return formatIdName(enchantmentId);
    }

    public boolean isFavorite(String enchantmentId) {
        return configManager.getConfig().enchantments.favoriteEnchantments.contains(enchantmentId);
    }

    public void toggleFavorite(String enchantmentId) {
        List<String> favs = configManager.getConfig().enchantments.favoriteEnchantments;
        if (favs.contains(enchantmentId)) favs.remove(enchantmentId);
        else favs.add(enchantmentId);
        configManager.save();
    }

    public void applyProfileToEntry(KitItemEntry entry, ModConfig.EnchantmentProfile profile, boolean preserveExisting) {
        if (entry == null || profile == null) return;
        if (!preserveExisting) {
            entry.enchantments.clear();
        }
        for (var e : profile.enchantments.entrySet()) {
            int max = getMaxLevelFor(e.getKey());
            entry.enchantments.put(e.getKey(), Math.max(1, Math.min(max, e.getValue())));
        }
        configManager.getActivityLog().record("Enchantments", "Applied profile '" + profile.name + "'");
    }

    public static String toRoman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> String.valueOf(level);
        };
    }

    private static String buildRegistryDescription(Enchantment ench, String idStr, int maxLvl) {
        for (FallbackDef def : FALLBACK_DEFS) {
            if (def.id().equals(idStr)) {
                return def.description() + " (Max " + toRoman(maxLvl) + ", Anvil cost " + ench.definition().anvilCost() + ")";
            }
        }
        return "Max level " + toRoman(maxLvl) + " • Anvil cost " + ench.definition().anvilCost() + " • Weight " + ench.definition().weight();
    }

    private static boolean isFallbackCompatible(FallbackDef def, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return true;
        String itemPath = stack.getItem().toString().toLowerCase(Locale.ROOT);
        return switch (def.category()) {
            case "SPEAR" -> itemPath.contains("spear") || itemPath.contains("trident");
            case "SWORD" -> itemPath.contains("sword");
            case "WEAPON" -> itemPath.contains("sword") || itemPath.contains("axe") || itemPath.contains("spear");
            case "MACE" -> itemPath.contains("mace");
            case "DIGGER" -> itemPath.contains("pickaxe") || itemPath.contains("axe") || itemPath.contains("shovel") || itemPath.contains("hoe");
            case "ARMOR" -> itemPath.contains("helmet") || itemPath.contains("chestplate") || itemPath.contains("leggings") || itemPath.contains("boots");
            case "HELMET" -> itemPath.contains("helmet") || itemPath.contains("turtle_helmet");
            case "LEGGINGS" -> itemPath.contains("leggings");
            case "BOOTS" -> itemPath.contains("boots");
            case "BOW" -> itemPath.contains("bow") && !itemPath.contains("crossbow");
            case "CROSSBOW" -> itemPath.contains("crossbow");
            case "TRIDENT" -> itemPath.contains("trident");
            case "FISHING" -> itemPath.contains("fishing_rod");
            default -> true;
        };
    }

    private static String formatIdName(String id) {
        String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
        String[] parts = path.split("_");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
        }
        return sb.toString();
    }
}
