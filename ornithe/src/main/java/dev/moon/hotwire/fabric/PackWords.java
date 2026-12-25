package dev.moon.hotwire.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resource.Resource;
import net.minecraft.resource.Identifier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Hotwire's words, which are in files 1.8.9 does not read itself: from its own jar, then from the player's packs. */
final class PackWords {
    private static final Logger LOGGER = LoggerFactory.getLogger(PackWords.class);
    private static final String ENGLISH = "en_us";
    private static final String OWN = "hotwire.";

    private static final Map<String, String> SAME_LANGUAGE = Map.ofEntries(Map.entry("es", "es_es"),
            Map.entry("pt", "pt_br"), Map.entry("de", "de_de"), Map.entry("fr", "fr_fr"), Map.entry("ru", "ru_ru"),
            Map.entry("it", "it_it"), Map.entry("nl", "nl_nl"), Map.entry("pl", "pl_pl"), Map.entry("cs", "cs_cz"),
            Map.entry("da", "da_dk"), Map.entry("fi", "fi_fi"), Map.entry("sv", "sv_se"), Map.entry("no", "no_no"),
            Map.entry("nb", "no_no"), Map.entry("nn", "no_no"), Map.entry("el", "el_gr"), Map.entry("hu", "hu_hu"),
            Map.entry("id", "id_id"), Map.entry("ja", "ja_jp"), Map.entry("ro", "ro_ro"), Map.entry("th", "th_th"),
            Map.entry("tr", "tr_tr"), Map.entry("uk", "uk_ua"), Map.entry("vi", "vi_vn"));

    private static volatile @Nullable String readFor;
    private static volatile Map<String, String> words = Map.of();

    private PackWords() {
    }

    static void forget() {
        readFor = null;
    }

    static @Nullable String find(String key) {
        Minecraft client = Minecraft.getInstance();
        String now = client == null || client.options == null || client.options.language == null ? ENGLISH
                : client.options.language;
        if (!now.equals(readFor)) {
            synchronized (PackWords.class) {
                if (!now.equals(readFor)) {
                    words = read(now.toLowerCase(Locale.ROOT));
                    readFor = now;
                }
            }
        }
        return words.get(key);
    }

    private static Map<String, String> read(String chosen) {
        Map<String, String> read = new HashMap<>();
        int region = chosen.indexOf('_');
        String same = SAME_LANGUAGE.get(region < 0 ? chosen : chosen.substring(0, region));
        List<String> codes = chosen.equals(ENGLISH) ? List.of(ENGLISH)
                : same == null || same.equals(chosen) ? List.of(ENGLISH, chosen) : List.of(ENGLISH, same, chosen);
        for (String code : codes) {
            String file = "lang/" + code + ".json";
            InputStream own = PackWords.class.getResourceAsStream("/assets/" + HotwireClient.ID + "/" + file);
            if (own != null) {
                readInto(read, own, "of Hotwire itself");
            }
            readFromPacks(read, new Identifier(HotwireClient.ID, file));
        }
        return Map.copyOf(read);
    }

    private static void readFromPacks(Map<String, String> into, Identifier file) {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.getResourceManager() == null) {
            return;
        }
        try {
            for (Resource found : client.getResourceManager().getResources(file)) {
                readInto(into, found.asStream(), found.getSourceName());
            }
        } catch (IOException absent) {
            // No pack has words for Hotwire in this language, which is the usual case.
        } catch (RuntimeException | LinkageError e) {
            LOGGER.debug("[Hotwire] the packs could not be asked for Hotwire's words: {}", e.toString());
        }
    }

    private static void readInto(Map<String, String> into, InputStream file, String pack) {
        try (Reader reader = new InputStreamReader(file, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!(root instanceof JsonObject lines)) {
                return;
            }
            for (Map.Entry<String, JsonElement> line : lines.entrySet()) {
                JsonElement said = line.getValue();
                if (line.getKey().startsWith(OWN) && said.isJsonPrimitive() && said.getAsJsonPrimitive().isString()) {
                    into.put(line.getKey(), said.getAsString());
                }
            }
        } catch (IOException | JsonParseException e) {
            LOGGER.warn("[Hotwire] the pack {} has words for Hotwire that could not be read: {}", pack, e.toString());
        }
    }
}
