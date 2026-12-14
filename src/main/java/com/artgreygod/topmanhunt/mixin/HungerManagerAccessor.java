package com.artgreygod.topmanhunt.mixin;

import net.minecraft.entity.player.HungerManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HungerManager.class)
public interface HungerManagerAccessor {
    @Accessor("foodSaturationLevel")
    void topmanhunt$setFoodSaturationLevel(float value);

    @Accessor("exhaustion")
    void topmanhunt$setExhaustion(float value);
}
