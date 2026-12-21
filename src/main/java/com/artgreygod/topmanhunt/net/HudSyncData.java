package com.artgreygod.topmanhunt.net;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;

import java.util.ArrayList;
import java.util.List;

/**
 * Wire DTO for per-player HUD synchronization (strictly redacted on the server per ARCH-4).
 */
public class HudSyncData {
    private static final Gson GSON = new Gson();

    public static final class RunnerHudEntry {
        public String name = "";
        public int lives = -1;
        public boolean eliminated = false;
        public boolean offline = false;
        /** Teammate locator, only filled for a runner's fellow runners. */
        public boolean located = false;
        public boolean hasBearing = false;
        public float bearingDegrees = 0.0f;
        public int distanceBlocks = -1;
        /** The teammate's dimension when it differs from yours, otherwise empty. */
        public String otherDimension = "";

        public RunnerHudEntry() {
        }

        public RunnerHudEntry(String name, int lives, boolean eliminated, boolean offline) {
            this.name = name == null ? "" : name;
            this.lives = lives;
            this.eliminated = eliminated;
            this.offline = offline;
        }
    }

    public String matchState = "LOBBY";
    public String pausedFromState = "";
    public long elapsedMatchTicks = 0L;
    public int phaseRemainingTicks = 0;
    public int resumeCountdownTicks = 0;
    public String pauseReason = "";
    /** RUNNERS_WIN / HUNTERS_WIN / NO_WINNER once the match has ENDED, otherwise empty. */
    public String winOutcome = "";
    public boolean timeLimitEnabled = false;
    public int timeLimitMinutes = 90;

    public String selfTeam = "SPECTATOR";
    public boolean selfSpectatorModeSwitchAllowed = false;
    public String selfSpectatorMode = "LOCKED";

    public boolean allowTracker = true;
    public boolean allowDistance = true;
    public boolean allowDimension = true;
    public boolean allowLivesPanel = true;
    public boolean allowTeamList = true;
    public boolean allowTimer = true;
    public boolean livesHiddenForSelf = false;

    public boolean trackerActive = false;
    public String trackerMode = "NO_TARGET";
    public String trackerTargetName = "";
    public boolean trackerTargetOffline = false;
    public boolean trackerHasBearing = false;
    public float trackerBearingDegrees = 0.0f;
    public int trackerDistanceBlocks = -1;
    public String trackerTargetDimension = "";

    public boolean softBorderOutside = false;
    public boolean softBorderDamaging = false;
    public int softBorderGraceRemainingTicks = 0;
    public int softBorderDistanceOutside = 0;

    public List<String> offlineRunners = new ArrayList<String>();
    public List<RunnerHudEntry> runners = new ArrayList<RunnerHudEntry>();
    public List<String> hunters = new ArrayList<String>();

    public String toJson() {
        return GSON.toJson(this);
    }

    public static HudSyncData fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new HudSyncData();
        }
        try {
            HudSyncData data = GSON.fromJson(json, HudSyncData.class);
            if (data == null) {
                return new HudSyncData();
            }
            if (data.offlineRunners == null) {
                data.offlineRunners = new ArrayList<String>();
            }
            if (data.runners == null) {
                data.runners = new ArrayList<RunnerHudEntry>();
            }
            if (data.hunters == null) {
                data.hunters = new ArrayList<String>();
            }
            return data;
        } catch (JsonSyntaxException ex) {
            return new HudSyncData();
        }
    }
}
