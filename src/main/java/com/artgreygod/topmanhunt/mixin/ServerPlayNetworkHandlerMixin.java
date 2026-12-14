package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.ManhuntManager;
import net.minecraft.entity.Entity;
import net.minecraft.SharedConstants;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInputC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractItemC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.SpectatorTeleportC2SPacket;
import net.minecraft.network.packet.c2s.play.VehicleMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.VehicleMoveS2CPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.apache.commons.lang3.StringUtils;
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
        // Vanilla re-queues this packet onto the server thread; only act there so we never touch
        // player state from the network thread.
        if (!this.player.server.isOnThread()) {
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
            // The client already moved itself locally (client-side prediction), so just ignoring the
            // packet would let frozen players keep walking on their own screen. Snap them back to the
            // locked spot, keeping the rotation they sent so they can still look around.
            float yaw = packet.getYaw(this.player.yaw);
            float pitch = packet.getPitch(this.player.pitch);
            ((ServerPlayNetworkHandler) (Object) this).requestTeleport(locked[0], locked[1], locked[2], yaw, pitch);
            ci.cancel();
        }
    }

    @Inject(method = "onVehicleMove", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onVehicleMove(VehicleMoveC2SPacket packet, CallbackInfo ci) {
        if (this.player == null || !this.player.server.isOnThread()) {
            return;
        }
        ManhuntManager manager = ManhuntManager.get(this.player.server);
        if (manager == null || !manager.shouldFreezePlayer(this.player)) {
            return;
        }
        Entity vehicle = this.player.getRootVehicle();
        if (vehicle == this.player) {
            return;
        }
        double dx = packet.getX() - vehicle.getX();
        double dy = packet.getY() - vehicle.getY();
        double dz = packet.getZ() - vehicle.getZ();
        if ((dx * dx + dy * dy + dz * dz) > 0.0025) {
            // Boats and horses are steered client-side; reject the move and snap the rider's
            // view of the vehicle back to where the server is holding it.
            ((ServerPlayNetworkHandler) (Object) this).sendPacket(new VehicleMoveS2CPacket(vehicle));
            ci.cancel();
        }
    }

    @Inject(method = "onSpectatorTeleport", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$onSpectatorTeleport(SpectatorTeleportC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        ManhuntManager manager = ManhuntManager.get(this.player.server);
        if (manager != null && manager.getSpectatorManager().isLockedSpectator(manager, this.player)) {
            ci.cancel();
        }
    }

    @Inject(method = "onHandSwing", at = @At("HEAD"))
    private void topmanhunt$onHandSwing(HandSwingC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        ManhuntManager manager = ManhuntManager.get(this.player.server);
        if (manager != null && manager.getSpectatorManager().isLockedSpectator(manager, this.player)) {
            manager.getSpectatorManager().cycleTarget(this.player.server, manager, this.player, -1);
        }
    }

    @Inject(method = "onPlayerInteractItem", at = @At("HEAD"))
    private void topmanhunt$onPlayerInteractItem(PlayerInteractItemC2SPacket packet, CallbackInfo ci) {
        if (this.player == null) {
            return;
        }
        ManhuntManager manager = ManhuntManager.get(this.player.server);
        if (manager != null && manager.getSpectatorManager().isLockedSpectator(manager, this.player)) {
            manager.getSpectatorManager().cycleTarget(this.player.server, manager, this.player, 1);
        }
    }

    @Inject(method = "onPlayerInput", at = @At("TAIL"))
    private void topmanhunt$onPlayerInput(PlayerInputC2SPacket packet, CallbackInfo ci) {
        if (this.player == null || !packet.isSneaking()) {
            return;
        }
        ManhuntManager manager = ManhuntManager.get(this.player.server);
        if (manager != null && manager.getSpectatorManager().isLockedSpectator(manager, this.player)) {
            manager.getSpectatorManager().resyncCameraPacket(this.player);
        }
    }

    @Inject(
            method = "onGameMessage",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/network/ServerPlayerEntity;updateLastActionTime()V",
                    shift = At.Shift.AFTER
            ),
            cancellable = true
    )
    private void topmanhunt$onGameMessage(ChatMessageC2SPacket packet, CallbackInfo ci) {
        if (this.player == null || packet == null) {
            return;
        }
        String normalized = StringUtils.normalizeSpace(packet.getChatMessage());
        for (int i = 0; i < normalized.length(); i++) {
            if (!SharedConstants.isValidChar(normalized.charAt(i))) {
                return;
            }
        }
        ManhuntManager manager = ManhuntManager.get(this.player.server);
        if (manager != null && manager.handleIncomingGameMessage(this.player, normalized)) {
            ci.cancel();
        }
    }
}
