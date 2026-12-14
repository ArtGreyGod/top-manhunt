package com.artgreygod.topmanhunt.core;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DisconnectPenaltyTracker {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class PenaltyEvent {
        private final UUID runnerUuid;
        private final String runnerName;
        private final MatchRuntimeData.DeathOutcome deathOutcome;

        public PenaltyEvent(UUID runnerUuid, String runnerName, MatchRuntimeData.DeathOutcome deathOutcome) {
            this.runnerUuid = runnerUuid;
            this.runnerName = runnerName;
            this.deathOutcome = deathOutcome;
        }

        public UUID getRunnerUuid() {
            return runnerUuid;
        }

        public String getRunnerName() {
            return runnerName;
        }

        public MatchRuntimeData.DeathOutcome getDeathOutcome() {
            return deathOutcome;
        }
    }

    private static final class OfflineRunnerEntry {
        String name;
        long offlineTicks;
        int penaltiesApplied;

        OfflineRunnerEntry(String name, long offlineTicks, int penaltiesApplied) {
            this.name = name == null ? "" : name;
            this.offlineTicks = Math.max(0L, offlineTicks);
            this.penaltiesApplied = Math.max(0, penaltiesApplied);
        }
    }

    private final Map<UUID, OfflineRunnerEntry> offlineRunners = new LinkedHashMap<UUID, OfflineRunnerEntry>();

    public void onRunnerDisconnect(UUID runnerUuid, String runnerName) {
        if (runnerUuid == null) {
            return;
        }
        if (!offlineRunners.containsKey(runnerUuid)) {
            offlineRunners.put(runnerUuid, new OfflineRunnerEntry(runnerName, 0L, 0));
        }
    }

    public boolean onRunnerReconnect(UUID runnerUuid) {
        if (runnerUuid == null) {
            return false;
        }
        return offlineRunners.remove(runnerUuid) != null;
    }

    public boolean isTrackedOffline(UUID runnerUuid) {
        return runnerUuid != null && offlineRunners.containsKey(runnerUuid);
    }

    public List<String> getOfflineRunnerNames() {
        List<String> names = new ArrayList<String>(offlineRunners.size());
        for (OfflineRunnerEntry entry : offlineRunners.values()) {
            names.add(entry.name);
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    public List<PenaltyEvent> tick(ManhuntSettings settings, MatchRuntimeData runtime,
                                   TeamManager teams, long elapsedMatchTicks) {
        if (offlineRunners.isEmpty() || settings == null || runtime == null || teams == null) {
            return Collections.emptyList();
        }
        List<PenaltyEvent> events = new ArrayList<PenaltyEvent>();
        long graceTicks = (long) settings.disconnectPenaltyGraceMinutes * 60L * 20L;
        long intervalTicks = (long) Math.max(1, settings.disconnectPenaltyMinutesPerLife) * 60L * 20L;

        Iterator<Map.Entry<UUID, OfflineRunnerEntry>> it = offlineRunners.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, OfflineRunnerEntry> mapEntry = it.next();
            UUID runnerUuid = mapEntry.getKey();
            OfflineRunnerEntry entry = mapEntry.getValue();

            if (teams.getTeam(runnerUuid) != ManhuntTeam.RUNNER || runtime.isEliminated(runnerUuid)) {
                it.remove();
                continue;
            }

            entry.offlineTicks++;
            if (!settings.disconnectPenaltyEnabled) {
                continue;
            }

            if (entry.offlineTicks >= graceTicks + intervalTicks) {
                int expected = (int) ((entry.offlineTicks - graceTicks) / intervalTicks);
                while (entry.penaltiesApplied < expected && !runtime.isEliminated(runnerUuid)) {
                    entry.penaltiesApplied++;
                    MatchRuntimeData.DeathOutcome outcome = runtime.recordRunnerDeath(
                            runnerUuid,
                            entry.name,
                            elapsedMatchTicks,
                            null,
                            "",
                            "disconnected too long",
                            teams
                    );
                    events.add(new PenaltyEvent(runnerUuid, entry.name, outcome));
                    if (outcome.isNewlyEliminated()) {
                        it.remove();
                        break;
                    }
                }
            }
        }
        return events;
    }

    public void clearForReset() {
        offlineRunners.clear();
    }

    public String toJson() {
        Data data = new Data();
        for (Map.Entry<UUID, OfflineRunnerEntry> entry : offlineRunners.entrySet()) {
            EntryData ed = new EntryData();
            ed.name = entry.getValue().name;
            ed.offlineTicks = entry.getValue().offlineTicks;
            ed.penaltiesApplied = entry.getValue().penaltiesApplied;
            data.offlineRunners.put(entry.getKey().toString(), ed);
        }
        return GSON.toJson(data);
    }

    public static DisconnectPenaltyTracker fromJson(String json) {
        DisconnectPenaltyTracker tracker = new DisconnectPenaltyTracker();
        if (json == null || json.trim().isEmpty()) {
            return tracker;
        }
        try {
            Data data = GSON.fromJson(json, Data.class);
            if (data == null || data.offlineRunners == null) {
                return tracker;
            }
            for (Map.Entry<String, EntryData> entry : data.offlineRunners.entrySet()) {
                UUID id = parseUuid(entry.getKey());
                EntryData ed = entry.getValue();
                if (id != null && ed != null) {
                    tracker.offlineRunners.put(id, new OfflineRunnerEntry(ed.name, ed.offlineTicks, ed.penaltiesApplied));
                }
            }
        } catch (JsonSyntaxException ignored) {
            return new DisconnectPenaltyTracker();
        }
        return tracker;
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static final class EntryData {
        String name = "";
        long offlineTicks;
        int penaltiesApplied;
    }

    private static final class Data {
        Map<String, EntryData> offlineRunners = new LinkedHashMap<String, EntryData>();
    }
}
