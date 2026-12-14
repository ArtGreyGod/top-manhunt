package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.CompassTrackerData;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompassTrackerDataTest {
    @Test
    void hunterTargetSelectionCyclingAndEliminatedSkipping() {
        CompassTrackerData data = new CompassTrackerData();
        UUID h1 = UUID.randomUUID();
        UUID r1 = UUID.randomUUID();
        UUID r2 = UUID.randomUUID();

        Map<UUID, String> names = new LinkedHashMap<UUID, String>();
        names.put(r1, "Steve");
        names.put(r2, "Alex");

        data.updatePosition(r1, "minecraft:overworld", 100, 64, 0, true);
        data.updatePosition(r2, "minecraft:overworld", 0, 64, 200, true);

        List<UUID> living = Arrays.asList(r1, r2);
        assertEquals(r1, data.resolveSelectedRunner(h1, living));
        assertEquals(r2, data.cycleNextRunner(h1, living));
        assertEquals(r1, data.cycleNextRunner(h1, living));

        // Mark r2 offline -> stays targetable at last known coords, marked offline
        data.cycleNextRunner(h1, living);
        data.markOffline(r2);
        CompassTrackerData.TrackingResolution offlineRes = data.resolveForHunter(
                h1, "minecraft:overworld", 0, 64, 0, living, names, SettingEnums.CrossDimensionMode.SPIN);
        assertEquals(r2, offlineRes.getTargetUuid());
        assertFalse(offlineRes.isTargetOnline());
        assertEquals(CompassTrackerData.ResolutionMode.SAME_DIMENSION, offlineRes.getMode());
        assertEquals(200, offlineRes.getTargetZ());

        // Eliminating r2 skips automatically back to r1
        List<UUID> onlyR1 = Collections.singletonList(r1);
        CompassTrackerData.TrackingResolution skippedRes = data.resolveForHunter(
                h1, "minecraft:overworld", 0, 64, 0, onlyR1, names, SettingEnums.CrossDimensionMode.SPIN);
        assertEquals(r1, skippedRes.getTargetUuid());
        assertTrue(skippedRes.isTargetOnline());
        assertEquals(100, skippedRes.getTargetX());
    }

    @Test
    void crossDimensionSpinLastPortalAndFallback() {
        CompassTrackerData data = new CompassTrackerData();
        UUID h1 = UUID.randomUUID();
        UUID r1 = UUID.randomUUID();
        List<UUID> living = Collections.singletonList(r1);
        Map<UUID, String> names = Collections.singletonMap(r1, "Steve");

        // Runner enters Nether before any End portal exists
        data.recordPortalTransition(
                r1,
                "minecraft:overworld", new CompassTrackerData.BlockCoord(160, 70, -80),
                "minecraft:the_nether", new CompassTrackerData.BlockCoord(20, 70, -10)
        );
        data.updatePosition(r1, "minecraft:the_nether", 50, 64, 10, true);

        // SPIN mode ignores portal
        CompassTrackerData.TrackingResolution spin = data.resolveForHunter(
                h1, "minecraft:overworld", 0, 70, 0, living, names, SettingEnums.CrossDimensionMode.SPIN);
        assertEquals(CompassTrackerData.ResolutionMode.SPIN, spin.getMode());

        // LAST_PORTAL from overworld -> points to overworld portal (160, 70, -80)
        CompassTrackerData.TrackingResolution portal = data.resolveForHunter(
                h1, "minecraft:overworld", 0, 70, 0, living, names, SettingEnums.CrossDimensionMode.LAST_PORTAL);
        assertEquals(CompassTrackerData.ResolutionMode.LAST_PORTAL, portal.getMode());
        assertEquals(160, portal.getTargetX());
        assertEquals(70, portal.getTargetY());
        assertEquals(-80, portal.getTargetZ());

        // Hunter in the End (no portal recorded in the_end) falls back to SPIN
        CompassTrackerData.TrackingResolution fallback = data.resolveForHunter(
                h1, "minecraft:the_end", 0, 64, 0, living, names, SettingEnums.CrossDimensionMode.LAST_PORTAL);
        assertEquals(CompassTrackerData.ResolutionMode.SPIN, fallback.getMode());

        // Round-trip JSON persistence
        CompassTrackerData reloaded = CompassTrackerData.fromJson(data.toJson());
        assertEquals(new CompassTrackerData.BlockCoord(20, 70, -10),
                reloaded.getPortalPosition(r1, "minecraft:the_nether"));
        reloaded.clearForReset();
        assertNull(reloaded.getLastKnownPosition(r1));
    }

    @Test
    void runnerTrackerSelectsNearestHunterAndCrossDimPortal() {
        CompassTrackerData data = new CompassTrackerData();
        UUID hFar = UUID.randomUUID();
        UUID hNear = UUID.randomUUID();
        UUID hNether = UUID.randomUUID();

        Map<UUID, String> names = new LinkedHashMap<UUID, String>();
        names.put(hFar, "FarHunter");
        names.put(hNear, "NearHunter");
        names.put(hNether, "NetherHunter");

        data.updatePosition(hFar, "minecraft:overworld", 500, 64, 0, true);
        data.updatePosition(hNear, "minecraft:overworld", 30, 64, 40, true);
        data.updatePosition(hNether, "minecraft:the_nether", 5, 64, 5, true);
        data.recordPortalTransition(
                hNether,
                "minecraft:overworld", new CompassTrackerData.BlockCoord(100, 64, 0),
                "minecraft:the_nether", new CompassTrackerData.BlockCoord(12, 64, 0)
        );

        CompassTrackerData.TrackingResolution res = data.resolveNearestHunterForRunner(
                "minecraft:overworld", 0.5, 64, 0.5,
                Arrays.asList(hFar, hNear, hNether), names, SettingEnums.CrossDimensionMode.LAST_PORTAL);
        assertEquals(hNear, res.getTargetUuid());
        assertEquals(CompassTrackerData.ResolutionMode.SAME_DIMENSION, res.getMode());
        assertEquals(50.0, res.getDistanceBlocks(), 0.01);

        // When only cross-dimension hunter is online with LAST_PORTAL
        CompassTrackerData.TrackingResolution portalRes = data.resolveNearestHunterForRunner(
                "minecraft:overworld", 0, 64, 0,
                Collections.singletonList(hNether), names, SettingEnums.CrossDimensionMode.LAST_PORTAL);
        assertEquals(hNether, portalRes.getTargetUuid());
        assertEquals(CompassTrackerData.ResolutionMode.LAST_PORTAL, portalRes.getMode());
        assertEquals(100, portalRes.getTargetX());

        // When no hunters
        CompassTrackerData.TrackingResolution none = data.resolveNearestHunterForRunner(
                "minecraft:overworld", 0, 64, 0,
                Collections.<UUID>emptyList(), names, SettingEnums.CrossDimensionMode.SPIN);
        assertEquals(CompassTrackerData.ResolutionMode.NO_TARGET, none.getMode());
    }
}
