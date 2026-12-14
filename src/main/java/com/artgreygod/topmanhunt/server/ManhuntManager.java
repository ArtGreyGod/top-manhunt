package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.PresetManager;
import com.artgreygod.topmanhunt.config.ServerConfig;
import com.artgreygod.topmanhunt.core.HostPermission;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.MatchStateMachine;
import com.artgreygod.topmanhunt.core.PermissionManager;
import com.artgreygod.topmanhunt.core.TeamManager;
import com.mojang.authlib.GameProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class ManhuntManager {
    private static final Map<MinecraftServer, ManhuntManager> INSTANCES = new IdentityHashMap<MinecraftServer, ManhuntManager>();
    private static final long RESET_CONFIRM_TIMEOUT_TICKS = 30L * 20L;

    public static final class ResolvedPlayer {
        private final UUID uuid;
        private final String name;
        private final int vanillaOpLevel;
        private final boolean online;

        public ResolvedPlayer(UUID uuid, String name, int vanillaOpLevel, boolean online) {
            this.uuid = uuid;
            this.name = name;
            this.vanillaOpLevel = vanillaOpLevel;
            this.online = online;
        }

        public UUID getUuid() {
            return uuid;
        }

        public String getName() {
            return name;
        }

        public int getVanillaOpLevel() {
            return vanillaOpLevel;
        }

        public boolean isOnline() {
            return online;
        }
    }

    private final MinecraftServer server;
    private final ServerConfig serverConfig;
    private final PresetManager presetManager;
    private final ManhuntWorldData worldData;
    private final HandshakeManager handshakeManager = new HandshakeManager();
    private final Map<UUID, Long> pendingResetConfirmations = new HashMap<UUID, Long>();
    private final Random random = new Random();
    private long serverTick = 0L;

    private ManhuntManager(MinecraftServer server, ServerConfig serverConfig, PresetManager presetManager, ManhuntWorldData worldData) {
        this.server = server;
        this.serverConfig = serverConfig;
        this.presetManager = presetManager;
        this.worldData = worldData;
    }

    public static void onServerStarted(MinecraftServer server) {
        Path configDir = FabricLoader.getInstance().getConfigDir();
        ServerConfig serverConfig;
        try {
            serverConfig = ServerConfig.loadOrCreate(configDir);
        } catch (IOException ex) {
            TopManhuntMod.LOGGER.error("Failed to load config/top-manhunt/server.json; falling back to defaults", ex);
            serverConfig = new ServerConfig();
        }
        PresetManager presetManager = new PresetManager(configDir);
        ManhuntWorldData worldData = ManhuntWorldData.getOrCreate(server);
        ManhuntManager manager = new ManhuntManager(server, serverConfig, presetManager, worldData);
        INSTANCES.put(server, manager);
        ScoreboardTeamSync.ensureTeamsAndRules(server, worldData.getSettings());
        ScoreboardTeamSync.syncAllOnlinePlayers(server, worldData.getTeams(), worldData.getSettings());
    }

    public static void onServerStopped(MinecraftServer server) {
        INSTANCES.remove(server);
    }

    public static ManhuntManager get(MinecraftServer server) {
        return server == null ? null : INSTANCES.get(server);
    }

    public MinecraftServer getServer() {
        return server;
    }

    public ServerConfig getServerConfig() {
        return serverConfig;
    }

    public PresetManager getPresetManager() {
        return presetManager;
    }

    public ManhuntWorldData getWorldData() {
        return worldData;
    }

    public ManhuntSettings getSettings() {
        return worldData.getSettings();
    }

    public PermissionManager getPermissions() {
        return worldData.getPermissions();
    }

    public TeamManager getTeams() {
        return worldData.getTeams();
    }

    public MatchStateMachine getStateMachine() {
        return worldData.getStateMachine();
    }

    public HandshakeManager getHandshakeManager() {
        return handshakeManager;
    }

    public long getServerTick() {
        return serverTick;
    }

    public void saveWorldData() {
        worldData.markDirty();
    }

    public void tick() {
        serverTick++;
        handshakeManager.tick(server, serverTick);
        MatchStateMachine.TickEvent event = getStateMachine().tick(getSettings().startHeadStartSeconds);
        if (event != MatchStateMachine.TickEvent.NONE || getStateMachine().getState().isActiveMatch() && (serverTick % 20L == 0L)) {
            saveWorldData();
        }
    }

    public void onPlayerConnect(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        String name = player.getGameProfile().getName();
        getTeams().recordKnownPlayer(uuid, name);
        getPermissions().recordKnownPlayer(uuid, name);
        handshakeManager.onPlayerJoin(server, player, serverTick, serverConfig.handshakeTimeoutSeconds);
        ScoreboardTeamSync.syncPlayer(server, getSettings(), player.getEntityName(), getTeams().getTeam(uuid));
        saveWorldData();
    }

    public void onPlayerDisconnect(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        pendingResetConfirmations.remove(uuid);
        handshakeManager.onPlayerDisconnect(uuid);
    }

    public boolean shouldFreezePlayer(ServerPlayerEntity player) {
        return player != null && handshakeManager.isPending(player.getUuid());
    }

    public double[] getLockedPosition(ServerPlayerEntity player) {
        if (player == null) {
            return null;
        }
        HandshakeManager.PendingHandshake entry = handshakeManager.getPending(player.getUuid());
        if (entry != null) {
            return new double[]{entry.getX(), entry.getY(), entry.getZ()};
        }
        return null;
    }

    public PermissionManager.ActorContext buildActorContext(ServerCommandSource source) {
        if (source != null && source.getEntity() instanceof ServerPlayerEntity) {
            ServerPlayerEntity player = (ServerPlayerEntity) source.getEntity();
            GameProfile profile = player.getGameProfile();
            int opLevel = server.getPermissionLevel(profile);
            boolean isIntegratedHost = !server.isDedicated() && server.isHost(profile);
            return new PermissionManager.ActorContext(
                    player.getUuid(),
                    profile.getName(),
                    opLevel,
                    false,
                    isIntegratedHost,
                    server.isDedicated(),
                    serverConfig.mainHost
            );
        }
        return PermissionManager.ActorContext.console(serverConfig.mainHost);
    }

    public boolean hasPermission(ServerCommandSource source, HostPermission perm) {
        return getPermissions().hasPermission(buildActorContext(source), perm);
    }

    public boolean isMainHost(ServerCommandSource source) {
        return getPermissions().isMainHost(buildActorContext(source));
    }

    public boolean canEditSetting(ServerCommandSource source, String settingKey) {
        return getPermissions().canEditSetting(buildActorContext(source), settingKey);
    }

    public void syncScoreboardRulesAndTeams() {
        ScoreboardTeamSync.syncAllOnlinePlayers(server, getTeams(), getSettings());
    }

    public void syncPlayerScoreboardTeam(UUID uuid, String name) {
        if (name != null && !name.trim().isEmpty()) {
            ScoreboardTeamSync.syncPlayer(server, getSettings(), name, getTeams().getTeam(uuid));
        }
    }

    public ResolvedPlayer resolvePlayer(String name) {
        if (name == null || name.trim().isEmpty()) {
            return null;
        }
        String trimmed = name.trim();
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(trimmed);
        if (online != null) {
            GameProfile profile = online.getGameProfile();
            return new ResolvedPlayer(profile.getId(), profile.getName(), server.getPermissionLevel(profile), true);
        }
        for (Map.Entry<UUID, String> entry : getTeams().getKnownNames().entrySet()) {
            if (entry.getValue().equalsIgnoreCase(trimmed)) {
                GameProfile gp = new GameProfile(entry.getKey(), entry.getValue());
                return new ResolvedPlayer(entry.getKey(), entry.getValue(), server.getPermissionLevel(gp), false);
            }
        }
        for (Map.Entry<UUID, String> entry : getPermissions().getKnownNames().entrySet()) {
            if (entry.getValue().equalsIgnoreCase(trimmed)) {
                GameProfile gp = new GameProfile(entry.getKey(), entry.getValue());
                return new ResolvedPlayer(entry.getKey(), entry.getValue(), server.getPermissionLevel(gp), false);
            }
        }
        GameProfile cached = server.getUserCache().findByName(trimmed);
        if (cached != null && cached.getId() != null) {
            return new ResolvedPlayer(cached.getId(), cached.getName(), server.getPermissionLevel(cached), false);
        }
        return null;
    }

    public String getDisplayNameForUuid(UUID uuid) {
        if (uuid == null) {
            return "unknown";
        }
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(uuid);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        String known = getTeams().getKnownName(uuid);
        if (known != null) {
            return known;
        }
        known = getPermissions().getKnownName(uuid);
        if (known != null) {
            return known;
        }
        return uuid.toString();
    }

    public List<UUID> getOnlinePlayerUuids() {
        List<UUID> uuids = new ArrayList<UUID>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            uuids.add(player.getUuid());
        }
        return uuids;
    }

    public Map<UUID, String> getOnlinePlayerNames() {
        Map<UUID, String> names = new LinkedHashMap<UUID, String>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            names.put(player.getUuid(), player.getGameProfile().getName());
        }
        return names;
    }

    public TeamManager.OperationResult randomizeTeams(int runnerCount) {
        TeamManager.OperationResult result = getTeams().randomize(
                getOnlinePlayerUuids(),
                getOnlinePlayerNames(),
                runnerCount,
                random,
                getStateMachine().getState()
        );
        if (result.isOk()) {
            syncScoreboardRulesAndTeams();
            saveWorldData();
        }
        return result;
    }

    public boolean startMatch() {
        if (getStateMachine().getState() != MatchState.LOBBY || !getTeams().hasMinimumTeams()) {
            return false;
        }
        getTeams().clearRequests();
        boolean started = getStateMachine().start(getSettings().startCountdownSeconds, getSettings().startHeadStartSeconds);
        if (started) {
            syncScoreboardRulesAndTeams();
            saveWorldData();
        }
        return started;
    }

    public boolean pauseMatch(String reason) {
        boolean paused = getStateMachine().pause(reason);
        if (paused) {
            saveWorldData();
        }
        return paused;
    }

    public boolean resumeMatch() {
        boolean resumed = getStateMachine().startResume(getSettings().pauseResumeCountdownSeconds);
        if (resumed) {
            saveWorldData();
        }
        return resumed;
    }

    public boolean endMatch() {
        boolean ended = getStateMachine().end();
        if (ended) {
            saveWorldData();
        }
        return ended;
    }

    public void resetMatch() {
        getStateMachine().reset();
        pendingResetConfirmations.clear();
        syncScoreboardRulesAndTeams();
        saveWorldData();
    }

    public boolean isResetConfirmationRequired(UUID actorUuid) {
        if (!getStateMachine().getState().isActiveMatch()) {
            return false;
        }
        if (actorUuid == null) {
            return false;
        }
        Long expires = pendingResetConfirmations.get(actorUuid);
        if (expires != null && serverTick <= expires.longValue()) {
            return false;
        }
        pendingResetConfirmations.put(actorUuid, Long.valueOf(serverTick + RESET_CONFIRM_TIMEOUT_TICKS));
        return true;
    }

    public void clearResetConfirmation(UUID actorUuid) {
        if (actorUuid != null) {
            pendingResetConfirmations.remove(actorUuid);
        }
    }

    public boolean isTargetMainHost(ResolvedPlayer target) {
        if (target == null) {
            return false;
        }
        PermissionManager.ActorContext ctx = new PermissionManager.ActorContext(
                target.getUuid(),
                target.getName(),
                target.getVanillaOpLevel(),
                false,
                !server.isDedicated() && server.isHost(new GameProfile(target.getUuid(), target.getName())),
                server.isDedicated(),
                serverConfig.mainHost
        );
        return getPermissions().isMainHost(ctx);
    }
}
