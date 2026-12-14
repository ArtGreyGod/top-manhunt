package com.artgreygod.topmanhunt.core;

public enum ManhuntTeam {
    RUNNER("runner", "topmh_runners"),
    HUNTER("hunter", "topmh_hunters"),
    SPECTATOR("spectator", "topmh_spectators");

    private final String key;
    private final String scoreboardTeamName;

    ManhuntTeam(String key, String scoreboardTeamName) {
        this.key = key;
        this.scoreboardTeamName = scoreboardTeamName;
    }

    public String getKey() {
        return key;
    }

    public String getScoreboardTeamName() {
        return scoreboardTeamName;
    }

    public static ManhuntTeam fromKey(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        for (ManhuntTeam team : values()) {
            if (team.key.equalsIgnoreCase(trimmed) || team.name().equalsIgnoreCase(trimmed)) {
                return team;
            }
        }
        return null;
    }
}
