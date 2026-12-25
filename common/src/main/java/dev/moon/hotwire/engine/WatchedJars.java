package dev.moon.hotwire.engine;

import dev.moon.hotwire.add.AddFirstLook;
import dev.moon.hotwire.add.ModAdder;
import dev.moon.hotwire.jar.FileHashes;
import dev.moon.hotwire.jar.JarLookup;
import dev.moon.hotwire.jar.ModManifest;
import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.ui.AddMode;
import dev.moon.hotwire.ui.AddPreview;
import dev.moon.hotwire.ui.FpsTest;
import dev.moon.hotwire.ui.JarHost;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.notices.Notice;
import dev.moon.hotwire.ui.notices.Notices;
import dev.moon.hotwire.update.UpdatePreview;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A folder of the player's own whose new jars are offered, or go in by themselves when the player set it so. The
 * folder's jar stays free to be built or downloaded again: the game reads a copy of it.
 */
final class WatchedJars implements AutoCloseable {
    private static final Logger LOGGER = LoggerFactory.getLogger(WatchedJars.class);
    private static final float NOTICE_FOR = 9;

    private final HotwireEngine engine;
    private final JarRequests jars;
    private final Path mods;

    private final Path copies;
    private @Nullable ModsFolderWatch watch;
    private int builds;

    private record Waiting(String id, Path jar) {
    }

    private final Deque<Waiting> waiting = new ArrayDeque<>();

    WatchedJars(HotwireEngine engine, JarRequests jars, Path mods, Path copies) {
        this.engine = engine;
        this.jars = jars;
        this.mods = mods.toAbsolutePath().normalize();
        this.copies = copies;
    }

    boolean watch(@Nullable Path folder) {
        this.close();
        if (this.builds == 0) {
            clear(this.copies);
        }
        if (folder == null || !Files.isDirectory(folder) || folder.toAbsolutePath().normalize().startsWith(this.mods)) {
            return false;
        }
        try {
            this.watch = new ModsFolderWatch(folder, this::take);
            LOGGER.info("[Hotwire] a folder is watched for the jars built into it");
            return true;
        } catch (IOException | RuntimeException e) {
            LOGGER.info("[Hotwire] the folder is not watched for built jars: {}", e.toString());
            return false;
        }
    }

    private boolean take(Path built) {
        if (this.engine.progress.isBusy() || FpsTest.isUnderWay()) {
            return false;
        }
        if (!isModsOwnJar(built)) {
            return true;
        }
        Optional<String> refused = AddFirstLook.findRefusal(built);
        if (refused.isPresent()) {
            LOGGER.info("[Hotwire] watched folder: {} is not for this game and is left alone: {}",
                    built.getFileName(), refused.get());
            return true;
        }
        Path jar;
        try {
            Path into = this.copies.resolve(String.valueOf(++this.builds));
            Files.createDirectories(into);
            jar = Files.copy(built, into.resolve(built.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOGGER.info("[Hotwire] {} of the watched folder could not be copied: {}", built.getFileName(),
                    e.toString());
            return true;
        }
        if (this.engine.getSettings().isWatchedAsked()) {
            this.offer(jar, String.valueOf(built.getParent() == null ? "" : built.getParent().getFileName()));
            return true;
        }
        boolean[] handedOn = {true};
        try {
            if (this.engine.canUpdate(jar)) {
                UpdatePreview preview = this.engine.dryRunUpdate(jar).join();
                Games.getNow().runOnGameAndWait(() -> handedOn[0] = this.update(jar, preview));
            } else {
                AddPreview preview = this.engine.dryRunAdd(jar).join();
                Games.getNow().runOnGameAndWait(() -> handedOn[0] = this.add(jar, preview));
            }
        } catch (CompletionException e) {
            LOGGER.warn("[Hotwire] {} of the watched folder could not be looked at", built.getFileName(), e);
        }
        return handedOn[0];
    }

    private void offer(Path jar, String folder) {
        ModManifest manifest = JarLookup.findManifest(jar);
        if (manifest == null || this.isRunning(manifest.id(), jar)) {
            return;
        }
        LOGGER.info("[Hotwire] watched folder: {} is offered as {} {}", jar.getFileName(), manifest.name(),
                manifest.version());
        synchronized (this.waiting) {
            this.waiting.removeIf(one -> one.id().equals(manifest.id()));
            this.waiting.add(new Waiting(manifest.id(), jar));
        }
        if (!Games.getNow().isHotwireShown()) {
            Notices.show(Notice.ofAsk(Lang.get("hotwire.watched.title", manifest.name(), manifest.version(), folder),
                    Lang.get("hotwire.watched.detail")).makeResting(NOTICE_FOR));
        }
    }

    private boolean isRunning(String id, Path jar) {
        Path running = this.engine.findJarOf(id);
        try {
            return running != null && Files.isRegularFile(running)
                    && FileHashes.findSha256(running).equals(FileHashes.findSha256(jar));
        } catch (IOException e) {
            return false;
        }
    }

    void offerNext(JarHost host) {
        Waiting next;
        synchronized (this.waiting) {
            next = this.waiting.poll();
        }
        if (next != null && Files.isRegularFile(next.jar())) {
            host.onJarFetched(next.jar(), this.engine.canUpdate(next.jar()));
        }
    }

    private boolean update(Path jar, UpdatePreview preview) {
        if (this.engine.progress.isBusy()) {
            return false;
        }
        switch (preview) {
            case UpdatePreview.Ready ready -> {
                LOGGER.info("[Hotwire] watched folder: {} goes in as an update of {}, {}", jar.getFileName(),
                        ready.name(), ready.method());
                this.jars.update(jar, ready.method());
            }
            case UpdatePreview.Refused refused -> {
                LOGGER.info("[Hotwire] watched folder: the update of {} is refused", refused.name());
                this.engine.showMessage(Lang.get("hotwire.watched.left", refused.name(), refused.reason()), true);
            }
            case UpdatePreview.SameVersion same ->
                LOGGER.info("[Hotwire] watched folder: {} is the build the game runs", same.name());
            case UpdatePreview.Unreadable unreadable ->
                LOGGER.info("[Hotwire] watched folder: {} could not be read as a mod", unreadable.fileName());
        }
        return true;
    }

    private boolean add(Path jar, AddPreview preview) {
        if (this.engine.progress.isBusy()) {
            return false;
        }
        if (preview.mode() == AddMode.NOW || preview.mode() == AddMode.NEXT_START) {
            LOGGER.info("[Hotwire] watched folder: {} goes in as an add of {}, {}", jar.getFileName(), preview.name(),
                    preview.mode());
            this.jars.add(jar, preview.mode(), false, (result, said) -> this.engine.showMessage(said,
                    !(result instanceof ModAdder.Result.Added || result instanceof ModAdder.Result.Queued)));
        } else {
            LOGGER.info("[Hotwire] watched folder: the add of {} is left, {}", preview.name(), preview.mode());
            this.engine.showMessage(Lang.get("hotwire.watched.left", preview.name(),
                    preview.lines().isEmpty() ? "" : preview.lines().get(0)), true);
        }
        return true;
    }

    static boolean isModsOwnJar(Path jar) {
        ModManifest manifest = hasClasses(jar) ? JarLookup.findManifest(jar) : null;
        Path folder = jar.getParent();
        if (manifest == null || folder == null) {
            return false;
        }
        try (Stream<Path> beside = Files.list(folder)) {
            return beside.filter(other -> !other.equals(jar)
                    && other.toString().toLowerCase(Locale.ROOT).endsWith(".jar") && hasClasses(other))
                    .noneMatch(other -> {
                        ModManifest its = JarLookup.findManifest(other);
                        return its != null && its.id().equals(manifest.id()) && ORDER.compare(other, jar) > 0;
                    });
        } catch (IOException e) {
            return true;
        }
    }

    private static void clear(Path copies) {
        if (!Files.isDirectory(copies)) {
            return;
        }
        try (Stream<Path> all = Files.walk(copies)) {
            all.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException | RuntimeException e) {
            LOGGER.debug("[Hotwire] the watched folder's old copies stay", e);
        }
    }

    private static final Comparator<Path> ORDER = Comparator.comparingLong(WatchedJars::findWritten)
            .thenComparingInt(jar -> -String.valueOf(jar.getFileName()).length());

    private static long findWritten(Path jar) {
        try {
            return Files.getLastModifiedTime(jar).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    private static boolean hasClasses(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return zip.stream().map(ZipEntry::getName).anyMatch(name -> name.endsWith(".class"));
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public void close() {
        ModsFolderWatch watched = this.watch;
        this.watch = null;
        if (watched != null) {
            watched.close();
        }
    }
}
