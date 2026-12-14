package com.artgreygod.topmanhunt.config;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

public class PresetManager {
    private static final Pattern VALID_NAME_PATTERN = Pattern.compile("^[A-Za-z0-9 _-]{1,48}$");
    private final Path presetsDir;

    public PresetManager(Path configDir) {
        this.presetsDir = configDir.resolve("top-manhunt").resolve("presets");
    }

    public Path getPresetsDir() {
        return presetsDir;
    }

    public static String validateName(String rawName) {
        if (rawName == null) {
            throw new IllegalArgumentException("Preset name cannot be empty");
        }
        String trimmed = rawName.trim();
        if (trimmed.isEmpty() || trimmed.startsWith(".") || trimmed.endsWith(".")
                || trimmed.contains("..") || trimmed.contains("/") || trimmed.contains("\\")
                || !VALID_NAME_PATTERN.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("Preset name must be 1-48 characters using letters, numbers, spaces, '_' or '-'");
        }
        return trimmed;
    }

    public void save(String rawName, ManhuntSettings settings) throws IOException {
        String name = validateName(rawName);
        Files.createDirectories(presetsDir);
        Path target = presetsDir.resolve(name + ".json");
        Files.write(target, settings.toJson().getBytes(StandardCharsets.UTF_8));
    }

    public ManhuntSettings load(String rawName) throws IOException {
        String name = validateName(rawName);
        Path target = presetsDir.resolve(name + ".json");
        if (!Files.exists(target)) {
            throw new FileNotFoundException("Preset not found: " + name);
        }
        String json = new String(Files.readAllBytes(target), StandardCharsets.UTF_8);
        return ManhuntSettings.fromJson(json);
    }

    public boolean delete(String rawName) throws IOException {
        String name = validateName(rawName);
        Path target = presetsDir.resolve(name + ".json");
        return Files.deleteIfExists(target);
    }

    public List<String> list() throws IOException {
        if (!Files.exists(presetsDir)) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<String>();
        DirectoryStream<Path> stream = Files.newDirectoryStream(presetsDir, "*.json");
        try {
            for (Path entry : stream) {
                if (Files.isRegularFile(entry)) {
                    String fileName = entry.getFileName().toString();
                    if (fileName.endsWith(".json") && fileName.length() > 5) {
                        names.add(fileName.substring(0, fileName.length() - 5));
                    }
                }
            }
        } finally {
            stream.close();
        }
        Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
        return names;
    }
}
