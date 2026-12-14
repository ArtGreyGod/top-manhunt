package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.core.BorderMath;
import com.artgreygod.topmanhunt.core.HostPermission;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.PermissionManager;
import com.artgreygod.topmanhunt.core.TeamManager;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import com.artgreygod.topmanhunt.net.ManhuntPackets;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.TranslatableText;
import net.minecraft.util.Formatting;

import java.io.IOException;
import java.util.Locale;

/**
 * Handles C2S GUI actions on the dedicated/integrated server with full permission and state validation.
 */
public final class GuiActionHandler {
    private static final class Outcome {
        final String feedback;
        final boolean error;

        Outcome(String feedback, boolean error) {
            this.feedback = feedback;
            this.error = error;
        }
    }

    private GuiActionHandler() {
    }

    public static void handle(
            MinecraftServer server,
            ManhuntManager manager,
            ServerPlayerEntity player,
            String actionType,
            String arg1,
            String arg2,
            String arg3
    ) {
        if (server == null || manager == null || player == null || actionType == null) {
            return;
        }
        Outcome outcome = execute(server, manager, player, actionType, arg1, arg2, arg3);
        manager.syncHudToAll();
        GuiSyncData reply = SyncPacketBuilder.buildGuiSync(server, manager, player, outcome.feedback, outcome.error);
        ManhuntPackets.sendGuiSync(player, reply, false);
    }

    private static Outcome execute(
            MinecraftServer server,
            ManhuntManager manager,
            ServerPlayerEntity player,
            String actionType,
            String arg1,
            String arg2,
            String arg3
    ) {
        ServerCommandSource source = player.getCommandSource();
        String actorName = player.getGameProfile().getName();
        MatchState state = manager.getStateMachine().getState();

        if ("SET_SETTING".equals(actionType)) {
            if (!SettingsRegistry.hasKey(arg1)) {
                return new Outcome("Unknown setting: " + arg1, true);
            }
            if (!manager.canEditSetting(source, arg1)) {
                return new Outcome(SettingsRegistry.isMainHostOnly(arg1)
                        ? "Only the Main Host can change " + arg1
                        : "Missing permission to change settings.", true);
            }
            if (!state.isSettingsEditable()) {
                return new Outcome("Settings are locked during a match. Reset first.", true);
            }
            SettingsRegistry.SetResult res = SettingsRegistry.set(manager.getSettings(), arg1, arg2);
            if (!res.isOk()) {
                return new Outcome(res.getValueOrError(), true);
            }
            if (arg1.startsWith("friendlyFire.") || "nametags.hideEnemy".equals(arg1)) {
                manager.syncScoreboardRulesAndTeams();
            }
            String feedback = "Updated " + arg1 + " = " + res.getValueOrError();
            boolean warn = false;
            if (arg1.startsWith("center.") || arg1.startsWith("border.")) {
                if (manager.getSettings().borderType == SettingEnums.BorderType.OFF) {
                    manager.getWorldBorderManager().restoreVanillaBorders(server);
                }
                BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().checkCurrentSetup(server, manager);
                if (check.isWarning()) {
                    feedback = feedback + " (" + describeStrongholdShort(check) + ")";
                    warn = true;
                }
            }
            manager.saveWorldData();
            return new Outcome(feedback, warn);
        }

        if ("TEAM_SET".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
                return new Outcome("Missing permission to assign teams.", true);
            }
            ManhuntTeam targetTeam = ManhuntTeam.fromKey(arg2);
            if (targetTeam == null) {
                return new Outcome("Unknown team: " + arg2, true);
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return new Outcome("Player '" + arg1 + "' not found.", true);
            }
            boolean midMatchLateHunter = state.isActiveMatch()
                    && manager.getTeams().getTeam(target.getUuid()) == ManhuntTeam.SPECTATOR
                    && targetTeam == ManhuntTeam.HUNTER;
            TeamManager.OperationResult op = manager.getTeams().setTeamForMatchState(target.getUuid(), target.getName(), targetTeam, state);
            if (!op.isOk()) {
                return new Outcome(describeTeamError(op.getErrorKey()), true);
            }
            manager.syncPlayerScoreboardTeam(target.getUuid(), target.getName());
            if (midMatchLateHunter) {
                ServerPlayerEntity onlineTarget = server.getPlayerManager().getPlayer(target.getUuid());
                if (onlineTarget != null) {
                    manager.onLateHunterAdded(onlineTarget);
                }
            }
            manager.saveWorldData();
            return new Outcome("Assigned " + target.getName() + " to " + targetTeam.name() + ".", false);
        }

        if ("TEAM_RANDOMIZE".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
                return new Outcome("Missing permission to assign teams.", true);
            }
            int runnerCount;
            try {
                runnerCount = Integer.parseInt(arg1.trim());
            } catch (NumberFormatException ex) {
                return new Outcome("Invalid runner count: " + arg1, true);
            }
            if (runnerCount < 1) {
                return new Outcome("Runner count must be at least 1.", true);
            }
            TeamManager.OperationResult op = manager.randomizeTeams(runnerCount);
            if (!op.isOk()) {
                return new Outcome(describeTeamError(op.getErrorKey()), true);
            }
            return new Outcome("Randomized teams with " + runnerCount + " runner(s).", false);
        }

        if ("TEAM_REQUEST".equals(actionType)) {
            ManhuntTeam requested = ManhuntTeam.fromKey(arg1);
            TeamManager.OperationResult op = manager.getTeams().requestTeam(player.getUuid(), actorName, requested, state);
            if (!op.isOk()) {
                return new Outcome(describeTeamError(op.getErrorKey()), true);
            }
            for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
                if (manager.hasPermission(other.getCommandSource(), HostPermission.ASSIGN_TEAMS)) {
                    other.sendMessage(new TranslatableText("top-manhunt.command.team.request.notify",
                            actorName, requested.getKey(), actorName).formatted(Formatting.AQUA), false);
                }
            }
            manager.saveWorldData();
            return new Outcome("Requested to join " + requested.name() + ".", false);
        }

        if ("TEAM_ACCEPT".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
                return new Outcome("Missing permission to assign teams.", true);
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return new Outcome("Player '" + arg1 + "' not found.", true);
            }
            TeamManager.OperationResult op = manager.getTeams().acceptRequest(target.getUuid(), state);
            if (!op.isOk()) {
                return new Outcome(describeTeamError(op.getErrorKey()), true);
            }
            manager.syncPlayerScoreboardTeam(target.getUuid(), target.getName());
            manager.saveWorldData();
            return new Outcome("Accepted " + target.getName() + "'s team request.", false);
        }

        if ("START".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.START_MATCH)) {
                return new Outcome("Missing permission to start matches.", true);
            }
            ManhuntManager.StartMatchResult res = manager.startMatchDetailed();
            if (!res.isOk()) {
                return new Outcome(describeStartFailure(server, manager), true);
            }
            return new Outcome("Match started (" + manager.getStateMachine().getState().name() + ").", false);
        }

        if ("PAUSE".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.PAUSE_RESUME)) {
                return new Outcome("Missing permission to pause.", true);
            }
            if (!manager.pauseMatch("Paused by " + actorName)) {
                return new Outcome("Match can only be paused while active.", true);
            }
            return new Outcome("Match paused.", false);
        }

        if ("RESUME".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.PAUSE_RESUME)) {
                return new Outcome("Missing permission to resume.", true);
            }
            if (!manager.resumeMatch(actorName)) {
                return new Outcome("Match is not paused.", true);
            }
            return new Outcome("Match resuming...", false);
        }

        if ("END".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return new Outcome("Only the Main Host can end the match early.", true);
            }
            if (!manager.endMatch()) {
                return new Outcome("No active match to end.", true);
            }
            return new Outcome("Match ended early.", false);
        }

        if ("RESET".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.RESET)) {
                return new Outcome("Missing permission to reset.", true);
            }
            manager.resetMatch();
            return new Outcome("Match reset to LOBBY.", false);
        }

        if ("BORDER_CHECK".equals(actionType)) {
            PermissionManager.ActorContext actor = manager.buildActorContext(source);
            if (!manager.getPermissions().isMainHost(actor) && !manager.getPermissions().isCoHost(actor)) {
                return new Outcome("Only hosts can run the stronghold check.", true);
            }
            BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().checkCurrentSetup(server, manager);
            return new Outcome(describeStrongholdFull(check), check.isWarning());
        }

        if ("PRESET_SAVE".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
                return new Outcome("Missing permission to save presets.", true);
            }
            try {
                manager.getPresetManager().save(arg1, manager.getSettings());
                return new Outcome("Saved preset '" + arg1.trim() + "'.", false);
            } catch (IllegalArgumentException | IOException ex) {
                return new Outcome(ex.getMessage(), true);
            }
        }

        if ("PRESET_LOAD".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
                return new Outcome("Missing permission to load presets.", true);
            }
            if (!state.isSettingsEditable()) {
                return new Outcome("Settings are locked during a match. Reset first.", true);
            }
            try {
                ManhuntSettings loaded = manager.getPresetManager().load(arg1);
                manager.getWorldData().setSettings(loaded);
                manager.syncScoreboardRulesAndTeams();
                if (loaded.borderType == SettingEnums.BorderType.OFF) {
                    manager.getWorldBorderManager().restoreVanillaBorders(server);
                }
                BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().checkCurrentSetup(server, manager);
                manager.saveWorldData();
                if (check.isWarning()) {
                    return new Outcome("Loaded '" + arg1.trim() + "' (" + describeStrongholdShort(check) + ")", true);
                }
                return new Outcome("Loaded preset '" + arg1.trim() + "'.", false);
            } catch (IllegalArgumentException | IOException ex) {
                return new Outcome(ex.getMessage(), true);
            }
        }

        if ("PRESET_DELETE".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
                return new Outcome("Missing permission to delete presets.", true);
            }
            try {
                boolean deleted = manager.getPresetManager().delete(arg1);
                return deleted
                        ? new Outcome("Deleted preset '" + arg1.trim() + "'.", false)
                        : new Outcome("Preset '" + arg1.trim() + "' not found.", true);
            } catch (IllegalArgumentException | IOException ex) {
                return new Outcome(ex.getMessage(), true);
            }
        }

        if ("COHOST_ADD".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return new Outcome("Only the Main Host can manage co-hosts.", true);
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return new Outcome("Player '" + arg1 + "' not found.", true);
            }
            if (manager.isTargetMainHost(target)) {
                return new Outcome("Cannot modify co-host status on the Main Host.", true);
            }
            manager.getPermissions().addCoHost(target.getUuid(), target.getName());
            manager.saveWorldData();
            return new Outcome("Added " + target.getName() + " as a co-host.", false);
        }

        if ("COHOST_REMOVE".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return new Outcome("Only the Main Host can manage co-hosts.", true);
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return new Outcome("Player '" + arg1 + "' not found.", true);
            }
            if (manager.isTargetMainHost(target)) {
                return new Outcome("Cannot modify co-host status on the Main Host.", true);
            }
            boolean removed = manager.getPermissions().removeCoHost(
                    target.getUuid(), target.getName(), target.getVanillaOpLevel() >= 2);
            manager.saveWorldData();
            return removed
                    ? new Outcome("Removed co-host " + target.getName() + ".", false)
                    : new Outcome(target.getName() + " is not a co-host.", true);
        }

        if ("COHOST_PERM".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return new Outcome("Only the Main Host can change co-host permissions.", true);
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return new Outcome("Player '" + arg1 + "' not found.", true);
            }
            if (manager.isTargetMainHost(target)) {
                return new Outcome("Cannot modify co-host permissions on the Main Host.", true);
            }
            HostPermission perm = HostPermission.fromKey(arg2);
            if (perm == null) {
                return new Outcome("Unknown permission: " + arg2, true);
            }
            boolean allowed = "true".equalsIgnoreCase(arg3);
            manager.getPermissions().setCoHostPermission(target.getUuid(), target.getName(), perm, allowed);
            manager.saveWorldData();
            return new Outcome("Updated " + target.getName() + "." + perm.getKey() + " = " + allowed, false);
        }

        if ("HOST_TRANSFER".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return new Outcome("Only the Main Host can transfer Main Host.", true);
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return new Outcome("Player '" + arg1 + "' not found.", true);
            }
            manager.getPermissions().transferMainHost(target.getUuid(), target.getName());
            manager.saveWorldData();
            return new Outcome("Transferred Main Host to " + target.getName() + ".", false);
        }

        return new Outcome("Unknown action: " + actionType, true);
    }

    private static String describeTeamError(String errorKey) {
        if ("top-manhunt.error.lobby_only".equals(errorKey)) {
            return "Only allowed in LOBBY state.";
        }
        if ("top-manhunt.error.match_ended_reset_required".equals(errorKey)) {
            return "Match ended. Reset before changing teams.";
        }
        if ("top-manhunt.error.cannot_add_runner_mid_match".equals(errorKey)) {
            return "Players cannot be added as runners mid-match.";
        }
        if ("top-manhunt.error.team_locked_mid_match".equals(errorKey)) {
            return "Mid-match, only spectators can be added as hunters.";
        }
        if ("top-manhunt.error.no_pending_request".equals(errorKey)) {
            return "No pending request for that player.";
        }
        if ("top-manhunt.error.randomize_need_two_players".equals(errorKey)) {
            return "Need at least 2 players to randomize teams.";
        }
        if ("top-manhunt.error.randomize_too_many_runners".equals(errorKey)) {
            return "Runner count must be less than player count.";
        }
        return errorKey == null ? "Operation failed." : errorKey;
    }

    private static String describeStartFailure(MinecraftServer server, ManhuntManager manager) {
        if (manager.getStateMachine().getState() != MatchState.LOBBY) {
            return "Match can only start in LOBBY state.";
        }
        if (!manager.getTeams().hasMinimumTeams()) {
            return "Need at least 1 runner and 1 hunter to start.";
        }
        BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().getLastStrongholdCheck();
        if (manager.getSettings().centerMode == SettingEnums.CenterMode.RANDOM) {
            return "Could not find dry land with a stronghold after 50 random attempts.";
        }
        if (check != null && check.isBlocking() && !manager.getSettings().borderAllowStartWithoutStronghold) {
            return describeStrongholdShort(check);
        }
        return "Cannot start match in current state.";
    }

    private static String describeStrongholdShort(BorderMath.StrongholdCheckResult check) {
        if (check.getStatus() == BorderMath.StrongholdStatus.WARNING_NO_STRONGHOLD_IN_WORLD) {
            return "No stronghold found in world";
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.WARNING_OUTSIDE_BORDER) {
            return "Stronghold is ~" + Math.round(check.getDistanceFromCenter()) + " blocks out (outside border)";
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.WARNING_TOO_FAR_OFF_BORDER) {
            return "Stronghold is ~" + Math.round(check.getDistanceFromCenter()) + " blocks away (> 3000)";
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.RANDOM_DEFERRED) {
            return "Random center mode: stronghold reachable";
        }
        return "Stronghold OK (~" + Math.round(check.getDistanceFromCenter()) + " blocks)";
    }

    private static String describeStrongholdFull(BorderMath.StrongholdCheckResult check) {
        if (check == null) {
            return "Stronghold check unavailable.";
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.RANDOM_DEFERRED) {
            return String.format(Locale.ROOT, "Random center (%d-%d): stronghold reachable inside border.",
                    Integer.valueOf(check.getCheckedCenterX()), Integer.valueOf(check.getCheckedCenterZ()));
        }
        if (!check.isStrongholdFound()) {
            return "WARNING: No stronghold found in world!";
        }
        String coords = "(" + check.getStrongholdX() + ", " + check.getStrongholdZ() + ")";
        int dist = (int) Math.round(check.getDistanceFromCenter());
        if (check.getStatus() == BorderMath.StrongholdStatus.OK) {
            return "Stronghold OK at " + coords + " (" + dist + " blocks from center).";
        }
        return "WARNING: Stronghold at " + coords + " is " + dist + " blocks away (" + check.getStatus().name() + ").";
    }
}
