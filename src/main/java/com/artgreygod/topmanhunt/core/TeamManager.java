package com.artgreygod.topmanhunt.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class TeamManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static final class OperationResult {
        private final boolean ok;
        private final String errorKey;

        private OperationResult(boolean ok, String errorKey) {
            this.ok = ok;
            this.errorKey = errorKey;
        }

        public static OperationResult ok() {
            return new OperationResult(true, null);
        }

        public static OperationResult error(String errorKey) {
            return new OperationResult(false, errorKey);
        }

        public boolean isOk() {
            return ok;
        }

        public String getErrorKey() {
            return errorKey;
        }
    }

    private final Map<UUID, ManhuntTeam> assignments = new LinkedHashMap<UUID, ManhuntTeam>();
    private final Map<UUID, ManhuntTeam> pendingRequests = new LinkedHashMap<UUID, ManhuntTeam>();
    private final Set<UUID> randomizeExcluded = new LinkedHashSet<UUID>();
    private final Map<UUID, String> knownNames = new LinkedHashMap<UUID, String>();

    public ManhuntTeam getTeam(UUID uuid) {
        if (uuid == null) {
            return ManhuntTeam.SPECTATOR;
        }
        ManhuntTeam team = assignments.get(uuid);
        return team == null ? ManhuntTeam.SPECTATOR : team;
    }

    public void recordKnownPlayer(UUID uuid, String name) {
        if (uuid != null && name != null && !name.trim().isEmpty()) {
            knownNames.put(uuid, name.trim());
        }
    }

    public String getKnownName(UUID uuid) {
        return knownNames.get(uuid);
    }

    public Map<UUID, String> getKnownNames() {
        return Collections.unmodifiableMap(knownNames);
    }

    public void setTeam(UUID uuid, String name, ManhuntTeam team) {
        if (uuid == null || team == null) {
            return;
        }
        recordKnownPlayer(uuid, name);
        if (team == ManhuntTeam.SPECTATOR) {
            assignments.remove(uuid);
        } else {
            assignments.put(uuid, team);
        }
        pendingRequests.remove(uuid);
    }

    public OperationResult setTeamForMatchState(UUID uuid, String name, ManhuntTeam targetTeam, MatchState state) {
        if (uuid == null || targetTeam == null || state == null) {
            return OperationResult.error("top-manhunt.error.invalid_argument");
        }
        if (state == MatchState.LOBBY) {
            setTeam(uuid, name, targetTeam);
            return OperationResult.ok();
        }
        if (state == MatchState.ENDED) {
            return OperationResult.error("top-manhunt.error.match_ended_reset_required");
        }
        ManhuntTeam current = getTeam(uuid);
        if (current == ManhuntTeam.SPECTATOR && targetTeam == ManhuntTeam.HUNTER) {
            setTeam(uuid, name, ManhuntTeam.HUNTER);
            return OperationResult.ok();
        }
        if (targetTeam == ManhuntTeam.RUNNER) {
            return OperationResult.error("top-manhunt.error.cannot_add_runner_mid_match");
        }
        return OperationResult.error("top-manhunt.error.team_locked_mid_match");
    }

    public OperationResult requestTeam(UUID uuid, String name, ManhuntTeam requested, MatchState state) {
        if (state != MatchState.LOBBY) {
            return OperationResult.error("top-manhunt.error.lobby_only");
        }
        if (uuid == null || requested == null || requested == ManhuntTeam.SPECTATOR) {
            return OperationResult.error("top-manhunt.error.invalid_team_request");
        }
        recordKnownPlayer(uuid, name);
        pendingRequests.put(uuid, requested);
        return OperationResult.ok();
    }

    public OperationResult acceptRequest(UUID uuid, MatchState state) {
        if (state != MatchState.LOBBY) {
            return OperationResult.error("top-manhunt.error.lobby_only");
        }
        if (uuid == null) {
            return OperationResult.error("top-manhunt.error.no_pending_request");
        }
        ManhuntTeam requested = pendingRequests.remove(uuid);
        if (requested == null) {
            return OperationResult.error("top-manhunt.error.no_pending_request");
        }
        setTeam(uuid, getKnownName(uuid), requested);
        return OperationResult.ok();
    }

    public Map<UUID, ManhuntTeam> getPendingRequests() {
        return Collections.unmodifiableMap(pendingRequests);
    }

    public void clearRequests() {
        pendingRequests.clear();
    }

    public void setExcludedFromRandomize(UUID uuid, String name, boolean excluded) {
        if (uuid == null) {
            return;
        }
        recordKnownPlayer(uuid, name);
        if (excluded) {
            randomizeExcluded.add(uuid);
        } else {
            randomizeExcluded.remove(uuid);
        }
    }

    public boolean isExcludedFromRandomize(UUID uuid) {
        return uuid != null && randomizeExcluded.contains(uuid);
    }

    public Set<UUID> getRandomizeExcluded() {
        return Collections.unmodifiableSet(randomizeExcluded);
    }

    public OperationResult randomize(Collection<UUID> onlinePlayers, Map<UUID, String> onlineNames,
                                     int runnerCount, Random rng, MatchState state) {
        if (state != MatchState.LOBBY) {
            return OperationResult.error("top-manhunt.error.lobby_only");
        }
        if (runnerCount < 1) {
            return OperationResult.error("top-manhunt.error.invalid_runner_count");
        }
        if (onlineNames != null) {
            for (Map.Entry<UUID, String> e : onlineNames.entrySet()) {
                recordKnownPlayer(e.getKey(), e.getValue());
            }
        }
        Set<UUID> candidateSet = new LinkedHashSet<UUID>();
        if (onlinePlayers != null) {
            for (UUID id : onlinePlayers) {
                if (id != null && !randomizeExcluded.contains(id)) {
                    candidateSet.add(id);
                }
            }
        }
        for (UUID id : assignments.keySet()) {
            if (!randomizeExcluded.contains(id)) {
                candidateSet.add(id);
            }
        }
        if (candidateSet.size() < 2) {
            return OperationResult.error("top-manhunt.error.randomize_need_two_players");
        }
        if (runnerCount >= candidateSet.size()) {
            return OperationResult.error("top-manhunt.error.randomize_too_many_runners");
        }

        List<UUID> shuffled = new ArrayList<UUID>(candidateSet);
        Collections.shuffle(shuffled, rng);
        for (int i = 0; i < shuffled.size(); i++) {
            UUID id = shuffled.get(i);
            ManhuntTeam assigned = i < runnerCount ? ManhuntTeam.RUNNER : ManhuntTeam.HUNTER;
            setTeam(id, getKnownName(id), assigned);
        }
        return OperationResult.ok();
    }

    public List<UUID> getPlayersOnTeam(ManhuntTeam team) {
        List<UUID> result = new ArrayList<UUID>();
        for (Map.Entry<UUID, ManhuntTeam> entry : assignments.entrySet()) {
            if (entry.getValue() == team) {
                result.add(entry.getKey());
            }
        }
        return result;
    }

    public List<UUID> getOnlineSpectators(Collection<UUID> onlinePlayers) {
        List<UUID> result = new ArrayList<UUID>();
        if (onlinePlayers == null) {
            return result;
        }
        for (UUID id : onlinePlayers) {
            if (getTeam(id) == ManhuntTeam.SPECTATOR) {
                result.add(id);
            }
        }
        return result;
    }

    public boolean hasMinimumTeams() {
        return !getPlayersOnTeam(ManhuntTeam.RUNNER).isEmpty()
                && !getPlayersOnTeam(ManhuntTeam.HUNTER).isEmpty();
    }

    public String toJson() {
        Data data = new Data();
        for (Map.Entry<UUID, ManhuntTeam> entry : assignments.entrySet()) {
            if (entry.getValue() != null && entry.getValue() != ManhuntTeam.SPECTATOR) {
                data.assignments.put(entry.getKey().toString(), entry.getValue().getKey());
            }
        }
        for (UUID id : randomizeExcluded) {
            data.randomizeExcluded.add(id.toString());
        }
        for (Map.Entry<UUID, String> entry : knownNames.entrySet()) {
            data.knownNames.put(entry.getKey().toString(), entry.getValue());
        }
        return GSON.toJson(data);
    }

    public static TeamManager fromJson(String json) {
        TeamManager manager = new TeamManager();
        if (json == null || json.trim().isEmpty()) {
            return manager;
        }
        try {
            Data data = GSON.fromJson(json, Data.class);
            if (data == null) {
                return manager;
            }
            if (data.assignments != null) {
                for (Map.Entry<String, String> entry : data.assignments.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    ManhuntTeam team = ManhuntTeam.fromKey(entry.getValue());
                    if (id != null && team != null && team != ManhuntTeam.SPECTATOR) {
                        manager.assignments.put(id, team);
                    }
                }
            }
            if (data.randomizeExcluded != null) {
                for (String raw : data.randomizeExcluded) {
                    UUID id = parseUuid(raw);
                    if (id != null) {
                        manager.randomizeExcluded.add(id);
                    }
                }
            }
            if (data.knownNames != null) {
                for (Map.Entry<String, String> entry : data.knownNames.entrySet()) {
                    UUID id = parseUuid(entry.getKey());
                    if (id != null && entry.getValue() != null) {
                        manager.knownNames.put(id, entry.getValue());
                    }
                }
            }
        } catch (JsonSyntaxException ignored) {
            return new TeamManager();
        }
        return manager;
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

    private static final class Data {
        Map<String, String> assignments = new LinkedHashMap<String, String>();
        Set<String> randomizeExcluded = new LinkedHashSet<String>();
        Map<String, String> knownNames = new LinkedHashMap<String, String>();
    }
}
