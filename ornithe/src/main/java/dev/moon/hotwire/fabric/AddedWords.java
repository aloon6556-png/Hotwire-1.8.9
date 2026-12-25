package dev.moon.hotwire.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import dev.moon.hotwire.fabric.mixin.client.resource.LanguageManagerAccessor;
import dev.moon.hotwire.fabric.mixin.client.resource.LocaleAccessor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AddedWords {
    private static final Logger LOGGER = LoggerFactory.getLogger(AddedWords.class);
    private static final String ENGLISH = "en_US";

    // As the game does with its own: only the words' own %s is safe to format with whatever they are given.
    private static final Pattern NOT_FOR_WORDS = Pattern.compile("%(\\d+\\$)?[\\d\\.]*[df]");

    private AddedWords() {
    }

    public static void addFor(List<String> ids) {
        Minecraft game = Minecraft.getInstance();
        if (game.options == null) {
            return;
        }
        Map<String, String> table = ((LocaleAccessor) LanguageManagerAccessor.hotwire$getLocale())
                .hotwire$getTranslations();
        Map<String, String> words = new HashMap<>();
        for (String id : ids) {
            FabricLoader.getInstance().getModContainer(id).flatMap(mod -> mod.findPath("assets")).ifPresent(assets -> {
                read(assets, ENGLISH, words);
                if (!ENGLISH.equals(game.options.language)) {
                    read(assets, game.options.language, words);
                }
            });
        }
        words.keySet().removeAll(table.keySet());
        if (words.isEmpty()) {
            return;
        }
        table.putAll(words);
        Language.setTranslations(table);
        LOGGER.info("[Hotwire] {} words of {} are in the language table before their start", words.size(), ids);
    }

    private static void read(Path assets, String code, Map<String, String> into) {
        try (Stream<Path> spaces = Files.list(assets)) {
            for (Path space : spaces.toList()) {
                // 1.8.9 reads the first of these itself, and Ornithe the others.
                for (String name : List.of(code + ".lang", code + ".json", code.toLowerCase(Locale.ROOT) + ".lang",
                        code.toLowerCase(Locale.ROOT) + ".json")) {
                    Path file = space.resolve("lang").resolve(name);
                    if (Files.isRegularFile(file)) {
                        readInto(Files.readString(file, StandardCharsets.UTF_8), name.endsWith(".json"), into);
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.debug("[Hotwire] the words in {} could not be read: {}", assets, e.toString());
        }
    }

    static void readInto(String text, boolean json, Map<String, String> into) {
        if (json) {
            for (Map.Entry<String, JsonElement> line : JsonParser.parseString(text).getAsJsonObject().entrySet()) {
                if (line.getValue().isJsonPrimitive()) {
                    into.put(line.getKey(), NOT_FOR_WORDS.matcher(line.getValue().getAsString()).replaceAll("%$1s"));
                }
            }
            return;
        }
        text.lines().filter(line -> !line.isEmpty() && line.charAt(0) != '#').map(line -> line.split("=", 2))
                .filter(parts -> parts.length == 2)
                .forEach(parts -> into.put(parts[0], NOT_FOR_WORDS.matcher(parts[1]).replaceAll("%$1s")));
    }
}
