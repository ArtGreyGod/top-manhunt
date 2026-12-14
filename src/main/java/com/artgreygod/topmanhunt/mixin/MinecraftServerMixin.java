package com.artgreygod.topmanhunt.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.border.WorldBorderListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Redirect(
            method = "createWorlds",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/border/WorldBorder;addListener(Lnet/minecraft/world/border/WorldBorderListener;)V"
            )
    )
    private void topmanhunt$decoupleDimensionBorders(WorldBorder border, WorldBorderListener listener) {
        if (listener instanceof WorldBorderListener.WorldBorderSyncer) {
            return;
        }
        border.addListener(listener);
    }
}
