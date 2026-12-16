package dev.controlcraft.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("clickCount")
    int controlcraft$getClickCount();

    @Accessor("clickCount")
    void controlcraft$setClickCount(int clickCount);
}
