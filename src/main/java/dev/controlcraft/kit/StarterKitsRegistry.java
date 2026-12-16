package dev.controlcraft.kit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.controlcraft.ControlCraftClient;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class StarterKitsRegistry {
    private static final Gson GSON = new GsonBuilder().create();
    private static final List<String> BUILTIN_PRESETS = List.of(
            "/assets/controlcraft/presets/kits/starter_pvp_diamond.json",
            "/assets/controlcraft/presets/kits/starter_builder.json",
            "/assets/controlcraft/presets/kits/starter_miner.json",
            "/assets/controlcraft/presets/kits/starter_redstone.json"
    );

    private StarterKitsRegistry() {}

    public static int installStarterPack(KitManager kitManager) {
        int added = 0;
        for (String resourcePath : BUILTIN_PRESETS) {
            try (InputStream is = StarterKitsRegistry.class.getResourceAsStream(resourcePath)) {
                if (is == null) continue;
                String json = new String(is.readAllBytes(), StandardCharsets.UTF_8);
                Kit parsed = GSON.fromJson(json, Kit.class);
                if (parsed == null || parsed.id == null) continue;
                boolean alreadyExists = kitManager.getAllKitsOrdered().stream()
                        .anyMatch(k -> k.name.equalsIgnoreCase(parsed.name));
                if (!alreadyExists) {
                    if (kitManager.importKitFromJson(json).isPresent()) {
                        added++;
                    }
                }
            } catch (IOException e) {
                ControlCraftClient.LOGGER.error("Failed to load starter kit preset {}", resourcePath, e);
            }
        }
        return added;
    }
}
