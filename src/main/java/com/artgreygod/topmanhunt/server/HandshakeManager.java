package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class HandshakeManager {
    public static final class PendingHandshake {
        private final UUID uuid;
        private final GameMode previousGameMode;
        private final double x;
        private final double y;
        private final double z;
        private final float yaw;
        private final float pitch;
        private final RegistryKey<World> dimension;
        private final long deadlineTick;
        private long lastTeleportTick;

        private PendingHandshake(UUID uuid, GameMode previousGameMode, double x, double y, double z,
                                 float yaw, float pitch, RegistryKey<World> dimension, long deadlineTick) {
            this.uuid = uuid;
            this.previousGameMode = previousGameMode;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
            this.dimension = dimension;
            this.deadlineTick = deadlineTick;
            this.lastTeleportTick = -100L;
        }

        public double getX() {
            return x;
        }

        public double getY() {
            return y;
        }

        public double getZ() {
            return z;
        }

        public RegistryKey<World> getDimension() {
            return dimension;
        }
    }

    private final Map<UUID, PendingHandshake> pending = new HashMap<UUID, PendingHandshake>();
    private final Set<UUID> verified = new HashSet<UUID>();

    public void onPlayerJoin(MinecraftServer server, ServerPlayerEntity player, long serverTick, int timeoutSeconds) {
        UUID uuid = player.getUuid();
        verified.remove(uuid);
        pending.remove(uuid);

        if (!server.isDedicated() && server.isHost(player.getGameProfile())) {
            verified.add(uuid);
            return;
        }

        GameMode prevMode = player.interactionManager.getGameMode();
        if (prevMode == null || prevMode == GameMode.NOT_SET) {
            prevMode = server.getDefaultGameMode();
        }

        long timeoutTicks = Math.max(2, timeoutSeconds) * 20L;
        PendingHandshake entry = new PendingHandshake(
                uuid,
                prevMode,
                player.getX(),
                player.getY(),
                player.getZ(),
                player.yaw,
                player.pitch,
                player.getServerWorld().getRegistryKey(),
                serverTick + timeoutTicks
        );
        pending.put(uuid, entry);
        player.setGameMode(GameMode.SPECTATOR);
        ManhuntPackets.sendHello(player, TopManhuntMod.getModVersion(), TopManhuntMod.PROTOCOL_VERSION);
    }

    public void onClientAck(ServerPlayerEntity player, String clientVersion, int clientProtocol) {
        UUID uuid = player.getUuid();
        PendingHandshake entry = pending.remove(uuid);
        if (entry == null && verified.contains(uuid)) {
            return;
        }

        String serverVersion = TopManhuntMod.getModVersion();
        if (!serverVersion.equals(clientVersion) || TopManhuntMod.PROTOCOL_VERSION != clientProtocol) {
            String safeClientVersion = (clientVersion == null || clientVersion.trim().isEmpty()) ? "unknown" : clientVersion.trim();
            player.networkHandler.disconnect(new LiteralText(
                    "Version mismatch: server has TOP Manhunt " + serverVersion + ", you have " + safeClientVersion + "."
            ));
            return;
        }

        verified.add(uuid);
        if (entry != null) {
            ManhuntManager manager = ManhuntManager.get(player.server);
            if (manager == null || (!manager.getStateMachine().getState().isActiveMatch()
                    && manager.getStateMachine().getState() != com.artgreygod.topmanhunt.core.MatchState.ENDED)) {
                player.setGameMode(entry.previousGameMode);
            } else {
                manager.onHandshakeVerified(player);
            }
        }
    }

    public void tick(MinecraftServer server, long serverTick) {
        if (pending.isEmpty()) {
            return;
        }
        List<UUID> uuids = new ArrayList<UUID>(pending.keySet());
        for (UUID uuid : uuids) {
            PendingHandshake entry = pending.get(uuid);
            if (entry == null) {
                continue;
            }
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            if (player == null) {
                pending.remove(uuid);
                continue;
            }
            if (serverTick >= entry.deadlineTick) {
                pending.remove(uuid);
                player.networkHandler.disconnect(new LiteralText(
                        "This server requires TOP Manhunt " + TopManhuntMod.getModVersion()
                                + " (Fabric 1.16.1). Install it and rejoin."
                ));
                continue;
            }
            if (!player.isSpectator()) {
                player.setGameMode(GameMode.SPECTATOR);
            }
            double dx = player.getX() - entry.x;
            double dy = player.getY() - entry.y;
            double dz = player.getZ() - entry.z;
            if ((dx * dx + dy * dy + dz * dz) > 0.0025 && (serverTick - entry.lastTeleportTick) >= 5L) {
                entry.lastTeleportTick = serverTick;
                player.networkHandler.requestTeleport(entry.x, entry.y, entry.z, player.yaw, player.pitch);
            }
        }
    }

    public boolean isPending(UUID uuid) {
        return uuid != null && pending.containsKey(uuid);
    }

    public PendingHandshake getPending(UUID uuid) {
        return uuid == null ? null : pending.get(uuid);
    }

    public boolean isVerified(UUID uuid) {
        return uuid != null && verified.contains(uuid);
    }

    public void onPlayerDisconnect(UUID uuid) {
        if (uuid != null) {
            pending.remove(uuid);
            verified.remove(uuid);
        }
    }
}
