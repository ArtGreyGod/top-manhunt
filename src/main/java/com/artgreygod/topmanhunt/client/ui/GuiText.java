package com.artgreygod.topmanhunt.client.ui;

import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.net.GuiSyncData;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resource.language.I18n;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Client-side translation and formatting helpers: human-readable setting labels, values, states and feedback.
 */
@Environment(EnvType.CLIENT)
public final class GuiText {
    /** Prefix for feedback arguments that should be localized on the client (see GuiActionHandler). */
    public static final char ARG_MARKER = '$';
    public static final String ARG_SEPARATOR = "\u001F";

    private static final Set<String> SECONDS_KEYS = new HashSet<String>(Arrays.asList(
            "start.countdownSeconds",
            "start.headStartSeconds",
            "respawn.invulnerabilitySeconds",
            "border.soft.graceSeconds",
            "border.soft.damageIntervalSeconds",
            "pause.resumeCountdownSeconds"
    ));
    private static final Set<String> ZERO_IS_OFF_KEYS = new HashSet<String>(Arrays.asList(
            "start.countdownSeconds",
            "start.headStartSeconds",
            "respawn.invulnerabilitySeconds",
            "pause.resumeCountdownSeconds"
    ));
    private static final Set<String> MINUTES_KEYS = new HashSet<String>(Arrays.asList(
            "disconnect.penalty.graceMinutes",
            "disconnect.penalty.minutesPerLife",
            "timeLimit.minutes"
    ));
    private static final Set<String> BLOCK_KEYS = new HashSet<String>(Arrays.asList(
            "center.randomMinDistance",
            "center.randomMaxDistance",
            "border.size",
            "border.nether.customSize",
            "border.strongholdMargin"
    ));

    private GuiText() {
    }

    public static String tr(String key, Object... args) {
        return I18n.translate(key, args);
    }

    public static boolean has(String key) {
        return I18n.hasTranslation(key);
    }

    public static String settingLabel(String key) {
        String k = "top-manhunt.setting." + key;
        return has(k) ? tr(k) : key;
    }

    public static String settingDescription(String key) {
        String k = "top-manhunt.setting." + key + ".desc";
        return has(k) ? tr(k) : "";
    }

    public static String enumLabel(String raw) {
        if (raw == null) {
            return "";
        }
        String k = "top-manhunt.enum." + raw.toLowerCase(Locale.ROOT);
        return has(k) ? tr(k) : raw;
    }

    public static String onOff(boolean value) {
        return tr(value ? "top-manhunt.value.on" : "top-manhunt.value.off");
    }

    public static String teamLabel(String team) {
        if (team == null) {
            return "";
        }
        return tr("top-manhunt.team." + team.toLowerCase(Locale.ROOT));
    }

    public static String stateLabel(String state) {
        if (state == null) {
            return "";
        }
        String k = "top-manhunt.state." + state.toLowerCase(Locale.ROOT);
        return has(k) ? tr(k) : state;
    }

    public static int stateColor(String state) {
        if ("RUNNING".equals(state)) {
            return UiDraw.OK;
        }
        if ("PAUSED".equals(state)) {
            return UiDraw.WARN;
        }
        if ("COUNTDOWN".equals(state)) {
            return UiDraw.ACCENT;
        }
        if ("HEAD_START".equals(state)) {
            return 0xFFFF9F5A;
        }
        if ("ENDED".equals(state)) {
            return UiDraw.PORTAL;
        }
        return UiDraw.INFO;
    }

    public static String outcomeLabel(String outcome) {
        if ("RUNNERS_WIN".equals(outcome)) {
            return tr("top-manhunt.hud.outcome.runners_win");
        }
        if ("HUNTERS_WIN".equals(outcome)) {
            return tr("top-manhunt.hud.outcome.hunters_win");
        }
        return stateLabel("ENDED");
    }

    public static int outcomeColor(String outcome) {
        if ("RUNNERS_WIN".equals(outcome)) {
            return UiDraw.RUNNER;
        }
        if ("HUNTERS_WIN".equals(outcome)) {
            return UiDraw.HUNTER;
        }
        return UiDraw.PORTAL;
    }

    public static String permissionLabel(String permKey) {
        return tr("top-manhunt.permission." + permKey);
    }

    /** Clock formatting: {@code m:ss} below an hour, {@code h:mm:ss} above. */
    public static String clock(long ticks) {
        long totalSec = Math.max(0L, ticks / 20L);
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", Long.valueOf(h), Long.valueOf(m), Long.valueOf(s));
        }
        return String.format(Locale.ROOT, "%d:%02d", Long.valueOf(m), Long.valueOf(s));
    }

    public static String secondsCeil(int ticks) {
        return Integer.toString(Math.max(1, (ticks + 19) / 20));
    }

    public static String grouped(long n) {
        return String.format(Locale.ROOT, "%,d", Long.valueOf(n));
    }

    public static String distance(int blocks) {
        return tr("top-manhunt.unit.meters", grouped(blocks));
    }

    public static String dimensionLabel(String dimensionId) {
        if (dimensionId == null || dimensionId.isEmpty()) {
            return "";
        }
        if ("minecraft:overworld".equals(dimensionId)) {
            return tr("top-manhunt.dimension.overworld");
        }
        if ("minecraft:the_nether".equals(dimensionId)) {
            return tr("top-manhunt.dimension.nether");
        }
        if ("minecraft:the_end".equals(dimensionId)) {
            return tr("top-manhunt.dimension.end");
        }
        int colon = dimensionId.indexOf(':');
        return colon >= 0 ? dimensionId.substring(colon + 1) : dimensionId;
    }

    /** Human-readable value for a setting row. */
    public static String formatValue(String key, String raw) {
        SettingsRegistry.SettingEntry entry = SettingsRegistry.getEntry(key);
        if (entry == null || raw == null) {
            return raw == null ? "" : raw;
        }
        switch (entry.getType()) {
            case BOOLEAN:
                return onOff("true".equalsIgnoreCase(raw));
            case ENUM:
                return enumLabel(raw);
            case OVERRIDES_MAP:
                return formatOverrides(raw);
            case FLOAT:
                if ("border.soft.damageAmount".equals(key)) {
                    try {
                        float hp = Float.parseFloat(raw);
                        float hearts = hp / 2.0f;
                        String num = hearts == Math.floor(hearts)
                                ? Integer.toString((int) hearts)
                                : String.format(Locale.ROOT, "%.2f", Float.valueOf(hearts)).replaceAll("0+$", "");
                        return tr(hearts == 1.0f ? "top-manhunt.unit.heart" : "top-manhunt.unit.hearts", num);
                    } catch (NumberFormatException ignored) {
                        return raw;
                    }
                }
                return raw;
            case INTEGER:
            default:
                long n;
                try {
                    n = Long.parseLong(raw.trim());
                } catch (NumberFormatException ex) {
                    return raw;
                }
                if (n == 0 && ZERO_IS_OFF_KEYS.contains(key)) {
                    return onOff(false);
                }
                if (SECONDS_KEYS.contains(key)) {
                    return tr("top-manhunt.unit.seconds", grouped(n));
                }
                if (MINUTES_KEYS.contains(key)) {
                    return tr("top-manhunt.unit.minutes", grouped(n));
                }
                if (BLOCK_KEYS.contains(key)) {
                    return tr("top-manhunt.unit.blocks", grouped(n));
                }
                if ("compass.updateIntervalTicks".equals(key)) {
                    return tr("top-manhunt.unit.ticks", grouped(n));
                }
                return grouped(n);
        }
    }

    /** Formats the {@code {name=lives, ...}} wire value as "name 2 · other 1", or "None". */
    public static String formatOverrides(String raw) {
        List<String[]> pairs = parseOverrides(raw);
        if (pairs.isEmpty()) {
            return tr("top-manhunt.value.none");
        }
        StringBuilder sb = new StringBuilder();
        for (String[] p : pairs) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(p[0]).append(' ').append(p[1]);
        }
        return sb.toString();
    }

    /** Converts the wire value into the editable "name=lives, name=lives" form. */
    public static String overridesForEditing(String raw) {
        List<String[]> pairs = parseOverrides(raw);
        StringBuilder sb = new StringBuilder();
        for (String[] p : pairs) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(p[0]).append('=').append(p[1]);
        }
        return sb.toString();
    }

    private static List<String[]> parseOverrides(String raw) {
        List<String[]> out = new ArrayList<String[]>();
        if (raw == null) {
            return out;
        }
        String s = raw.trim();
        if (s.startsWith("{") && s.endsWith("}")) {
            s = s.substring(1, s.length() - 1);
        }
        for (String part : s.split(",")) {
            String p = part.trim();
            int eq = p.indexOf('=');
            if (eq > 0 && eq < p.length() - 1) {
                out.add(new String[]{p.substring(0, eq).trim(), p.substring(eq + 1).trim()});
            }
        }
        return out;
    }

    /** Range hint for numeric settings, e.g. "1 – 99", or empty when unknown. */
    public static String rangeHint(String key) {
        SettingsRegistry.SettingEntry entry = SettingsRegistry.getEntry(key);
        if (entry == null || Double.isNaN(entry.getMin()) || Double.isNaN(entry.getMax())) {
            return "";
        }
        if (entry.getType() == SettingsRegistry.SettingType.FLOAT) {
            return tr("top-manhunt.gui.tooltip.range",
                    String.format(Locale.ROOT, "%.1f", Double.valueOf(entry.getMin())),
                    String.format(Locale.ROOT, "%.1f", Double.valueOf(entry.getMax())));
        }
        return tr("top-manhunt.gui.tooltip.range",
                grouped((long) entry.getMin()), grouped((long) entry.getMax()));
    }

    /** Resolves the server's localized feedback (key + args) into display text. */
    public static String feedback(GuiSyncData data) {
        if (data == null) {
            return "";
        }
        if (data.feedbackKey != null && !data.feedbackKey.isEmpty()) {
            return tr(data.feedbackKey, resolveArgs(data.feedbackArgs));
        }
        return data.feedbackText == null ? "" : data.feedbackText;
    }

    private static Object[] resolveArgs(List<String> args) {
        if (args == null) {
            return new Object[0];
        }
        Object[] out = new Object[args.size()];
        for (int i = 0; i < args.size(); i++) {
            out[i] = resolveArg(args.get(i));
        }
        return out;
    }

    /**
     * Argument conventions: {@code $setting:<key>}, {@code $value:<key>=<raw>}, {@code $team:<TEAM>},
     * {@code $perm:<permKey>}, {@code $bool:<true|false>}, {@code $state:<STATE>}, and
     * {@code $tr:<langKey>[SEP arg...]} for nested translations. Anything else is shown as-is.
     */
    static String resolveArg(String arg) {
        if (arg == null || arg.isEmpty() || arg.charAt(0) != ARG_MARKER) {
            return arg == null ? "" : arg;
        }
        int colon = arg.indexOf(':');
        if (colon < 0) {
            return arg;
        }
        String kind = arg.substring(1, colon);
        String body = arg.substring(colon + 1);
        if ("setting".equals(kind)) {
            return settingLabel(body);
        }
        if ("value".equals(kind)) {
            int eq = body.indexOf('=');
            return eq < 0 ? body : formatValue(body.substring(0, eq), body.substring(eq + 1));
        }
        if ("team".equals(kind)) {
            return teamLabel(body);
        }
        if ("perm".equals(kind)) {
            return permissionLabel(body);
        }
        if ("bool".equals(kind)) {
            return onOff("true".equalsIgnoreCase(body));
        }
        if ("state".equals(kind)) {
            return stateLabel(body);
        }
        if ("tr".equals(kind)) {
            String[] parts = body.split(ARG_SEPARATOR, -1);
            List<String> nested = new ArrayList<String>();
            for (int i = 1; i < parts.length; i++) {
                nested.add(parts[i]);
            }
            return tr(parts[0], resolveArgs(nested));
        }
        return arg;
    }
}
