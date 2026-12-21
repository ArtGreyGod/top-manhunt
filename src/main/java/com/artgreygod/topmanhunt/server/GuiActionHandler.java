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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Handles C2S GUI actions on the dedicated/integrated server with full permission and state validation.
 */
public final class GuiActionHandler {
    /** A localized feedback message: translation key plus arguments (see GuiText#resolveArg on the client). */
    static final class Outcome {
        final String key;
        final List<String> args;
        final boolean error;

        Outcome(boolean error, String key, String... args) {
            this.key = key;
            this.args = new ArrayList<String>(Arrays.asList(args));
            this.error = error;
        }

        static Outcome ok(String key, String... args) {
            return new Outcome(false, key, args);
        }

        static Outcome fail(String key, String... args) {
            return new Outcome(true, key, args);
        }
    }

    private static final String SEP = "\u001F";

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
        GuiSyncData reply = SyncPacketBuilder.buildGuiSync(server, manager, player, outcome.key, outcome.args, outcome.error);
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
                return Outcome.fail("top-manhunt.gui.fb.unknown_setting", arg1);
            }
            if (!manager.canEditSetting(source, arg1)) {
                return SettingsRegistry.isMainHostOnly(arg1)
                        ? Outcome.fail("top-manhunt.gui.fb.main_host_only_setting", "$setting:" + arg1)
                        : Outcome.fail("top-manhunt.gui.fb.no_permission.settings");
            }
            if (!state.isSettingsEditable()) {
                return Outcome.fail("top-manhunt.gui.fb.settings_locked");
            }
            SettingsRegistry.SetResult res = SettingsRegistry.set(manager.getSettings(), arg1, arg2);
            if (!res.isOk()) {
                return Outcome.fail("top-manhunt.gui.fb.invalid_value", "$setting:" + arg1, res.getValueOrError());
            }
            if (arg1.startsWith("friendlyFire.") || "nametags.hideEnemy".equals(arg1)) {
                manager.syncScoreboardRulesAndTeams();
            }
            String labelArg = "$setting:" + arg1;
            String valueArg = "$value:" + arg1 + "=" + res.getValueOrError();
            Outcome result = Outcome.ok("top-manhunt.gui.fb.setting_updated", labelArg, valueArg);
            if (arg1.startsWith("center.") || arg1.startsWith("border.")) {
                if (manager.getSettings().borderType == SettingEnums.BorderType.OFF) {
                    manager.getWorldBorderManager().restoreVanillaBorders(server);
                }
                BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().checkCurrentSetup(server, manager);
                if (check.isWarning()) {
                    result = Outcome.fail("top-manhunt.gui.fb.setting_updated_warn", labelArg, valueArg, describeStrongholdShort(check));
                }
            }
            manager.saveWorldData();
            return result;
        }

        if ("TEAM_SET".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.teams");
            }
            ManhuntTeam targetTeam = ManhuntTeam.fromKey(arg2);
            if (targetTeam == null) {
                return Outcome.fail("top-manhunt.gui.fb.unknown_team", arg2);
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return Outcome.fail("top-manhunt.error.player_not_found", arg1);
            }
            boolean midMatchLateHunter = state.isActiveMatch()
                    && manager.getTeams().getTeam(target.getUuid()) == ManhuntTeam.SPECTATOR
                    && targetTeam == ManhuntTeam.HUNTER;
            TeamManager.OperationResult op = manager.getTeams().setTeamForMatchState(target.getUuid(), target.getName(), targetTeam, state);
            if (!op.isOk()) {
                return describeTeamError(op.getErrorKey());
            }
            manager.syncPlayerScoreboardTeam(target.getUuid(), target.getName());
            if (midMatchLateHunter) {
                ServerPlayerEntity onlineTarget = server.getPlayerManager().getPlayer(target.getUuid());
                if (onlineTarget != null) {
                    manager.onLateHunterAdded(onlineTarget);
                }
            }
            manager.saveWorldData();
            return Outcome.ok("top-manhunt.gui.fb.team_assigned", target.getName(), "$team:" + targetTeam.name());
        }

        if ("TEAM_RANDOMIZE".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.teams");
            }
            int runnerCount;
            try {
                runnerCount = Integer.parseInt(arg1.trim());
            } catch (NumberFormatException ex) {
                return Outcome.fail("top-manhunt.error.invalid_runner_count");
            }
            if (runnerCount < 1) {
                return Outcome.fail("top-manhunt.error.invalid_runner_count");
            }
            TeamManager.OperationResult op = manager.randomizeTeams(runnerCount);
            if (!op.isOk()) {
                return describeTeamError(op.getErrorKey());
            }
            return Outcome.ok("top-manhunt.gui.fb.teams_randomized", Integer.toString(runnerCount));
        }

        if ("TEAM_REQUEST".equals(actionType)) {
            ManhuntTeam requested = ManhuntTeam.fromKey(arg1);
            TeamManager.OperationResult op = manager.getTeams().requestTeam(player.getUuid(), actorName, requested, state);
            if (!op.isOk()) {
                return describeTeamError(op.getErrorKey());
            }
            for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
                if (manager.hasPermission(other.getCommandSource(), HostPermission.ASSIGN_TEAMS)) {
                    other.sendMessage(new TranslatableText("top-manhunt.command.team.request.notify",
                            actorName, requested.getKey(), actorName).formatted(Formatting.AQUA), false);
                }
            }
            manager.saveWorldData();
            return Outcome.ok("top-manhunt.gui.fb.team_requested", "$team:" + requested.name());
        }

        if ("TEAM_ACCEPT".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.ASSIGN_TEAMS)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.teams");
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return Outcome.fail("top-manhunt.error.player_not_found", arg1);
            }
            TeamManager.OperationResult op = manager.getTeams().acceptRequest(target.getUuid(), state);
            if (!op.isOk()) {
                return describeTeamError(op.getErrorKey());
            }
            manager.syncPlayerScoreboardTeam(target.getUuid(), target.getName());
            manager.saveWorldData();
            return Outcome.ok("top-manhunt.gui.fb.request_accepted", target.getName());
        }

        if ("START".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.START_MATCH)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.start");
            }
            ManhuntManager.StartMatchResult res = manager.startMatchDetailed();
            if (!res.isOk()) {
                return describeStartFailure(server, manager);
            }
            return Outcome.ok("top-manhunt.gui.fb.match_started");
        }

        if ("PAUSE".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.PAUSE_RESUME)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.pause");
            }
            if (!manager.pauseMatch("Paused by " + actorName)) {
                return Outcome.fail("top-manhunt.error.cannot_pause");
            }
            return Outcome.ok("top-manhunt.gui.fb.match_paused");
        }

        if ("RESUME".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.PAUSE_RESUME)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.pause");
            }
            if (!manager.resumeMatch(actorName)) {
                return Outcome.fail("top-manhunt.error.cannot_resume");
            }
            return Outcome.ok("top-manhunt.gui.fb.match_resuming");
        }

        if ("END".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return Outcome.fail("top-manhunt.gui.fb.main_host_only.end");
            }
            if (!manager.endMatch()) {
                return Outcome.fail("top-manhunt.error.cannot_end");
            }
            return Outcome.ok("top-manhunt.gui.fb.match_ended");
        }

        if ("REGEN_WORLD".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return Outcome.fail("top-manhunt.gui.fb.main_host_only.regen");
            }
            String error = manager.requestWorldRegeneration(null, actorName);
            if (error != null) {
                return Outcome.fail(error);
            }
            return Outcome.ok("top-manhunt.gui.fb.regen_started");
        }

        if ("RESET".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.RESET)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.reset");
            }
            manager.resetMatch();
            return Outcome.ok("top-manhunt.gui.fb.match_reset");
        }

        if ("BORDER_CHECK".equals(actionType)) {
            PermissionManager.ActorContext actor = manager.buildActorContext(source);
            if (!manager.getPermissions().isMainHost(actor) && !manager.getPermissions().isCoHost(actor)) {
                return Outcome.fail("top-manhunt.gui.fb.hosts_only");
            }
            BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().checkCurrentSetup(server, manager);
            return describeStrongholdFull(check);
        }

        if ("PRESET_SAVE".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.settings");
            }
            try {
                manager.getPresetManager().save(arg1, manager.getSettings());
                return Outcome.ok("top-manhunt.gui.fb.preset_saved", arg1.trim());
            } catch (IllegalArgumentException | IOException ex) {
                return Outcome.fail("top-manhunt.gui.fb.preset_error", String.valueOf(ex.getMessage()));
            }
        }

        if ("PRESET_LOAD".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.settings");
            }
            if (!state.isSettingsEditable()) {
                return Outcome.fail("top-manhunt.gui.fb.settings_locked");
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
                    return Outcome.fail("top-manhunt.gui.fb.preset_loaded_warn", arg1.trim(), describeStrongholdShort(check));
                }
                return Outcome.ok("top-manhunt.gui.fb.preset_loaded", arg1.trim());
            } catch (IllegalArgumentException | IOException ex) {
                return Outcome.fail("top-manhunt.gui.fb.preset_error", String.valueOf(ex.getMessage()));
            }
        }

        if ("PRESET_DELETE".equals(actionType)) {
            if (!manager.hasPermission(source, HostPermission.CHANGE_SETTINGS)) {
                return Outcome.fail("top-manhunt.gui.fb.no_permission.settings");
            }
            try {
                boolean deleted = manager.getPresetManager().delete(arg1);
                return deleted
                        ? Outcome.ok("top-manhunt.gui.fb.preset_deleted", arg1.trim())
                        : Outcome.fail("top-manhunt.command.preset.not_found", arg1.trim());
            } catch (IllegalArgumentException | IOException ex) {
                return Outcome.fail("top-manhunt.gui.fb.preset_error", String.valueOf(ex.getMessage()));
            }
        }

        if ("COHOST_ADD".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return Outcome.fail("top-manhunt.gui.fb.main_host_only.cohosts");
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return Outcome.fail("top-manhunt.error.player_not_found", arg1);
            }
            if (manager.isTargetMainHost(target)) {
                return Outcome.fail("top-manhunt.error.target_is_main_host");
            }
            manager.getPermissions().addCoHost(target.getUuid(), target.getName());
            manager.saveWorldData();
            return Outcome.ok("top-manhunt.command.cohost.add.success", target.getName());
        }

        if ("COHOST_REMOVE".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return Outcome.fail("top-manhunt.gui.fb.main_host_only.cohosts");
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return Outcome.fail("top-manhunt.error.player_not_found", arg1);
            }
            if (manager.isTargetMainHost(target)) {
                return Outcome.fail("top-manhunt.error.target_is_main_host");
            }
            boolean removed = manager.getPermissions().removeCoHost(
                    target.getUuid(), target.getName(), target.getVanillaOpLevel() >= 2);
            manager.saveWorldData();
            return removed
                    ? Outcome.ok("top-manhunt.command.cohost.remove.success", target.getName())
                    : Outcome.fail("top-manhunt.error.not_a_cohost", target.getName());
        }

        if ("COHOST_PERM".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return Outcome.fail("top-manhunt.gui.fb.main_host_only.cohosts");
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return Outcome.fail("top-manhunt.error.player_not_found", arg1);
            }
            if (manager.isTargetMainHost(target)) {
                return Outcome.fail("top-manhunt.error.target_is_main_host");
            }
            HostPermission perm = HostPermission.fromKey(arg2);
            if (perm == null) {
                return Outcome.fail("top-manhunt.gui.fb.unknown_permission", arg2);
            }
            boolean allowed = "true".equalsIgnoreCase(arg3);
            manager.getPermissions().setCoHostPermission(target.getUuid(), target.getName(), perm, allowed);
            manager.saveWorldData();
            return Outcome.ok("top-manhunt.gui.fb.cohost_permission", target.getName(), "$perm:" + perm.getKey(), "$bool:" + allowed);
        }

        if ("HOST_TRANSFER".equals(actionType)) {
            if (!manager.isMainHost(source)) {
                return Outcome.fail("top-manhunt.gui.fb.main_host_only.transfer");
            }
            ManhuntManager.ResolvedPlayer target = manager.resolvePlayer(arg1);
            if (target == null) {
                return Outcome.fail("top-manhunt.error.player_not_found", arg1);
            }
            manager.getPermissions().transferMainHost(target.getUuid(), target.getName());
            manager.saveWorldData();
            return Outcome.ok("top-manhunt.command.host.transfer.success", target.getName());
        }

        return Outcome.fail("top-manhunt.gui.fb.unknown_action", actionType);
    }

    private static Outcome describeTeamError(String errorKey) {
        if (errorKey == null || !errorKey.startsWith("top-manhunt.")) {
            return Outcome.fail("top-manhunt.gui.fb.operation_failed");
        }
        return Outcome.fail(errorKey);
    }

    private static Outcome describeStartFailure(MinecraftServer server, ManhuntManager manager) {
        if (manager.getStateMachine().getState() != MatchState.LOBBY) {
            return Outcome.fail("top-manhunt.error.cannot_start");
        }
        if (!manager.getTeams().hasMinimumTeams()) {
            return Outcome.fail("top-manhunt.error.need_runner_and_hunter");
        }
        BorderMath.StrongholdCheckResult check = manager.getWorldBorderManager().getLastStrongholdCheck();
        if (manager.getSettings().centerMode == SettingEnums.CenterMode.RANDOM) {
            return Outcome.fail("top-manhunt.error.random_center_failed", "50");
        }
        if (check != null && check.isBlocking() && !manager.getSettings().borderAllowStartWithoutStronghold) {
            return Outcome.fail("top-manhunt.gui.fb.start_blocked", describeStrongholdShort(check));
        }
        return Outcome.fail("top-manhunt.error.cannot_start");
    }

    /** Returns a nested-translation argument ({@code $tr:key␟args}) describing a stronghold warning. */
    private static String describeStrongholdShort(BorderMath.StrongholdCheckResult check) {
        String dist = Long.toString(Math.round(check.getDistanceFromCenter()));
        if (check.getStatus() == BorderMath.StrongholdStatus.WARNING_NO_STRONGHOLD_IN_WORLD) {
            return "$tr:top-manhunt.gui.stronghold.short.none";
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.WARNING_OUTSIDE_BORDER) {
            return "$tr:top-manhunt.gui.stronghold.short.outside" + SEP + dist;
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.WARNING_TOO_FAR_OFF_BORDER) {
            return "$tr:top-manhunt.gui.stronghold.short.far" + SEP + dist;
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.RANDOM_DEFERRED) {
            return "$tr:top-manhunt.gui.stronghold.short.random";
        }
        return "$tr:top-manhunt.gui.stronghold.short.ok" + SEP + dist;
    }

    private static Outcome describeStrongholdFull(BorderMath.StrongholdCheckResult check) {
        if (check == null) {
            return Outcome.fail("top-manhunt.gui.fb.stronghold.unavailable");
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.RANDOM_DEFERRED) {
            return Outcome.ok("top-manhunt.gui.fb.stronghold.random");
        }
        if (!check.isStrongholdFound()) {
            return Outcome.fail("top-manhunt.gui.fb.stronghold.none");
        }
        String x = Integer.toString(check.getStrongholdX());
        String z = Integer.toString(check.getStrongholdZ());
        String dist = Long.toString(Math.round(check.getDistanceFromCenter()));
        if (check.getStatus() == BorderMath.StrongholdStatus.OK) {
            return Outcome.ok("top-manhunt.gui.fb.stronghold.ok", x, z, dist);
        }
        if (check.getStatus() == BorderMath.StrongholdStatus.WARNING_OUTSIDE_BORDER) {
            return Outcome.fail("top-manhunt.gui.fb.stronghold.outside", x, z, dist);
        }
        return Outcome.fail("top-manhunt.gui.fb.stronghold.far", x, z, dist);
    }
}
