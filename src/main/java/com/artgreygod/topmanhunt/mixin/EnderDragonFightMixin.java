package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.boss.dragon.EnderDragonFight;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragonFight.class)
public abstract class EnderDragonFightMixin {
    @Shadow
    @Final
    private ServerWorld world;

    @Inject(method = "dragonKilled", at = @At("HEAD"))
    private void topmanhunt$onDragonKilled(EnderDragonEntity dragon, CallbackInfo ci) {
        if (this.world != null) {
            ManhuntManager manager = ManhuntManager.get(this.world.getServer());
            if (manager != null) {
                manager.onDragonDied(dragon, dragon == null ? null : dragon.getRecentDamageSource());
            }
        }
    }
}
