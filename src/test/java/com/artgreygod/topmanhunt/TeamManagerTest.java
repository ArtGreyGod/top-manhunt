package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.TeamManager;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamManagerTest {
    @Test
    void midMatchOnlyAllowsSpectatorToBecomeHunter() {
        TeamManager tm = new TeamManager();
        UUID runner = UUID.randomUUID();
        UUID lateJoiner = UUID.randomUUID();

        assertTrue(tm.setTeamForMatchState(runner, "Runner1", ManhuntTeam.RUNNER, MatchState.LOBBY).isOk());
        assertEquals(ManhuntTeam.SPECTATOR, tm.getTeam(lateJoiner));

        assertFalse(tm.setTeamForMatchState(lateJoiner, "Late", ManhuntTeam.RUNNER, MatchState.RUNNING).isOk());
        assertTrue(tm.setTeamForMatchState(lateJoiner, "Late", ManhuntTeam.HUNTER, MatchState.RUNNING).isOk());
        assertFalse(tm.setTeamForMatchState(runner, "Runner1", ManhuntTeam.SPECTATOR, MatchState.RUNNING).isOk());
        assertFalse(tm.setTeamForMatchState(lateJoiner, "Late", ManhuntTeam.SPECTATOR, MatchState.ENDED).isOk());
    }

    @Test
    void requestsAndRandomizeRespectExclusionsAndLobbyState() {
        TeamManager tm = new TeamManager();
        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();
        UUID excluded = UUID.randomUUID();

        assertFalse(tm.requestTeam(p1, "P1", ManhuntTeam.RUNNER, MatchState.RUNNING).isOk());
        assertTrue(tm.requestTeam(p1, "P1", ManhuntTeam.RUNNER, MatchState.LOBBY).isOk());
        assertTrue(tm.acceptRequest(p1, MatchState.LOBBY).isOk());
        assertEquals(ManhuntTeam.RUNNER, tm.getTeam(p1));

        tm.setExcludedFromRandomize(excluded, "SpecOnly", true);

        Map<UUID, String> names = new LinkedHashMap<UUID, String>();
        names.put(p1, "P1");
        names.put(p2, "P2");
        names.put(p3, "P3");
        names.put(excluded, "SpecOnly");
        List<UUID> online = Arrays.asList(p1, p2, p3, excluded);

        assertFalse(tm.randomize(online, names, 3, new Random(42L), MatchState.LOBBY).isOk());
        assertTrue(tm.randomize(online, names, 1, new Random(42L), MatchState.LOBBY).isOk());

        assertEquals(1, tm.getPlayersOnTeam(ManhuntTeam.RUNNER).size());
        assertEquals(2, tm.getPlayersOnTeam(ManhuntTeam.HUNTER).size());
        assertEquals(ManhuntTeam.SPECTATOR, tm.getTeam(excluded));
        assertTrue(tm.hasMinimumTeams());

        TeamManager reloaded = TeamManager.fromJson(tm.toJson());
        assertEquals(1, reloaded.getPlayersOnTeam(ManhuntTeam.RUNNER).size());
        assertEquals(2, reloaded.getPlayersOnTeam(ManhuntTeam.HUNTER).size());
        assertTrue(reloaded.isExcludedFromRandomize(excluded));
    }
}
