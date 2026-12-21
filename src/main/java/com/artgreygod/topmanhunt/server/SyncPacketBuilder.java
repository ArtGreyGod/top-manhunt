package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.TopManhuntMod;
import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.core.BorderMath;
import com.artgreygod.topmanhunt.core.CoHostPermissions;
import com.artgreygod.topmanhunt.core.CompassTrackerData;
import com.artgreygod.topmanhunt.core.DisconnectPenaltyTracker;
import com.artgreygod.topmanhunt.core.HostPermission;
import com.artgreygod.topmanhunt.core.HudMath;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchRuntimeData;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.MatchStateMachine;
import com.artgreygod.topmanhunt.core.PermissionManager;
import com.artgreygod.topmanhunt.core.SoftBorderTracker;
import com.artgreygod.topmanhunt.core.TeamManager;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import com.artgreygod.topmanhunt.net.HudSyncData;
import com.mojang.authlib.GameProfile;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Builds role- and visibility-redacted HUD and GUI snapshots on the server before serialization (ARCH-4).
 */
public final class SyncPacketBuilder {
    private SyncPacketBuilder() {
    }

    /** Where a player is, for the runner teammate locator. */
    public static final class Position {
        final String dimension;
        final double x;
        final double z;

        public Position(String dimension, double x, double z) {
            this.dimension = dimension == null ? "" : dimension;
            this.x = x;
            this.z = z;
        }
    }

    public static HudSyncData buildHudSync(MinecraftServer server, ManhuntManager manager, ServerPlayerEntity recipient) {
        ManhuntSettings settings = manager.getSettings();
        TeamManager teams = manager.getTeams();
        MatchStateMachine sm = manager.getStateMachine();
        MatchRuntimeData rt = manager.getRuntimeData();
        DisconnectPenaltyTracker disconnectTracker = manager.getDisconnectTracker();

        UUID recipientId = recipient.getUuid();
        ManhuntTeam recipientTeam = teams.getTeam(recipientId);

        Set<UUID> onlineUuids = new LinkedHashSet<UUID>(manager.getOnlinePlayerUuids());
        Map<UUID, String> displayNames = new HashMap<UUID, String>();
        for (UUID id : teams.getPlayersOnTeam(ManhuntTeam.RUNNER)) {
            displayNames.put(id, manager.getDisplayNameForUuid(id));
        }
        for (UUID id : teams.getPlayersOnTeam(ManhuntTeam.HUNTER)) {
            displayNames.put(id, manager.getDisplayNameForUuid(id));
        }

        boolean eligible = manager.getCompassManager().isEligibleForCompass(manager, recipient);
        CompassTrackerData.TrackingResolution res = eligible
                ? manager.getCompassManager().resolveForPlayer(server, manager, recipient)
                : null;
        SoftBorderTracker.PlayerBorderState borderState =
                manager.getWorldBorderManager().getSoftBorderTracker().getState(recipientId);

        // Positions of online runners; only used (and only sent) when the recipient is a runner.
        Map<UUID, Position> runnerPositions = new HashMap<UUID, Position>();
        if (recipientTeam == ManhuntTeam.RUNNER) {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (teams.getTeam(p.getUuid()) == ManhuntTeam.RUNNER
                        && !manager.getHandshakeManager().isPending(p.getUuid())) {
                    runnerPositions.put(p.getUuid(), new Position(
                            p.getServerWorld().getRegistryKey().getValue().toString(), p.getX(), p.getZ()));
                }
            }
        }

        return buildHudSyncInternal(
                settings,
                teams,
                sm,
                rt,
                disconnectTracker,
                displayNames,
                onlineUuids,
                recipientId,
                recipientTeam,
                res,
                eligible,
                recipient.getX(),
                recipient.getZ(),
                borderState,
                runnerPositions
        );
    }

    public static HudSyncData buildHudSyncForTest(
            ManhuntSettings settings,
            TeamManager teams,
            MatchStateMachine sm,
            MatchRuntimeData rt,
            DisconnectPenaltyTracker disconnectTracker,
            Set<UUID> onlineUuids,
            UUID recipientId,
            ManhuntTeam recipientTeam,
            CompassTrackerData.TrackingResolution trackerRes,
            boolean trackerEligible,
            double playerX,
            double playerZ,
            SoftBorderTracker.PlayerBorderState borderState
    ) {
        return buildHudSyncInternal(
                settings,
                teams,
                sm,
                rt,
                disconnectTracker,
                teams.getKnownNames(),
                onlineUuids == null ? Collections.<UUID>emptySet() : onlineUuids,
                recipientId,
                recipientTeam,
                trackerRes,
                trackerEligible,
                playerX,
                playerZ,
                borderState,
                null
        );
    }

    public static HudSyncData buildHudSyncForTest(
            ManhuntSettings settings,
            TeamManager teams,
            MatchStateMachine sm,
            MatchRuntimeData rt,
            Set<UUID> onlineUuids,
            UUID recipientId,
            Map<UUID, Position> runnerPositions
    ) {
        return buildHudSyncInternal(
                settings,
                teams,
                sm,
                rt,
                null,
                teams.getKnownNames(),
                onlineUuids == null ? Collections.<UUID>emptySet() : onlineUuids,
                recipientId,
                teams.getTeam(recipientId),
                null,
                false,
                0.0,
                0.0,
                null,
                runnerPositions
        );
    }

    private static HudSyncData buildHudSyncInternal(
            ManhuntSettings settings,
            TeamManager teams,
            MatchStateMachine sm,
            MatchRuntimeData rt,
            DisconnectPenaltyTracker disconnectTracker,
            Map<UUID, String> displayNames,
            Set<UUID> onlineUuids,
            UUID recipientId,
            ManhuntTeam recipientTeam,
            CompassTrackerData.TrackingResolution trackerRes,
            boolean trackerEligible,
            double playerX,
            double playerZ,
            SoftBorderTracker.PlayerBorderState borderState,
            Map<UUID, Position> runnerPositions
    ) {
        HudSyncData data = new HudSyncData();
        MatchState state = sm.getState();
        data.matchState = state.name();
        data.pausedFromState = sm.getPausedFromState() == null ? "" : sm.getPausedFromState().name();
        data.elapsedMatchTicks = sm.getElapsedMatchTicks();
        data.phaseRemainingTicks = sm.getPhaseRemainingTicks();
        data.resumeCountdownTicks = sm.getResumeCountdownTicks();
        data.pauseReason = sm.getPauseReason();
        data.winOutcome = (state == MatchState.ENDED && rt.getWinOutcome() != null) ? rt.getWinOutcome().name() : "";
        data.timeLimitEnabled = settings.timeLimitEnabled;
        data.timeLimitMinutes = settings.timeLimitMinutes;

        data.selfTeam = recipientTeam.name();
        data.selfSpectatorModeSwitchAllowed = settings.spectatorAllowSecondaryMode;
        data.selfSpectatorMode = rt.getSpectatorMode(recipientId, settings).name();

        data.allowTracker = settings.hudAllowTracker;
        data.allowDistance = settings.hudAllowDistance;
        data.allowDimension = settings.hudAllowDimension;
        data.allowLivesPanel = settings.hudAllowLivesPanel;
        data.allowTeamList = settings.hudAllowTeamList;
        data.allowTimer = settings.hudAllowTimer;
        data.livesHiddenForSelf = settings.hudHideRunnerLivesFromHunters && recipientTeam == ManhuntTeam.HUNTER;

        if (state == MatchState.PAUSED && disconnectTracker != null) {
            data.offlineRunners.addAll(disconnectTracker.getOfflineRunnerNames());
        }

        boolean hideLives = !settings.hudAllowLivesPanel || data.livesHiddenForSelf;
        MatchState effective = state == MatchState.PAUSED && sm.getPausedFromState() != null ? sm.getPausedFromState() : state;
        Position self = runnerPositions == null ? null : runnerPositions.get(recipientId);
        boolean locateTeammates = settings.hudAllowTeammateCompass
                && recipientTeam == ManhuntTeam.RUNNER
                && !rt.isEliminated(recipientId)
                && (effective == MatchState.HEAD_START || effective == MatchState.RUNNING)
                && self != null;
        if (settings.hudAllowLivesPanel || settings.hudAllowTeamList || locateTeammates) {
            for (UUID runnerId : teams.getPlayersOnTeam(ManhuntTeam.RUNNER)) {
                String name = resolveName(displayNames, teams, runnerId);
                boolean eliminated = rt.isEliminated(runnerId);
                boolean offline = state.isActiveMatch() && !eliminated && !onlineUuids.contains(runnerId);
                int lives = (hideLives || !state.isActiveMatch()) ? -1 : rt.getLives(runnerId);
                HudSyncData.RunnerHudEntry entry = new HudSyncData.RunnerHudEntry(name, lives, eliminated, offline);
                Position mate = runnerPositions == null ? null : runnerPositions.get(runnerId);
                if (locateTeammates && !runnerId.equals(recipientId) && !eliminated && !offline && mate != null) {
                    locateTeammate(entry, self, mate);
                }
                data.runners.add(entry);
            }
        }

        if (settings.hudAllowTeamList) {
            for (UUID hunterId : teams.getPlayersOnTeam(ManhuntTeam.HUNTER)) {
                data.hunters.add(resolveName(displayNames, teams, hunterId));
            }
        }

        if (settings.hudAllowTracker && trackerEligible && trackerRes != null) {
            data.trackerActive = true;
            data.trackerMode = trackerRes.getMode().name();
            data.trackerTargetName = trackerRes.getTargetName();
            data.trackerTargetOffline = !trackerRes.isTargetOnline();

            if (trackerRes.getMode() == CompassTrackerData.ResolutionMode.SAME_DIMENSION
                    || trackerRes.getMode() == CompassTrackerData.ResolutionMode.LAST_PORTAL) {
                data.trackerHasBearing = true;
                data.trackerBearingDegrees = HudMath.computeTargetYawDegrees(
                        playerX,
                        playerZ,
                        trackerRes.getTargetX() + 0.5,
                        trackerRes.getTargetZ() + 0.5
                );
                if (settings.hudAllowDistance) {
                    double dx = (trackerRes.getTargetX() + 0.5) - playerX;
                    double dz = (trackerRes.getTargetZ() + 0.5) - playerZ;
                    data.trackerDistanceBlocks = Math.max(0, (int) Math.round(Math.hypot(dx, dz)));
                } else {
                    data.trackerDistanceBlocks = -1;
                }
            } else {
                data.trackerHasBearing = false;
                data.trackerDistanceBlocks = -1;
            }

            if (settings.hudAllowDimension && trackerRes.getTargetDimensionId() != null) {
                data.trackerTargetDimension = trackerRes.getTargetDimensionId();
            } else {
                data.trackerTargetDimension = "";
            }
        }

        if (borderState != null && borderState.isOutside()) {
            data.softBorderOutside = true;
            data.softBorderDamaging = borderState.getPhase() == SoftBorderTracker.Phase.DAMAGING;
            data.softBorderGraceRemainingTicks = Math.max(0, borderState.getGraceRemainingTicks());
            data.softBorderDistanceOutside = Math.max(1, (int) Math.ceil(borderState.getDistanceOutside()));
        }

        return data;
    }

    private static void locateTeammate(HudSyncData.RunnerHudEntry entry, Position self, Position mate) {
        entry.located = true;
        if (!self.dimension.equals(mate.dimension)) {
            entry.otherDimension = mate.dimension;
            return;
        }
        entry.hasBearing = true;
        entry.bearingDegrees = HudMath.computeTargetYawDegrees(self.x, self.z, mate.x, mate.z);
        entry.distanceBlocks = Math.max(0, (int) Math.round(Math.hypot(mate.x - self.x, mate.z - self.z)));
    }

    public static GuiSyncData buildGuiSync(
            MinecraftServer server,
            ManhuntManager manager,
            ServerPlayerEntity recipient,
            String feedbackKey,
            List<String> feedbackArgs,
            boolean feedbackError
    ) {
        GuiSyncData data = new GuiSyncData();
        ManhuntSettings settings = manager.getSettings();
        TeamManager teams = manager.getTeams();
        PermissionManager perms = manager.getPermissions();
        MatchStateMachine sm = manager.getStateMachine();
        MatchRuntimeData rt = manager.getRuntimeData();

        PermissionManager.ActorContext actor = manager.buildActorContext(recipient.getCommandSource());
        ManhuntTeam recipientTeam = teams.getTeam(recipient.getUuid());

        data.modVersion = TopManhuntMod.getModVersion();
        data.matchState = sm.getState().name();
        data.settingsEditable = sm.getState().isSettingsEditable();
        data.isMainHost = perms.isMainHost(actor);
        data.isCoHost = perms.isCoHost(actor);
        data.role = data.isMainHost ? "MAIN_HOST" : (data.isCoHost ? "CO_HOST" : "VIEWER");
        data.canChangeSettings = perms.hasPermission(actor, com.artgreygod.topmanhunt.core.HostPermission.CHANGE_SETTINGS);
        data.canAssignTeams = perms.hasPermission(actor, com.artgreygod.topmanhunt.core.HostPermission.ASSIGN_TEAMS);
        data.canStartMatch = perms.hasPermission(actor, com.artgreygod.topmanhunt.core.HostPermission.START_MATCH);
        data.canPauseResume = perms.hasPermission(actor, com.artgreygod.topmanhunt.core.HostPermission.PAUSE_RESUME);
        data.canReset = perms.hasPermission(actor, com.artgreygod.topmanhunt.core.HostPermission.RESET);
        data.canEndMatch = data.isMainHost;
        data.canRegenerateWorld = data.isMainHost;
        data.worldRegenPending = manager.isWorldRegenerationPending();

        data.mainHostName = resolveMainHostDisplayName(server, manager);
        data.pauseReason = sm.getPauseReason();
        data.hasActiveCenter = rt.hasActiveCenter();
        data.activeCenterX = rt.getActiveCenterX();
        data.activeCenterZ = rt.getActiveCenterZ();

        BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().getLastStrongholdCheck();
        if (check == null) {
            check = manager.getWorldBorderManager().checkCurrentSetup(server, manager);
        }
        if (check != null) {
            data.strongholdStatus = check.getStatus().name();
            data.strongholdBlocking = check.isBlocking();
            data.strongholdFound = check.isStrongholdFound();
            data.strongholdDistance = (check.isStrongholdFound() && Double.isFinite(check.getDistanceFromCenter()))
                    ? Math.max(0, (int) Math.round(check.getDistanceFromCenter()))
                    : -1;
            boolean coordsVisible = data.isMainHost || data.isCoHost;
            data.strongholdCoordsVisible = coordsVisible;
            if (coordsVisible
                    && check.isStrongholdFound()
                    && check.getStatus() != BorderMath.StrongholdStatus.RANDOM_DEFERRED) {
                data.strongholdX = check.getStrongholdX();
                data.strongholdZ = check.getStrongholdZ();
            }
        }

        for (String key : SettingsRegistry.getAllKeys()) {
            String value = SettingsRegistry.get(settings, key);
            if (value != null) {
                data.settings.put(key, value);
            }
        }

        Set<UUID> onlineUuids = new LinkedHashSet<UUID>(manager.getOnlinePlayerUuids());
        Set<UUID> allRosterIds = new LinkedHashSet<UUID>();
        allRosterIds.addAll(onlineUuids);
        allRosterIds.addAll(teams.getKnownNames().keySet());
        allRosterIds.addAll(teams.getPlayersOnTeam(ManhuntTeam.RUNNER));
        allRosterIds.addAll(teams.getPlayersOnTeam(ManhuntTeam.HUNTER));

        boolean redactLives = settings.hudHideRunnerLivesFromHunters && recipientTeam == ManhuntTeam.HUNTER;
        for (UUID id : allRosterIds) {
            String name = manager.getDisplayNameForUuid(id);
            ManhuntTeam team = teams.getTeam(id);
            boolean online = onlineUuids.contains(id);
            boolean eliminated = team == ManhuntTeam.RUNNER && sm.getState().isActiveMatch() && rt.isEliminated(id);
            int lives = -1;
            if (team == ManhuntTeam.RUNNER && sm.getState().isActiveMatch() && !redactLives) {
                lives = rt.getLives(id);
            }
            data.players.add(new GuiSyncData.PlayerRow(name, team.name(), online, eliminated, lives));
        }
        Collections.sort(data.players, new Comparator<GuiSyncData.PlayerRow>() {
            @Override
            public int compare(GuiSyncData.PlayerRow a, GuiSyncData.PlayerRow b) {
                return String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name);
            }
        });

        for (Map.Entry<UUID, ManhuntTeam> req : teams.getPendingRequests().entrySet()) {
            data.teamRequests.add(new GuiSyncData.TeamRequestRow(
                    manager.getDisplayNameForUuid(req.getKey()),
                    req.getValue().name()
            ));
        }

        Set<UUID> allPermIds = new LinkedHashSet<UUID>();
        allPermIds.addAll(onlineUuids);
        allPermIds.addAll(perms.getExplicitCoHosts());
        allPermIds.addAll(perms.getKnownNames().keySet());
        for (UUID id : allPermIds) {
            String name = manager.getDisplayNameForUuid(id);
            GameProfile gp = new GameProfile(id, name);
            int opLevel = server.getPermissionLevel(gp);
            boolean isIntegrated = !server.isDedicated() && server.isHost(gp);
            PermissionManager.ActorContext targetCtx = new PermissionManager.ActorContext(
                    id,
                    name,
                    opLevel,
                    false,
                    isIntegrated,
                    server.isDedicated(),
                    manager.getServerConfig().mainHost
            );
            if (perms.isCoHost(targetCtx)) {
                CoHostPermissions coPerms = perms.getEffectiveCoHostPermissions(id);
                GuiSyncData.CoHostRow row = new GuiSyncData.CoHostRow();
                row.name = name;
                row.changeSettings = coPerms.has(HostPermission.CHANGE_SETTINGS);
                row.assignTeams = coPerms.has(HostPermission.ASSIGN_TEAMS);
                row.startMatch = coPerms.has(HostPermission.START_MATCH);
                row.pauseResume = coPerms.has(HostPermission.PAUSE_RESUME);
                row.reset = coPerms.has(HostPermission.RESET);
                data.coHosts.add(row);
            }
        }
        Collections.sort(data.coHosts, new Comparator<GuiSyncData.CoHostRow>() {
            @Override
            public int compare(GuiSyncData.CoHostRow a, GuiSyncData.CoHostRow b) {
                return String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name);
            }
        });

        try {
            List<String> presetNames = manager.getPresetManager().list();
            Collections.sort(presetNames, String.CASE_INSENSITIVE_ORDER);
            data.presets.addAll(presetNames);
        } catch (IOException ex) {
            TopManhuntMod.LOGGER.warn("Failed to list presets for GUI sync", ex);
        }

        data.feedbackKey = feedbackKey == null ? "" : feedbackKey;
        if (feedbackArgs != null) {
            data.feedbackArgs.addAll(feedbackArgs);
        }
        data.feedbackError = feedbackError;
        return data;
    }

    private static String resolveName(Map<UUID, String> displayNames, TeamManager teams, UUID id) {
        if (displayNames != null) {
            String found = displayNames.get(id);
            if (found != null && !found.trim().isEmpty()) {
                return found;
            }
        }
        String known = teams.getKnownName(id);
        return known == null ? id.toString() : known;
    }

    private static String resolveMainHostDisplayName(MinecraftServer server, ManhuntManager manager) {
        PermissionManager perms = manager.getPermissions();
        if (perms.getMainHostUuid() != null) {
            return manager.getDisplayNameForUuid(perms.getMainHostUuid());
        }
        if (perms.getMainHostName() != null && !perms.getMainHostName().isEmpty()) {
            return perms.getMainHostName();
        }
        if (!server.isDedicated()) {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) {
                if (server.isHost(p.getGameProfile())) {
                    return p.getGameProfile().getName();
                }
            }
        }
        if (manager.getServerConfig().mainHost != null && !manager.getServerConfig().mainHost.isEmpty()) {
            return manager.getServerConfig().mainHost;
        }
        return "Op level 4 (auto)";
    }
}
