package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.config.SettingsRegistry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ManhuntSettingsTest {
    @Test
    void registryCoversAllSpecSettingsAndDefaults() {
        ManhuntSettings settings = new ManhuntSettings();
        assertEquals(57, SettingsRegistry.getAllKeys().size());
        assertEquals(3, settings.livesRunner);
        assertEquals(10, settings.startCountdownSeconds);
        assertEquals(30, settings.startHeadStartSeconds);
        assertEquals(SettingEnums.BorderType.SOFT, settings.borderType);
        assertEquals(10000, settings.borderSize);
        assertEquals(SettingEnums.CrossDimensionMode.SPIN, settings.compassCrossDimensionMode);
        assertEquals(SettingEnums.SpectatorMode.LOCKED, settings.spectatorDefaultMode);
        assertFalse(settings.spectatorAllowSecondaryMode);
        assertTrue(SettingsRegistry.isMainHostOnly("spectator.defaultMode"));
        assertTrue(SettingsRegistry.isMainHostOnly("spectator.allowSecondaryMode"));
        assertFalse(SettingsRegistry.isMainHostOnly("lives.runner"));
    }

    @Test
    void registryValidationRejectsInvalidValuesAndEnforcesBounds() {
        ManhuntSettings settings = new ManhuntSettings();
        assertFalse(SettingsRegistry.set(settings, "lives.runner", "0").isOk());
        assertFalse(SettingsRegistry.set(settings, "lives.runner", "100").isOk());
        assertFalse(SettingsRegistry.set(settings, "lives.runner", "abc").isOk());
        assertTrue(SettingsRegistry.set(settings, "lives.runner", "7").isOk());
        assertEquals(7, settings.livesRunner);

        assertFalse(SettingsRegistry.set(settings, "friendlyFire.runners", "yes").isOk());
        assertTrue(SettingsRegistry.set(settings, "friendlyFire.runners", "true").isOk());
        assertTrue(settings.friendlyFireRunners);

        assertFalse(SettingsRegistry.set(settings, "border.soft.damageAmount", "NaN").isOk());
        assertFalse(SettingsRegistry.set(settings, "border.soft.damageAmount", "25.0").isOk());
        assertTrue(SettingsRegistry.set(settings, "border.soft.damageAmount", "4.5").isOk());
        assertEquals(4.5f, settings.borderSoftDamageAmount, 0.001f);

        assertTrue(SettingsRegistry.set(settings, "center.randomMaxDistance", "500").isOk());
        assertFalse(SettingsRegistry.set(settings, "center.randomMinDistance", "600").isOk());
        assertTrue(SettingsRegistry.set(settings, "center.randomMinDistance", "250").isOk());
        assertFalse(SettingsRegistry.set(settings, "center.randomMaxDistance", "100").isOk());

        assertTrue(SettingsRegistry.set(settings, "compass.crossDimensionMode", "last_portal").isOk());
        assertEquals(SettingEnums.CrossDimensionMode.LAST_PORTAL, settings.compassCrossDimensionMode);
    }

    @Test
    void livesOverridesCaseInsensitiveAndRemovable() {
        ManhuntSettings settings = new ManhuntSettings();
        assertTrue(SettingsRegistry.set(settings, "lives.overrides", "Steve=5,Alex=2").isOk());
        assertEquals(5, settings.getLivesForRunner("steve"));
        assertEquals(2, settings.getLivesForRunner("ALEX"));
        assertEquals(3, settings.getLivesForRunner("Notch"));

        assertTrue(SettingsRegistry.set(settings, "lives.overrides.Steve", "remove").isOk());
        assertEquals(3, settings.getLivesForRunner("Steve"));
        assertEquals(2, settings.getLivesForRunner("Alex"));
    }

    @Test
    void jsonSerializationIgnoresUnknownKeysAndSanitizesBadValues() {
        String raw = "{\"lives.runner\": 999, \"border.size\": 4, \"unknown.future.key\": true, \"center.randomMinDistance\": 9000, \"center.randomMaxDistance\": 1000}";
        ManhuntSettings parsed = ManhuntSettings.fromJson(raw);
        assertEquals(99, parsed.livesRunner);
        assertEquals(16, parsed.borderSize);
        assertEquals(1000, parsed.centerRandomMaxDistance);
        assertEquals(1000, parsed.centerRandomMinDistance);
        assertEquals(10, parsed.startCountdownSeconds);
    }
}
