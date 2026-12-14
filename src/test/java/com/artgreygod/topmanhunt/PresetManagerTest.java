package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.PresetManager;
import com.artgreygod.topmanhunt.config.SettingEnums;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.FileNotFoundException;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PresetManagerTest {
    @TempDir
    Path tempDir;

    @Test
    void saveListLoadDeleteAndRejectInvalidNames() throws Exception {
        PresetManager pm = new PresetManager(tempDir);
        assertTrue(pm.list().isEmpty());

        ManhuntSettings sweaty = new ManhuntSettings();
        sweaty.livesRunner = 1;
        sweaty.compassRunnerTracker = true;
        pm.save("Sweaty 1 life", sweaty);

        ManhuntSettings casual = new ManhuntSettings();
        casual.livesRunner = 5;
        pm.save("Casual_5", casual);

        assertEquals(Arrays.asList("Casual_5", "Sweaty 1 life"), pm.list());

        ManhuntSettings loaded = pm.load("Sweaty 1 life");
        assertEquals(1, loaded.livesRunner);
        assertTrue(loaded.compassRunnerTracker);

        assertTrue(pm.delete("Casual_5"));
        assertFalse(pm.delete("Casual_5"));
        assertThrows(FileNotFoundException.class, () -> pm.load("Casual_5"));

        assertThrows(IllegalArgumentException.class, () -> pm.save("../evil", sweaty));
        assertThrows(IllegalArgumentException.class, () -> pm.save("bad/name", sweaty));
        assertThrows(IllegalArgumentException.class, () -> pm.save("bad.dot", sweaty));
        assertThrows(IllegalArgumentException.class, () -> pm.save("   ", sweaty));
    }

    @Test
    void ensureDefaultPresetsSeedsOnceAndRespectsDeletions() throws Exception {
        PresetManager pm = new PresetManager(tempDir);
        pm.ensureDefaultPresets();

        assertEquals(Arrays.asList("Casual 3 Lives", "Classic Unlimited", "Sweaty 1 Life"), pm.list());

        ManhuntSettings casual = pm.load("Casual 3 Lives");
        assertEquals(3, casual.livesRunner);
        assertEquals(SettingEnums.BorderType.SOFT, casual.borderType);

        ManhuntSettings sweaty = pm.load("Sweaty 1 Life");
        assertEquals(1, sweaty.livesRunner);
        assertEquals(SettingEnums.BorderType.HARD, sweaty.borderType);
        assertEquals(SettingEnums.CompassUpdateMode.MANUAL, sweaty.compassUpdateMode);
        assertTrue(sweaty.hudHideRunnerLivesFromHunters);
        assertTrue(sweaty.disconnectPenaltyEnabled);

        ManhuntSettings classic = pm.load("Classic Unlimited");
        assertEquals(SettingEnums.BorderType.OFF, classic.borderType);
        assertFalse(classic.hudAllowDistance);

        assertTrue(pm.delete("Sweaty 1 Life"));
        pm.ensureDefaultPresets();
        assertEquals(Arrays.asList("Casual 3 Lives", "Classic Unlimited"), pm.list());
    }
}
