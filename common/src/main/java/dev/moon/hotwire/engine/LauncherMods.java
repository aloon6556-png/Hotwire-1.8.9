package dev.moon.hotwire.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.moon.hotwire.add.AddSupport;
import dev.moon.hotwire.config.AtomicFiles;
import dev.moon.hotwire.jar.FileHashes;
import dev.moon.hotwire.jar.JarLookup;
import dev.moon.hotwire.jar.ModManifest;
import dev.moon.hotwire.report.GameLog;
import dev.moon.hotwire.update.UpdateFolders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OneClient keeps its own list of a cluster's mods. A jar that left the mods folder is only off there, and what is off
 * is put back as .jar.disabled at every launch, which would undo each delete. So the deleted mods are remembered here,
 * and the jars that the launcher put back for them leave again as the game starts.
 */
public final class LauncherMods {
    private static final Logger LOGGER = LoggerFactory.getLogger(LauncherMods.class);

    /** What the launcher put into the mods folder, by its own account. */
    private static final String PLACED = ".oneclient-mods.json";
    private static final String REMOVED = "removed-mods.txt";
    private static final String OFF = ".jar" + DisabledJars.SUFFIX;

    private LauncherMods() {
    }

    static void onRemoved(String id) {
        change(ids -> ids.add(id));
    }

    public static void onBack(Collection<String> back) {
        change(ids -> ids.removeAll(back));
    }

    /** Runs before the mods folder is read, so that nothing of Hotwire's sees the jars that leave. */
    static synchronized void clearPutBack(FabricLoader loader) {
        try {
            Path mods = findMods();
            Path placed = mods == null ? null : findPlaced(mods);
            Set<String> ids = placed == null ? Set.of() : read(mods);
            if (placed == null || ids.isEmpty()) {
                return;
            }
            // A mod that runs from the folder was turned on or put back by the player since.
            if (ids.removeIf(id -> AddSupport.findFolderJar(mods, id) != null)) {
                write(mods, ids);
            }
            JsonObject list = JsonParser.parseString(Files.readString(placed, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (JsonElement entry : list.getAsJsonArray("entries")) {
                String path = entry.getAsJsonObject().get("path").getAsString();
                String name = path.substring(path.lastIndexOf('/') + 1);
                if (path.equals("mods/" + name) && name.endsWith(OFF)) {
                    clear(mods.resolve(name), entry.getAsJsonObject().get("hash").getAsString(), ids);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("[Hotwire] what the launcher put back could not be looked through", e);
        }
    }

    // Only the very file that the launcher placed: it has that one in its own store too, so nothing is lost with it.
    private static void clear(Path jar, String hash, Set<String> ids) {
        if (!Files.isRegularFile(jar)) {
            return;
        }
        ModManifest manifest = JarLookup.findManifest(jar);
        if (manifest == null || !ids.contains(manifest.id())) {
            return;
        }
        try {
            if (FileHashes.findSha1(jar).equalsIgnoreCase(hash)) {
                Files.delete(jar);
                GameLog.LOGGER.info("[Hotwire] {} was deleted earlier and the launcher had put {} back: it left the"
                        + " mods folder again", manifest.id(), jar.getFileName());
            }
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] {}, which the launcher put back, could not leave the mods folder",
                    jar.getFileName(), e);
        }
    }

    private interface Change {
        boolean apply(Set<String> ids);
    }

    private static synchronized void change(Change change) {
        try {
            Path mods = findMods();
            if (mods == null || findPlaced(mods) == null) {
                return;
            }
            Set<String> ids = read(mods);
            if (change.apply(ids)) {
                write(mods, ids);
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("[Hotwire] the list of deleted mods could not be changed; the launcher may put them back", e);
        }
    }

    // The game can be given a link to the folder, and the launcher's list is beside the folder itself.
    private static @Nullable Path findMods() throws IOException {
        Path mods = ModsFolder.find(FabricLoader.getInstance());
        return Files.isDirectory(mods) ? mods.toRealPath() : null;
    }

    private static @Nullable Path findPlaced(Path mods) {
        Path placed = mods.resolveSibling(PLACED);
        return Files.isRegularFile(placed) ? placed : null;
    }

    private static Path findRemoved(Path mods) {
        return UpdateFolders.findBeside(mods).resolve(REMOVED);
    }

    private static Set<String> read(Path mods) throws IOException {
        Path file = findRemoved(mods);
        Set<String> ids = new TreeSet<>();
        if (Files.isRegularFile(file)) {
            Files.readAllLines(file, StandardCharsets.UTF_8).stream().map(String::strip)
                    .filter(line -> !line.isEmpty()).forEach(ids::add);
        }
        return ids;
    }

    private static void write(Path mods, Set<String> ids) throws IOException {
        Path file = findRemoved(mods);
        if (ids.isEmpty()) {
            Files.deleteIfExists(file);
        } else {
            AtomicFiles.writeString(file, String.join("\n", List.copyOf(ids)) + "\n");
        }
    }
}
