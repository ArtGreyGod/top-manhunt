package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.core.SoftBorderTracker;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class SoftBorderTrackerTest {
    @Test
    void gracePeriodTransitionsIntoPeriodicDamage() {
        SoftBorderTracker tracker = new SoftBorderTracker();
        UUID id = UUID.randomUUID();

        SoftBorderTracker.TickOutcome enter = tracker.tickPlayer(id, true, 12.0, 2, 1);
        assertEquals(SoftBorderTracker.Phase.GRACE, enter.getPhase());
        assertTrue(enter.isNewlyOutside());
        assertFalse(enter.isShouldDamage());
        assertEquals(40, enter.getGraceRemainingTicks());

        for (int i = 0; i < 39; i++) {
            SoftBorderTracker.TickOutcome mid = tracker.tickPlayer(id, true, 14.0, 2, 1);
            assertEquals(SoftBorderTracker.Phase.GRACE, mid.getPhase());
            assertFalse(mid.isShouldDamage());
        }

        SoftBorderTracker.TickOutcome firstHit = tracker.tickPlayer(id, true, 15.0, 2, 1);
        assertEquals(SoftBorderTracker.Phase.DAMAGING, firstHit.getPhase());
        assertTrue(firstHit.isShouldDamage());

        for (int i = 0; i < 19; i++) {
            SoftBorderTracker.TickOutcome wait = tracker.tickPlayer(id, true, 15.0, 2, 1);
            assertEquals(SoftBorderTracker.Phase.DAMAGING, wait.getPhase());
            assertFalse(wait.isShouldDamage());
        }

        SoftBorderTracker.TickOutcome secondHit = tracker.tickPlayer(id, true, 15.0, 2, 1);
        assertEquals(SoftBorderTracker.Phase.DAMAGING, secondHit.getPhase());
        assertTrue(secondHit.isShouldDamage());
    }

    @Test
    void returningInsideResetsGraceAndZeroGraceDamagesImmediately() {
        SoftBorderTracker tracker = new SoftBorderTracker();
        UUID id = UUID.randomUUID();

        tracker.tickPlayer(id, true, 5.0, 5, 1);
        SoftBorderTracker.TickOutcome returned = tracker.tickPlayer(id, false, 0.0, 5, 1);
        assertEquals(SoftBorderTracker.Phase.INSIDE, returned.getPhase());
        assertTrue(returned.isReturnedInside());
        assertNull(tracker.getState(id));

        SoftBorderTracker.TickOutcome zeroGrace = tracker.tickPlayer(id, true, 8.0, 0, 1);
        assertEquals(SoftBorderTracker.Phase.DAMAGING, zeroGrace.getPhase());
        assertTrue(zeroGrace.isNewlyOutside());
        assertTrue(zeroGrace.isShouldDamage());
    }
}
