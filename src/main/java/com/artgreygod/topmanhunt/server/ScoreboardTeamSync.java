package com.artgreygod.topmanhunt.server;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.TeamManager;
import net.minecraft.scoreboard.AbstractTeam;
import net.minecraft.scoreboard.ServerScoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.util.Formatting;

public final class ScoreboardTeamSync {
    private ScoreboardTeamSync() {
    }

    public static void ensureTeamsAndRules(MinecraftServer server, ManhuntSettings settings) {
        ServerScoreboard scoreboard = server.getScoreboard();
        AbstractTeam.VisibilityRule visibility = settings.nametagsHideEnemy
                ? AbstractTeam.VisibilityRule.HIDE_FOR_OTHER_TEAMS
                : AbstractTeam.VisibilityRule.ALWAYS;

        Team runners = getOrCreateTeam(scoreboard, ManhuntTeam.RUNNER.getScoreboardTeamName());
        runners.setDisplayName(new LiteralText("Runners"));
        runners.setColor(Formatting.GREEN);
        runners.setFriendlyFireAllowed(settings.friendlyFireRunners);
        runners.setNameTagVisibilityRule(visibility);

        Team hunters = getOrCreateTeam(scoreboard, ManhuntTeam.HUNTER.getScoreboardTeamName());
        hunters.setDisplayName(new LiteralText("Hunters"));
        hunters.setColor(Formatting.RED);
        hunters.setFriendlyFireAllowed(settings.friendlyFireHunters);
        hunters.setNameTagVisibilityRule(visibility);

        Team spectators = getOrCreateTeam(scoreboard, ManhuntTeam.SPECTATOR.getScoreboardTeamName());
        spectators.setDisplayName(new LiteralText("Spectators"));
        spectators.setColor(Formatting.GRAY);
        spectators.setFriendlyFireAllowed(false);
        spectators.setNameTagVisibilityRule(AbstractTeam.VisibilityRule.ALWAYS);
    }

    public static void syncPlayer(MinecraftServer server, ManhuntSettings settings, String playerName, ManhuntTeam team) {
        if (playerName == null || playerName.trim().isEmpty()) {
            return;
        }
        ensureTeamsAndRules(server, settings);
        ServerScoreboard scoreboard = server.getScoreboard();
        Team targetTeam = scoreboard.getTeam(team.getScoreboardTeamName());
        if (targetTeam != null) {
            scoreboard.addPlayerToTeam(playerName, targetTeam);
        }
    }

    public static void removePlayerFromManhuntTeams(MinecraftServer server, String playerName) {
        if (playerName == null || playerName.trim().isEmpty()) {
            return;
        }
        ServerScoreboard scoreboard = server.getScoreboard();
        Team current = scoreboard.getPlayerTeam(playerName);
        if (current != null && current.getName().startsWith("topmh_")) {
            scoreboard.removePlayerFromTeam(playerName, current);
        }
    }

    public static void syncAllOnlinePlayers(MinecraftServer server, TeamManager teams, ManhuntSettings settings) {
        ensureTeamsAndRules(server, settings);
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            ManhuntTeam team = teams.getTeam(player.getUuid());
            syncPlayer(server, settings, player.getEntityName(), team);
        }
    }

    private static Team getOrCreateTeam(ServerScoreboard scoreboard, String name) {
        Team team = scoreboard.getTeam(name);
        if (team == null) {
            team = scoreboard.addTeam(name);
        }
        return team;
    }
}
