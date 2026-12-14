package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.ManhuntSettings;
import com.artgreygod.topmanhunt.config.SettingEnums;
import com.artgreygod.topmanhunt.core.BorderMath;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class BorderMathTest {
    @Test
    void dimensionBordersRespectNetherModesAndDisableEnd() {
        ManhuntSettings settings = new ManhuntSettings();
        settings.borderType = SettingEnums.BorderType.HARD;
        settings.borderSize = 10000;
        settings.borderNetherMode = SettingEnums.NetherBorderMode.DIVIDE_BY_8;

        BorderMath.DimensionBorder ow = BorderMath.forDimension("minecraft:overworld", 800.0, -1600.0, settings);
        assertTrue(ow.isEnabled());
        assertEquals(800.0, ow.getCenterX(), 0.001);
        assertEquals(-1600.0, ow.getCenterZ(), 0.001);
        assertEquals(10000.0, ow.getSize(), 0.001);

        BorderMath.DimensionBorder netherDiv = BorderMath.forDimension("minecraft:the_nether", 800.0, -1600.0, settings);
        assertTrue(netherDiv.isEnabled());
        assertEquals(100.0, netherDiv.getCenterX(), 0.001);
        assertEquals(-200.0, netherDiv.getCenterZ(), 0.001);
        assertEquals(1250.0, netherDiv.getSize(), 0.001);

        settings.borderNetherMode = SettingEnums.NetherBorderMode.SAME_AS_OVERWORLD;
        BorderMath.DimensionBorder netherSame = BorderMath.forDimension("minecraft:the_nether", 800.0, -1600.0, settings);
        assertEquals(100.0, netherSame.getCenterX(), 0.001);
        assertEquals(-200.0, netherSame.getCenterZ(), 0.001);
        assertEquals(10000.0, netherSame.getSize(), 0.001);

        settings.borderNetherMode = SettingEnums.NetherBorderMode.CUSTOM;
        settings.borderNetherCustomSize = 2400;
        BorderMath.DimensionBorder netherCustom = BorderMath.forDimension("minecraft:the_nether", 800.0, -1600.0, settings);
        assertEquals(2400.0, netherCustom.getSize(), 0.001);

        BorderMath.DimensionBorder end = BorderMath.forDimension("minecraft:the_end", 800.0, -1600.0, settings);
        assertFalse(end.isEnabled());

        settings.borderType = SettingEnums.BorderType.OFF;
        BorderMath.DimensionBorder owOff = BorderMath.forDimension("minecraft:overworld", 800.0, -1600.0, settings);
        assertFalse(owOff.isEnabled());
    }

    @Test
    void dimensionBorderDistanceAndMarginWorkCorrectly() {
        BorderMath.DimensionBorder border = new BorderMath.DimensionBorder(100.0, -50.0, 200.0, true);
        assertTrue(border.contains(200.0, 50.0));
        assertFalse(border.contains(201.0, 50.0));
        assertEquals(0.0, border.distanceOutside(150.0, 0.0), 0.001);
        assertEquals(15.5, border.distanceOutside(215.5, 40.0), 0.001);

        assertTrue(border.containsWithMargin(180.0, 30.0, 20.0));
        assertFalse(border.containsWithMargin(185.0, 30.0, 20.0));
    }

    @Test
    void strongholdEvaluationChecksBorderMarginAndOffDistance() {
        ManhuntSettings settings = new ManhuntSettings();
        settings.borderType = SettingEnums.BorderType.SOFT;
        settings.borderSize = 1000;
        settings.borderStrongholdMargin = 100;

        BorderMath.StrongholdCheckResult ok = BorderMath.evaluateStronghold(0, 0, Integer.valueOf(350), Integer.valueOf(-200), settings);
        assertEquals(BorderMath.StrongholdStatus.OK, ok.getStatus());
        assertFalse(ok.isBlocking());
        assertFalse(ok.isWarning());

        BorderMath.StrongholdCheckResult edgeWarn = BorderMath.evaluateStronghold(0, 0, Integer.valueOf(450), Integer.valueOf(0), settings);
        assertEquals(BorderMath.StrongholdStatus.WARNING_OUTSIDE_BORDER, edgeWarn.getStatus());
        assertTrue(edgeWarn.isBlocking());
        assertTrue(edgeWarn.isWarning());

        BorderMath.StrongholdCheckResult farOut = BorderMath.evaluateStronghold(100000, 100000, Integer.valueOf(1500), Integer.valueOf(-1200), settings);
        assertEquals(BorderMath.StrongholdStatus.WARNING_OUTSIDE_BORDER, farOut.getStatus());
        assertTrue(farOut.isBlocking());

        BorderMath.StrongholdCheckResult noSh = BorderMath.evaluateStronghold(0, 0, null, null, settings);
        assertEquals(BorderMath.StrongholdStatus.WARNING_NO_STRONGHOLD_IN_WORLD, noSh.getStatus());
        assertTrue(noSh.isBlocking());

        settings.borderType = SettingEnums.BorderType.OFF;
        BorderMath.StrongholdCheckResult offOk = BorderMath.evaluateStronghold(0, 0, Integer.valueOf(2000), Integer.valueOf(0), settings);
        assertEquals(BorderMath.StrongholdStatus.OK, offOk.getStatus());
        assertFalse(offOk.isBlocking());

        BorderMath.StrongholdCheckResult offWarn = BorderMath.evaluateStronghold(0, 0, Integer.valueOf(4000), Integer.valueOf(0), settings);
        assertEquals(BorderMath.StrongholdStatus.WARNING_TOO_FAR_OFF_BORDER, offWarn.getStatus());
        assertFalse(offWarn.isBlocking());
        assertTrue(offWarn.isWarning());
    }

    @Test
    void randomPointSamplingRespectsMinAndMaxRadius() {
        Random rng = new Random(12345L);
        int[] zero = BorderMath.sampleRandomPoint(rng, 0, 0);
        assertEquals(0, zero[0]);
        assertEquals(0, zero[1]);

        for (int i = 0; i < 100; i++) {
            int[] pt = BorderMath.sampleRandomPoint(rng, 5000, 20000);
            double dist = Math.hypot(pt[0], pt[1]);
            assertTrue(dist >= 4999.0 && dist <= 20001.0, "Sampled distance out of range: " + dist);
        }
    }
}
