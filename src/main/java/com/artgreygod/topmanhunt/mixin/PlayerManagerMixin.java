package com.artgreygod.topmanhunt.mixin;

import com.artgreygod.topmanhunt.server.ManhuntManager;
import com.artgreygod.topmanhunt.server.WorldBorderManager;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.packet.s2c.play.WorldBorderS2CPacket;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;
import net.minecraft.world.border.WorldBorder;
import net.minecraft.world.border.WorldBorderListener;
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

    @Inject(method = "setMainWorld", at = @At("HEAD"), cancellable = true)
    private void topmanhunt$setMainWorldBorderListener(ServerWorld world, CallbackInfo ci) {
        final PlayerManager self = (PlayerManager) (Object) this;
        world.getWorldBorder().addListener(new WorldBorderListener() {
            @Override
            public void onSizeChange(WorldBorder border, double size) {
                self.sendToDimension(new WorldBorderS2CPacket(border, WorldBorderS2CPacket.Type.SET_SIZE), world.getRegistryKey());
            }

            @Override
            public void onInterpolateSize(WorldBorder border, double fromSize, double toSize, long time) {
                self.sendToDimension(new WorldBorderS2CPacket(border, WorldBorderS2CPacket.Type.LERP_SIZE), world.getRegistryKey());
            }

            @Override
            public void onCenterChanged(WorldBorder border, double centerX, double centerZ) {
                self.sendToDimension(new WorldBorderS2CPacket(border, WorldBorderS2CPacket.Type.SET_CENTER), world.getRegistryKey());
            }

            @Override
            public void onWarningTimeChanged(WorldBorder border, int warningTime) {
                self.sendToDimension(new WorldBorderS2CPacket(border, WorldBorderS2CPacket.Type.SET_WARNING_TIME), world.getRegistryKey());
            }

            @Override
            public void onWarningBlocksChanged(WorldBorder border, int warningBlockDistance) {
                self.sendToDimension(new WorldBorderS2CPacket(border, WorldBorderS2CPacket.Type.SET_WARNING_BLOCKS), world.getRegistryKey());
            }

            @Override
            public void onDamagePerBlockChanged(WorldBorder border, double damagePerBlock) {
            }

            @Override
            public void onSafeZoneChanged(WorldBorder border, double safeZoneRadius) {
            }
        });
        ci.cancel();
    }

    @Inject(method = "sendWorldInfo", at = @At("TAIL"))
    private void topmanhunt$onSendWorldInfo(ServerPlayerEntity player, ServerWorld world, CallbackInfo ci) {
        if (world != null && world.getRegistryKey() != World.OVERWORLD) {
            WorldBorderManager.syncBorderToPlayer(player, world);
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
