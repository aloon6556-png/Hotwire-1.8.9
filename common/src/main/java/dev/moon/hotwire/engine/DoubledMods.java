package dev.moon.hotwire.engine;

import dev.moon.hotwire.config.JsonFile;
import dev.moon.hotwire.jar.FileHashes;
import dev.moon.hotwire.jar.JarLookup;
import dev.moon.hotwire.jar.ModManifest;
import dev.moon.hotwire.report.GameLog;
import dev.moon.hotwire.ui.DoubledMod;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.notices.Notice;
import dev.moon.hotwire.ui.notices.Notices;
import dev.moon.hotwire.update.UpdateQueue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The mods that lie in the mods folder more than once, which the player is told of once for each set of jars. */
final class DoubledMods {
    private static final Logger LOGGER = LoggerFactory.getLogger(DoubledMods.class);
    private static final float SHOWN_FOR = 12;

    @SuppressWarnings("FieldCanBeFinal")
    private static final class ToldJson {
        @Nullable List<String> jars = List.of();
    }

    private final InstalledMods installed;
    private final DisabledMods disabled;
    private final UpdateQueue queue;
    private final JsonFile<ToldJson> told;

    DoubledMods(InstalledMods installed, DisabledMods disabled, UpdateQueue queue, Path configFolder) {
        this.installed = installed;
        this.disabled = disabled;
        this.queue = queue;
        this.told = new JsonFile<>(configFolder.resolve("hotwire/doubled-mods-told.json"), ToldJson.class,
                ToldJson::new);
    }

    List<DoubledMod> find() {
        List<DoubledMod> all = new ArrayList<>();
        for (String id : this.installed.getTopLevel()) {
            List<Path> beside = this.installed.isRemovedAtClose(id) ? List.of() : this.disabled.findDoubles(id);
            Path folder = beside.isEmpty() ? null : this.installed.findFolderJarOf(id);
            Path running = folder == null ? null : DisabledJars.findNow(folder);
            if (running == null) {
                continue;
            }
            // The one that takes over as the game closes leaves nothing to choose.
            List<DoubledMod.Copy> others = beside.stream().filter(jar -> !this.isTakingOver(id, jar))
                    .map(DoubledMods::read).toList();
            if (!others.isEmpty()) {
                all.add(new DoubledMod(id, this.installed.nameOf(id), read(running), others));
            }
        }
        all.sort(Comparator.comparing(DoubledMod::name, String.CASE_INSENSITIVE_ORDER));
        return all;
    }

    private boolean isTakingOver(String id, Path jar) {
        try {
            for (UpdateQueue.Entry entry : this.queue.getEntries()) {
                if (entry.modId().equals(id) && entry.stagedSha256().equals(FileHashes.findSha256(jar))) {
                    return true;
                }
            }
        } catch (IOException e) {
            LOGGER.debug("[Hotwire] {} could not be compared with what waits", jar.getFileName(), e);
        }
        return false;
    }

    private static DoubledMod.Copy read(Path jar) {
        ModManifest manifest = JarLookup.findManifest(jar);
        long changed;
        try {
            changed = Files.getLastModifiedTime(jar).toMillis();
        } catch (IOException e) {
            changed = 0;
        }
        return new DoubledMod.Copy(jar, manifest == null ? "" : manifest.version(), changed);
    }

    void warnOnce() {
        List<DoubledMod> now = this.find();
        List<String> jars = now.stream().flatMap(mod -> Stream.concat(Stream.of(mod.running()),
                mod.others().stream())).map(DoubledMod.Copy::getFileName).sorted().toList();
        if (jars.equals(this.told.load().jars)) {
            return;
        }
        ToldJson telling = new ToldJson();
        telling.jars = jars;
        try {
            this.told.save(telling);
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] which doubled mods the player was told of was not saved: {}", e.toString());
        }
        if (now.isEmpty()) {
            return;
        }
        String names = String.join(", ", now.stream().map(DoubledMod::name).toList());
        LOGGER.info("[Hotwire] the player is told that these are in the mods folder more than once: {}", names);
        Notices.show(Notice.ofAsk(now.size() == 1 ? Lang.get("hotwire.doubled.notice_one", names)
                : Lang.get("hotwire.doubled.notice", now.size()), now.size() == 1
                        ? Lang.get("hotwire.doubled.notice_open") : names + ". "
                        + Lang.get("hotwire.doubled.notice_open")).makeResting(SHOWN_FOR));
    }

    /** Deletes a jar the game does not run. An empty answer says that it is gone. */
    String remove(String id, Path jar) {
        boolean known = this.find().stream().filter(mod -> mod.id().equals(id)).flatMap(mod -> mod.others().stream())
                .anyMatch(other -> other.jar().equals(jar));
        if (!known) {
            return Lang.get("hotwire.switch.not_installed", String.valueOf(jar.getFileName()));
        }
        try {
            String where = JarBin.throwAway(jar);
            GameLog.LOGGER.info("[Hotwire] {}, a jar of {} the game does not run, went to {}", jar.getFileName(), id,
                    where);
        } catch (IOException | RuntimeException e) {
            LOGGER.info("[Hotwire] {}, a jar of {} the game does not run, could not be deleted: {}",
                    jar.getFileName(), id, e.toString());
            return Lang.get("hotwire.delete.failed", jar.getFileName(), String.valueOf(e.getMessage()));
        }
        if (this.disabled.findDoubles(id).isEmpty()) {
            this.disabled.forgetDoubles(id);
        }
        return "";
    }
}
