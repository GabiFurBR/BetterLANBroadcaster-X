package com.betterlanbroadcasterx.modded;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Finds mistakes that Minecraft would only show as a missing button or an untranslated text.
 */
class ModResourcesTest {

    private static final List<String> LANGUAGES = List.of(
            "en_us", "pt_br", "pt_pt", "es_es", "es_mx", "fr_fr", "de_de", "it_it", "nl_nl", "pl_pl", "ru_ru", "uk_ua",
            "tr_tr", "zh_cn", "zh_tw", "ja_jp", "ko_kr", "id_id"
    );

    @Test
    void everyLanguageHasEveryText() throws IOException {
        JsonObject english = language("en_us");
        for (String code : LANGUAGES) {
            JsonObject translation = language(code);
            assertEquals(english.keySet(), translation.keySet(), code);
            for (Map.Entry<String, JsonElement> text : translation.entrySet()) {
                String value = text.getValue().getAsString();
                String original = english.get(text.getKey()).getAsString();
                assertFalse(value.isBlank(), code + " " + text.getKey());
                assertEquals(original.split("%s", -1).length, value.split("%s", -1).length, code + " " + text.getKey());
            }
        }
    }

    @Test
    void everyMixinExists() throws IOException {
        JsonObject config = json("/betterlanbroadcasterx.mixins.json");
        String plugin = config.get("plugin").getAsString();
        assertNotNull(ModResourcesTest.class.getResource("/" + plugin.replace('.', '/') + ".class"), plugin);
        String directory = "/" + config.get("package").getAsString().replace('.', '/') + "/";
        assertAll(config.getAsJsonArray("client").asList().stream().map(name -> () -> assertNotNull(
                ModResourcesTest.class.getResource(directory + name.getAsString() + ".class"), name.getAsString()
        )));
    }

    private static JsonObject language(String code) throws IOException {
        return json("/assets/betterlanbroadcasterx/lang/" + code + ".json");
    }

    private static JsonObject json(String resource) throws IOException {
        try (InputStream input = ModResourcesTest.class.getResourceAsStream(resource)) {
            assertNotNull(input, resource);
            return JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
