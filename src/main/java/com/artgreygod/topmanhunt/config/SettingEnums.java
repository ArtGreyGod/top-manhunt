package com.artgreygod.topmanhunt.config;

public final class SettingEnums {
    private SettingEnums() {
    }

    public enum InvulnerabilityTarget {
        RUNNERS,
        BOTH,
        NONE
    }

    public enum SpectatorMode {
        LOCKED,
        FREE
    }

    public enum CompassUpdateMode {
        AUTO,
        MANUAL
    }

    public enum CrossDimensionMode {
        SPIN,
        LAST_PORTAL
    }

    public enum CenterMode {
        WORLD_SPAWN,
        FIXED,
        RANDOM
    }

    public enum BorderType {
        SOFT,
        HARD,
        OFF
    }

    public enum NetherBorderMode {
        DIVIDE_BY_8,
        SAME_AS_OVERWORLD,
        CUSTOM
    }

    public enum ChatChannel {
        GLOBAL,
        TEAM
    }
}
