package dev.moon.hotwire.engine;

import dev.moon.hotwire.config.JsonFile;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The jars of mods that lie in the mods folder more than once and are kept off: the one the game ran first, then those
 * it left beside it. Once all of them are kept off, their names no longer tell.
 */
final class DoubleJars {
    private static final Logger LOGGER = LoggerFactory.getLogger(DoubleJars.class);

    @SuppressWarnings("FieldCanBeFinal")
    private static final class DoublesJson {
        @Nullable Map<String, List<String>> keptOff = new TreeMap<>();
    }

    private final JsonFile<DoublesJson> file;

    DoubleJars(Path configFolder) {
        this.file = new JsonFile<>(configFolder.resolve("hotwire/double-jars.json"), DoublesJson.class,
                DoublesJson::new);
    }

    synchronized Map<String, List<String>> read() {
        Map<String, List<String>> all = new TreeMap<>();
        Map<String, List<String>> saved = this.file.load().keptOff;
        if (saved != null) {
            saved.forEach((id, names) -> {
                if (names != null && names.size() > 1 && names.stream().allMatch(Objects::nonNull)) {
                    all.put(id, List.copyOf(names));
                }
            });
        }
        return all;
    }

    synchronized void remember(String id, List<String> names) {
        Map<String, List<String>> all = this.read();
        if (!names.equals(all.put(id, names))) {
            this.save(all);
        }
    }

    synchronized void forget(String id) {
        Map<String, List<String>> all = this.read();
        if (all.remove(id) != null) {
            this.save(all);
        }
    }

    private void save(Map<String, List<String>> all) {
        DoublesJson json = new DoublesJson();
        json.keptOff = all;
        try {
            this.file.save(json);
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] which jar ran of the mods with more than one was not saved: {}", e.toString());
        }
    }
}
