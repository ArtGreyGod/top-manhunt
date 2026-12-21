package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MobEntity.class)
public abstract class MobEntityMixin {
    /** Mobs ignore players between matches. */
    @Inject(method = "canTarget(Lnet/minecraft/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onCanTarget(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (target instanceof ServerPlayerEntity) {
            ServerPlayerEntity player = (ServerPlayerEntity) target;
            ManhuntManager manager = ManhuntManager.get(player.server);
            if (manager != null && manager.isLobbyProtected(player)) {
                cir.setReturnValue(Boolean.FALSE);
            }
        }
    }
}
