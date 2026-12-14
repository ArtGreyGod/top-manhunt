package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.DeathRecord;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchRuntimeData;
import com.artgreygod.topmanhunt.core.TeamManager;
import com.artgreygod.topmanhunt.core.WinOutcome;
import com.artgreygod.topmanhunt.core.WinReason;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchRuntimeDataTest {
    @Test
    void livesOverridesEliminationAndMultiRunnerWinChecks() {
        TeamManager teams = new TeamManager();
        UUID r1 = UUID.randomUUID();
        UUID r2 = UUID.randomUUID();
        UUID h1 = UUID.randomUUID();
        teams.setTeam(r1, "Steve", ManhuntTeam.RUNNER);
        teams.setTeam(r2, "Alex", ManhuntTeam.RUNNER);
        teams.setTeam(h1, "Dream", ManhuntTeam.HUNTER);

        ManhuntSettings settings = new ManhuntSettings();
        settings.livesRunner = 3;
        settings.setLifeOverride("Steve", Integer.valueOf(2));

        MatchRuntimeData runtime = new MatchRuntimeData();
        runtime.initializeForStart(teams, settings);

        assertEquals(2, runtime.getLives(r1));
        assertEquals(3, runtime.getLives(r2));
        assertTrue(runtime.hasLivingRunner(teams));

        MatchRuntimeData.DeathOutcome d1 = runtime.recordRunnerDeath(
                r1, "Steve", 200L, h1, "Dream", "slain by Dream", teams);
        assertEquals(1, d1.getRemainingLives());
        assertFalse(d1.isNewlyEliminated());
        assertFalse(d1.isAllRunnersEliminated());

        MatchRuntimeData.DeathOutcome d2 = runtime.recordRunnerDeath(
                r1, "Steve", 400L, h1, "Dream", "slain by Dream", teams);
        assertEquals(0, d2.getRemainingLives());
        assertTrue(d2.isNewlyEliminated());
        assertFalse(d2.isAllRunnersEliminated());
        assertTrue(runtime.isEliminated(r1));
        assertTrue(runtime.hasLivingRunner(teams));
        assertEquals(Integer.valueOf(2), runtime.getHunterKills().get(h1));

        // Second runner dies 3 times -> all eliminated
        runtime.recordRunnerDeath(r2, "Alex", 500L, null, "", "fell from a high place", teams);
        runtime.recordRunnerDeath(r2, "Alex", 600L, null, "", "drowned", teams);
        MatchRuntimeData.DeathOutcome finalDeath = runtime.recordRunnerDeath(
                r2, "Alex", 700L, h1, "Dream", "slain by Dream", teams);
        assertTrue(finalDeath.isNewlyEliminated());
        assertTrue(finalDeath.isAllRunnersEliminated());
        assertFalse(runtime.hasLivingRunner(teams));
    }

    @Test
    void invulnerabilityTimeLimitSpectatorModeAndPersistence() {
        ManhuntSettings settings = new ManhuntSettings();
        settings.timeLimitEnabled = true;
        settings.timeLimitMinutes = 90;
        settings.spectatorDefaultMode = SettingEnums.SpectatorMode.LOCKED;
        settings.spectatorAllowSecondaryMode = false;

        MatchRuntimeData runtime = new MatchRuntimeData();
        assertFalse(runtime.isTimeLimitReached(90L * 60L * 20L - 1L, settings));
        assertTrue(runtime.isTimeLimitReached(90L * 60L * 20L, settings));

        UUID player = UUID.randomUUID();
        runtime.grantInvulnerability(player, 10);
        for (int i = 0; i < 199; i++) {
            runtime.tickActiveTimers();
            assertTrue(runtime.isInvulnerable(player));
        }
        runtime.tickActiveTimers();
        assertFalse(runtime.isInvulnerable(player));

        runtime.grantInvulnerability(player, 10);
        runtime.clearInvulnerability(player);
        assertFalse(runtime.isInvulnerable(player));

        runtime.setSavedDoDaylightCycle(Boolean.TRUE);
        runtime.setActiveCenter(1200, -3400);
        runtime.setMatchSpawn(1210, 72, -3390);

        runtime.setSpectatorModeOverride(player, SettingEnums.SpectatorMode.FREE);
        assertEquals(SettingEnums.SpectatorMode.LOCKED, runtime.getSpectatorMode(player, settings));
        settings.spectatorAllowSecondaryMode = true;
        assertEquals(SettingEnums.SpectatorMode.FREE, runtime.getSpectatorMode(player, settings));

        runtime.recordDragonKill("Steve");
        runtime.recordWin(WinOutcome.RUNNERS_WIN, WinReason.DRAGON_KILLED);

        MatchRuntimeData reloaded = MatchRuntimeData.fromJson(runtime.toJson());
        assertEquals("Steve", reloaded.getDragonKiller());
        assertEquals(WinOutcome.RUNNERS_WIN, reloaded.getWinOutcome());
        assertEquals(WinReason.DRAGON_KILLED, reloaded.getWinReason());
        assertEquals(Boolean.TRUE, reloaded.getSavedDoDaylightCycle());
        assertTrue(reloaded.hasActiveCenter());
        assertEquals(1200, reloaded.getActiveCenterX());
        assertEquals(-3400, reloaded.getActiveCenterZ());
        assertTrue(reloaded.hasMatchSpawn());
        assertEquals(1210, reloaded.getMatchSpawnX());
        assertEquals(72, reloaded.getMatchSpawnY());
        assertEquals(-3390, reloaded.getMatchSpawnZ());
        assertEquals(SettingEnums.SpectatorMode.FREE, reloaded.getSpectatorMode(player, settings));

        reloaded.clearForReset();
        assertNull(reloaded.getSavedDoDaylightCycle());
        assertFalse(reloaded.hasActiveCenter());
        assertFalse(reloaded.hasMatchSpawn());
        assertNull(reloaded.getWinOutcome());
        assertEquals(WinReason.NONE, reloaded.getWinReason());
        assertEquals("", reloaded.getDragonKiller());

        assertEquals("02:05", DeathRecord.formatTimestamp(125L * 20L));
        assertEquals("1:01:05", DeathRecord.formatTimestamp(3665L * 20L));
    }
}
