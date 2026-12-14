package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.core.DisconnectPenaltyTracker;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchRuntimeData;
import com.artgreygod.topmanhunt.core.TeamManager;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DisconnectPenaltyTrackerTest {
    @Test
    void gracePeriodPenaltyCadenceReconnectAndPersistence() {
        TeamManager teams = new TeamManager();
        UUID r1 = UUID.randomUUID();
        UUID h1 = UUID.randomUUID();
        teams.setTeam(r1, "Steve", ManhuntTeam.RUNNER);
        teams.setTeam(h1, "Dream", ManhuntTeam.HUNTER);

        ManhuntSettings settings = new ManhuntSettings();
        settings.livesRunner = 2;
        settings.disconnectPenaltyEnabled = true;
        settings.disconnectPenaltyGraceMinutes = 5;
        settings.disconnectPenaltyMinutesPerLife = 5;

        MatchRuntimeData runtime = new MatchRuntimeData();
        runtime.initializeForStart(teams, settings);

        DisconnectPenaltyTracker tracker = new DisconnectPenaltyTracker();
        tracker.onRunnerDisconnect(r1, "Steve");
        assertTrue(tracker.isTrackedOffline(r1));
        assertEquals(Collections.singletonList("Steve"), tracker.getOfflineRunnerNames());

        // 5 minutes grace (6000 ticks) + 4m59s (5980 ticks) = 11980 ticks -> no penalty yet
        for (int i = 0; i < 11999; i++) {
            assertTrue(tracker.tick(settings, runtime, teams, 100L).isEmpty());
        }
        assertEquals(2, runtime.getLives(r1));

        // Reconnect resets offline timer before first penalty
        assertTrue(tracker.onRunnerReconnect(r1));
        assertFalse(tracker.isTrackedOffline(r1));
        tracker.onRunnerDisconnect(r1, "Steve");

        // Advance 10 minutes (12000 ticks) -> 1st penalty at tick 12000
        List<DisconnectPenaltyTracker.PenaltyEvent> first = Collections.emptyList();
        for (int i = 0; i < 12000; i++) {
            List<DisconnectPenaltyTracker.PenaltyEvent> ev = tracker.tick(settings, runtime, teams, 200L);
            if (!ev.isEmpty()) {
                first = ev;
            }
        }
        assertEquals(1, first.size());
        assertEquals(1, first.get(0).getDeathOutcome().getRemainingLives());
        assertFalse(first.get(0).getDeathOutcome().isNewlyEliminated());

        // Serialize mid-disconnect and reload
        DisconnectPenaltyTracker reloaded = DisconnectPenaltyTracker.fromJson(tracker.toJson());
        assertTrue(reloaded.isTrackedOffline(r1));

        // Advance another 5 minutes (6000 ticks) -> 2nd penalty eliminates runner
        List<DisconnectPenaltyTracker.PenaltyEvent> second = Collections.emptyList();
        for (int i = 0; i < 6000; i++) {
            List<DisconnectPenaltyTracker.PenaltyEvent> ev = reloaded.tick(settings, runtime, teams, 200L);
            if (!ev.isEmpty()) {
                second = ev;
            }
        }
        assertEquals(1, second.size());
        assertEquals(0, second.get(0).getDeathOutcome().getRemainingLives());
        assertTrue(second.get(0).getDeathOutcome().isNewlyEliminated());
        assertTrue(second.get(0).getDeathOutcome().isAllRunnersEliminated());
        assertFalse(reloaded.isTrackedOffline(r1));
    }

    @Test
    void disabledPenaltyTracksOfflineNameWithoutDeductingLives() {
        TeamManager teams = new TeamManager();
        UUID r1 = UUID.randomUUID();
        teams.setTeam(r1, "Steve", ManhuntTeam.RUNNER);

        ManhuntSettings settings = new ManhuntSettings();
        settings.livesRunner = 3;
        settings.disconnectPenaltyEnabled = false;

        MatchRuntimeData runtime = new MatchRuntimeData();
        runtime.initializeForStart(teams, settings);

        DisconnectPenaltyTracker tracker = new DisconnectPenaltyTracker();
        tracker.onRunnerDisconnect(r1, "Steve");

        for (int i = 0; i < 25000; i++) {
            assertTrue(tracker.tick(settings, runtime, teams, 0L).isEmpty());
        }
        assertEquals(3, runtime.getLives(r1));
        assertTrue(tracker.isTrackedOffline(r1));
    }
}
