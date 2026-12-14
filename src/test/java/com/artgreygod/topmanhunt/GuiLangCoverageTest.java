package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.config.SettingsLayout;
import com.artgreygod.topmanhunt.config.SettingsRegistry;
import com.artgreygod.topmanhunt.core.HostPermission;
import com.artgreygod.topmanhunt.core.ManhuntTeam;
import com.artgreygod.topmanhunt.core.MatchState;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The settings screen builds translation keys dynamically (setting labels, enum values, sections...).
 * These tests make sure every one of them exists so no raw key ever shows up in the GUI.
 */
class GuiLangCoverageTest {
    private static Map<String, String> lang;

    @BeforeAll
    static void loadLang() throws IOException {
        String raw = new String(Files.readAllBytes(
                Paths.get("src/main/resources/assets/top-manhunt/lang/en_us.json")), StandardCharsets.UTF_8);
        lang = new Gson().fromJson(raw, new TypeToken<Map<String, String>>() {
        }.getType());
    }

    private static void assertKeys(List<String> keys) {
        List<String> missing = new ArrayList<String>();
        for (String k : keys) {
            if (!lang.containsKey(k)) {
                missing.add(k);
            }
        }
        assertTrue(missing.isEmpty(), "Missing en_us.json translations: " + missing);
    }

    @Test
    void everySettingHasLabelAndDescription() {
        List<String> keys = new ArrayList<String>();
        for (String key : SettingsRegistry.getAllKeys()) {
            keys.add("top-manhunt.setting." + key);
            keys.add("top-manhunt.setting." + key + ".desc");
        }
        assertKeys(keys);
    }

    @Test
    void everyEnumValueHasLabel() {
        List<String> keys = new ArrayList<String>();
        for (Class<?> c : SettingEnums.class.getDeclaredClasses()) {
            if (c.isEnum()) {
                for (Object constant : c.getEnumConstants()) {
                    keys.add("top-manhunt.enum." + ((Enum<?>) constant).name().toLowerCase(Locale.ROOT));
                }
            }
        }
        assertKeys(keys);
    }

    @Test
    void sectionsTeamsStatesAndPermissionsHaveLabels() {
        List<String> keys = new ArrayList<String>();
        for (SettingsLayout.Section s : SettingsLayout.getSections()) {
            keys.add("top-manhunt.gui.section." + s.getId());
        }
        keys.add("top-manhunt.gui.section.other");
        for (ManhuntTeam t : ManhuntTeam.values()) {
            keys.add("top-manhunt.team." + t.name().toLowerCase(Locale.ROOT));
        }
        for (MatchState st : MatchState.values()) {
            keys.add("top-manhunt.state." + st.name().toLowerCase(Locale.ROOT));
        }
        for (HostPermission p : HostPermission.values()) {
            keys.add("top-manhunt.permission." + p.getKey());
            keys.add("top-manhunt.gui.hosts.perm_tooltip." + p.getKey());
        }
        for (String tab : new String[]{"teams", "rules", "tracking", "world", "presets", "hosts"}) {
            keys.add("top-manhunt.gui.tab." + tab);
        }
        assertKeys(keys);
    }

    @Test
    void nestedFeedbackKeysExist() throws IOException {
        String src = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/artgreygod/topmanhunt/server/GuiActionHandler.java")), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\\$tr:(top-manhunt\\.[a-z0-9_.]+)").matcher(src);
        List<String> keys = new ArrayList<String>();
        while (m.find()) {
            keys.add(m.group(1));
        }
        assertTrue(!keys.isEmpty(), "Expected nested $tr: feedback keys in GuiActionHandler");
        assertKeys(keys);
    }

    @Test
    void layoutPlacesEveryRegistryKeyExactlyOnce() {
        Set<String> seen = new HashSet<String>();
        for (SettingsLayout.Section s : SettingsLayout.getSections()) {
            for (String key : s.getKeys()) {
                assertTrue(SettingsRegistry.hasKey(key), "Layout references unknown setting " + key);
                assertTrue(seen.add(key), "Setting placed twice in layout: " + key);
            }
        }
        assertEquals(new ArrayList<String>(), SettingsLayout.getUnplacedKeys(), "Settings missing from the GUI layout");
    }

    @Test
    void dependentSettingsHideWithTheirParent() {
        Map<String, String> v = new HashMap<String, String>();
        v.put("center.mode", "WORLD_SPAWN");
        v.put("border.type", "SOFT");
        v.put("border.nether.mode", "DIVIDE_BY_8");
        v.put("timeLimit.enabled", "false");
        assertTrue(!SettingsLayout.isRelevant("center.x", v));
        assertTrue(!SettingsLayout.isRelevant("center.randomMaxDistance", v));
        assertTrue(SettingsLayout.isRelevant("border.soft.graceSeconds", v));
        assertTrue(!SettingsLayout.isRelevant("border.nether.customSize", v));
        assertTrue(!SettingsLayout.isRelevant("timeLimit.minutes", v));

        v.put("center.mode", "FIXED");
        v.put("border.type", "HARD");
        v.put("timeLimit.enabled", "true");
        assertTrue(SettingsLayout.isRelevant("center.x", v));
        assertTrue(!SettingsLayout.isRelevant("border.soft.graceSeconds", v));
        assertTrue(SettingsLayout.isRelevant("timeLimit.minutes", v));

        v.put("border.type", "OFF");
        assertTrue(!SettingsLayout.isRelevant("border.size", v));
        assertTrue(!SettingsLayout.isRelevant("border.nether.mode", v));
    }

    @Test
    void numericSettingsExposeRanges() {
        SettingsRegistry.SettingEntry lives = SettingsRegistry.getEntry("lives.runner");
        assertEquals(1.0, lives.getMin());
        assertEquals(99.0, lives.getMax());
        SettingsRegistry.SettingEntry dmg = SettingsRegistry.getEntry("border.soft.damageAmount");
        assertEquals(0.5, dmg.getMin(), 1e-6);
        assertEquals(20.0, dmg.getMax(), 1e-6);
        assertTrue(Double.isNaN(SettingsRegistry.getEntry("timeLimit.enabled").getMin()));
    }
}
