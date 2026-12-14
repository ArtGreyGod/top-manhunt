package com.artgreygod.topmanhunt.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

public class MatchStateMachine {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public enum TickEvent {
        NONE,
        COUNTDOWN_FINISHED,
        HEAD_START_FINISHED,
        RESUME_COMPLETED
    }

    private MatchState state = MatchState.LOBBY;
    private MatchState pausedFromState = null;
    private long elapsedMatchTicks = 0L;
    private int phaseRemainingTicks = 0;
    private int resumeCountdownTicks = 0;
    private String pauseReason = "";

    public MatchState getState() {
        return state;
    }

    public MatchState getPausedFromState() {
        return pausedFromState;
    }

    public long getElapsedMatchTicks() {
        return elapsedMatchTicks;
    }

    public int getPhaseRemainingTicks() {
        return phaseRemainingTicks;
    }

    public int getResumeCountdownTicks() {
        return resumeCountdownTicks;
    }

    public String getPauseReason() {
        return pauseReason;
    }

    public boolean start(int countdownSeconds, int headStartSeconds) {
        if (state != MatchState.LOBBY) {
            return false;
        }
        elapsedMatchTicks = 0L;
        pausedFromState = null;
        resumeCountdownTicks = 0;
        pauseReason = "";
        if (countdownSeconds > 0) {
            state = MatchState.COUNTDOWN;
            phaseRemainingTicks = countdownSeconds * 20;
        } else if (headStartSeconds > 0) {
            state = MatchState.HEAD_START;
            phaseRemainingTicks = headStartSeconds * 20;
        } else {
            state = MatchState.RUNNING;
            phaseRemainingTicks = 0;
        }
        return true;
    }

    public void tickCountdownComplete(int headStartSeconds) {
        if (state != MatchState.COUNTDOWN) {
            return;
        }
        if (headStartSeconds > 0) {
            state = MatchState.HEAD_START;
            phaseRemainingTicks = headStartSeconds * 20;
        } else {
            state = MatchState.RUNNING;
            phaseRemainingTicks = 0;
        }
    }

    public void tickHeadStartComplete() {
        if (state != MatchState.HEAD_START) {
            return;
        }
        state = MatchState.RUNNING;
        phaseRemainingTicks = 0;
    }

    public boolean pause(String reason) {
        if (state == MatchState.PAUSED && resumeCountdownTicks > 0) {
            resumeCountdownTicks = 0;
            pauseReason = reason == null ? "" : reason;
            return true;
        }
        if (state != MatchState.COUNTDOWN && state != MatchState.HEAD_START && state != MatchState.RUNNING) {
            return false;
        }
        pausedFromState = state;
        state = MatchState.PAUSED;
        resumeCountdownTicks = 0;
        pauseReason = reason == null ? "" : reason;
        return true;
    }

    public boolean startResume(int resumeCountdownSeconds) {
        if (state != MatchState.PAUSED || pausedFromState == null) {
            return false;
        }
        if (resumeCountdownSeconds <= 0) {
            finishResume();
        } else {
            resumeCountdownTicks = resumeCountdownSeconds * 20;
        }
        return true;
    }

    public void finishResume() {
        if (state != MatchState.PAUSED || pausedFromState == null) {
            return;
        }
        state = pausedFromState;
        pausedFromState = null;
        resumeCountdownTicks = 0;
        pauseReason = "";
    }

    public boolean end() {
        if (!state.isActiveMatch()) {
            return false;
        }
        state = MatchState.ENDED;
        pausedFromState = null;
        resumeCountdownTicks = 0;
        phaseRemainingTicks = 0;
        pauseReason = "";
        return true;
    }

    public void reset() {
        state = MatchState.LOBBY;
        pausedFromState = null;
        elapsedMatchTicks = 0L;
        phaseRemainingTicks = 0;
        resumeCountdownTicks = 0;
        pauseReason = "";
    }

    public boolean onWorldReload() {
        if (state == MatchState.COUNTDOWN || state == MatchState.HEAD_START || state == MatchState.RUNNING) {
            pausedFromState = state;
            state = MatchState.PAUSED;
            resumeCountdownTicks = 0;
            pauseReason = "Server restarted";
            return true;
        }
        if (state == MatchState.PAUSED && resumeCountdownTicks > 0) {
            resumeCountdownTicks = 0;
            return true;
        }
        return false;
    }

    public TickEvent tick(int headStartSeconds) {
        if (state == MatchState.COUNTDOWN) {
            phaseRemainingTicks--;
            if (phaseRemainingTicks <= 0) {
                tickCountdownComplete(headStartSeconds);
                return TickEvent.COUNTDOWN_FINISHED;
            }
            return TickEvent.NONE;
        }
        if (state == MatchState.HEAD_START) {
            elapsedMatchTicks++;
            phaseRemainingTicks--;
            if (phaseRemainingTicks <= 0) {
                tickHeadStartComplete();
                return TickEvent.HEAD_START_FINISHED;
            }
            return TickEvent.NONE;
        }
        if (state == MatchState.RUNNING) {
            elapsedMatchTicks++;
            return TickEvent.NONE;
        }
        if (state == MatchState.PAUSED && resumeCountdownTicks > 0) {
            resumeCountdownTicks--;
            if (resumeCountdownTicks <= 0) {
                finishResume();
                return TickEvent.RESUME_COMPLETED;
            }
            return TickEvent.NONE;
        }
        return TickEvent.NONE;
    }

    public String toJson() {
        Data data = new Data();
        data.state = state.name();
        data.pausedFromState = pausedFromState == null ? null : pausedFromState.name();
        data.elapsedMatchTicks = elapsedMatchTicks;
        data.phaseRemainingTicks = phaseRemainingTicks;
        data.resumeCountdownTicks = resumeCountdownTicks;
        data.pauseReason = pauseReason;
        return GSON.toJson(data);
    }

    public static MatchStateMachine fromJson(String json) {
        MatchStateMachine machine = new MatchStateMachine();
        if (json == null || json.trim().isEmpty()) {
            return machine;
        }
        try {
            Data data = GSON.fromJson(json, Data.class);
            if (data == null) {
                return machine;
            }
            MatchState loadedState = parseState(data.state);
            if (loadedState != null) {
                machine.state = loadedState;
            }
            machine.pausedFromState = parseState(data.pausedFromState);
            if (machine.state == MatchState.PAUSED && machine.pausedFromState == null) {
                machine.pausedFromState = MatchState.RUNNING;
            }
            machine.elapsedMatchTicks = Math.max(0L, data.elapsedMatchTicks);
            machine.phaseRemainingTicks = Math.max(0, data.phaseRemainingTicks);
            machine.resumeCountdownTicks = Math.max(0, data.resumeCountdownTicks);
            machine.pauseReason = data.pauseReason == null ? "" : data.pauseReason;
        } catch (JsonSyntaxException ignored) {
            return new MatchStateMachine();
        }
        return machine;
    }

    private static MatchState parseState(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return MatchState.valueOf(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static final class Data {
        String state = MatchState.LOBBY.name();
        String pausedFromState;
        long elapsedMatchTicks;
        int phaseRemainingTicks;
        int resumeCountdownTicks;
        String pauseReason = "";
    }
}
