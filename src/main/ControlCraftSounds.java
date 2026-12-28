package dev.controlcraft.notification;

import dev.controlcraft.ControlCraftClient;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class ControlCraftSounds {
    private ControlCraftSounds() {}

    public static final SoundEvent KIT_SWITCH = register("kit_switch");
    public static final SoundEvent UI_CLICK = register("ui_click");
    public static final SoundEvent SEQUENCE_STEP = register("sequence_step");
    public static final SoundEvent ERROR_TONE = register("error_tone");

    private static SoundEvent register(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(ControlCraftClient.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public static void initialize() {
        ControlCraftClient.LOGGER.info("Registered ControlCraft custom sound events.");
    }
}
