package dev.rocketify.plume;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.rocketify.plume.audio.ThrusterSoundVariant;
import dev.rocketify.plume.style.PlumeStyle;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Every key the HUD, items and messages ask for exists in en_us, so nothing shows a raw translation key. */
class LangCoverageTest {
    @Test
    void everyUserFacingKeyIsTranslated() throws Exception {
        JsonObject lang;
        try (var in = LangCoverageTest.class.getResourceAsStream("/assets/rocketify_plume/lang/en_us.json")) {
            lang = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        List<String> keys = new ArrayList<>(List.of(
                "rocketify_plume.picker.expand", "rocketify_plume.picker.style.cycle",
                "rocketify_plume.picker.audio.cycle", "rocketify_plume.picker.apply",
                "rocketify_plume.picker.unsupported",
                "key.rocketify_plume.expand_picker", "key.categories.rocketify_plume",
                "rocketify_plume.message.style", "rocketify_plume.message.audio",
                "rocketify_plume.message.override_off"));
        for (PlumeStyle s : PlumeStyle.values()) {
            keys.add(s.langKey());
            keys.add(s.langKey() + ".desc");
        }
        for (ThrusterSoundVariant v : ThrusterSoundVariant.values()) {
            keys.add(v.langKey());
            keys.add(v.langKey() + ".short");
            keys.add(v.langKey() + ".desc");
        }
        List<String> missing = keys.stream().filter(k -> !lang.has(k)).toList();
        assertTrue(missing.isEmpty(), "missing en_us keys: " + missing);
        assertTrue(lang.get("rocketify_plume.picker.expand").getAsString().contains("%s"),
                "the expand hint must show the bound key");
    }
}
