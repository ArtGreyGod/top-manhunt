package com.artgreygod.topmanhunt.core;

import java.util.Locale;
import java.util.UUID;

public final class DeathRecord {
    private final UUID runnerUuid;
    private final String runnerName;
    private final long matchTick;
    private final String killerName;
    private final String causeText;
    private final int livesRemainingAfter;

    public DeathRecord(UUID runnerUuid, String runnerName, long matchTick,
                       String killerName, String causeText, int livesRemainingAfter) {
        this.runnerUuid = runnerUuid;
        this.runnerName = runnerName == null ? "" : runnerName;
        this.matchTick = Math.max(0L, matchTick);
        this.killerName = killerName == null ? "" : killerName;
        this.causeText = causeText == null ? "" : causeText;
        this.livesRemainingAfter = Math.max(0, livesRemainingAfter);
    }

    public UUID getRunnerUuid() {
        return runnerUuid;
    }

    public String getRunnerName() {
        return runnerName;
    }

    public long getMatchTick() {
        return matchTick;
    }

    public String getKillerName() {
        return killerName;
    }

    public String getCauseText() {
        return causeText;
    }

    public int getLivesRemainingAfter() {
        return livesRemainingAfter;
    }

    public static String formatTimestamp(long matchTicks) {
        long totalSeconds = Math.max(0L, matchTicks) / 20L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0L) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", Long.valueOf(hours), Long.valueOf(minutes), Long.valueOf(seconds));
        }
        return String.format(Locale.ROOT, "%02d:%02d", Long.valueOf(minutes), Long.valueOf(seconds));
    }
}
