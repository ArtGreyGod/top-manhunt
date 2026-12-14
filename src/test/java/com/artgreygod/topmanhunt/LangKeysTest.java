package com.artgreygod.topmanhunt;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LangKeysTest {
    private static final Pattern LANG_KEY_PATTERN = Pattern.compile(
            "\"((?:(?:top-manhunt|key\\.top-manhunt)\\.[a-z0-9_.]+|key\\.categories\\.top-manhunt|death\\.attack\\.top_manhunt[a-z0-9_.]+))\""
    );

    @Test
    void allJavaTranslationKeysExistInEnglishLangFile() throws IOException {
        Path langPath = Paths.get("src/main/resources/assets/top-manhunt/lang/en_us.json");
        assertTrue(Files.exists(langPath), "Missing en_us.json at " + langPath.toAbsolutePath());

        String raw = new String(Files.readAllBytes(langPath), StandardCharsets.UTF_8);
        Type mapType = new TypeToken<Map<String, String>>() {
        }.getType();
        Map<String, String> entries = new Gson().fromJson(raw, mapType);
        assertFalse(entries == null || entries.isEmpty(), "en_us.json must contain translations");

        for (Map.Entry<String, String> entry : entries.entrySet()) {
            assertFalse(entry.getKey().trim().isEmpty(), "Blank key in en_us.json");
            assertFalse(entry.getValue() == null || entry.getValue().trim().isEmpty(),
                    "Empty translation value for key: " + entry.getKey());
        }

        assertTrue(entries.containsKey("death.attack.top_manhunt_soft_border"),
                "Missing custom damage death message key");
        assertTrue(entries.containsKey("key.categories.top-manhunt"),
                "Missing keybinding category translation");

        Set<String> usedKeys = new LinkedHashSet<String>();
        Path javaRoot = Paths.get("src/main/java");
        List<Path> javaFiles;
        try (Stream<Path> walk = Files.walk(javaRoot)) {
            javaFiles = walk.filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".java"))
                    .collect(Collectors.toList());
        }

        for (Path javaFile : javaFiles) {
            String src = new String(Files.readAllBytes(javaFile), StandardCharsets.UTF_8);
            Matcher matcher = LANG_KEY_PATTERN.matcher(src);
            while (matcher.find()) {
                String key = matcher.group(1);
                // Keys ending in '.' are prefixes for dynamically built keys (covered by GuiLangCoverageTest).
                if (!"top-manhunt:tracker".equals(key) && !"top-manhunt.ciSmokeTest".equals(key)
                        && !"top-manhunt".equals(key) && !key.endsWith(".")) {
                    usedKeys.add(key);
                }
            }
        }

        List<String> missing = new ArrayList<String>();
        for (String key : usedKeys) {
            if (!entries.containsKey(key)) {
                missing.add(key);
            }
        }
        Collections.sort(missing);
        assertTrue(missing.isEmpty(), "Missing en_us.json translations for keys: " + missing);
    }
}
