package com.artgreygod.topmanhunt.core;

public enum HostPermission {
    CHANGE_SETTINGS("changeSettings"),
    ASSIGN_TEAMS("assignTeams"),
    START_MATCH("startMatch"),
    PAUSE_RESUME("pauseResume"),
    RESET("reset");

    private final String key;

    HostPermission(String key) {
        this.key = key;
    }

    public String getKey() {
        return key;
    }

    public static HostPermission fromKey(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        for (HostPermission perm : values()) {
            if (perm.key.equalsIgnoreCase(trimmed) || perm.name().equalsIgnoreCase(trimmed)) {
                return perm;
            }
        }
        return null;
    }
}
