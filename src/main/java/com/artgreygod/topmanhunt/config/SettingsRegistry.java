package com.artgreygod.topmanhunt.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class SettingsRegistry {
    public enum SettingType {
        BOOLEAN,
        INTEGER,
        FLOAT,
        ENUM,
        OVERRIDES_MAP
    }

    public static final class SetResult {
        private final boolean ok;
        private final String valueOrError;

        private SetResult(boolean ok, String valueOrError) {
            this.ok = ok;
            this.valueOrError = valueOrError;
        }

        public static SetResult ok(String normalizedValue) {
            return new SetResult(true, normalizedValue);
        }

        public static SetResult error(String message) {
            return new SetResult(false, message);
        }

        public boolean isOk() {
            return ok;
        }

        public String getValueOrError() {
            return valueOrError;
        }
    }

    public interface SettingAccessor {
        String get(ManhuntSettings settings);

        SetResult set(ManhuntSettings settings, String rawValue);
    }

    public static final class SettingEntry {
        private final String key;
        private final SettingType type;
        private final boolean mainHostOnly;
        private final List<String> suggestions;
        private final SettingAccessor accessor;
        private double min = Double.NaN;
        private double max = Double.NaN;

        private SettingEntry(String key, SettingType type, boolean mainHostOnly, List<String> suggestions, SettingAccessor accessor) {
            this.key = key;
            this.type = type;
            this.mainHostOnly = mainHostOnly;
            this.suggestions = Collections.unmodifiableList(suggestions);
            this.accessor = accessor;
        }

        public String getKey() {
            return key;
        }

        public SettingType getType() {
            return type;
        }

        public boolean isMainHostOnly() {
            return mainHostOnly;
        }

        public List<String> getSuggestions() {
            return suggestions;
        }

        /** Lower bound for numeric settings, or {@code NaN} when not numeric. */
        public double getMin() {
            return min;
        }

        /** Upper bound for numeric settings, or {@code NaN} when not numeric. */
        public double getMax() {
            return max;
        }

        private SettingEntry withRange(double min, double max) {
            this.min = min;
            this.max = max;
            return this;
        }

        public String getValue(ManhuntSettings settings) {
            return accessor.get(settings);
        }

        public SetResult setValue(ManhuntSettings settings, String rawValue) {
            return accessor.set(settings, rawValue);
        }
    }

    private interface BooleanGetter {
        boolean get(ManhuntSettings s);
    }

    private interface BooleanSetter {
        void set(ManhuntSettings s, boolean v);
    }

    private interface IntGetter {
        int get(ManhuntSettings s);
    }

    private interface IntSetter {
        void set(ManhuntSettings s, int v);
    }

    private interface FloatGetter {
        float get(ManhuntSettings s);
    }

    private interface FloatSetter {
        void set(ManhuntSettings s, float v);
    }

    private interface EnumGetter<E extends Enum<E>> {
        E get(ManhuntSettings s);
    }

    private interface EnumSetter<E extends Enum<E>> {
        void set(ManhuntSettings s, E v);
    }

    private static final String OVERRIDES_PREFIX = "lives.overrides.";
    private static final Map<String, SettingEntry> ENTRIES = new LinkedHashMap<String, SettingEntry>();
    private static final List<String> ORDERED_KEYS = new ArrayList<String>();

    static {
        addInt("lives.runner", 1, 99, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.livesRunner; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.livesRunner = v; }
        });

        registerOverridesEntry();

        addBool("start.teleportEveryone", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.startTeleportEveryone; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.startTeleportEveryone = v; }
        });
        addBool("start.resetPlayers", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.startResetPlayers; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.startResetPlayers = v; }
        });
        addBool("start.clearEnderChest", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.startClearEnderChest; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.startClearEnderChest = v; }
        });
        addBool("start.resetTimeAndWeather", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.startResetTimeAndWeather; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.startResetTimeAndWeather = v; }
        });
        addInt("start.countdownSeconds", 0, 60, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.startCountdownSeconds; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.startCountdownSeconds = v; }
        });
        addInt("start.headStartSeconds", 0, 600, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.startHeadStartSeconds; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.startHeadStartSeconds = v; }
        });
        addBool("start.headStartFreezeHunters", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.startHeadStartFreezeHunters; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.startHeadStartFreezeHunters = v; }
        });
        addBool("start.headStartBlindHunters", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.startHeadStartBlindHunters; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.startHeadStartBlindHunters = v; }
        });
        addBool("start.headStartHuntersInvulnerable", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.startHeadStartHuntersInvulnerable; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.startHeadStartHuntersInvulnerable = v; }
        });

        addBool("respawn.atDeathSpot", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.respawnAtDeathSpot; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.respawnAtDeathSpot = v; }
        });
        addInt("respawn.invulnerabilitySeconds", 0, 60, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.respawnInvulnerabilitySeconds; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.respawnInvulnerabilitySeconds = v; }
        });
        addEnum("respawn.invulnerabilityAppliesTo", false, SettingEnums.InvulnerabilityTarget.class, new EnumGetter<SettingEnums.InvulnerabilityTarget>() {
            @Override public SettingEnums.InvulnerabilityTarget get(ManhuntSettings s) { return s.respawnInvulnerabilityAppliesTo; }
        }, new EnumSetter<SettingEnums.InvulnerabilityTarget>() {
            @Override public void set(ManhuntSettings s, SettingEnums.InvulnerabilityTarget v) { s.respawnInvulnerabilityAppliesTo = v; }
        });

        addBool("keepInventory.runners", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.keepInventoryRunners; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.keepInventoryRunners = v; }
        });
        addBool("keepInventory.hunters", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.keepInventoryHunters; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.keepInventoryHunters = v; }
        });

        addEnum("spectator.defaultMode", true, SettingEnums.SpectatorMode.class, new EnumGetter<SettingEnums.SpectatorMode>() {
            @Override public SettingEnums.SpectatorMode get(ManhuntSettings s) { return s.spectatorDefaultMode; }
        }, new EnumSetter<SettingEnums.SpectatorMode>() {
            @Override public void set(ManhuntSettings s, SettingEnums.SpectatorMode v) { s.spectatorDefaultMode = v; }
        });
        addBool("spectator.allowSecondaryMode", true, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.spectatorAllowSecondaryMode; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.spectatorAllowSecondaryMode = v; }
        });

        addBool("compass.giveOnRelease", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.compassGiveOnRelease; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.compassGiveOnRelease = v; }
        });
        addEnum("compass.updateMode", false, SettingEnums.CompassUpdateMode.class, new EnumGetter<SettingEnums.CompassUpdateMode>() {
            @Override public SettingEnums.CompassUpdateMode get(ManhuntSettings s) { return s.compassUpdateMode; }
        }, new EnumSetter<SettingEnums.CompassUpdateMode>() {
            @Override public void set(ManhuntSettings s, SettingEnums.CompassUpdateMode v) { s.compassUpdateMode = v; }
        });
        addInt("compass.updateIntervalTicks", 1, 200, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.compassUpdateIntervalTicks; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.compassUpdateIntervalTicks = v; }
        });
        addEnum("compass.crossDimensionMode", false, SettingEnums.CrossDimensionMode.class, new EnumGetter<SettingEnums.CrossDimensionMode>() {
            @Override public SettingEnums.CrossDimensionMode get(ManhuntSettings s) { return s.compassCrossDimensionMode; }
        }, new EnumSetter<SettingEnums.CrossDimensionMode>() {
            @Override public void set(ManhuntSettings s, SettingEnums.CrossDimensionMode v) { s.compassCrossDimensionMode = v; }
        });
        addBool("compass.bound", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.compassBound; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.compassBound = v; }
        });
        addBool("compass.runnerTracker", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.compassRunnerTracker; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.compassRunnerTracker = v; }
        });

        addBool("hud.allowTracker", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.hudAllowTracker; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.hudAllowTracker = v; }
        });
        addBool("hud.allowTeammateCompass", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.hudAllowTeammateCompass; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.hudAllowTeammateCompass = v; }
        });
        addBool("hud.allowDistance", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.hudAllowDistance; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.hudAllowDistance = v; }
        });
        addBool("hud.allowDimension", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.hudAllowDimension; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.hudAllowDimension = v; }
        });
        addBool("hud.allowLivesPanel", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.hudAllowLivesPanel; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.hudAllowLivesPanel = v; }
        });
        addBool("hud.allowTeamList", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.hudAllowTeamList; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.hudAllowTeamList = v; }
        });
        addBool("hud.allowTimer", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.hudAllowTimer; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.hudAllowTimer = v; }
        });
        addBool("hud.hideRunnerLivesFromHunters", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.hudHideRunnerLivesFromHunters; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.hudHideRunnerLivesFromHunters = v; }
        });

        addEnum("center.mode", false, SettingEnums.CenterMode.class, new EnumGetter<SettingEnums.CenterMode>() {
            @Override public SettingEnums.CenterMode get(ManhuntSettings s) { return s.centerMode; }
        }, new EnumSetter<SettingEnums.CenterMode>() {
            @Override public void set(ManhuntSettings s, SettingEnums.CenterMode v) { s.centerMode = v; }
        });
        addInt("center.x", -ManhuntSettings.MAX_COORD, ManhuntSettings.MAX_COORD, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.centerX; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.centerX = v; }
        });
        addInt("center.z", -ManhuntSettings.MAX_COORD, ManhuntSettings.MAX_COORD, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.centerZ; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.centerZ = v; }
        });
        register(new SettingEntry("center.randomMaxDistance", SettingType.INTEGER, false, Collections.<String>emptyList(), new SettingAccessor() {
            @Override
            public String get(ManhuntSettings s) {
                return Integer.toString(s.centerRandomMaxDistance);
            }

            @Override
            public SetResult set(ManhuntSettings s, String rawValue) {
                Integer parsed = parseIntInRange(rawValue, 0, ManhuntSettings.MAX_COORD);
                if (parsed == null) {
                    return SetResult.error("Expected an integer between 0 and " + ManhuntSettings.MAX_COORD);
                }
                if (parsed.intValue() < s.centerRandomMinDistance) {
                    return SetResult.error("center.randomMaxDistance (" + parsed + ") cannot be less than center.randomMinDistance (" + s.centerRandomMinDistance + ")");
                }
                s.centerRandomMaxDistance = parsed.intValue();
                return SetResult.ok(Integer.toString(s.centerRandomMaxDistance));
            }
        }).withRange(0, ManhuntSettings.MAX_COORD));
        register(new SettingEntry("center.randomMinDistance", SettingType.INTEGER, false, Collections.<String>emptyList(), new SettingAccessor() {
            @Override
            public String get(ManhuntSettings s) {
                return Integer.toString(s.centerRandomMinDistance);
            }

            @Override
            public SetResult set(ManhuntSettings s, String rawValue) {
                Integer parsed = parseIntInRange(rawValue, 0, ManhuntSettings.MAX_COORD);
                if (parsed == null) {
                    return SetResult.error("Expected an integer between 0 and " + ManhuntSettings.MAX_COORD);
                }
                if (parsed.intValue() > s.centerRandomMaxDistance) {
                    return SetResult.error("center.randomMinDistance (" + parsed + ") cannot exceed center.randomMaxDistance (" + s.centerRandomMaxDistance + ")");
                }
                s.centerRandomMinDistance = parsed.intValue();
                return SetResult.ok(Integer.toString(s.centerRandomMinDistance));
            }
        }).withRange(0, ManhuntSettings.MAX_COORD));

        addEnum("border.type", false, SettingEnums.BorderType.class, new EnumGetter<SettingEnums.BorderType>() {
            @Override public SettingEnums.BorderType get(ManhuntSettings s) { return s.borderType; }
        }, new EnumSetter<SettingEnums.BorderType>() {
            @Override public void set(ManhuntSettings s, SettingEnums.BorderType v) { s.borderType = v; }
        });
        addInt("border.size", 16, ManhuntSettings.MAX_BORDER_SIZE, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.borderSize; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.borderSize = v; }
        });
        addInt("border.soft.graceSeconds", 0, 300, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.borderSoftGraceSeconds; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.borderSoftGraceSeconds = v; }
        });
        addFloat("border.soft.damageAmount", 0.5f, 20.0f, new FloatGetter() {
            @Override public float get(ManhuntSettings s) { return s.borderSoftDamageAmount; }
        }, new FloatSetter() {
            @Override public void set(ManhuntSettings s, float v) { s.borderSoftDamageAmount = v; }
        });
        addInt("border.soft.damageIntervalSeconds", 1, 60, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.borderSoftDamageIntervalSeconds; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.borderSoftDamageIntervalSeconds = v; }
        });
        addEnum("border.nether.mode", false, SettingEnums.NetherBorderMode.class, new EnumGetter<SettingEnums.NetherBorderMode>() {
            @Override public SettingEnums.NetherBorderMode get(ManhuntSettings s) { return s.borderNetherMode; }
        }, new EnumSetter<SettingEnums.NetherBorderMode>() {
            @Override public void set(ManhuntSettings s, SettingEnums.NetherBorderMode v) { s.borderNetherMode = v; }
        });
        addInt("border.nether.customSize", 16, ManhuntSettings.MAX_BORDER_SIZE, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.borderNetherCustomSize; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.borderNetherCustomSize = v; }
        });
        addBool("border.allowStartWithoutStronghold", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.borderAllowStartWithoutStronghold; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.borderAllowStartWithoutStronghold = v; }
        });
        addInt("border.strongholdMargin", 0, 1000, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.borderStrongholdMargin; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.borderStrongholdMargin = v; }
        });

        addBool("pause.autoPauseOnRunnerDisconnect", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.pauseAutoPauseOnRunnerDisconnect; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.pauseAutoPauseOnRunnerDisconnect = v; }
        });
        addInt("pause.resumeCountdownSeconds", 0, 10, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.pauseResumeCountdownSeconds; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.pauseResumeCountdownSeconds = v; }
        });

        addBool("disconnect.penalty.enabled", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.disconnectPenaltyEnabled; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.disconnectPenaltyEnabled = v; }
        });
        addInt("disconnect.penalty.graceMinutes", 0, 120, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.disconnectPenaltyGraceMinutes; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.disconnectPenaltyGraceMinutes = v; }
        });
        addInt("disconnect.penalty.minutesPerLife", 1, 120, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.disconnectPenaltyMinutesPerLife; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.disconnectPenaltyMinutesPerLife = v; }
        });

        addBool("friendlyFire.runners", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.friendlyFireRunners; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.friendlyFireRunners = v; }
        });
        addBool("friendlyFire.hunters", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.friendlyFireHunters; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.friendlyFireHunters = v; }
        });

        addEnum("chat.defaultChannel", false, SettingEnums.ChatChannel.class, new EnumGetter<SettingEnums.ChatChannel>() {
            @Override public SettingEnums.ChatChannel get(ManhuntSettings s) { return s.chatDefaultChannel; }
        }, new EnumSetter<SettingEnums.ChatChannel>() {
            @Override public void set(ManhuntSettings s, SettingEnums.ChatChannel v) { s.chatDefaultChannel = v; }
        });

        addBool("timeLimit.enabled", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.timeLimitEnabled; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.timeLimitEnabled = v; }
        });
        addInt("timeLimit.minutes", 1, 1440, new IntGetter() {
            @Override public int get(ManhuntSettings s) { return s.timeLimitMinutes; }
        }, new IntSetter() {
            @Override public void set(ManhuntSettings s, int v) { s.timeLimitMinutes = v; }
        });

        addBool("announce.lifeLoss", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.announceLifeLoss; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.announceLifeLoss = v; }
        });
        addBool("nametags.hideEnemy", false, new BooleanGetter() {
            @Override public boolean get(ManhuntSettings s) { return s.nametagsHideEnemy; }
        }, new BooleanSetter() {
            @Override public void set(ManhuntSettings s, boolean v) { s.nametagsHideEnemy = v; }
        });
    }

    private SettingsRegistry() {
    }

    public static List<String> getAllKeys() {
        return Collections.unmodifiableList(ORDERED_KEYS);
    }

    public static SettingEntry getEntry(String key) {
        if (key == null) {
            return null;
        }
        return ENTRIES.get(key);
    }

    public static boolean hasKey(String key) {
        if (key == null) {
            return false;
        }
        if (ENTRIES.containsKey(key)) {
            return true;
        }
        return key.startsWith(OVERRIDES_PREFIX) && key.length() > OVERRIDES_PREFIX.length();
    }

    public static boolean isMainHostOnly(String key) {
        SettingEntry entry = getEntry(key);
        return entry != null && entry.isMainHostOnly();
    }

    public static String get(ManhuntSettings settings, String key) {
        if (key == null) {
            return null;
        }
        SettingEntry entry = ENTRIES.get(key);
        if (entry != null) {
            return entry.getValue(settings);
        }
        if (key.startsWith(OVERRIDES_PREFIX) && key.length() > OVERRIDES_PREFIX.length()) {
            String playerName = key.substring(OVERRIDES_PREFIX.length());
            if (settings.livesOverrides != null) {
                for (Map.Entry<String, Integer> e : settings.livesOverrides.entrySet()) {
                    if (e.getKey().equalsIgnoreCase(playerName)) {
                        return String.valueOf(e.getValue());
                    }
                }
            }
            return "(default: " + settings.livesRunner + ")";
        }
        return null;
    }

    public static SetResult set(ManhuntSettings settings, String key, String rawValue) {
        if (key == null) {
            return SetResult.error("Unknown setting key");
        }
        SettingEntry entry = ENTRIES.get(key);
        if (entry != null) {
            return entry.setValue(settings, rawValue);
        }
        if (key.startsWith(OVERRIDES_PREFIX) && key.length() > OVERRIDES_PREFIX.length()) {
            String playerName = key.substring(OVERRIDES_PREFIX.length()).trim();
            if (playerName.isEmpty()) {
                return SetResult.error("Player name cannot be empty");
            }
            String trimmedVal = rawValue == null ? "" : rawValue.trim();
            if ("remove".equalsIgnoreCase(trimmedVal) || "clear".equalsIgnoreCase(trimmedVal) || "0".equals(trimmedVal)) {
                settings.setLifeOverride(playerName, null);
                return SetResult.ok(formatOverrides(settings.livesOverrides));
            }
            Integer count = parseIntInRange(trimmedVal, 1, 99);
            if (count == null) {
                return SetResult.error("Expected an integer between 1 and 99 (or 'remove'/'0')");
            }
            settings.setLifeOverride(playerName, count);
            return SetResult.ok(formatOverrides(settings.livesOverrides));
        }
        return SetResult.error("Unknown setting: " + key);
    }

    public static List<String> getSuggestionsForKey(String key) {
        if (key == null) {
            return Collections.emptyList();
        }
        SettingEntry entry = ENTRIES.get(key);
        if (entry != null) {
            return entry.getSuggestions();
        }
        return Collections.emptyList();
    }

    private static void register(SettingEntry entry) {
        ENTRIES.put(entry.getKey(), entry);
        ORDERED_KEYS.add(entry.getKey());
    }

    private static void registerOverridesEntry() {
        List<String> suggestions = new ArrayList<String>();
        suggestions.add("clear");
        register(new SettingEntry("lives.overrides", SettingType.OVERRIDES_MAP, false, suggestions, new SettingAccessor() {
            @Override
            public String get(ManhuntSettings s) {
                return formatOverrides(s.livesOverrides);
            }

            @Override
            public SetResult set(ManhuntSettings s, String rawValue) {
                String trimmed = rawValue == null ? "" : rawValue.trim();
                if (trimmed.isEmpty() || "clear".equalsIgnoreCase(trimmed) || "{}".equals(trimmed)) {
                    s.livesOverrides.clear();
                    return SetResult.ok("{}");
                }
                String[] parts = trimmed.split(",");
                if (parts.length > 1 || (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
                    String inner = trimmed;
                    if (inner.startsWith("{") && inner.endsWith("}")) {
                        inner = inner.substring(1, inner.length() - 1).trim();
                        if (inner.isEmpty()) {
                            s.livesOverrides.clear();
                            return SetResult.ok("{}");
                        }
                        parts = inner.split(",");
                    }
                    Map<String, Integer> replacement = new LinkedHashMap<String, Integer>();
                    for (String part : parts) {
                        String p = part.trim();
                        if (p.isEmpty()) {
                            continue;
                        }
                        String[] kv = splitPair(p);
                        if (kv == null) {
                            return SetResult.error("Expected player=lives pairs, got: " + p);
                        }
                        if ("remove".equalsIgnoreCase(kv[1]) || "0".equals(kv[1])) {
                            continue;
                        }
                        Integer count = parseIntInRange(kv[1], 1, 99);
                        if (count == null) {
                            return SetResult.error("Lives for " + kv[0] + " must be between 1 and 99");
                        }
                        replacement.put(kv[0], count);
                    }
                    s.livesOverrides.clear();
                    for (Map.Entry<String, Integer> e : replacement.entrySet()) {
                        s.setLifeOverride(e.getKey(), e.getValue());
                    }
                    return SetResult.ok(formatOverrides(s.livesOverrides));
                }

                String[] kv = splitPair(trimmed);
                if (kv == null) {
                    return SetResult.error("Expected 'clear', '{}', or 'player=lives' (1-99)");
                }
                if ("remove".equalsIgnoreCase(kv[1]) || "0".equals(kv[1])) {
                    s.setLifeOverride(kv[0], null);
                    return SetResult.ok(formatOverrides(s.livesOverrides));
                }
                Integer count = parseIntInRange(kv[1], 1, 99);
                if (count == null) {
                    return SetResult.error("Lives for " + kv[0] + " must be between 1 and 99 (or 'remove'/'0')");
                }
                s.setLifeOverride(kv[0], count);
                return SetResult.ok(formatOverrides(s.livesOverrides));
            }
        }));
    }

    private static String[] splitPair(String token) {
        int sep = token.indexOf('=');
        if (sep < 0) {
            sep = token.indexOf(':');
        }
        if (sep <= 0 || sep >= token.length() - 1) {
            return null;
        }
        String k = token.substring(0, sep).trim();
        String v = token.substring(sep + 1).trim();
        if (k.isEmpty() || v.isEmpty()) {
            return null;
        }
        return new String[]{k, v};
    }

    private static String formatOverrides(Map<String, Integer> map) {
        if (map == null || map.isEmpty()) {
            return "{}";
        }
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        boolean first = true;
        for (Map.Entry<String, Integer> e : map.entrySet()) {
            if (!first) {
                sb.append(", ");
            }
            first = false;
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        sb.append('}');
        return sb.toString();
    }

    private static void addBool(String key, boolean mainHostOnly, final BooleanGetter getter, final BooleanSetter setter) {
        List<String> suggestions = new ArrayList<String>();
        suggestions.add("true");
        suggestions.add("false");
        register(new SettingEntry(key, SettingType.BOOLEAN, mainHostOnly, suggestions, new SettingAccessor() {
            @Override
            public String get(ManhuntSettings s) {
                return Boolean.toString(getter.get(s));
            }

            @Override
            public SetResult set(ManhuntSettings s, String rawValue) {
                if (rawValue == null) {
                    return SetResult.error("Expected 'true' or 'false'");
                }
                String trimmed = rawValue.trim().toLowerCase(Locale.ROOT);
                if ("true".equals(trimmed)) {
                    setter.set(s, true);
                    return SetResult.ok("true");
                }
                if ("false".equals(trimmed)) {
                    setter.set(s, false);
                    return SetResult.ok("false");
                }
                return SetResult.error("Expected 'true' or 'false', got: " + rawValue);
            }
        }));
    }

    private static void addInt(String key, final int min, final int max, final IntGetter getter, final IntSetter setter) {
        register(new SettingEntry(key, SettingType.INTEGER, false, Collections.<String>emptyList(), new SettingAccessor() {
            @Override
            public String get(ManhuntSettings s) {
                return Integer.toString(getter.get(s));
            }

            @Override
            public SetResult set(ManhuntSettings s, String rawValue) {
                Integer parsed = parseIntInRange(rawValue, min, max);
                if (parsed == null) {
                    return SetResult.error("Expected an integer between " + min + " and " + max);
                }
                setter.set(s, parsed.intValue());
                return SetResult.ok(Integer.toString(parsed.intValue()));
            }
        }).withRange(min, max));
    }

    private static void addFloat(String key, final float min, final float max, final FloatGetter getter, final FloatSetter setter) {
        register(new SettingEntry(key, SettingType.FLOAT, false, Collections.<String>emptyList(), new SettingAccessor() {
            @Override
            public String get(ManhuntSettings s) {
                return Float.toString(getter.get(s));
            }

            @Override
            public SetResult set(ManhuntSettings s, String rawValue) {
                if (rawValue == null) {
                    return SetResult.error("Expected a decimal between " + min + " and " + max);
                }
                float parsed;
                try {
                    parsed = Float.parseFloat(rawValue.trim());
                } catch (NumberFormatException ex) {
                    return SetResult.error("Expected a decimal between " + min + " and " + max);
                }
                if (!Float.isFinite(parsed) || parsed < min || parsed > max) {
                    return SetResult.error("Expected a decimal between " + min + " and " + max);
                }
                setter.set(s, parsed);
                return SetResult.ok(Float.toString(parsed));
            }
        }).withRange(min, max));
    }

    private static <E extends Enum<E>> void addEnum(String key, boolean mainHostOnly, final Class<E> enumClass,
                                                    final EnumGetter<E> getter, final EnumSetter<E> setter) {
        final E[] constants = enumClass.getEnumConstants();
        List<String> suggestions = new ArrayList<String>(constants.length);
        final StringBuilder allowed = new StringBuilder();
        for (int i = 0; i < constants.length; i++) {
            String name = constants[i].name();
            suggestions.add(name);
            if (i > 0) {
                allowed.append(", ");
            }
            allowed.append(name);
        }
        register(new SettingEntry(key, SettingType.ENUM, mainHostOnly, suggestions, new SettingAccessor() {
            @Override
            public String get(ManhuntSettings s) {
                return getter.get(s).name();
            }

            @Override
            public SetResult set(ManhuntSettings s, String rawValue) {
                if (rawValue == null) {
                    return SetResult.error("Expected one of: " + allowed);
                }
                String trimmed = rawValue.trim();
                for (E constant : constants) {
                    if (constant.name().equalsIgnoreCase(trimmed)) {
                        setter.set(s, constant);
                        return SetResult.ok(constant.name());
                    }
                }
                return SetResult.error("Expected one of: " + allowed);
            }
        }));
    }

    private static Integer parseIntInRange(String rawValue, int min, int max) {
        if (rawValue == null) {
            return null;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(rawValue.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
        if (parsed < min || parsed > max) {
            return null;
        }
        return Integer.valueOf(parsed);
    }
}
