package com.artgreygod.topmanhunt.core;

public enum MatchState {
    LOBBY,
    COUNTDOWN,
    HEAD_START,
    RUNNING,
    PAUSED,
    ENDED;

    public boolean isActiveMatch() {
        return this == COUNTDOWN || this == HEAD_START || this == RUNNING || this == PAUSED;
    }

    public boolean isSettingsEditable() {
        return this == LOBBY;
    }
}
