package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.core.CompassTrackerData;
import com.artgreygod.topmanhunt.core.DisconnectPenaltyTracker;
import com.artgreygod.topmanhunt.core.HudMath;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchRuntimeData;
import com.artgreygod.topmanhunt.core.MatchStateMachine;
import com.artgreygod.topmanhunt.core.SoftBorderTracker;
import com.artgreygod.topmanhunt.core.TeamManager;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import com.artgreygod.topmanhunt.net.HudSyncData;
import com.artgreygod.topmanhunt.server.SyncPacketBuilder;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class HudMathAndSyncTest {
    @Test
    void targetYawAndRelativeArrowAnglesMatchMinecraftAxes() {
        // Target due South (+Z): MC yaw = 0
        float southYaw = HudMath.computeTargetYawDegrees(0.0, 0.0, 0.0, 50.0);
        assertEquals(0.0f, southYaw, 0.01f);

        // Target due West (-X): MC yaw = +90
        float westYaw = HudMath.computeTargetYawDegrees(0.0, 0.0, -50.0, 0.0);
        assertEquals(90.0f, westYaw, 0.01f);

        // Target due East (+X): MC yaw = -90
        float eastYaw = HudMath.computeTargetYawDegrees(0.0, 0.0, 50.0, 0.0);
        assertEquals(-90.0f, eastYaw, 0.01f);

        // Player facing South (0) with target West (+90) -> arrow points right (+90)
        assertEquals(90.0f, HudMath.computeRelativeArrowAngle(westYaw, 0.0f), 0.01f);
        // Player facing West (+90) with target West (+90) -> arrow points straight up (0)
        assertEquals(0.0f, HudMath.computeRelativeArrowAngle(westYaw, 90.0f), 0.01f);
        // Player facing North (180) with target South (0) -> behind (180 or -180)
        assertEquals(180.0f, Math.abs(HudMath.computeRelativeArrowAngle(0.0f, 180.0f)), 0.01f);

        assertEquals("Overworld", HudMath.formatDimensionLabel("minecraft:overworld"));
        assertEquals("Nether", HudMath.formatDimensionLabel("minecraft:the_nether"));
        assertEquals("The End", HudMath.formatDimensionLabel("minecraft:the_end"));
    }

    @Test
    void hudSyncRedactsHiddenDataOnTheWire() {
        ManhuntSettings settings = new ManhuntSettings();
        settings.livesRunner = 3;
        settings.hudHideRunnerLivesFromHunters = true;
        settings.hudAllowDistance = false;
        settings.hudAllowDimension = false;
        settings.hudAllowTeamList = false;

        TeamManager teams = new TeamManager();
        UUID runnerId = UUID.randomUUID();
        UUID hunterId = UUID.randomUUID();
        teams.setTeam(runnerId, "Runner1", ManhuntTeam.RUNNER);
        teams.setTeam(hunterId, "Hunter1", ManhuntTeam.HUNTER);

        MatchStateMachine sm = new MatchStateMachine();
        sm.start(0, 0);
        MatchRuntimeData rt = new MatchRuntimeData();
        rt.initializeForStart(teams, settings);

        DisconnectPenaltyTracker disconnectTracker = new DisconnectPenaltyTracker();
        Set<UUID> online = new LinkedHashSet<UUID>(Arrays.asList(runnerId, hunterId));
        CompassTrackerData.TrackingResolution res = new CompassTrackerData.TrackingResolution(
                runnerId,
                "Runner1",
                true,
                "minecraft:overworld",
                CompassTrackerData.ResolutionMode.SAME_DIMENSION,
                30,
                64,
                40,
                50.0
        );
        SoftBorderTracker tracker = new SoftBorderTracker();
        tracker.tickPlayer(hunterId, true, 12.0, 5, 1);

        // Hunter gets bearing, NO distance, NO dimension, NO hunter list, and redacted runner lives (-1)
        HudSyncData hunterHud = SyncPacketBuilder.buildHudSyncForTest(
                settings,
                teams,
                sm,
                rt,
                disconnectTracker,
                online,
                hunterId,
                ManhuntTeam.HUNTER,
                res,
                true,
                0.0,
                0.0,
                tracker.getState(hunterId)
        );
        assertTrue(hunterHud.trackerActive);
        assertTrue(hunterHud.trackerHasBearing);
        assertEquals(-1, hunterHud.trackerDistanceBlocks);
        assertEquals("", hunterHud.trackerTargetDimension);
        assertTrue(hunterHud.hunters.isEmpty());
        assertEquals(1, hunterHud.runners.size());
        assertEquals(-1, hunterHud.runners.get(0).lives);
        assertTrue(hunterHud.softBorderOutside);
        assertEquals(12, hunterHud.softBorderDistanceOutside);

        // Runner still sees their own lives even when hideRunnerLivesFromHunters=true
        HudSyncData runnerHud = SyncPacketBuilder.buildHudSyncForTest(
                settings,
                teams,
                sm,
                rt,
                disconnectTracker,
                online,
                runnerId,
                ManhuntTeam.RUNNER,
                null,
                false,
                30.0,
                40.0,
                null
        );
        assertFalse(runnerHud.trackerActive);
        assertEquals(3, runnerHud.runners.get(0).lives);

        // Disabling hud.allowTracker strips tracker payload completely
        settings.hudAllowTracker = false;
        HudSyncData noTrackerHud = SyncPacketBuilder.buildHudSyncForTest(
                settings,
                teams,
                sm,
                rt,
                disconnectTracker,
                online,
                hunterId,
                ManhuntTeam.HUNTER,
                res,
                true,
                0.0,
                0.0,
                null
        );
        assertFalse(noTrackerHud.trackerActive);
        assertFalse(noTrackerHud.trackerHasBearing);
        assertEquals("", noTrackerHud.trackerTargetName);
    }

    @Test
    void runnersSeeTeammateArrowsAndHuntersDoNot() {
        ManhuntSettings settings = new ManhuntSettings();
        TeamManager teams = new TeamManager();
        UUID me = UUID.randomUUID();
        UUID east = UUID.randomUUID();
        UUID nether = UUID.randomUUID();
        UUID hunter = UUID.randomUUID();
        teams.setTeam(me, "Me", ManhuntTeam.RUNNER);
        teams.setTeam(east, "East", ManhuntTeam.RUNNER);
        teams.setTeam(nether, "Nether", ManhuntTeam.RUNNER);
        teams.setTeam(hunter, "Hunter", ManhuntTeam.HUNTER);
        MatchStateMachine sm = new MatchStateMachine();
        sm.start(0, 0);
        MatchRuntimeData rt = new MatchRuntimeData();
        rt.initializeForStart(teams, settings);
        Set<UUID> online = new LinkedHashSet<UUID>(Arrays.asList(me, east, nether, hunter));
        java.util.Map<UUID, SyncPacketBuilder.Position> pos = new java.util.HashMap<UUID, SyncPacketBuilder.Position>();
        pos.put(me, new SyncPacketBuilder.Position("minecraft:overworld", 0.0, 0.0));
        pos.put(east, new SyncPacketBuilder.Position("minecraft:overworld", 300.0, 400.0));
        pos.put(nether, new SyncPacketBuilder.Position("minecraft:the_nether", 10.0, 10.0));

        HudSyncData hud = SyncPacketBuilder.buildHudSyncForTest(settings, teams, sm, rt, online, me, pos);
        HudSyncData.RunnerHudEntry self = entry(hud, "Me");
        HudSyncData.RunnerHudEntry eastEntry = entry(hud, "East");
        HudSyncData.RunnerHudEntry netherEntry = entry(hud, "Nether");
        assertFalse(self.located);
        assertTrue(eastEntry.located);
        assertTrue(eastEntry.hasBearing);
        assertEquals(500, eastEntry.distanceBlocks);
        assertEquals(HudMath.computeTargetYawDegrees(0.0, 0.0, 300.0, 400.0), eastEntry.bearingDegrees, 0.01f);
        assertTrue(netherEntry.located);
        assertFalse(netherEntry.hasBearing);
        assertEquals("minecraft:the_nether", netherEntry.otherDimension);

        // Hunters never receive runner positions, even if the server had them.
        HudSyncData hunterHud = SyncPacketBuilder.buildHudSyncForTest(settings, teams, sm, rt, online, hunter, pos);
        for (HudSyncData.RunnerHudEntry r : hunterHud.runners) {
            assertFalse(r.located);
            assertFalse(r.hasBearing);
            assertEquals(-1, r.distanceBlocks);
        }

        // The host can turn it off.
        settings.hudAllowTeammateCompass = false;
        HudSyncData off = SyncPacketBuilder.buildHudSyncForTest(settings, teams, sm, rt, online, me, pos);
        assertFalse(entry(off, "East").located);
    }

    private static HudSyncData.RunnerHudEntry entry(HudSyncData hud, String name) {
        for (HudSyncData.RunnerHudEntry r : hud.runners) {
            if (name.equals(r.name)) {
                return r;
            }
        }
        throw new AssertionError("no runner row for " + name);
    }

    @Test
    void guiSyncJsonRoundTripPreservesStrongholdRedaction() {
        GuiSyncData gui = new GuiSyncData();
        gui.role = "VIEWER";
        gui.matchState = "LOBBY";
        gui.strongholdStatus = "OK";
        gui.strongholdCoordsVisible = false;
        gui.strongholdX = 0;
        gui.strongholdZ = 0;
        gui.strongholdDistance = 1520;
        gui.settings.put("lives.runner", "3");
        gui.players.add(new GuiSyncData.PlayerRow("Runner1", "RUNNER", true, false, -1));

        GuiSyncData reloaded = GuiSyncData.fromJson(gui.toJson());
        assertEquals("VIEWER", reloaded.role);
        assertFalse(reloaded.strongholdCoordsVisible);
        assertEquals(0, reloaded.strongholdX);
        assertEquals(0, reloaded.strongholdZ);
        assertEquals(1520, reloaded.strongholdDistance);
        assertEquals("3", reloaded.settings.get("lives.runner"));
        assertEquals(-1, reloaded.players.get(0).lives);
    }
}
