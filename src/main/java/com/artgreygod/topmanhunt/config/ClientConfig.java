package com.artgreygod.topmanhunt.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Per-client HUD layout configuration stored in config/top-manhunt-client.json.
 */
public class ClientConfig {
    public static final String FILE_NAME = "top-manhunt-client.json";
    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 2.0f;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public enum HudCorner {
        TOP_RIGHT,
        TOP_LEFT,
        BOTTOM_LEFT,
        BOTTOM_RIGHT
    }

    public HudCorner hudCorner = HudCorner.TOP_RIGHT;
    public float hudScale = 1.0f;
    public boolean showTracker = true;
    public boolean showDistance = true;
    public boolean showDimension = true;
    public boolean showLivesPanel = true;
    public boolean showTeamList = true;
    public boolean showTimer = true;
    public boolean showWarnings = true;

    public void validateAndSanitize() {
        if (hudCorner == null) {
            hudCorner = HudCorner.TOP_RIGHT;
        }
        if (Float.isNaN(hudScale) || Float.isInfinite(hudScale)) {
            hudScale = 1.0f;
        } else if (hudScale < MIN_SCALE) {
            hudScale = MIN_SCALE;
        } else if (hudScale > MAX_SCALE) {
            hudScale = MAX_SCALE;
        }
    }

    public void resetDefaults() {
        this.hudCorner = HudCorner.TOP_RIGHT;
        this.hudScale = 1.0f;
        this.showTracker = true;
        this.showDistance = true;
        this.showDimension = true;
        this.showLivesPanel = true;
        this.showTeamList = true;
        this.showTimer = true;
        this.showWarnings = true;
    }

    public String toJson() {
        validateAndSanitize();
        return GSON.toJson(this);
    }

    public static ClientConfig fromJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            ClientConfig cfg = new ClientConfig();
            cfg.validateAndSanitize();
            return cfg;
        }
        try {
            ClientConfig cfg = GSON.fromJson(raw, ClientConfig.class);
            if (cfg == null) {
                cfg = new ClientConfig();
            }
            cfg.validateAndSanitize();
            return cfg;
        } catch (JsonSyntaxException ex) {
            ClientConfig cfg = new ClientConfig();
            cfg.validateAndSanitize();
            return cfg;
        }
    }

    public static ClientConfig loadOrCreate(Path configDir) throws IOException {
        Files.createDirectories(configDir);
        Path file = configDir.resolve(FILE_NAME);
        if (Files.exists(file)) {
            String raw = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            try {
                ClientConfig cfg = GSON.fromJson(raw, ClientConfig.class);
                if (cfg == null) {
                    cfg = new ClientConfig();
                }
                cfg.validateAndSanitize();
                return cfg;
            } catch (JsonSyntaxException ex) {
                throw new IOException("Malformed client config at " + file, ex);
            }
        }
        ClientConfig cfg = new ClientConfig();
        cfg.validateAndSanitize();
        Files.write(file, cfg.toJson().getBytes(StandardCharsets.UTF_8));
        return cfg;
    }

    public void save(Path configDir) throws IOException {
        Files.createDirectories(configDir);
        validateAndSanitize();
        Path file = configDir.resolve(FILE_NAME);
        Files.write(file, toJson().getBytes(StandardCharsets.UTF_8));
    }
}
