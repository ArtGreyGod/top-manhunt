package com.artgreygod.topmanhunt.net;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Wire DTO for the full TOP Manhunt screen snapshot (role- and visibility-redacted server-side).
 */
public class GuiSyncData {
    private static final Gson GSON = new Gson();

    public static final class PlayerRow {
        public String name = "";
        public String team = "SPECTATOR";
        public boolean online = false;
        public boolean eliminated = false;
        public int lives = -1;

        public PlayerRow() {
        }

        public PlayerRow(String name, String team, boolean online, boolean eliminated, int lives) {
            this.name = name == null ? "" : name;
            this.team = team == null ? "SPECTATOR" : team;
            this.online = online;
            this.eliminated = eliminated;
            this.lives = lives;
        }
    }

    public static final class TeamRequestRow {
        public String playerName = "";
        public String requestedTeam = "RUNNER";

        public TeamRequestRow() {
        }

        public TeamRequestRow(String playerName, String requestedTeam) {
            this.playerName = playerName == null ? "" : playerName;
            this.requestedTeam = requestedTeam == null ? "RUNNER" : requestedTeam;
        }
    }

    public static final class CoHostRow {
        public String name = "";
        public boolean changeSettings = true;
        public boolean assignTeams = true;
        public boolean startMatch = true;
        public boolean pauseResume = true;
        public boolean reset = true;
    }

    public String modVersion = "";
    public String matchState = "LOBBY";
    public boolean settingsEditable = true;
    public String role = "VIEWER";

    public boolean isMainHost = false;
    public boolean isCoHost = false;
    public boolean canChangeSettings = false;
    public boolean canAssignTeams = false;
    public boolean canStartMatch = false;
    public boolean canPauseResume = false;
    public boolean canReset = false;
    public boolean canEndMatch = false;
    /** Main host only, between matches. */
    public boolean canRegenerateWorld = false;
    public boolean worldRegenPending = false;

    public String mainHostName = "(none)";
    public String pauseReason = "";
    public boolean hasActiveCenter = false;
    public int activeCenterX = 0;
    public int activeCenterZ = 0;

    public String strongholdStatus = "OK";
    public boolean strongholdBlocking = false;
    public boolean strongholdFound = false;
    public int strongholdDistance = -1;
    public boolean strongholdCoordsVisible = false;
    public int strongholdX = 0;
    public int strongholdZ = 0;

    public Map<String, String> settings = new LinkedHashMap<String, String>();
    public List<PlayerRow> players = new ArrayList<PlayerRow>();
    public List<TeamRequestRow> teamRequests = new ArrayList<TeamRequestRow>();
    public List<CoHostRow> coHosts = new ArrayList<CoHostRow>();
    public List<String> presets = new ArrayList<String>();

    /** Legacy plain-text feedback (kept for compatibility; prefer {@link #feedbackKey}). */
    public String feedbackText = "";
    /** Translation key of the last action's feedback, resolved on the client (ARCH-7). */
    public String feedbackKey = "";
    /** Arguments for {@link #feedbackKey}; see GuiText#resolveArg for the {@code $kind:} conventions. */
    public List<String> feedbackArgs = new ArrayList<String>();
    public boolean feedbackError = false;

    public String toJson() {
        return GSON.toJson(this);
    }

    public static GuiSyncData fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new GuiSyncData();
        }
        try {
            GuiSyncData data = GSON.fromJson(json, GuiSyncData.class);
            if (data == null) {
                return new GuiSyncData();
            }
            if (data.settings == null) {
                data.settings = new LinkedHashMap<String, String>();
            }
            if (data.players == null) {
                data.players = new ArrayList<PlayerRow>();
            }
            if (data.teamRequests == null) {
                data.teamRequests = new ArrayList<TeamRequestRow>();
            }
            if (data.coHosts == null) {
                data.coHosts = new ArrayList<CoHostRow>();
            }
            if (data.presets == null) {
                data.presets = new ArrayList<String>();
            }
            if (data.feedbackArgs == null) {
                data.feedbackArgs = new ArrayList<String>();
            }
            if (data.feedbackKey == null) {
                data.feedbackKey = "";
            }
            return data;
        } catch (JsonSyntaxException ex) {
            return new GuiSyncData();
        }
    }
}
