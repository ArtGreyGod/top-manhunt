package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.s2c.play.SetCameraEntityS2CPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SpectatorManager {
    private static final long CYCLE_DEBOUNCE_TICKS = 5L;
    /**
     * Ticks to wait after moving a spectator before pointing their camera at the target. The client
     * ignores a camera packet for an entity it hasn't been sent yet, which happens right after a
     * teleport or respawn (especially across dimensions).
     */
    private static final long CAMERA_SETTLE_TICKS = 10L;

    private final Map<UUID, UUID> spectatingTargets = new HashMap<UUID, UUID>();
    private final Map<UUID, Long> lastCycleTick = new HashMap<UUID, Long>();
    private final Set<UUID> internalCameraUpdates = new HashSet<UUID>();
    /** Spectator -> tick at which their camera may be attached to the target. */
    private final Map<UUID, Long> cameraSettleUntil = new HashMap<UUID, Long>();
    private long ticks = 0L;

    public boolean isActiveMatchSpectator(ManhuntManager manager, ServerPlayerEntity player) {
        if (manager == null || player == null) {
            return false;
        }
        if (!manager.getStateMachine().getState().isActiveMatch()) {
            return false;
        }
        if (manager.getHandshakeManager().isPending(player.getUuid())) {
            return false;
        }
        ManhuntTeam team = manager.getTeams().getTeam(player.getUuid());
        if (team == ManhuntTeam.SPECTATOR) {
            return true;
        }
        return team == ManhuntTeam.RUNNER && manager.getRuntimeData().isEliminated(player.getUuid());
    }

    public boolean isLockedSpectator(ManhuntManager manager, ServerPlayerEntity player) {
        if (!isActiveMatchSpectator(manager, player)) {
            return false;
        }
        return manager.getRuntimeData().getSpectatorMode(player.getUuid(), manager.getSettings())
                == SettingEnums.SpectatorMode.LOCKED;
    }

    public List<ServerPlayerEntity> getLivingOnlineRunners(MinecraftServer server, ManhuntManager manager) {
        List<ServerPlayerEntity> living = new ArrayList<ServerPlayerEntity>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (manager.getHandshakeManager().isPending(player.getUuid())) {
                continue;
            }
            if (manager.getTeams().getTeam(player.getUuid()) == ManhuntTeam.RUNNER
                    && !manager.getRuntimeData().isEliminated(player.getUuid())
                    && player.isAlive()) {
                living.add(player);
            }
        }
        Collections.sort(living, new Comparator<ServerPlayerEntity>() {
            @Override
            public int compare(ServerPlayerEntity a, ServerPlayerEntity b) {
                return a.getGameProfile().getName().compareToIgnoreCase(b.getGameProfile().getName());
            }
        });
        return living;
    }

    public boolean hasLivingOnlineRunner(MinecraftServer server, ManhuntManager manager) {
        return !getLivingOnlineRunners(server, manager).isEmpty();
    }

    public void tick(MinecraftServer server, ManhuntManager manager) {
        ticks++;
        if (!manager.getStateMachine().getState().isActiveMatch()) {
            return;
        }
        List<ServerPlayerEntity> livingRunners = getLivingOnlineRunners(server, manager);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!isActiveMatchSpectator(manager, player)) {
                continue;
            }
            if (!player.isSpectator()) {
                player.setGameMode(GameMode.SPECTATOR);
            }
            if (manager.getRuntimeData().getSpectatorMode(player.getUuid(), manager.getSettings())
                    == SettingEnums.SpectatorMode.LOCKED) {
                enforceLockedCamera(player, livingRunners);
            } else {
                spectatingTargets.remove(player.getUuid());
                cameraSettleUntil.remove(player.getUuid());
            }
        }
    }

    public void enforceLockedCamera(ServerPlayerEntity spectator, List<ServerPlayerEntity> livingRunners) {
        UUID specId = spectator.getUuid();
        if (livingRunners.isEmpty()) {
            spectatingTargets.remove(specId);
            cameraSettleUntil.remove(specId);
            if (spectator.getCameraEntity() != spectator) {
                setCameraInternally(spectator, spectator);
            }
            return;
        }

        UUID currentTargetId = spectatingTargets.get(specId);
        ServerPlayerEntity target = findByUuid(livingRunners, currentTargetId);
        if (target == null) {
            target = livingRunners.get(0);
            spectatingTargets.put(specId, target.getUuid());
            attachSpectatorToTarget(spectator, target);
            return;
        }

        if (spectator.getServerWorld() != target.getServerWorld()) {
            attachSpectatorToTarget(spectator, target);
            return;
        }
        Long settle = cameraSettleUntil.get(specId);
        if (settle != null) {
            if (ticks < settle.longValue()) {
                return;
            }
            cameraSettleUntil.remove(specId);
            if (spectator.getCameraEntity() == target) {
                // Already set on the server; make sure the client has it too.
                resyncCameraPacket(spectator);
            } else {
                setCameraInternally(spectator, target);
            }
            return;
        }
        if (spectator.getCameraEntity() != target) {
            setCameraInternally(spectator, target);
        }
    }

    public void cycleTarget(MinecraftServer server, ManhuntManager manager, ServerPlayerEntity spectator, int delta) {
        if (!isLockedSpectator(manager, spectator)) {
            return;
        }
        long tick = manager.getServerTick();
        Long last = lastCycleTick.get(spectator.getUuid());
        if (last != null && (tick - last.longValue()) < CYCLE_DEBOUNCE_TICKS) {
            return;
        }
        lastCycleTick.put(spectator.getUuid(), Long.valueOf(tick));

        List<ServerPlayerEntity> livingRunners = getLivingOnlineRunners(server, manager);
        if (livingRunners.isEmpty()) {
            AnnouncementHelper.sendActionBar(spectator,
                    new TranslatableText("top-manhunt.spectate.no_living_runners").formatted(Formatting.GRAY));
            return;
        }

        UUID currentId = spectatingTargets.get(spectator.getUuid());
        int currentIndex = -1;
        for (int i = 0; i < livingRunners.size(); i++) {
            if (livingRunners.get(i).getUuid().equals(currentId)) {
                currentIndex = i;
                break;
            }
        }
        int nextIndex;
        if (currentIndex < 0) {
            nextIndex = 0;
        } else {
            nextIndex = (currentIndex + delta) % livingRunners.size();
            if (nextIndex < 0) {
                nextIndex += livingRunners.size();
            }
        }

        ServerPlayerEntity target = livingRunners.get(nextIndex);
        spectatingTargets.put(spectator.getUuid(), target.getUuid());
        attachSpectatorToTarget(spectator, target);
        AnnouncementHelper.sendActionBar(spectator,
                new TranslatableText("top-manhunt.spectate.following", target.getGameProfile().getName())
                        .formatted(Formatting.GREEN));
    }

    public void onModeChanged(MinecraftServer server, ManhuntManager manager, ServerPlayerEntity spectator,
                              SettingEnums.SpectatorMode newMode) {
        if (newMode == SettingEnums.SpectatorMode.FREE) {
            spectatingTargets.remove(spectator.getUuid());
            cameraSettleUntil.remove(spectator.getUuid());
            setCameraInternally(spectator, spectator);
        } else if (isLockedSpectator(manager, spectator)) {
            enforceLockedCamera(spectator, getLivingOnlineRunners(server, manager));
        }
    }

    public boolean shouldBlockCameraChange(ManhuntManager manager, ServerPlayerEntity spectator, Entity newCamera) {
        if (spectator == null || internalCameraUpdates.contains(spectator.getUuid())) {
            return false;
        }
        if (!isLockedSpectator(manager, spectator)) {
            return false;
        }
        if (newCamera == null || newCamera == spectator) {
            return true;
        }
        if (!(newCamera instanceof ServerPlayerEntity)) {
            return true;
        }
        ServerPlayerEntity target = (ServerPlayerEntity) newCamera;
        return manager.getTeams().getTeam(target.getUuid()) != ManhuntTeam.RUNNER
                || manager.getRuntimeData().isEliminated(target.getUuid())
                || !target.isAlive();
    }

    public void resyncCameraPacket(ServerPlayerEntity spectator) {
        if (spectator != null && spectator.networkHandler != null) {
            Entity cam = spectator.getCameraEntity();
            if (cam != null && cam != spectator) {
                spectator.networkHandler.sendPacket(new SetCameraEntityS2CPacket(cam));
            }
        }
    }

    public void detachAll(MinecraftServer server) {
        spectatingTargets.clear();
        lastCycleTick.clear();
        cameraSettleUntil.clear();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (player.getCameraEntity() != player) {
                setCameraInternally(player, player);
            }
        }
    }

    public void onPlayerDisconnect(UUID uuid) {
        if (uuid != null) {
            spectatingTargets.remove(uuid);
            lastCycleTick.remove(uuid);
            internalCameraUpdates.remove(uuid);
            cameraSettleUntil.remove(uuid);
        }
    }

    /**
     * Moves the spectator to the target, then attaches the camera a few ticks later (see
     * CAMERA_SETTLE_TICKS). teleport() first resets the camera to the spectator itself; that reset must
     * go through (it is an internal update, not the player escaping the lock). If it were blocked, the
     * server would think the camera is still on the target, never resend it, and the client would be left
     * rendering from an entity in the world it just unloaded: a smeared, frozen view.
     */
    private void attachSpectatorToTarget(ServerPlayerEntity spectator, ServerPlayerEntity target) {
        ServerWorld targetWorld = target.getServerWorld();
        UUID id = spectator.getUuid();
        internalCameraUpdates.add(id);
        try {
            if (spectator.getServerWorld() != targetWorld || spectator.squaredDistanceTo(target) > 1024.0) {
                spectator.teleport(targetWorld, target.getX(), target.getY(), target.getZ(), target.yaw, target.pitch);
            } else if (spectator.getCameraEntity() != spectator) {
                spectator.setCameraEntity(spectator);
            }
        } finally {
            internalCameraUpdates.remove(id);
        }
        cameraSettleUntil.put(id, Long.valueOf(ticks + CAMERA_SETTLE_TICKS));
    }

    private void setCameraInternally(ServerPlayerEntity spectator, Entity entity) {
        UUID id = spectator.getUuid();
        internalCameraUpdates.add(id);
        try {
            spectator.setCameraEntity(entity);
        } finally {
            internalCameraUpdates.remove(id);
        }
    }

    private static ServerPlayerEntity findByUuid(List<ServerPlayerEntity> list, UUID uuid) {
        if (uuid == null) {
            return null;
        }
        for (ServerPlayerEntity p : list) {
            if (p.getUuid().equals(uuid)) {
                return p;
            }
        }
        return null;
    }
}
