package com.artgreygod.topmanhunt;

import com.artgreygod.topmanhunt.config.ClientConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ClientConfigTest {
    @Test
    void defaultsAndSanitizationClampScaleAndRecoverCorner() {
        ClientConfig cfg = new ClientConfig();
        assertEquals(ClientConfig.HudCorner.TOP_RIGHT, cfg.hudCorner);
        assertEquals(1.0f, cfg.hudScale, 0.0001f);
        assertTrue(cfg.showTracker);
        assertTrue(cfg.showDistance);
        assertTrue(cfg.showDimension);
        assertTrue(cfg.showLivesPanel);
        assertTrue(cfg.showTeamList);
        assertTrue(cfg.showTimer);
        assertTrue(cfg.showWarnings);

        cfg.hudCorner = null;
        cfg.hudScale = 9.5f;
        cfg.validateAndSanitize();
        assertEquals(ClientConfig.HudCorner.TOP_RIGHT, cfg.hudCorner);
        assertEquals(ClientConfig.MAX_SCALE, cfg.hudScale, 0.0001f);

        cfg.hudScale = Float.NaN;
        cfg.validateAndSanitize();
        assertEquals(1.0f, cfg.hudScale, 0.0001f);

        cfg.hudScale = 0.1f;
        cfg.validateAndSanitize();
        assertEquals(ClientConfig.MIN_SCALE, cfg.hudScale, 0.0001f);
    }

    @Test
    void saveAndLoadOrCreateRoundTrip(@TempDir Path tempDir) throws IOException {
        ClientConfig first = ClientConfig.loadOrCreate(tempDir);
        assertTrue(Files.exists(tempDir.resolve(ClientConfig.FILE_NAME)));
        assertEquals(ClientConfig.HudCorner.TOP_RIGHT, first.hudCorner);

        first.hudCorner = ClientConfig.HudCorner.BOTTOM_LEFT;
        first.hudScale = 1.4f;
        first.showDistance = false;
        first.save(tempDir);

        ClientConfig reloaded = ClientConfig.loadOrCreate(tempDir);
        assertEquals(ClientConfig.HudCorner.BOTTOM_LEFT, reloaded.hudCorner);
        assertEquals(1.4f, reloaded.hudScale, 0.0001f);
        assertEquals(false, reloaded.showDistance);
        assertTrue(reloaded.showTracker);
    }
}
