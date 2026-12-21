package com.artgreygod.topmanhunt.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.google.gson.annotations.SerializedName;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class ManhuntSettings {
    public static final int MAX_COORD = 29999000;
    public static final int MAX_BORDER_SIZE = 59999968;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    @SerializedName("lives.runner")
    public int livesRunner = 3;

    @SerializedName("lives.overrides")
    public Map<String, Integer> livesOverrides = new LinkedHashMap<String, Integer>();

    @SerializedName("start.teleportEveryone")
    public boolean startTeleportEveryone = true;

    @SerializedName("start.resetPlayers")
    public boolean startResetPlayers = true;

    @SerializedName("start.clearEnderChest")
    public boolean startClearEnderChest = true;

    @SerializedName("start.resetTimeAndWeather")
    public boolean startResetTimeAndWeather = true;

    @SerializedName("start.countdownSeconds")
    public int startCountdownSeconds = 10;

    @SerializedName("start.headStartSeconds")
    public int startHeadStartSeconds = 30;

    @SerializedName("start.headStartFreezeHunters")
    public boolean startHeadStartFreezeHunters = true;

    @SerializedName("start.headStartBlindHunters")
    public boolean startHeadStartBlindHunters = true;

    @SerializedName("start.headStartHuntersInvulnerable")
    public boolean startHeadStartHuntersInvulnerable = true;

    @SerializedName("respawn.atDeathSpot")
    public boolean respawnAtDeathSpot = false;

    @SerializedName("respawn.invulnerabilitySeconds")
    public int respawnInvulnerabilitySeconds = 10;

    @SerializedName("respawn.invulnerabilityAppliesTo")
    public SettingEnums.InvulnerabilityTarget respawnInvulnerabilityAppliesTo = SettingEnums.InvulnerabilityTarget.RUNNERS;

    @SerializedName("keepInventory.runners")
    public boolean keepInventoryRunners = false;

    @SerializedName("keepInventory.hunters")
    public boolean keepInventoryHunters = false;

    @SerializedName("spectator.defaultMode")
    public SettingEnums.SpectatorMode spectatorDefaultMode = SettingEnums.SpectatorMode.LOCKED;

    @SerializedName("spectator.allowSecondaryMode")
    public boolean spectatorAllowSecondaryMode = false;

    @SerializedName("compass.giveOnRelease")
    public boolean compassGiveOnRelease = true;

    @SerializedName("compass.updateMode")
    public SettingEnums.CompassUpdateMode compassUpdateMode = SettingEnums.CompassUpdateMode.AUTO;

    @SerializedName("compass.updateIntervalTicks")
    public int compassUpdateIntervalTicks = 20;

    @SerializedName("compass.crossDimensionMode")
    public SettingEnums.CrossDimensionMode compassCrossDimensionMode = SettingEnums.CrossDimensionMode.SPIN;

    @SerializedName("compass.bound")
    public boolean compassBound = true;

    @SerializedName("compass.runnerTracker")
    public boolean compassRunnerTracker = false;

    @SerializedName("hud.allowTracker")
    public boolean hudAllowTracker = true;

    @SerializedName("hud.allowDistance")
    public boolean hudAllowDistance = true;

    @SerializedName("hud.allowDimension")
    public boolean hudAllowDimension = true;

    @SerializedName("hud.allowLivesPanel")
    public boolean hudAllowLivesPanel = true;

    @SerializedName("hud.allowTeamList")
    public boolean hudAllowTeamList = true;

    @SerializedName("hud.allowTeammateCompass")
    public boolean hudAllowTeammateCompass = true;

    @SerializedName("hud.allowTimer")
    public boolean hudAllowTimer = true;

    @SerializedName("hud.hideRunnerLivesFromHunters")
    public boolean hudHideRunnerLivesFromHunters = false;

    @SerializedName("center.mode")
    public SettingEnums.CenterMode centerMode = SettingEnums.CenterMode.WORLD_SPAWN;

    @SerializedName("center.x")
    public int centerX = 0;

    @SerializedName("center.z")
    public int centerZ = 0;

    @SerializedName("center.randomMaxDistance")
    public int centerRandomMaxDistance = 20000;

    @SerializedName("center.randomMinDistance")
    public int centerRandomMinDistance = 0;

    @SerializedName("border.type")
    public SettingEnums.BorderType borderType = SettingEnums.BorderType.SOFT;

    @SerializedName("border.size")
    public int borderSize = 10000;

    @SerializedName("border.soft.graceSeconds")
    public int borderSoftGraceSeconds = 10;

    @SerializedName("border.soft.damageAmount")
    public float borderSoftDamageAmount = 2.0f;

    @SerializedName("border.soft.damageIntervalSeconds")
    public int borderSoftDamageIntervalSeconds = 1;

    @SerializedName("border.nether.mode")
    public SettingEnums.NetherBorderMode borderNetherMode = SettingEnums.NetherBorderMode.DIVIDE_BY_8;

    @SerializedName("border.nether.customSize")
    public int borderNetherCustomSize = 1250;

    @SerializedName("border.allowStartWithoutStronghold")
    public boolean borderAllowStartWithoutStronghold = false;

    @SerializedName("border.strongholdMargin")
    public int borderStrongholdMargin = 100;

    @SerializedName("pause.autoPauseOnRunnerDisconnect")
    public boolean pauseAutoPauseOnRunnerDisconnect = true;

    @SerializedName("pause.resumeCountdownSeconds")
    public int pauseResumeCountdownSeconds = 3;

    @SerializedName("disconnect.penalty.enabled")
    public boolean disconnectPenaltyEnabled = false;

    @SerializedName("disconnect.penalty.graceMinutes")
    public int disconnectPenaltyGraceMinutes = 5;

    @SerializedName("disconnect.penalty.minutesPerLife")
    public int disconnectPenaltyMinutesPerLife = 5;

    @SerializedName("friendlyFire.runners")
    public boolean friendlyFireRunners = false;

    @SerializedName("friendlyFire.hunters")
    public boolean friendlyFireHunters = false;

    @SerializedName("chat.defaultChannel")
    public SettingEnums.ChatChannel chatDefaultChannel = SettingEnums.ChatChannel.GLOBAL;

    @SerializedName("timeLimit.enabled")
    public boolean timeLimitEnabled = false;

    @SerializedName("timeLimit.minutes")
    public int timeLimitMinutes = 90;

    @SerializedName("announce.lifeLoss")
    public boolean announceLifeLoss = true;

    @SerializedName("nametags.hideEnemy")
    public boolean nametagsHideEnemy = false;

    public void validateAndSanitize() {
        livesRunner = clampInt(livesRunner, 1, 99);
        if (livesOverrides == null) {
            livesOverrides = new LinkedHashMap<String, Integer>();
        } else {
            Map<String, Integer> cleaned = new LinkedHashMap<String, Integer>();
            Iterator<Map.Entry<String, Integer>> it = livesOverrides.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Integer> entry = it.next();
                String key = entry.getKey();
                Integer val = entry.getValue();
                if (key == null || val == null) {
                    continue;
                }
                String trimmed = key.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                removeIgnoreCase(cleaned, trimmed);
                cleaned.put(trimmed, Integer.valueOf(clampInt(val.intValue(), 1, 99)));
            }
            livesOverrides = cleaned;
        }

        startCountdownSeconds = clampInt(startCountdownSeconds, 0, 60);
        startHeadStartSeconds = clampInt(startHeadStartSeconds, 0, 600);
        respawnInvulnerabilitySeconds = clampInt(respawnInvulnerabilitySeconds, 0, 60);
        if (respawnInvulnerabilityAppliesTo == null) {
            respawnInvulnerabilityAppliesTo = SettingEnums.InvulnerabilityTarget.RUNNERS;
        }

        if (spectatorDefaultMode == null) {
            spectatorDefaultMode = SettingEnums.SpectatorMode.LOCKED;
        }
        if (compassUpdateMode == null) {
            compassUpdateMode = SettingEnums.CompassUpdateMode.AUTO;
        }
        compassUpdateIntervalTicks = clampInt(compassUpdateIntervalTicks, 1, 200);
        if (compassCrossDimensionMode == null) {
            compassCrossDimensionMode = SettingEnums.CrossDimensionMode.SPIN;
        }

        if (centerMode == null) {
            centerMode = SettingEnums.CenterMode.WORLD_SPAWN;
        }
        centerX = clampInt(centerX, -MAX_COORD, MAX_COORD);
        centerZ = clampInt(centerZ, -MAX_COORD, MAX_COORD);
        centerRandomMaxDistance = clampInt(centerRandomMaxDistance, 0, MAX_COORD);
        centerRandomMinDistance = clampInt(centerRandomMinDistance, 0, MAX_COORD);
        if (centerRandomMinDistance > centerRandomMaxDistance) {
            centerRandomMinDistance = centerRandomMaxDistance;
        }

        if (borderType == null) {
            borderType = SettingEnums.BorderType.SOFT;
        }
        borderSize = clampInt(borderSize, 16, MAX_BORDER_SIZE);
        borderSoftGraceSeconds = clampInt(borderSoftGraceSeconds, 0, 300);
        if (!Float.isFinite(borderSoftDamageAmount)) {
            borderSoftDamageAmount = 2.0f;
        } else {
            borderSoftDamageAmount = clampFloat(borderSoftDamageAmount, 0.5f, 20.0f);
        }
        borderSoftDamageIntervalSeconds = clampInt(borderSoftDamageIntervalSeconds, 1, 60);
        if (borderNetherMode == null) {
            borderNetherMode = SettingEnums.NetherBorderMode.DIVIDE_BY_8;
        }
        borderNetherCustomSize = clampInt(borderNetherCustomSize, 16, MAX_BORDER_SIZE);
        borderStrongholdMargin = clampInt(borderStrongholdMargin, 0, 1000);

        pauseResumeCountdownSeconds = clampInt(pauseResumeCountdownSeconds, 0, 10);
        disconnectPenaltyGraceMinutes = clampInt(disconnectPenaltyGraceMinutes, 0, 120);
        disconnectPenaltyMinutesPerLife = clampInt(disconnectPenaltyMinutesPerLife, 1, 120);

        if (chatDefaultChannel == null) {
            chatDefaultChannel = SettingEnums.ChatChannel.GLOBAL;
        }
        timeLimitMinutes = clampInt(timeLimitMinutes, 1, 1440);
    }

    public int getLivesForRunner(String playerName) {
        if (playerName != null && livesOverrides != null) {
            for (Map.Entry<String, Integer> entry : livesOverrides.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(playerName) && entry.getValue() != null) {
                    return clampInt(entry.getValue().intValue(), 1, 99);
                }
            }
        }
        return livesRunner;
    }

    public void setLifeOverride(String playerName, Integer livesOrNull) {
        if (playerName == null) {
            return;
        }
        String trimmed = playerName.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        if (livesOverrides == null) {
            livesOverrides = new LinkedHashMap<String, Integer>();
        }
        removeIgnoreCase(livesOverrides, trimmed);
        if (livesOrNull != null && livesOrNull.intValue() > 0) {
            livesOverrides.put(trimmed, Integer.valueOf(clampInt(livesOrNull.intValue(), 1, 99)));
        }
    }

    public String toJson() {
        validateAndSanitize();
        return GSON.toJson(this);
    }

    public static ManhuntSettings fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            ManhuntSettings defaults = new ManhuntSettings();
            defaults.validateAndSanitize();
            return defaults;
        }
        try {
            ManhuntSettings parsed = GSON.fromJson(json, ManhuntSettings.class);
            if (parsed == null) {
                parsed = new ManhuntSettings();
            }
            parsed.validateAndSanitize();
            return parsed;
        } catch (JsonSyntaxException ex) {
            throw new IllegalArgumentException("Invalid settings JSON: " + ex.getMessage(), ex);
        }
    }

    public ManhuntSettings copy() {
        return fromJson(toJson());
    }

    private static void removeIgnoreCase(Map<String, Integer> map, String target) {
        Iterator<String> it = map.keySet().iterator();
        while (it.hasNext()) {
            if (it.next().equalsIgnoreCase(target)) {
                it.remove();
            }
        }
    }

    private static int clampInt(int value, int min, int max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    private static float clampFloat(float value, float min, float max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
