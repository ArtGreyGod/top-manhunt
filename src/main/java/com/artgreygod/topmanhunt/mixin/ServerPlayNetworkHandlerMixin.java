package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow
    public ServerPlayerEntity player;

    @Inject(method = "onDisconnected", at = @At("HEAD"))
    private void topmanhunt$onDisconnected(Text reason, CallbackInfo ci) {
        if (this.player != null) {
            ManhuntManager manager = ManhuntManager.get(this.player.server);
            if (manager != null) {
                manager.onPlayerDisconnect(this.player);
            }
        }
    }

    @Inject(method = "onPlayerMove", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onPlayerMove(PlayerMoveC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        ManhuntManager manager = ManhuntManager.get(this.player.server);
        if (manager == null || !manager.shouldFreezePlayer(this.player)) {
            return;
        }
        double[] locked = manager.getLockedPosition(this.player);
        if (locked == null) {
            return;
        }
        double targetX = packet.getX(this.player.getX());
        double targetY = packet.getY(this.player.getY());
        double targetZ = packet.getZ(this.player.getZ());
        double dx = targetX - locked[0];
        double dy = targetY - locked[1];
        double dz = targetZ - locked[2];
        if ((dx * dx + dy * dy + dz * dz) > 0.0025) {
            ci.cancel();
        }
    }
}
