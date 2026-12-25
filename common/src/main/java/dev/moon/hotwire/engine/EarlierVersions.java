package dev.moon.hotwire.engine;

import dev.moon.hotwire.config.JsonFile;
import dev.moon.hotwire.jar.FileHashes;
import dev.moon.hotwire.jar.JarLookup;
import dev.moon.hotwire.jar.ModManifest;
import dev.moon.hotwire.ui.EarlierVersion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The versions of each mod that ran before the one there now, whoever put the newer one in: Hotwire, the launcher or
 * the player. Each jar gets a second name in a folder of its own, which takes no room before the mods folder has let go
 * of the jar.
 */
final class EarlierVersions implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(EarlierVersions.class);

    private static final int EARLIER_OF_MOD = 2;
    private static final long MOST_BYTES = 512L << 20;
    private static final long ABSENT_MILLIS = Duration.ofDays(14).toMillis();
    private static final int FOLDER_NAME = 12;
    private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
    private static final Pattern FOLDER = Pattern.compile("[0-9a-f]{" + FOLDER_NAME + "}");

    @SuppressWarnings("FieldCanBeFinal")
    private static final class VersionsJson {
        @Nullable List<@Nullable Kept> kept = List.of();
    }

    private static final class Kept {
        @Nullable String id;
        @Nullable String version;
        @Nullable String file;
        @Nullable String sha256;
        @Nullable String stamp;
        long bytes;
        long changed;
        long lastRan;
        boolean runs;

        String getId() {
            return this.id == null ? "" : this.id;
        }

        String getSha256() {
            return this.sha256 == null ? "" : this.sha256;
        }

        // The file is written by hand sometimes, and a name with folders in it would lead out of the own folder.
        boolean isWhole() {
            return this.id != null && this.version != null && this.sha256 != null
                    && SHA256.matcher(this.sha256).matches() && this.file != null && this.file.endsWith(".jar")
                    && !this.file.contains("/") && !this.file.contains("\\") && !this.file.contains(":");
        }

        String getFolder() {
            return this.getSha256().substring(0, FOLDER_NAME);
        }
    }

    private final InstalledMods installed;
    private final Path folder;
    private final JsonFile<VersionsJson> file;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(work ->
            Thread.ofPlatform().name("hotwire-earlier-versions").daemon().unstarted(work));
    private volatile List<Kept> known = List.of();
    private volatile int notedAt = -1;

    EarlierVersions(InstalledMods installed, Path folder) {
        this.installed = installed;
        this.folder = folder;
        this.file = new JsonFile<>(folder.resolve("versions.json"), VersionsJson.class, VersionsJson::new);
    }

    /** Notes what runs now, if mods were changed since the last time. */
    void noteSoon() {
        int changes = this.installed.getChanges();
        if (changes == this.notedAt || this.worker.isShutdown()) {
            return;
        }
        this.notedAt = changes;
        this.worker.execute(this::noteQuietly);
    }

    private void noteQuietly() {
        try {
            this.note();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("[Hotwire] the versions of the mods there now could not be noted", e);
        }
    }

    List<EarlierVersion> find(String id) {
        return this.known.stream().filter(one -> !one.runs && one.getId().equals(id))
                .sorted(Comparator.comparingLong((Kept one) -> one.lastRan).reversed())
                .map(one -> new EarlierVersion(String.valueOf(one.version), this.findFile(one), one.lastRan))
                .filter(one -> Files.isRegularFile(one.jar())).toList();
    }

    boolean isKept(Path jar) {
        return jar.toAbsolutePath().normalize().startsWith(this.folder.toAbsolutePath().normalize());
    }

    // Two names of one file change together when a program writes into it instead of putting a new file in its place.
    private boolean isUntouched(Kept one) {
        try {
            Path jar = this.findFile(one);
            return Files.size(jar) == one.bytes && Files.getLastModifiedTime(jar).toMillis() == one.changed;
        } catch (IOException e) {
            return false;
        }
    }

    private Path findFile(Kept one) {
        return this.folder.resolve(one.getFolder()).resolve(String.valueOf(one.file));
    }

    private synchronized void note() throws IOException {
        long now = System.currentTimeMillis();
        List<Kept> kept = new ArrayList<>();
        List<@Nullable Kept> saved = this.file.load().kept;
        if (saved != null) {
            saved.stream().filter(one -> one != null && one.isWhole() && this.isUntouched(one)).forEach(kept::add);
        }
        Map<String, Path> running = this.findRunning();
        int links = 0;
        for (Map.Entry<String, Path> mod : running.entrySet()) {
            try {
                links += this.noteOne(kept, mod.getKey(), mod.getValue(), now) ? 1 : 0;
            } catch (IOException | RuntimeException e) {
                LOGGER.info("[Hotwire] {} is not kept for later: {}", mod.getValue().getFileName(), e.toString());
            }
        }
        this.trim(kept, running.keySet(), now);
        VersionsJson json = new VersionsJson();
        json.kept = List.copyOf(kept);
        this.file.save(json);
        this.known = List.copyOf(kept);
        this.sweep(kept);
        if (links > 0) {
            LOGGER.info("[Hotwire] {} jars of mods are kept, in case a later version of theirs has to go: {} with an"
                    + " earlier version", links, kept.stream().filter(one -> !one.runs).count());
        }
    }

    private Map<String, Path> findRunning() {
        Map<String, Path> running = new LinkedHashMap<>();
        for (String id : this.installed.getTopLevel()) {
            Path jar = ModPolicy.isHotwire(id) ? null : this.installed.findJarNow(id);
            if (jar != null && Files.isRegularFile(jar)) {
                running.put(id, jar);
            }
        }
        return running;
    }

    private boolean noteOne(List<Kept> kept, String id, Path jar, long now) throws IOException {
        String stamp = jar.getFileName() + "|" + Files.size(jar) + "|" + Files.getLastModifiedTime(jar).toMillis();
        for (Kept one : kept) {
            if (one.runs && one.getId().equals(id) && stamp.equals(one.stamp)) {
                one.lastRan = now;
                return false;
            }
        }
        String sha256 = FileHashes.findSha256(jar);
        Kept found = kept.stream().filter(one -> one.getId().equals(id) && one.getSha256().equals(sha256)).findFirst()
                .orElse(null);
        boolean made = found == null;
        if (found == null) {
            ModManifest manifest = JarLookup.findManifest(jar);
            if (manifest == null) {
                return false;
            }
            found = new Kept();
            found.id = id;
            found.version = manifest.version();
            found.sha256 = sha256;
            found.bytes = Files.size(jar);
            String name = String.valueOf(jar.getFileName());
            found.file = name.endsWith(DisabledJars.SUFFIX)
                    ? name.substring(0, name.length() - DisabledJars.SUFFIX.length()) : name;
            if (!found.isWhole()) {
                return false;
            }
            Path into = this.findFile(found);
            keep(jar, into);
            found.changed = Files.getLastModifiedTime(into).toMillis();
            kept.add(found);
        }
        for (Kept one : kept) {
            if (one.getId().equals(id)) {
                one.runs = false;
            }
        }
        found.runs = true;
        found.stamp = stamp;
        found.lastRan = now;
        return made;
    }

    private static void keep(Path jar, Path into) throws IOException {
        Files.createDirectories(into.getParent());
        Files.deleteIfExists(into);
        try {
            Files.createLink(into, jar);
        } catch (IOException | UnsupportedOperationException e) {
            Files.copy(jar, into, StandardCopyOption.COPY_ATTRIBUTES);
        }
    }

    private void trim(List<Kept> kept, Set<String> running, long now) {
        kept.removeIf(one -> this.installed.isDeleted(one.getId())
                || (!running.contains(one.getId()) && now - one.lastRan > ABSENT_MILLIS));
        List<Kept> earlier = new ArrayList<>(kept.stream().filter(one -> !one.runs).toList());
        earlier.sort(Comparator.comparingLong((Kept one) -> one.lastRan).reversed());
        Map<String, Integer> count = new LinkedHashMap<>();
        long bytes = 0;
        for (Kept one : earlier) {
            bytes += one.bytes;
            if (count.merge(one.getId(), 1, Integer::sum) > EARLIER_OF_MOD || bytes > MOST_BYTES) {
                kept.remove(one);
            }
        }
    }

    // What the game still reads cannot be deleted; the next start gets it.
    private void sweep(List<Kept> kept) throws IOException {
        Set<String> folders = new HashSet<>();
        kept.forEach(one -> folders.add(one.getFolder()));
        List<Path> gone;
        try (Stream<Path> all = Files.list(this.folder)) {
            gone = all.filter(one -> FOLDER.matcher(String.valueOf(one.getFileName())).matches()
                    && !folders.contains(String.valueOf(one.getFileName()))).toList();
        }
        for (Path one : gone) {
            try (Stream<Path> files = Files.list(one)) {
                for (Path file : files.toList()) {
                    Files.deleteIfExists(file);
                }
                Files.deleteIfExists(one);
            } catch (IOException e) {
                LOGGER.debug("[Hotwire] {} stays until the next start", one.getFileName(), e);
            }
        }
    }

    @Override
    public void close() {
        this.worker.shutdown();
    }
}
