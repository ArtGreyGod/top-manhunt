package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.player.HungerManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HungerManager.class)
public abstract class HungerManagerMixin {
    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onHungerUpdate(PlayerEntity player, CallbackInfo ci) {
        if (player instanceof ServerPlayerEntity) {
            ServerPlayerEntity sp = (ServerPlayerEntity) player;
            ManhuntManager manager = ManhuntManager.get(sp.server);
            if (manager != null && (manager.getStateMachine().getState() == MatchState.PAUSED || manager.isLobbyProtected(sp))) {
                ci.cancel();
            }
        }
    }
}
