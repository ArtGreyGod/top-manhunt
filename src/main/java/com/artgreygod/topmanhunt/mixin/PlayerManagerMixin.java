package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.network.ClientConnection;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerManager.class)
public abstract class PlayerManagerMixin {
    @Inject(method = "onPlayerConnect", at = @At("TAIL"))
    private void topmanhunt$onPlayerConnect(ClientConnection connection, ServerPlayerEntity player, CallbackInfo ci) {
        ManhuntManager manager = ManhuntManager.get(player.server);
        if (manager != null) {
            manager.onPlayerConnect(player);
        }
    }

    @Inject(method = "respawnPlayer", at = @At("RETURN"))
    private void topmanhunt$onRespawnPlayer(ServerPlayerEntity player, boolean alive, CallbackInfoReturnable<ServerPlayerEntity> cir) {
        ServerPlayerEntity respawned = cir.getReturnValue();
        if (respawned != null) {
            ManhuntManager manager = ManhuntManager.get(respawned.server);
            if (manager != null) {
                manager.onPlayerRespawn(player, respawned, alive);
            }
        }
    }
}
