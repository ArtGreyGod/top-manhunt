package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.server.world.ServerWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragonEntity.class)
public abstract class EnderDragonEntityMixin {
    @Inject(method = "kill", at = @At("HEAD"))
    private void topmanhunt$onDragonKillCommand(CallbackInfo ci) {
        EnderDragonEntity self = (EnderDragonEntity) (Object) this;
        if (!self.world.isClient && self.world instanceof ServerWorld) {
            ManhuntManager manager = ManhuntManager.get(((ServerWorld) self.world).getServer());
            if (manager != null) {
                manager.onDragonDied(self, DamageSource.OUT_OF_WORLD);
            }
        }
    }
}
