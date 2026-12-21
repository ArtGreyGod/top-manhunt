package com.artgreygod.topmanhunt.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure-Java description of how settings are grouped and ordered in the settings screen.
 * Lives outside the client package so tests can verify every registry key is placed exactly once.
 */
public final class SettingsLayout {
    public enum Page {
        RULES,
        TRACKING,
        WORLD
    }

    public static final class Section {
        private final String id;
        private final Page page;
        private final List<String> keys;

        Section(String id, Page page, String... keys) {
            this.id = id;
            this.page = page;
            this.keys = Collections.unmodifiableList(Arrays.asList(keys));
        }

        /** Short id used to build the translation key {@code top-manhunt.gui.section.<id>}. */
        public String getId() {
            return id;
        }

        public Page getPage() {
            return page;
        }

        public List<String> getKeys() {
            return keys;
        }
    }

    private static final List<Section> SECTIONS = Collections.unmodifiableList(Arrays.asList(
            new Section("lives", Page.RULES,
                    "lives.runner",
                    "lives.overrides",
                    "keepInventory.runners",
                    "keepInventory.hunters",
                    "respawn.atDeathSpot",
                    "respawn.invulnerabilitySeconds",
                    "respawn.invulnerabilityAppliesTo"),
            new Section("start", Page.RULES,
                    "start.countdownSeconds",
                    "start.headStartSeconds",
                    "start.headStartFreezeHunters",
                    "start.headStartBlindHunters",
                    "start.headStartHuntersInvulnerable",
                    "start.teleportEveryone",
                    "start.resetPlayers",
                    "start.clearEnderChest",
                    "start.resetTimeAndWeather"),
            new Section("time_limit", Page.RULES,
                    "timeLimit.enabled",
                    "timeLimit.minutes"),
            new Section("pause", Page.RULES,
                    "pause.autoPauseOnRunnerDisconnect",
                    "pause.resumeCountdownSeconds",
                    "disconnect.penalty.enabled",
                    "disconnect.penalty.graceMinutes",
                    "disconnect.penalty.minutesPerLife"),
            new Section("social", Page.RULES,
                    "chat.defaultChannel",
                    "announce.lifeLoss",
                    "friendlyFire.runners",
                    "friendlyFire.hunters",
                    "nametags.hideEnemy"),
            new Section("spectators", Page.RULES,
                    "spectator.defaultMode",
                    "spectator.allowSecondaryMode"),
            new Section("compass", Page.TRACKING,
                    "compass.giveOnRelease",
                    "compass.bound",
                    "compass.updateMode",
                    "compass.updateIntervalTicks",
                    "compass.crossDimensionMode",
                    "compass.runnerTracker"),
            new Section("hud", Page.TRACKING,
                    "hud.allowTracker",
                    "hud.allowTeammateCompass",
                    "hud.allowDistance",
                    "hud.allowDimension",
                    "hud.allowTimer",
                    "hud.allowLivesPanel",
                    "hud.hideRunnerLivesFromHunters",
                    "hud.allowTeamList"),
            new Section("center", Page.WORLD,
                    "center.mode",
                    "center.x",
                    "center.z",
                    "center.randomMinDistance",
                    "center.randomMaxDistance"),
            new Section("border", Page.WORLD,
                    "border.type",
                    "border.size",
                    "border.soft.graceSeconds",
                    "border.soft.damageAmount",
                    "border.soft.damageIntervalSeconds"),
            new Section("nether_border", Page.WORLD,
                    "border.nether.mode",
                    "border.nether.customSize"),
            new Section("stronghold", Page.WORLD,
                    "border.strongholdMargin",
                    "border.allowStartWithoutStronghold")
    ));

    private SettingsLayout() {
    }

    public static List<Section> getSections() {
        return SECTIONS;
    }

    public static List<Section> getSections(Page page) {
        List<Section> out = new ArrayList<Section>();
        for (Section s : SECTIONS) {
            if (s.page == page) {
                out.add(s);
            }
        }
        return out;
    }

    /** Registry keys that no section lists (shown in a trailing "Other" section so nothing is ever hidden). */
    public static List<String> getUnplacedKeys() {
        Set<String> placed = new LinkedHashSet<String>();
        for (Section s : SECTIONS) {
            placed.addAll(s.keys);
        }
        List<String> out = new ArrayList<String>();
        for (String key : SettingsRegistry.getAllKeys()) {
            if (!placed.contains(key)) {
                out.add(key);
            }
        }
        return out;
    }

    /**
     * Whether a setting row is relevant given the current values. Dependent settings are hidden when
     * their parent option makes them meaningless (they stay reachable via {@code /manhunt settings}).
     */
    public static boolean isRelevant(String key, Map<String, String> values) {
        if (values == null) {
            return true;
        }
        if ("center.x".equals(key) || "center.z".equals(key)) {
            return is(values, "center.mode", "FIXED");
        }
        if ("center.randomMinDistance".equals(key) || "center.randomMaxDistance".equals(key)) {
            return is(values, "center.mode", "RANDOM");
        }
        if ("border.size".equals(key)) {
            return !is(values, "border.type", "OFF");
        }
        if (key.startsWith("border.soft.")) {
            return is(values, "border.type", "SOFT");
        }
        if ("border.nether.mode".equals(key)) {
            return !is(values, "border.type", "OFF");
        }
        if ("border.nether.customSize".equals(key)) {
            return !is(values, "border.type", "OFF") && is(values, "border.nether.mode", "CUSTOM");
        }
        if ("timeLimit.minutes".equals(key)) {
            return isTrue(values, "timeLimit.enabled");
        }
        if ("disconnect.penalty.graceMinutes".equals(key) || "disconnect.penalty.minutesPerLife".equals(key)) {
            return isTrue(values, "disconnect.penalty.enabled");
        }
        if ("start.headStartFreezeHunters".equals(key)
                || "start.headStartBlindHunters".equals(key)
                || "start.headStartHuntersInvulnerable".equals(key)) {
            return !is(values, "start.headStartSeconds", "0");
        }
        if ("start.clearEnderChest".equals(key)) {
            return isTrue(values, "start.resetPlayers");
        }
        if ("respawn.invulnerabilityAppliesTo".equals(key)) {
            return !is(values, "respawn.invulnerabilitySeconds", "0");
        }
        if ("compass.updateIntervalTicks".equals(key)) {
            return is(values, "compass.updateMode", "AUTO");
        }
        if ("hud.allowDistance".equals(key) || "hud.allowDimension".equals(key)) {
            return isTrue(values, "hud.allowTracker");
        }
        if ("hud.hideRunnerLivesFromHunters".equals(key)) {
            return isTrue(values, "hud.allowLivesPanel");
        }
        return true;
    }

    private static boolean is(Map<String, String> values, String key, String expected) {
        String v = values.get(key);
        return v != null && v.equalsIgnoreCase(expected);
    }

    private static boolean isTrue(Map<String, String> values, String key) {
        return is(values, key, "true");
    }
}
