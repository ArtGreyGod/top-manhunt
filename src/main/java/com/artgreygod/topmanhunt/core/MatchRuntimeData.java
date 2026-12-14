package com.artgreygod.topmanhunt.core;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class MatchRuntimeData {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class DeathOutcome {
        private final int remainingLives;
        private final boolean newlyEliminated;
        private final boolean allRunnersEliminated;

        public DeathOutcome(int remainingLives, boolean newlyEliminated, boolean allRunnersEliminated) {
            this.remainingLives = remainingLives;
            this.newlyEliminated = newlyEliminated;
            this.allRunnersEliminated = allRunnersEliminated;
        }

        public int getRemainingLives() {
            return remainingLives;
        }

        public boolean isNewlyEliminated() {
            return newlyEliminated;
        }

        public boolean isAllRunnersEliminated() {
            return allRunnersEliminated;
        }
    }

    private final Map<UUID, Integer> runnerLives = new LinkedHashMap<UUID, Integer>();
    private final Set<UUID> eliminatedRunners = new LinkedHashSet<UUID>();
    private final List<DeathRecord> runnerDeaths = new ArrayList<DeathRecord>();
    private final Map<UUID, Integer> hunterKills = new LinkedHashMap<UUID, Integer>();
    private String dragonKiller = "";
    private WinOutcome winOutcome = null;
    private WinReason winReason = WinReason.NONE;
    private Boolean savedDoDaylightCycle = null;
    private boolean hasActiveCenter = false;
    private int activeCenterX = 0;
    private int activeCenterZ = 0;
    private boolean hasMatchSpawn = false;
    private int matchSpawnX = 0;
    private int matchSpawnY = 64;
    private int matchSpawnZ = 0;
    private final Map<UUID, SettingEnums.SpectatorMode> spectatorModeOverrides = new LinkedHashMap<UUID, SettingEnums.SpectatorMode>();
    private final Map<UUID, Integer> invulnerabilityRemainingTicks = new HashMap<UUID, Integer>();

    public void initializeForStart(TeamManager teams, ManhuntSettings settings) {
        clearForReset();
        if (teams == null || settings == null) {
            return;
        }
        for (UUID runnerId : teams.getPlayersOnTeam(ManhuntTeam.RUNNER)) {
            String name = teams.getKnownName(runnerId);
            int startingLives = settings.getLivesForRunner(name);
            runnerLives.put(runnerId, Integer.valueOf(startingLives));
        }
    }

    public int getLives(UUID runnerUuid) {
        if (runnerUuid == null || eliminatedRunners.contains(runnerUuid)) {
            return 0;
        }
        Integer lives = runnerLives.get(runnerUuid);
        return lives == null ? 0 : Math.max(0, lives.intValue());
    }

    public Map<UUID, Integer> getRunnerLives() {
        return Collections.unmodifiableMap(runnerLives);
    }

    public boolean isEliminated(UUID runnerUuid) {
        return runnerUuid != null && eliminatedRunners.contains(runnerUuid);
    }

    public Set<UUID> getEliminatedRunners() {
        return Collections.unmodifiableSet(eliminatedRunners);
    }

    public boolean hasLivingRunner(TeamManager teams) {
        if (teams == null) {
            return false;
        }
        for (UUID runnerId : teams.getPlayersOnTeam(ManhuntTeam.RUNNER)) {
            if (!eliminatedRunners.contains(runnerId)) {
                return true;
            }
        }
        return false;
    }

    public DeathOutcome recordRunnerDeath(UUID runnerUuid, String runnerName, long matchTick,
                                        UUID killerUuid, String killerName, String causeText,
                                        TeamManager teams) {
        if (runnerUuid == null || teams == null || teams.getTeam(runnerUuid) != ManhuntTeam.RUNNER) {
            return new DeathOutcome(0, false, !hasLivingRunner(teams));
        }
        if (eliminatedRunners.contains(runnerUuid)) {
            return new DeathOutcome(0, false, !hasLivingRunner(teams));
        }
        int remaining = Math.max(0, getLives(runnerUuid) - 1);
        runnerLives.put(runnerUuid, Integer.valueOf(remaining));
        runnerDeaths.add(new DeathRecord(runnerUuid, runnerName, matchTick, killerName, causeText, remaining));
        if (killerUuid != null && teams.getTeam(killerUuid) == ManhuntTeam.HUNTER) {
            Integer prevKills = hunterKills.get(killerUuid);
            hunterKills.put(killerUuid, Integer.valueOf((prevKills == null ? 0 : prevKills.intValue()) + 1));
        }
        boolean newlyEliminated = remaining == 0;
        if (newlyEliminated) {
            eliminatedRunners.add(runnerUuid);
        }
        boolean allEliminated = !hasLivingRunner(teams);
        return new DeathOutcome(remaining, newlyEliminated, allEliminated);
    }

    public List<DeathRecord> getRunnerDeaths() {
        return Collections.unmodifiableList(runnerDeaths);
    }

    public Map<UUID, Integer> getHunterKills() {
        return Collections.unmodifiableMap(hunterKills);
    }

    public void recordDragonKill(String killerOrCause) {
        this.dragonKiller = killerOrCause == null ? "" : killerOrCause;
    }

    public String getDragonKiller() {
        return dragonKiller;
    }

    public void recordWin(WinOutcome outcome, WinReason reason) {
        this.winOutcome = outcome;
        this.winReason = reason == null ? WinReason.NONE : reason;
    }

    public WinOutcome getWinOutcome() {
        return winOutcome;
    }

    public WinReason getWinReason() {
        return winReason;
    }

    public Boolean getSavedDoDaylightCycle() {
        return savedDoDaylightCycle;
    }

    public void setSavedDoDaylightCycle(Boolean savedDoDaylightCycle) {
        this.savedDoDaylightCycle = savedDoDaylightCycle;
    }

    public boolean hasActiveCenter() {
        return hasActiveCenter;
    }

    public int getActiveCenterX() {
        return activeCenterX;
    }

    public int getActiveCenterZ() {
        return activeCenterZ;
    }

    public void setActiveCenter(int activeCenterX, int activeCenterZ) {
        this.hasActiveCenter = true;
        this.activeCenterX = activeCenterX;
        this.activeCenterZ = activeCenterZ;
    }

    public boolean hasMatchSpawn() {
        return hasMatchSpawn;
    }

    public int getMatchSpawnX() {
        return matchSpawnX;
    }

    public int getMatchSpawnY() {
        return matchSpawnY;
    }

    public int getMatchSpawnZ() {
        return matchSpawnZ;
    }

    public void setMatchSpawn(int matchSpawnX, int matchSpawnY, int matchSpawnZ) {
        this.hasMatchSpawn = true;
        this.matchSpawnX = matchSpawnX;
        this.matchSpawnY = matchSpawnY;
        this.matchSpawnZ = matchSpawnZ;
    }

    public boolean isTimeLimitReached(long elapsedMatchTicks, ManhuntSettings settings) {
        if (settings == null || !settings.timeLimitEnabled) {
            return false;
        }
        long limitTicks = (long) settings.timeLimitMinutes * 60L * 20L;
        return elapsedMatchTicks >= limitTicks;
    }

    public void grantInvulnerability(UUID playerUuid, int seconds) {
        if (playerUuid == null || seconds <= 0) {
            return;
        }
        invulnerabilityRemainingTicks.put(playerUuid, Integer.valueOf(seconds * 20));
    }

    public boolean isInvulnerable(UUID playerUuid) {
        if (playerUuid == null) {
            return false;
        }
        Integer remaining = invulnerabilityRemainingTicks.get(playerUuid);
        return remaining != null && remaining.intValue() > 0;
    }

    public void clearInvulnerability(UUID playerUuid) {
        if (playerUuid != null) {
            invulnerabilityRemainingTicks.remove(playerUuid);
        }
    }

    public void tickActiveTimers() {
        if (invulnerabilityRemainingTicks.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Integer>> it = invulnerabilityRemainingTicks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            int next = entry.getValue().intValue() - 1;
            if (next <= 0) {
                it.remove();
            } else {
                entry.setValue(Integer.valueOf(next));
            }
        }
    }

    public SettingEnums.SpectatorMode getSpectatorMode(UUID playerUuid, ManhuntSettings settings) {
        if (settings == null) {
            return SettingEnums.SpectatorMode.LOCKED;
        }
        if (settings.spectatorAllowSecondaryMode && playerUuid != null) {
            SettingEnums.SpectatorMode override = spectatorModeOverrides.get(playerUuid);
            if (override != null) {
                return override;
            }
        }
        return settings.spectatorDefaultMode;
    }

    public void setSpectatorModeOverride(UUID playerUuid, SettingEnums.SpectatorMode mode) {
        if (playerUuid == null) {
            return;
        }
        if (mode == null) {
            spectatorModeOverrides.remove(playerUuid);
        } else {
            spectatorModeOverrides.put(playerUuid, mode);
        }
    }

    public void clearForReset() {
        runnerLives.clear();
        eliminatedRunners.clear();
        runnerDeaths.clear();
        hunterKills.clear();
        dragonKiller = "";
        winOutcome = null;
        winReason = WinReason.NONE;
        savedDoDaylightCycle = null;
        hasActiveCenter = false;
        activeCenterX = 0;
        activeCenterZ = 0;
        hasMatchSpawn = false;
        matchSpawnX = 0;
        matchSpawnY = 64;
        matchSpawnZ = 0;
        spectatorModeOverrides.clear();
        invulnerabilityRemainingTicks.clear();
    }

    public String toJson() {
        Data data = new Data();
        for (Map.Entry<UUID, Integer> entry : runnerLives.entrySet()) {
            data.runnerLives.put(entry.getKey().toString(), entry.getValue());
        }
        for (UUID id : eliminatedRunners) {
            data.eliminatedRunners.add(id.toString());
        }
        for (DeathRecord record : runnerDeaths) {
            DeathRecordData rd = new DeathRecordData();
            rd.runnerUuid = record.getRunnerUuid() == null ? null : record.getRunnerUuid().toString();
            rd.runnerName = record.getRunnerName();
            rd.matchTick = record.getMatchTick();
            rd.killerName = record.getKillerName();
            rd.causeText = record.getCauseText();
            rd.livesRemainingAfter = record.getLivesRemainingAfter();
            data.runnerDeaths.add(rd);
        }
        for (Map.Entry<UUID, Integer> entry : hunterKills.entrySet()) {
            data.hunterKills.put(entry.getKey().toString(), entry.getValue());
        }
        data.dragonKiller = dragonKiller;
        data.winOutcome = winOutcome == null ? null : winOutcome.name();
        data.winReason = winReason == null ? WinReason.NONE.name() : winReason.name();
        data.savedDoDaylightCycle = savedDoDaylightCycle;
        data.hasActiveCenter = hasActiveCenter;
        data.activeCenterX = activeCenterX;
        data.activeCenterZ = activeCenterZ;
        data.hasMatchSpawn = hasMatchSpawn;
        data.matchSpawnX = matchSpawnX;
        data.matchSpawnY = matchSpawnY;
        data.matchSpawnZ = matchSpawnZ;
        for (Map.Entry<UUID, SettingEnums.SpectatorMode> entry : spectatorModeOverrides.entrySet()) {
            data.spectatorModeOverrides.put(entry.getKey().toString(), entry.getValue().name());
        }
        return GSON.toJson(data);
    }

    public static MatchRuntimeData fromJson(String json) {
        MatchRuntimeData runtime = new MatchRuntimeData();
        if (json == null || json.trim().isEmpty()) {
            return runtime;
        }
        try {
            Data data = GSON.fromJson(json, Data.class);
            if (data == null) {
                return runtime;
            }
            if (data.runnerLives != null) {
                for (Map.Entry<String, Integer> entry : data.runnerLives.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    if (id != null && entry.getValue() != null) {
                        runtime.runnerLives.put(id, Integer.valueOf(Math.max(0, entry.getValue().intValue())));
                    }
                }
            }
            if (data.eliminatedRunners != null) {
                for (String raw : data.eliminatedRunners) {
                    UUID id = parseUuid(raw);
                    if (id != null) {
                        runtime.eliminatedRunners.add(id);
                    }
                }
            }
            if (data.runnerDeaths != null) {
                for (DeathRecordData rd : data.runnerDeaths) {
                    if (rd != null) {
                        runtime.runnerDeaths.add(new DeathRecord(
                                parseUuid(rd.runnerUuid),
                                rd.runnerName,
                                rd.matchTick,
                                rd.killerName,
                                rd.causeText,
                                rd.livesRemainingAfter
                        ));
                    }
                }
            }
            if (data.hunterKills != null) {
                for (Map.Entry<String, Integer> entry : data.hunterKills.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    if (id != null && entry.getValue() != null) {
                        runtime.hunterKills.put(id, Integer.valueOf(Math.max(0, entry.getValue().intValue())));
                    }
                }
            }
            runtime.dragonKiller = data.dragonKiller == null ? "" : data.dragonKiller;
            if (data.winOutcome != null) {
                try {
                    runtime.winOutcome = WinOutcome.valueOf(data.winOutcome);
                } catch (IllegalArgumentException ignored) {
                    runtime.winOutcome = null;
                }
            }
            if (data.winReason != null) {
                try {
                    runtime.winReason = WinReason.valueOf(data.winReason);
                } catch (IllegalArgumentException ignored) {
                    runtime.winReason = WinReason.NONE;
                }
            }
            runtime.savedDoDaylightCycle = data.savedDoDaylightCycle;
            runtime.hasActiveCenter = data.hasActiveCenter;
            runtime.activeCenterX = data.activeCenterX;
            runtime.activeCenterZ = data.activeCenterZ;
            runtime.hasMatchSpawn = data.hasMatchSpawn;
            runtime.matchSpawnX = data.matchSpawnX;
            runtime.matchSpawnY = data.matchSpawnY;
            runtime.matchSpawnZ = data.matchSpawnZ;
            if (data.spectatorModeOverrides != null) {
                for (Map.Entry<String, String> entry : data.spectatorModeOverrides.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    if (id != null && entry.getValue() != null) {
                        try {
                            runtime.spectatorModeOverrides.put(id, SettingEnums.SpectatorMode.valueOf(entry.getValue()));
                        } catch (IllegalArgumentException ignored) {
                            // skip invalid enum value
                        }
                    }
                }
            }
        } catch (JsonSyntaxException ignored) {
            return new MatchRuntimeData();
        }
        return runtime;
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

    private static final class DeathRecordData {
        String runnerUuid;
        String runnerName = "";
        long matchTick;
        String killerName = "";
        String causeText = "";
        int livesRemainingAfter;
    }

    private static final class Data {
        Map<String, Integer> runnerLives = new LinkedHashMap<String, Integer>();
        Set<String> eliminatedRunners = new LinkedHashSet<String>();
        List<DeathRecordData> runnerDeaths = new ArrayList<DeathRecordData>();
        Map<String, Integer> hunterKills = new LinkedHashMap<String, Integer>();
        String dragonKiller = "";
        String winOutcome;
        String winReason = WinReason.NONE.name();
        Boolean savedDoDaylightCycle;
        boolean hasActiveCenter;
        int activeCenterX;
        int activeCenterZ;
        boolean hasMatchSpawn;
        int matchSpawnX;
        int matchSpawnY = 64;
        int matchSpawnZ;
        Map<String, String> spectatorModeOverrides = new LinkedHashMap<String, String>();
    }
}
