package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.core.MatchState;
import com.artgreygod.topmanhunt.core.MatchStateMachine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchStateMachineTest {
    @Test
    void fullLifecycleAndTimerRules() {
        MatchStateMachine sm = new MatchStateMachine();
        assertEquals(MatchState.LOBBY, sm.getState());

        assertTrue(sm.start(2, 3));
        assertEquals(MatchState.COUNTDOWN, sm.getState());
        assertFalse(sm.start(2, 3));

        // 40 ticks of countdown: elapsedMatchTicks remains 0 until countdown ends (START-1)
        for (int i = 0; i < 39; i++) {
            assertEquals(MatchStateMachine.TickEvent.NONE, sm.tick(3));
            assertEquals(0L, sm.getElapsedMatchTicks());
        }
        assertEquals(MatchStateMachine.TickEvent.COUNTDOWN_FINISHED, sm.tick(3));
        assertEquals(MatchState.HEAD_START, sm.getState());
        assertEquals(0L, sm.getElapsedMatchTicks());

        // Pause during HEAD_START stops match timer
        assertTrue(sm.pause("Test"));
        assertEquals(MatchState.PAUSED, sm.getState());
        assertEquals(MatchState.HEAD_START, sm.getPausedFromState());
        for (int i = 0; i < 20; i++) {
            assertEquals(MatchStateMachine.TickEvent.NONE, sm.tick(3));
        }
        assertEquals(0L, sm.getElapsedMatchTicks());

        // Resume with 1s countdown
        assertTrue(sm.startResume(1));
        for (int i = 0; i < 19; i++) {
            assertEquals(MatchStateMachine.TickEvent.NONE, sm.tick(3));
            assertEquals(MatchState.PAUSED, sm.getState());
        }
        assertEquals(MatchStateMachine.TickEvent.RESUME_COMPLETED, sm.tick(3));
        assertEquals(MatchState.HEAD_START, sm.getState());

        // Finish 3s (60 ticks) head start -> RUNNING
        for (int i = 0; i < 59; i++) {
            assertEquals(MatchStateMachine.TickEvent.NONE, sm.tick(3));
        }
        assertEquals(MatchStateMachine.TickEvent.HEAD_START_FINISHED, sm.tick(3));
        assertEquals(MatchState.RUNNING, sm.getState());
        assertEquals(60L, sm.getElapsedMatchTicks());

        // World reload pauses RUNNING match (ARCH-6)
        MatchStateMachine reloaded = MatchStateMachine.fromJson(sm.toJson());
        assertTrue(reloaded.onWorldReload());
        assertEquals(MatchState.PAUSED, reloaded.getState());
        assertEquals(MatchState.RUNNING, reloaded.getPausedFromState());

        // Instant resume, end, and reset
        assertTrue(reloaded.startResume(0));
        assertEquals(MatchState.RUNNING, reloaded.getState());
        assertTrue(reloaded.end());
        assertEquals(MatchState.ENDED, reloaded.getState());
        reloaded.reset();
        assertEquals(MatchState.LOBBY, reloaded.getState());
        assertEquals(0L, reloaded.getElapsedMatchTicks());
    }
}
