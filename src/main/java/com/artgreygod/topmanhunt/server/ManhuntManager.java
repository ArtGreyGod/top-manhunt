package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.PresetManager;
import com.artgreygod.topmanhunt.config.ServerConfig;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.BorderMath;
import com.artgreygod.topmanhunt.core.ChatPolicy;
import com.artgreygod.topmanhunt.core.CompassTrackerData;
import com.artgreygod.topmanhunt.core.DeathRecord;
import com.artgreygod.topmanhunt.core.DisconnectPenaltyTracker;
import com.artgreygod.topmanhunt.core.HostPermission;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchRuntimeData;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.MatchStateMachine;
import com.artgreygod.topmanhunt.core.PermissionManager;
import com.artgreygod.topmanhunt.core.TeamManager;
import com.artgreygod.topmanhunt.core.WinOutcome;
import com.artgreygod.topmanhunt.core.WinReason;
import com.artgreygod.topmanhunt.mixin.HungerManagerAccessor;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import com.mojang.authlib.GameProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.util.math.Vec3d;
import net.minecraft.network.packet.s2c.play.VehicleMoveS2CPacket;
import net.minecraft.entity.boss.dragon.EnderDragonEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.registry.RegistryKey;
import net.minecraft.world.GameMode;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

public class ManhuntManager {
    private static final Map<MinecraftServer, ManhuntManager> INSTANCES = new IdentityHashMap<MinecraftServer, ManhuntManager>();
    private static final long RESET_CONFIRM_TIMEOUT_TICKS = 30L * 20L;

    public static final class StartMatchResult {
        private final boolean ok;
        private final Text errorMessage;

        private StartMatchResult(boolean ok, Text errorMessage) {
            this.ok = ok;
            this.errorMessage = errorMessage;
        }

        public static StartMatchResult ok() {
            return new StartMatchResult(true, null);
        }

        public static StartMatchResult fail(Text errorMessage) {
            return new StartMatchResult(false, errorMessage);
        }

        public boolean isOk() {
            return ok;
        }

        public Text getErrorMessage() {
            return errorMessage;
        }
    }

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

    private static final class LockedPos {
        final RegistryKey<World> dimension;
        double x;
        double y;
        double z;
        long lastTeleportTick;

        LockedPos(RegistryKey<World> dimension, double x, double y, double z) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.lastTeleportTick = -100L;
        }
    }

    private static final class DeathLocation {
        final RegistryKey<World> dimension;
        final double x;
        final double y;
        final double z;
        final float yaw;
        final float pitch;

        DeathLocation(RegistryKey<World> dimension, double x, double y, double z, float yaw, float pitch) {
            this.dimension = dimension;
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }
    }

    private final MinecraftServer server;
    private final ServerConfig serverConfig;
    private final PresetManager presetManager;
    private final ManhuntWorldData worldData;
    private final HandshakeManager handshakeManager = new HandshakeManager();
    private final SpectatorManager spectatorManager = new SpectatorManager();
    private final CompassManager compassManager = new CompassManager();
    private final WorldBorderManager worldBorderManager = new WorldBorderManager();
    private final Map<UUID, Long> pendingResetConfirmations = new HashMap<UUID, Long>();
    private final Map<UUID, LockedPos> freezePositions = new HashMap<UUID, LockedPos>();
    /** Locked positions of vehicles (keyed by vehicle UUID) ridden by frozen players. */
    private final Map<UUID, double[]> frozenVehiclePositions = new HashMap<UUID, double[]>();
    private final Map<UUID, DeathLocation> lastDeathLocations = new HashMap<UUID, DeathLocation>();
    private final Random random = new Random();
    private BlockPos matchSpawnPos;
    private BlockPos preMatchOverworldSpawn;
    private String lastResumeActor = "";
    private long serverTick = 0L;
    /** Seed for the world that replaces this one when the server stops; null when no regeneration is pending. */
    private Long regenSeed = null;
    /** Server tick at which players are disconnected and the server stops for regeneration; -1 when idle. */
    private long regenStopAtTick = -1L;
    private boolean regenOnStop = false;
    private static final long REGEN_WARNING_TICKS = 5L * 20L;

    private ManhuntManager(MinecraftServer server, ServerConfig serverConfig, PresetManager presetManager, ManhuntWorldData worldData) {
        this.server = server;
        this.serverConfig = serverConfig;
        this.presetManager = presetManager;
        this.worldData = worldData;
        this.matchSpawnPos = server.getOverworld().getSpawnPos();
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
        try {
            presetManager.ensureDefaultPresets();
        } catch (IOException ex) {
            TopManhuntMod.LOGGER.warn("Failed to seed starter presets in config/top-manhunt/presets", ex);
        }
        ManhuntWorldData worldData = ManhuntWorldData.getOrCreate(server);
        ManhuntManager manager = new ManhuntManager(server, serverConfig, presetManager, worldData);
        INSTANCES.put(server, manager);
        ScoreboardTeamSync.ensureTeamsAndRules(server, worldData.getSettings());
        ScoreboardTeamSync.syncAllOnlinePlayers(server, worldData.getTeams(), worldData.getSettings());
        if (worldData.getRuntimeData().hasMatchSpawn()) {
            MatchRuntimeData rt = worldData.getRuntimeData();
            manager.matchSpawnPos = new BlockPos(rt.getMatchSpawnX(), rt.getMatchSpawnY(), rt.getMatchSpawnZ());
        }
        if (manager.getStateMachine().getState().isActiveMatch() && worldData.getRuntimeData().hasActiveCenter()) {
            MatchRuntimeData rt = worldData.getRuntimeData();
            manager.worldBorderManager.applyBordersForMatch(server, rt.getActiveCenterX(), rt.getActiveCenterZ(), worldData.getSettings());
        }
        if (manager.getStateMachine().getState() == MatchState.PAUSED) {
            manager.freezeDaylightCycle();
        }
    }

    public static void onServerStopped(MinecraftServer server) {
        ManhuntManager manager = INSTANCES.remove(server);
        if (manager != null && manager.regenOnStop && manager.regenSeed != null) {
            long seed = manager.regenSeed.longValue();
            Path worldDir = server.getSavePath(WorldSavePath.ROOT);
            TopManhuntMod.LOGGER.info("Generating a new world in {} with seed {}", worldDir, Long.valueOf(seed));
            WorldRegenerator.Result result = WorldRegenerator.regenerate(worldDir, seed);
            TopManhuntMod.LOGGER.info("Deleted from the old world: {}", result.deleted);
            for (String error : result.errors) {
                TopManhuntMod.LOGGER.error("New world: {}", error);
            }
            if (result.seedWritten) {
                TopManhuntMod.LOGGER.info("New world ready. Start the server again to play on seed {}.", Long.valueOf(seed));
            }
        }
    }

    public boolean isWorldRegenerationPending() {
        return regenSeed != null;
    }

    /**
     * Schedules a fresh world: after a short warning everyone is disconnected and the server stops; while it
     * shuts down the old world is deleted and level.dat gets the new seed. The next start generates it.
     * Returns an error lang key, or null on success.
     */
    public String requestWorldRegeneration(Long seed, String actorName) {
        if (regenSeed != null) {
            return "top-manhunt.regen.error.pending";
        }
        if (getStateMachine().getState().isActiveMatch()) {
            return "top-manhunt.regen.error.active_match";
        }
        if (getStateMachine().getState() != MatchState.LOBBY) {
            resetMatch();
        }
        regenSeed = Long.valueOf(seed != null ? seed.longValue() : new Random().nextLong());
        regenStopAtTick = serverTick + REGEN_WARNING_TICKS;
        String by = (actorName == null || actorName.trim().isEmpty()) ? "Host" : actorName;
        AnnouncementHelper.broadcastTitle(server,
                new TranslatableText("top-manhunt.regen.title").formatted(Formatting.GOLD, Formatting.BOLD),
                new TranslatableText("top-manhunt.regen.subtitle", Long.valueOf(REGEN_WARNING_TICKS / 20L)).formatted(Formatting.GRAY),
                5, (int) REGEN_WARNING_TICKS, 10);
        AnnouncementHelper.broadcastChat(server,
                new TranslatableText("top-manhunt.regen.chat", by, Long.valueOf(REGEN_WARNING_TICKS / 20L)).formatted(Formatting.GOLD));
        AnnouncementHelper.broadcastSound(server, SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.7f);
        TopManhuntMod.LOGGER.info("{} requested a new world (seed {})", by, regenSeed);
        saveWorldData();
        return null;
    }

    private void tickWorldRegeneration() {
        if (regenStopAtTick < 0L || serverTick < regenStopAtTick) {
            return;
        }
        regenStopAtTick = -1L;
        regenOnStop = true;
        saveWorldData();
        Text kick = new TranslatableText("top-manhunt.regen.kick");
        for (ServerPlayerEntity player : new ArrayList<ServerPlayerEntity>(server.getPlayerManager().getPlayerList())) {
            player.networkHandler.disconnect(kick);
        }
        server.stop(false);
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

    public MatchRuntimeData getRuntimeData() {
        return worldData.getRuntimeData();
    }

    public CompassTrackerData getCompassData() {
        return worldData.getCompassData();
    }

    public DisconnectPenaltyTracker getDisconnectTracker() {
        return worldData.getDisconnectTracker();
    }

    public HandshakeManager getHandshakeManager() {
        return handshakeManager;
    }

    public SpectatorManager getSpectatorManager() {
        return spectatorManager;
    }

    public CompassManager getCompassManager() {
        return compassManager;
    }

    public WorldBorderManager getWorldBorderManager() {
        return worldBorderManager;
    }

    public long getServerTick() {
        return serverTick;
    }

    public void saveWorldData() {
        worldData.markDirty();
    }

    public void tick() {
        serverTick++;
        tickWorldRegeneration();
        handshakeManager.tick(server, serverTick);

        MatchStateMachine sm = getStateMachine();
        MatchState prevState = sm.getState();
        MatchStateMachine.TickEvent event = sm.tick(getSettings().startHeadStartSeconds);
        MatchState curState = sm.getState();

        if (curState == MatchState.COUNTDOWN) {
            int remaining = sm.getPhaseRemainingTicks();
            if (remaining > 0 && remaining % 20 == 0) {
                int secondsLeft = remaining / 20;
                AnnouncementHelper.broadcastTitle(server,
                        new LiteralText(Integer.toString(secondsLeft)).formatted(Formatting.GOLD, Formatting.BOLD),
                        new TranslatableText("top-manhunt.announce.countdown.subtitle").formatted(Formatting.YELLOW),
                        0, 25, 5);
                AnnouncementHelper.broadcastSound(server, SoundEvents.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.0f);
            }
        } else if (event == MatchStateMachine.TickEvent.COUNTDOWN_FINISHED) {
            onCountdownFinished(curState);
        }

        if (curState == MatchState.HEAD_START) {
            getRuntimeData().tickActiveTimers();
            if (serverTick % 20L == 0L) {
                refreshHeadStartEffects();
                if (getRuntimeData().isTimeLimitReached(sm.getElapsedMatchTicks(), getSettings())) {
                    finishMatch(WinOutcome.HUNTERS_WIN, WinReason.TIME_LIMIT_EXPIRED);
                    return;
                }
            }
        } else if (event == MatchStateMachine.TickEvent.HEAD_START_FINISHED) {
            getRuntimeData().tickActiveTimers();
            onHuntersReleased();
        } else if (curState == MatchState.RUNNING) {
            getRuntimeData().tickActiveTimers();
            if (serverTick % 20L == 0L && getRuntimeData().isTimeLimitReached(sm.getElapsedMatchTicks(), getSettings())) {
                finishMatch(WinOutcome.HUNTERS_WIN, WinReason.TIME_LIMIT_EXPIRED);
                return;
            }
        } else if (curState == MatchState.PAUSED && sm.getResumeCountdownTicks() > 0) {
            int resumeTicks = sm.getResumeCountdownTicks();
            if (resumeTicks % 20 == 0) {
                int secondsLeft = resumeTicks / 20;
                AnnouncementHelper.broadcastTitle(server,
                        new LiteralText(Integer.toString(secondsLeft)).formatted(Formatting.GREEN, Formatting.BOLD),
                        new TranslatableText("top-manhunt.announce.resuming_subtitle").formatted(Formatting.YELLOW),
                        0, 25, 5);
                AnnouncementHelper.broadcastSound(server, SoundEvents.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
            }
        }

        if (event == MatchStateMachine.TickEvent.RESUME_COMPLETED) {
            onResumeCompleted(curState, lastResumeActor);
        }

        if (getStateMachine().getState().isActiveMatch()) {
            List<DisconnectPenaltyTracker.PenaltyEvent> penaltyEvents = getDisconnectTracker().tick(
                    getSettings(),
                    getRuntimeData(),
                    getTeams(),
                    sm.getElapsedMatchTicks()
            );
            if (!penaltyEvents.isEmpty()) {
                for (DisconnectPenaltyTracker.PenaltyEvent penaltyEvent : penaltyEvents) {
                    MatchRuntimeData.DeathOutcome outcome = penaltyEvent.getDeathOutcome();
                    if (outcome.isNewlyEliminated()) {
                        AnnouncementHelper.broadcastChat(server,
                                new TranslatableText("top-manhunt.announce.disconnect_penalty_eliminated", penaltyEvent.getRunnerName())
                                        .formatted(Formatting.RED));
                        AnnouncementHelper.announceElimination(server, penaltyEvent.getRunnerName());
                        if (outcome.isAllRunnersEliminated()) {
                            finishMatch(WinOutcome.HUNTERS_WIN, WinReason.ALL_RUNNERS_ELIMINATED);
                            return;
                        }
                    } else {
                        AnnouncementHelper.broadcastChat(server,
                                new TranslatableText("top-manhunt.announce.disconnect_penalty_life", penaltyEvent.getRunnerName())
                                        .formatted(Formatting.YELLOW));
                        AnnouncementHelper.announceLifeLoss(server, this, penaltyEvent.getRunnerName(), outcome.getRemainingLives());
                    }
                }
                saveWorldData();
            }
        }

        if (prevState != getStateMachine().getState() || (getStateMachine().getState().isActiveMatch() && serverTick % 20L == 0L)) {
            saveWorldData();
        }

        enforceFrozenPlayers();
        worldBorderManager.tickSoftBorder(server, this);
        spectatorManager.tick(server, this);
        compassManager.tick(server, this);
        if (prevState != getStateMachine().getState() || serverTick % 10L == 0L) {
            syncHudToAll();
        }
    }

    public void syncHudToPlayer(ServerPlayerEntity player) {
        if (player == null || handshakeManager.isPending(player.getUuid())) {
            return;
        }
        ManhuntPackets.sendHudSync(player, SyncPacketBuilder.buildHudSync(server, this, player));
    }

    public void syncHudToAll() {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!handshakeManager.isPending(player.getUuid())) {
                syncHudToPlayer(player);
            }
        }
    }

    private void onCountdownFinished(MatchState newState) {
        AnnouncementHelper.broadcastTitle(server,
                new TranslatableText("top-manhunt.announce.go").formatted(Formatting.GREEN, Formatting.BOLD),
                null, 0, 30, 10);
        AnnouncementHelper.broadcastSound(server, SoundEvents.ENTITY_PLAYER_LEVELUP, 1.0f, 1.2f);
        unlockRunnersAndSpectators();

        if (newState == MatchState.HEAD_START) {
            AnnouncementHelper.broadcastChat(server, new TranslatableText("top-manhunt.announce.head_start.started",
                    Integer.valueOf(getSettings().startHeadStartSeconds)).formatted(Formatting.YELLOW));
            refreshHeadStartEffects();
            compassManager.giveCompassToRunnersIfEnabled(server, this);
        } else if (newState == MatchState.RUNNING) {
            onHuntersReleased();
        }
    }

    private void onHuntersReleased() {
        clearHunterBlindness();
        freezePositions.clear();
        compassManager.giveCompassToHuntersOnRelease(server, this);
        compassManager.giveCompassToRunnersIfEnabled(server, this);
        AnnouncementHelper.broadcastTitle(server,
                new TranslatableText("top-manhunt.announce.hunters_released.title").formatted(Formatting.RED, Formatting.BOLD),
                new TranslatableText("top-manhunt.announce.hunters_released.subtitle").formatted(Formatting.GOLD),
                5, 50, 15);
        AnnouncementHelper.broadcastChat(server,
                new TranslatableText("top-manhunt.announce.hunters_released.chat").formatted(Formatting.RED));
        AnnouncementHelper.broadcastSound(server, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 1.0f);
    }

    private void onResumeCompleted(MatchState resumedState, String actorName) {
        restoreDaylightCycle();
        freezePositions.clear();
        if (resumedState == MatchState.COUNTDOWN || resumedState == MatchState.HEAD_START) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (shouldFreezeNonHandshakePlayer(player)) {
                    freezePositions.put(player.getUuid(), new LockedPos(
                            player.getServerWorld().getRegistryKey(),
                            player.getX(),
                            player.getY(),
                            player.getZ()
                    ));
                }
            }
            if (resumedState == MatchState.HEAD_START) {
                refreshHeadStartEffects();
            }
        }
        String by = (actorName == null || actorName.trim().isEmpty()) ? "Host" : actorName;
        AnnouncementHelper.broadcastTitle(server,
                new TranslatableText("top-manhunt.announce.resumed.title").formatted(Formatting.GREEN, Formatting.BOLD),
                new TranslatableText("top-manhunt.announce.resumed.subtitle", by).formatted(Formatting.GRAY),
                5, 30, 10);
        AnnouncementHelper.broadcastChat(server,
                new TranslatableText("top-manhunt.announce.resumed.chat", by).formatted(Formatting.GREEN));
        AnnouncementHelper.broadcastSound(server, SoundEvents.ENTITY_PLAYER_LEVELUP, 0.8f, 1.1f);
    }

    public void freezeDaylightCycle() {
        GameRules.BooleanRule rule = server.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE);
        if (getRuntimeData().getSavedDoDaylightCycle() == null) {
            getRuntimeData().setSavedDoDaylightCycle(Boolean.valueOf(rule.get()));
        }
        rule.set(false, server);
    }

    public void restoreDaylightCycle() {
        Boolean saved = getRuntimeData().getSavedDoDaylightCycle();
        if (saved != null) {
            server.getGameRules().get(GameRules.DO_DAYLIGHT_CYCLE).set(saved.booleanValue(), server);
            getRuntimeData().setSavedDoDaylightCycle(null);
        }
    }

    private void refreshHeadStartEffects() {
        ManhuntSettings settings = getSettings();
        int remainingSec = Math.max(1, (getStateMachine().getPhaseRemainingTicks() + 19) / 20);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (handshakeManager.isPending(player.getUuid())) {
                continue;
            }
            if (getTeams().getTeam(player.getUuid()) == ManhuntTeam.HUNTER) {
                if (settings.startHeadStartBlindHunters) {
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 45, 0, false, false, false));
                }
                AnnouncementHelper.sendActionBar(player,
                        new TranslatableText("top-manhunt.announce.head_start.hunter_actionbar", Integer.valueOf(remainingSec))
                                .formatted(Formatting.RED));
            }
        }
    }

    private void clearHunterBlindness() {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (getTeams().getTeam(player.getUuid()) == ManhuntTeam.HUNTER) {
                player.removeStatusEffect(StatusEffects.BLINDNESS);
            }
        }
    }

    private void unlockRunnersAndSpectators() {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            ManhuntTeam team = getTeams().getTeam(player.getUuid());
            if (team != ManhuntTeam.HUNTER || !getSettings().startHeadStartFreezeHunters) {
                freezePositions.remove(player.getUuid());
            }
        }
    }

    private void enforceFrozenPlayers() {
        Set<UUID> heldVehicles = new HashSet<UUID>();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            UUID uuid = player.getUuid();
            if (handshakeManager.isPending(uuid)) {
                continue;
            }
            if (!shouldFreezeNonHandshakePlayer(player)) {
                continue;
            }
            if (player.hasVehicle()) {
                holdVehicle(player, heldVehicles);
                continue;
            }
            LockedPos pos = getOrCaptureFreezePos(player);
            if (player.getServerWorld().getRegistryKey() != pos.dimension) {
                ServerWorld targetWorld = server.getWorld(pos.dimension);
                if (targetWorld != null && (serverTick - pos.lastTeleportTick) >= 5L) {
                    pos.lastTeleportTick = serverTick;
                    player.teleport(targetWorld, pos.x, pos.y, pos.z, player.yaw, player.pitch);
                }
                continue;
            }
            double dx = player.getX() - pos.x;
            double dy = player.getY() - pos.y;
            double dz = player.getZ() - pos.z;
            if ((dx * dx + dy * dy + dz * dz) > 0.0025 && (serverTick - pos.lastTeleportTick) >= 5L) {
                pos.lastTeleportTick = serverTick;
                player.networkHandler.requestTeleport(pos.x, pos.y, pos.z, player.yaw, player.pitch);
            }
        }
        frozenVehiclePositions.keySet().retainAll(heldVehicles);
    }

    /**
     * Keeps a frozen player's vehicle (boat, horse, minecart, pig, strider...) where it was when the
     * freeze began. Client-steered vehicles are also rejected in ServerPlayNetworkHandlerMixin; this
     * covers server-simulated ones like minecarts and any drift.
     */
    private void holdVehicle(ServerPlayerEntity player, Set<UUID> heldVehicles) {
        Entity vehicle = player.getRootVehicle();
        UUID id = vehicle.getUuid();
        heldVehicles.add(id);
        double[] lock = frozenVehiclePositions.get(id);
        if (lock == null) {
            lock = new double[]{vehicle.getX(), vehicle.getY(), vehicle.getZ()};
            frozenVehiclePositions.put(id, lock);
        }
        vehicle.setVelocity(Vec3d.ZERO);
        double dx = vehicle.getX() - lock[0];
        double dy = vehicle.getY() - lock[1];
        double dz = vehicle.getZ() - lock[2];
        if ((dx * dx + dy * dy + dz * dz) > 0.0025) {
            vehicle.refreshPositionAndAngles(lock[0], lock[1], lock[2], vehicle.yaw, vehicle.pitch);
            player.networkHandler.sendPacket(new VehicleMoveS2CPacket(vehicle));
        }
    }

    public void onPlayerConnect(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        String name = player.getGameProfile().getName();
        getTeams().recordKnownPlayer(uuid, name);
        getPermissions().recordKnownPlayer(uuid, name);
        handshakeManager.onPlayerJoin(server, player, serverTick, serverConfig.handshakeTimeoutSeconds);
        ScoreboardTeamSync.syncPlayer(server, getSettings(), player.getEntityName(), getTeams().getTeam(uuid));
        if (handshakeManager.isVerified(uuid)) {
            applyPostHandshakeState(player);
        }
        saveWorldData();
    }

    public void onHandshakeVerified(ServerPlayerEntity player) {
        applyPostHandshakeState(player);
        syncHudToPlayer(player);
    }

    public void onLateHunterAdded(ServerPlayerEntity player) {
        if (player == null || !getStateMachine().getState().isActiveMatch()) {
            return;
        }
        player.setCameraEntity(player);
        player.setGameMode(GameMode.SURVIVAL);
        ServerWorld overworld = server.getOverworld();
        if (overworld != null && matchSpawnPos != null) {
            player.teleport(overworld, matchSpawnPos.getX() + 0.5, matchSpawnPos.getY(), matchSpawnPos.getZ() + 0.5, player.yaw, player.pitch);
        }
        if (shouldFreezeNonHandshakePlayer(player)) {
            freezePositions.put(player.getUuid(), new LockedPos(
                    player.getServerWorld().getRegistryKey(),
                    player.getX(),
                    player.getY(),
                    player.getZ()
            ));
            if (getStateMachine().getState() == MatchState.HEAD_START && getSettings().startHeadStartBlindHunters) {
                player.addStatusEffect(new StatusEffectInstance(StatusEffects.BLINDNESS, 45, 0, false, false, false));
            }
        }
        compassManager.onPlayerRespawn(server, this, player);
        AnnouncementHelper.broadcastChat(server,
                new TranslatableText("top-manhunt.announce.late_hunter", player.getGameProfile().getName())
                        .formatted(Formatting.RED));
    }

    private void applyPostHandshakeState(ServerPlayerEntity player) {
        MatchState state = getStateMachine().getState();
        UUID uuid = player.getUuid();
        if (state == MatchState.ENDED) {
            player.setGameMode(GameMode.SPECTATOR);
            return;
        }
        if (!state.isActiveMatch()) {
            return;
        }
        ManhuntTeam team = getTeams().getTeam(uuid);
        if (team == ManhuntTeam.RUNNER && getDisconnectTracker().onRunnerReconnect(uuid)) {
            AnnouncementHelper.broadcastChat(server,
                    new TranslatableText("top-manhunt.announce.runner_reconnected", player.getGameProfile().getName())
                            .formatted(Formatting.GREEN));
            saveWorldData();
        }
        if (team == ManhuntTeam.SPECTATOR || (team == ManhuntTeam.RUNNER && getRuntimeData().isEliminated(uuid))) {
            player.setGameMode(GameMode.SPECTATOR);
        } else if (player.isSpectator()) {
            player.setGameMode(GameMode.SURVIVAL);
        }

        if (shouldFreezeNonHandshakePlayer(player)) {
            freezePositions.put(uuid, new LockedPos(
                    player.getServerWorld().getRegistryKey(),
                    player.getX(),
                    player.getY(),
                    player.getZ()
            ));
        }

        if (compassManager.isEligibleForCompass(this, player)) {
            if (team == ManhuntTeam.HUNTER && getSettings().compassGiveOnRelease && getSettings().compassBound) {
                compassManager.giveCompassIfMissing(server, this, player);
            } else if (team == ManhuntTeam.RUNNER && getSettings().compassRunnerTracker && getSettings().compassBound) {
                compassManager.giveCompassIfMissing(server, this, player);
            } else {
                compassManager.updatePlayerCompass(server, this, player, false);
            }
        }
    }

    public void onPlayerDisconnect(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        MatchState state = getStateMachine().getState();
        ManhuntTeam team = getTeams().getTeam(uuid);
        boolean wasVerifiedOrInMatch = !handshakeManager.isPending(uuid);

        pendingResetConfirmations.remove(uuid);
        freezePositions.remove(uuid);
        getCompassData().markOffline(uuid);
        handshakeManager.onPlayerDisconnect(uuid);
        spectatorManager.onPlayerDisconnect(uuid);
        compassManager.onPlayerDisconnect(uuid);
        worldBorderManager.clearPlayer(uuid);

        if (wasVerifiedOrInMatch && state.isActiveMatch() && team == ManhuntTeam.RUNNER
                && !getRuntimeData().isEliminated(uuid)) {
            String name = player.getGameProfile().getName();
            getDisconnectTracker().onRunnerDisconnect(uuid, name);
            AnnouncementHelper.broadcastChat(server,
                    new TranslatableText("top-manhunt.announce.runner_disconnected", name).formatted(Formatting.YELLOW));
            if (getSettings().pauseAutoPauseOnRunnerDisconnect && state != MatchState.PAUSED) {
                pauseMatch("Runner disconnected: " + name);
            } else {
                saveWorldData();
            }
        }
    }

    public boolean shouldFreezePlayer(ServerPlayerEntity player) {
        if (player == null) {
            return false;
        }
        if (handshakeManager.isPending(player.getUuid())) {
            return true;
        }
        return shouldFreezeNonHandshakePlayer(player);
    }

    private boolean shouldFreezeNonHandshakePlayer(ServerPlayerEntity player) {
        MatchState state = getStateMachine().getState();
        UUID uuid = player.getUuid();
        ManhuntTeam team = getTeams().getTeam(uuid);
        if (state == MatchState.PAUSED) {
            return true;
        }
        if (state == MatchState.COUNTDOWN) {
            return team == ManhuntTeam.RUNNER || team == ManhuntTeam.HUNTER;
        }
        if (state == MatchState.HEAD_START && team == ManhuntTeam.HUNTER && getSettings().startHeadStartFreezeHunters) {
            return true;
        }
        if (spectatorManager.isLockedSpectator(this, player) && !spectatorManager.hasLivingOnlineRunner(server, this)) {
            return true;
        }
        return false;
    }

    public double[] getLockedPosition(ServerPlayerEntity player) {
        if (player == null) {
            return null;
        }
        HandshakeManager.PendingHandshake entry = handshakeManager.getPending(player.getUuid());
        if (entry != null) {
            return new double[]{entry.getX(), entry.getY(), entry.getZ()};
        }
        if (shouldFreezeNonHandshakePlayer(player)) {
            LockedPos pos = getOrCaptureFreezePos(player);
            return new double[]{pos.x, pos.y, pos.z};
        }
        return null;
    }

    private LockedPos getOrCaptureFreezePos(ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        LockedPos pos = freezePositions.get(uuid);
        if (pos == null) {
            pos = new LockedPos(player.getServerWorld().getRegistryKey(), player.getX(), player.getY(), player.getZ());
            freezePositions.put(uuid, pos);
        }
        return pos;
    }

    /** Frozen players and players in the lobby can't touch the world. */
    public boolean shouldBlockInteraction(ServerPlayerEntity player) {
        return shouldFreezePlayer(player) || isLobbyProtected(player);
    }

    /** True between matches (lobby, or after a match ended): nobody can be hurt and the world is read-only. */
    public boolean isBetweenMatches() {
        MatchState state = getStateMachine().getState();
        return state == MatchState.LOBBY || state == MatchState.ENDED;
    }

    /**
     * Between matches, players can't break, place, use or attack anything, pick up or drop items, or be
     * hurt or targeted by mobs. Creative-mode players are exempt so a host can still build a lobby.
     */
    public boolean isLobbyProtected(ServerPlayerEntity player) {
        return player != null && isBetweenMatches() && !player.isCreative();
    }

    public boolean isPlayerInvulnerable(ServerPlayerEntity player) {
        if (player == null) {
            return false;
        }
        UUID uuid = player.getUuid();
        if (handshakeManager.isPending(uuid)) {
            return true;
        }
        MatchState state = getStateMachine().getState();
        if (state == MatchState.COUNTDOWN || state == MatchState.PAUSED) {
            return true;
        }
        if (state == MatchState.HEAD_START
                && getTeams().getTeam(uuid) == ManhuntTeam.HUNTER
                && getSettings().startHeadStartHuntersInvulnerable) {
            return true;
        }
        return getRuntimeData().isInvulnerable(uuid);
    }

    public void onPlayerAttackEntity(ServerPlayerEntity attacker) {
        if (attacker == null) {
            return;
        }
        if (getRuntimeData().isInvulnerable(attacker.getUuid())) {
            getRuntimeData().clearInvulnerability(attacker.getUuid());
            AnnouncementHelper.sendActionBar(attacker,
                    new TranslatableText("top-manhunt.announce.respawn_invuln_ended").formatted(Formatting.GRAY));
        }
    }

    public boolean shouldKeepInventory(ServerPlayerEntity player) {
        if (player == null || !getStateMachine().getState().isActiveMatch()) {
            return false;
        }
        ManhuntTeam team = getTeams().getTeam(player.getUuid());
        if (team == ManhuntTeam.RUNNER) {
            return getSettings().keepInventoryRunners;
        }
        if (team == ManhuntTeam.HUNTER) {
            return getSettings().keepInventoryHunters;
        }
        return false;
    }

    public void onPlayerDeath(ServerPlayerEntity player, DamageSource source) {
        if (player == null || !getStateMachine().getState().isActiveMatch()) {
            return;
        }
        UUID uuid = player.getUuid();
        worldBorderManager.clearPlayer(uuid);
        lastDeathLocations.put(uuid, new DeathLocation(
                player.getServerWorld().getRegistryKey(),
                player.getX(),
                Math.max(1.0, player.getY()),
                player.getZ(),
                player.yaw,
                player.pitch
        ));

        if (getTeams().getTeam(uuid) != ManhuntTeam.RUNNER || getRuntimeData().isEliminated(uuid)) {
            return;
        }

        UUID killerUuid = null;
        String killerName = "";
        Entity attacker = source == null ? null : source.getAttacker();
        if (attacker instanceof PlayerEntity) {
            killerUuid = attacker.getUuid();
            killerName = ((PlayerEntity) attacker).getGameProfile().getName();
        } else if (attacker != null) {
            killerName = attacker.getName().getString();
        }
        String causeText = source == null ? "died" : source.getDeathMessage(player).getString();
        String runnerName = player.getGameProfile().getName();

        MatchRuntimeData.DeathOutcome outcome = getRuntimeData().recordRunnerDeath(
                uuid,
                runnerName,
                getStateMachine().getElapsedMatchTicks(),
                killerUuid,
                killerName,
                causeText,
                getTeams()
        );
        saveWorldData();

        if (outcome.isNewlyEliminated()) {
            AnnouncementHelper.announceElimination(server, runnerName);
            if (outcome.isAllRunnersEliminated()) {
                finishMatch(WinOutcome.HUNTERS_WIN, WinReason.ALL_RUNNERS_ELIMINATED);
            }
        } else {
            AnnouncementHelper.announceLifeLoss(server, this, runnerName, outcome.getRemainingLives());
        }
    }

    public void onPlayerRespawn(ServerPlayerEntity oldPlayer, ServerPlayerEntity newPlayer, boolean alive) {
        if (newPlayer == null || alive) {
            return;
        }
        UUID uuid = newPlayer.getUuid();
        worldBorderManager.clearPlayer(uuid);
        syncPlayerScoreboardTeam(uuid, newPlayer.getGameProfile().getName());

        MatchState state = getStateMachine().getState();
        if (state == MatchState.ENDED) {
            newPlayer.setGameMode(GameMode.SPECTATOR);
            return;
        }
        if (!state.isActiveMatch()) {
            return;
        }

        ManhuntTeam team = getTeams().getTeam(uuid);
        if (team == ManhuntTeam.SPECTATOR || (team == ManhuntTeam.RUNNER && getRuntimeData().isEliminated(uuid))) {
            newPlayer.setGameMode(GameMode.SPECTATOR);
            DeathLocation deathLoc = lastDeathLocations.get(uuid);
            if (deathLoc != null) {
                ServerWorld world = server.getWorld(deathLoc.dimension);
                if (world != null) {
                    newPlayer.teleport(world, deathLoc.x, deathLoc.y, deathLoc.z, deathLoc.yaw, deathLoc.pitch);
                }
            }
            return;
        }

        if (getSettings().respawnAtDeathSpot) {
            DeathLocation deathLoc = lastDeathLocations.get(uuid);
            if (deathLoc != null) {
                ServerWorld world = server.getWorld(deathLoc.dimension);
                if (world != null) {
                    newPlayer.teleport(world, deathLoc.x, deathLoc.y, deathLoc.z, deathLoc.yaw, deathLoc.pitch);
                }
            }
        }

        int invulnSeconds = getSettings().respawnInvulnerabilitySeconds;
        SettingEnums.InvulnerabilityTarget targetRule = getSettings().respawnInvulnerabilityAppliesTo;
        boolean applies = invulnSeconds > 0 && (
                targetRule == SettingEnums.InvulnerabilityTarget.BOTH
                        || (targetRule == SettingEnums.InvulnerabilityTarget.RUNNERS && team == ManhuntTeam.RUNNER)
        );
        if (applies) {
            getRuntimeData().grantInvulnerability(uuid, invulnSeconds);
            AnnouncementHelper.sendActionBar(newPlayer,
                    new TranslatableText("top-manhunt.announce.respawn_invuln", Integer.valueOf(invulnSeconds))
                            .formatted(Formatting.AQUA));
        }

        compassManager.onPlayerRespawn(server, this, newPlayer);
    }

    public void onDragonDied(EnderDragonEntity dragon, DamageSource source) {
        MatchState state = getStateMachine().getState();
        if (state != MatchState.HEAD_START && state != MatchState.RUNNING && state != MatchState.PAUSED) {
            return;
        }
        String killerOrCause = resolveDragonKiller(dragon, source);
        getRuntimeData().recordDragonKill(killerOrCause);
        finishMatch(WinOutcome.RUNNERS_WIN, WinReason.DRAGON_KILLED);
    }

    private static String resolveDragonKiller(EnderDragonEntity dragon, DamageSource source) {
        if (source != null) {
            Entity attacker = source.getAttacker();
            if (attacker instanceof PlayerEntity) {
                return ((PlayerEntity) attacker).getGameProfile().getName();
            }
            if (attacker != null) {
                return attacker.getName().getString();
            }
            if (source.getName() != null && !source.getName().trim().isEmpty()) {
                return source.getName();
            }
        }
        if (dragon != null && dragon.getPrimeAdversary() != null) {
            return dragon.getPrimeAdversary().getName().getString();
        }
        return "unknown";
    }

    public void finishMatch(WinOutcome outcome, WinReason reason) {
        if (!getStateMachine().getState().isActiveMatch()) {
            return;
        }
        getStateMachine().end();
        getRuntimeData().recordWin(outcome, reason);
        restoreDaylightCycle();
        getDisconnectTracker().clearForReset();
        freezePositions.clear();
        clearHunterBlindness();
        spectatorManager.detachAll(server);
        compassManager.removeAllTrackers(server);
        compassManager.clearTransientState();
        worldBorderManager.clearTransientState();
        worldBorderManager.restoreVanillaBorders(server);

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (!handshakeManager.isPending(player.getUuid())) {
                player.setGameMode(GameMode.SPECTATOR);
            }
        }
        AnnouncementHelper.broadcastEndSummary(server, this);
        saveWorldData();
        syncHudToAll();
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
        return startMatchDetailed().isOk();
    }

    public StartMatchResult startMatchDetailed() {
        if (getStateMachine().getState() != MatchState.LOBBY) {
            return StartMatchResult.fail(new TranslatableText("top-manhunt.error.lobby_only"));
        }
        if (regenSeed != null) {
            return StartMatchResult.fail(new TranslatableText("top-manhunt.regen.error.pending"));
        }
        if (!getTeams().hasMinimumTeams()) {
            return StartMatchResult.fail(new TranslatableText("top-manhunt.error.need_runner_and_hunter"));
        }
        ManhuntSettings settings = getSettings();
        ServerWorld overworld = server.getOverworld();
        WorldBorderManager.CenterResolution resolution = worldBorderManager.resolveCenterAndSpawnForStart(server, settings, random);
        if (!resolution.isOk()) {
            return StartMatchResult.fail(resolution.getErrorMessage());
        }

        if (preMatchOverworldSpawn == null) {
            preMatchOverworldSpawn = overworld.getSpawnPos();
        }
        matchSpawnPos = resolution.getSafeSpawn();
        overworld.setSpawnPos(matchSpawnPos);

        if (settings.startResetTimeAndWeather) {
            overworld.setTimeOfDay(0L);
            overworld.setWeather(6000, 0, false, false);
        }

        getTeams().clearRequests();
        getRuntimeData().initializeForStart(getTeams(), settings);
        getRuntimeData().setActiveCenter(resolution.getCenterX(), resolution.getCenterZ());
        getRuntimeData().setMatchSpawn(matchSpawnPos.getX(), matchSpawnPos.getY(), matchSpawnPos.getZ());
        getCompassData().clearForReset();
        getDisconnectTracker().clearForReset();
        restoreDaylightCycle();
        compassManager.clearTransientState();
        compassManager.removeAllTrackers(server);
        worldBorderManager.clearTransientState();
        freezePositions.clear();
        lastDeathLocations.clear();
        spectatorManager.detachAll(server);

        if (settings.borderAllowStartWithoutStronghold) {
            settings.borderAllowStartWithoutStronghold = false;
        }
        worldBorderManager.applyBordersForMatch(server, resolution.getCenterX(), resolution.getCenterZ(), settings);

        double spawnX = matchSpawnPos.getX() + 0.5;
        double spawnY = matchSpawnPos.getY();
        double spawnZ = matchSpawnPos.getZ() + 0.5;

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (handshakeManager.isPending(player.getUuid())) {
                continue;
            }
            if (settings.startTeleportEveryone) {
                player.teleport(overworld, spawnX, spawnY, spawnZ, player.yaw, player.pitch);
            }
            if (settings.startResetPlayers) {
                resetPlayerForMatchStart(player, settings.startClearEnderChest);
            }
            ManhuntTeam team = getTeams().getTeam(player.getUuid());
            if (team == ManhuntTeam.SPECTATOR) {
                player.setGameMode(GameMode.SPECTATOR);
            } else {
                player.setGameMode(GameMode.SURVIVAL);
                freezePositions.put(player.getUuid(), new LockedPos(
                        player.getServerWorld().getRegistryKey(),
                        player.getX(),
                        player.getY(),
                        player.getZ()
                ));
            }
        }

        boolean started = getStateMachine().start(settings.startCountdownSeconds, settings.startHeadStartSeconds);
        if (!started) {
            worldBorderManager.restoreVanillaBorders(server);
            return StartMatchResult.fail(new TranslatableText("top-manhunt.error.cannot_start"));
        }

        syncScoreboardRulesAndTeams();
        AnnouncementHelper.broadcastChat(server, new TranslatableText("top-manhunt.announce.match_started").formatted(Formatting.GOLD));
        if (resolution.getStrongholdCheck() != null && resolution.getStrongholdCheck().isWarning()) {
            notifyHosts(new TranslatableText("top-manhunt.border.stronghold.started_with_warning").formatted(Formatting.GOLD));
        }

        MatchState newState = getStateMachine().getState();
        if (newState == MatchState.HEAD_START) {
            unlockRunnersAndSpectators();
            AnnouncementHelper.broadcastChat(server, new TranslatableText("top-manhunt.announce.head_start.started",
                    Integer.valueOf(settings.startHeadStartSeconds)).formatted(Formatting.YELLOW));
            refreshHeadStartEffects();
            compassManager.giveCompassToRunnersIfEnabled(server, this);
        } else if (newState == MatchState.RUNNING) {
            onHuntersReleased();
        }

        saveWorldData();
        syncHudToAll();
        return StartMatchResult.ok();
    }

    private void notifyHosts(Text message) {
        if (message == null) {
            return;
        }
        TopManhuntMod.LOGGER.warn(message.getString());
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            PermissionManager.ActorContext actor = buildActorContext(player.getCommandSource());
            if (getPermissions().isMainHost(actor) || getPermissions().isCoHost(actor)) {
                player.sendMessage(message, false);
            }
        }
    }

    private void resetPlayerForMatchStart(ServerPlayerEntity player, boolean clearEnderChest) {
        player.closeHandledScreen();
        player.inventory.clear();
        if (clearEnderChest) {
            player.getEnderChestInventory().clear();
        }
        player.clearStatusEffects();
        player.extinguish();
        player.fallDistance = 0.0f;
        player.setAbsorptionAmount(0.0f);
        player.setHealth(player.getMaxHealth());
        player.getHungerManager().setFoodLevel(20);
        ((HungerManagerAccessor) player.getHungerManager()).topmanhunt$setFoodSaturationLevel(5.0f);
        ((HungerManagerAccessor) player.getHungerManager()).topmanhunt$setExhaustion(0.0f);
        player.setExperienceLevel(0);
        player.setExperiencePoints(0);
        player.experienceProgress = 0.0f;
        player.setSpawnPoint(World.OVERWORLD, null, false, false);
    }

    public boolean pauseMatch(String reason) {
        boolean paused = getStateMachine().pause(reason);
        if (paused) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (!handshakeManager.isPending(player.getUuid())) {
                    player.closeHandledScreen();
                    freezePositions.put(player.getUuid(), new LockedPos(
                            player.getServerWorld().getRegistryKey(),
                            player.getX(),
                            player.getY(),
                            player.getZ()
                    ));
                }
            }
            freezeDaylightCycle();
            String displayReason = (reason == null || reason.trim().isEmpty()) ? "Paused" : reason;
            AnnouncementHelper.broadcastTitle(server,
                    new TranslatableText("top-manhunt.announce.paused.title").formatted(Formatting.YELLOW, Formatting.BOLD),
                    new LiteralText(displayReason).formatted(Formatting.GRAY),
                    5, 60, 10);
            AnnouncementHelper.broadcastChat(server,
                    new TranslatableText("top-manhunt.announce.paused.chat", displayReason).formatted(Formatting.YELLOW));
            AnnouncementHelper.broadcastSound(server, SoundEvents.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.7f);
            saveWorldData();
            syncHudToAll();
        }
        return paused;
    }

    public boolean resumeMatch() {
        return resumeMatch("Host");
    }

    public boolean resumeMatch(String actorName) {
        lastResumeActor = (actorName == null || actorName.trim().isEmpty()) ? "Host" : actorName;
        boolean resumed = getStateMachine().startResume(getSettings().pauseResumeCountdownSeconds);
        if (resumed) {
            if (getStateMachine().getState() != MatchState.PAUSED) {
                onResumeCompleted(getStateMachine().getState(), lastResumeActor);
            } else {
                AnnouncementHelper.broadcastChat(server,
                        new TranslatableText("top-manhunt.announce.resuming_started",
                                lastResumeActor, Integer.valueOf(getSettings().pauseResumeCountdownSeconds))
                                .formatted(Formatting.GREEN));
            }
            saveWorldData();
            syncHudToAll();
        }
        return resumed;
    }

    public boolean isPlayerMuted(ServerPlayerEntity player) {
        if (player == null) {
            return false;
        }
        UUID uuid = player.getUuid();
        return ChatPolicy.isMuted(
                getTeams().getTeam(uuid),
                getStateMachine().getState(),
                getRuntimeData().isEliminated(uuid)
        );
    }

    public void sendTeamChat(ServerPlayerEntity sender, String message) {
        if (sender == null || message == null) {
            return;
        }
        ManhuntTeam senderTeam = getTeams().getTeam(sender.getUuid());
        Formatting teamColor = senderTeam == ManhuntTeam.RUNNER ? Formatting.GREEN
                : (senderTeam == ManhuntTeam.HUNTER ? Formatting.RED : Formatting.GRAY);
        Text formatted = new TranslatableText("top-manhunt.chat.team_format",
                senderTeam.getKey().toUpperCase(Locale.ROOT),
                sender.getDisplayName(),
                message).formatted(teamColor);

        for (ServerPlayerEntity recipient : server.getPlayerManager().getPlayerList()) {
            if (getTeams().getTeam(recipient.getUuid()) == senderTeam) {
                recipient.sendMessage(formatted, false);
            }
        }
        TopManhuntMod.LOGGER.info("[Team:{}] <{}> {}", senderTeam.getKey(), sender.getGameProfile().getName(), message);
    }

    public boolean handleIncomingGameMessage(ServerPlayerEntity player, String rawMessage) {
        if (player == null || rawMessage == null) {
            return false;
        }
        boolean isCommand = rawMessage.startsWith("/");
        if (isPlayerMuted(player)) {
            if (!isCommand || ChatPolicy.isBlockedChatCommand(rawMessage)) {
                player.sendMessage(new TranslatableText("top-manhunt.chat.muted").formatted(Formatting.RED), false);
                return true;
            }
            return false;
        }
        if (!isCommand && ChatPolicy.shouldRouteDefaultChatToTeam(getSettings().chatDefaultChannel, getStateMachine().getState())) {
            sendTeamChat(player, rawMessage);
            return true;
        }
        return false;
    }

    public boolean endMatch() {
        if (!getStateMachine().getState().isActiveMatch()) {
            return false;
        }
        finishMatch(WinOutcome.NO_WINNER, WinReason.ENDED_EARLY);
        return true;
    }

    public void resetMatch() {
        restoreDaylightCycle();
        getStateMachine().reset();
        getRuntimeData().clearForReset();
        getCompassData().clearForReset();
        getDisconnectTracker().clearForReset();
        compassManager.clearTransientState();
        compassManager.removeAllTrackers(server);
        worldBorderManager.clearTransientState();
        worldBorderManager.restoreVanillaBorders(server);
        if (preMatchOverworldSpawn != null && server.getOverworld() != null) {
            server.getOverworld().setSpawnPos(preMatchOverworldSpawn);
            matchSpawnPos = preMatchOverworldSpawn;
            preMatchOverworldSpawn = null;
        }
        freezePositions.clear();
        lastDeathLocations.clear();
        pendingResetConfirmations.clear();
        spectatorManager.detachAll(server);
        clearHunterBlindness();

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (handshakeManager.isPending(player.getUuid())) {
                continue;
            }
            player.clearStatusEffects();
            player.extinguish();
            player.fallDistance = 0.0f;
            player.setAbsorptionAmount(0.0f);
            player.setHealth(player.getMaxHealth());
            player.getHungerManager().setFoodLevel(20);
            ((HungerManagerAccessor) player.getHungerManager()).topmanhunt$setFoodSaturationLevel(5.0f);
            ((HungerManagerAccessor) player.getHungerManager()).topmanhunt$setExhaustion(0.0f);
            player.setGameMode(GameMode.SURVIVAL);
        }

        syncScoreboardRulesAndTeams();
        saveWorldData();
        syncHudToAll();
    }

    public boolean isResetConfirmationRequired(UUID actorUuid) {
        if (!getStateMachine().getState().isActiveMatch() || actorUuid == null) {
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
