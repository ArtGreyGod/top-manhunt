package com.artgreygod.topmanhunt.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public class ServerConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public String mainHost = "";
    public int handshakeTimeoutSeconds = 5;

    public void validateAndSanitize() {
        if (mainHost == null) {
            mainHost = "";
        } else {
            mainHost = mainHost.trim();
        }
        if (handshakeTimeoutSeconds < 2) {
            handshakeTimeoutSeconds = 2;
        } else if (handshakeTimeoutSeconds > 60) {
            handshakeTimeoutSeconds = 60;
        }
    }

    public static ServerConfig loadOrCreate(Path configDir) throws IOException {
        Path modConfigDir = configDir.resolve("top-manhunt");
        Files.createDirectories(modConfigDir);
        Path file = modConfigDir.resolve("server.json");
        ServerConfig config = null;
        if (Files.exists(file)) {
            String raw = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
            try {
                config = GSON.fromJson(raw, ServerConfig.class);
            } catch (JsonSyntaxException ex) {
                throw new IOException("Malformed server.json at " + file, ex);
            }
        }
        if (config == null) {
            config = new ServerConfig();
        }
        config.validateAndSanitize();
        if (!Files.exists(file)) {
            Files.write(file, GSON.toJson(config).getBytes(StandardCharsets.UTF_8));
        }
        return config;
    }
}
