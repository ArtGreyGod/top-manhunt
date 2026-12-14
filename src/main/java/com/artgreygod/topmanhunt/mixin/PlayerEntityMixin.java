package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.CompassManager;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    @Inject(method = "dropInventory", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onDropInventory(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayerEntity) {
            ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
            ManhuntManager manager = ManhuntManager.get(player.server);
            if (manager == null) {
                return;
            }
            if (manager.shouldKeepInventory(player)) {
                ci.cancel();
            } else {
                manager.getCompassManager().stripBoundTrackersBeforeDeathDrop(player, manager);
            }
        }
    }

    @Inject(method = "getCurrentExperience(Lnet/minecraft/entity/player/PlayerEntity;)I", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onGetCurrentExperience(PlayerEntity playerArg, CallbackInfoReturnable<Integer> cir) {
        if ((Object) this instanceof ServerPlayerEntity) {
            ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
            ManhuntManager manager = ManhuntManager.get(player.server);
            if (manager != null && manager.shouldKeepInventory(player)) {
                cir.setReturnValue(Integer.valueOf(0));
            }
        }
    }

    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onDropSelectedItem(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof ServerPlayerEntity) {
            ServerPlayerEntity player = (ServerPlayerEntity) (Object) this;
            ManhuntManager manager = ManhuntManager.get(player.server);
            if (manager != null && manager.getCompassManager().isBoundProtectionActive(manager, player)) {
                ItemStack held = player.inventory.getMainHandStack();
                if (CompassManager.isTrackerCompass(held)) {
                    manager.getCompassManager().resyncInventoryAfterBlockedClick(player.currentScreenHandler, player);
                    cir.setReturnValue(Boolean.FALSE);
                }
            }
        }
    }
}
