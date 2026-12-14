package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "onDeath", at = @At("HEAD"))
    private void topmanhunt$onLivingDeath(DamageSource source, CallbackInfo ci) {
        if ((Object) this instanceof EnderDragonEntity) {
            EnderDragonEntity dragon = (EnderDragonEntity) (Object) this;
            if (!dragon.world.isClient && dragon.world instanceof ServerWorld) {
                ManhuntManager manager = ManhuntManager.get(((ServerWorld) dragon.world).getServer());
                if (manager != null) {
                    manager.onDragonDied(dragon, source);
                }
            }
        }
    }
}
