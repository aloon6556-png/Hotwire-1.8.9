package dev.moon.hotwire.engine;

import dev.moon.hotwire.plan.ModGraph;
import dev.moon.hotwire.rebuild.KnotInternals;
import dev.moon.hotwire.report.GameLog;
import dev.moon.hotwire.switching.PlayerMessages;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.RemovalPlan;
import dev.moon.hotwire.update.PendingChange;
import dev.moon.hotwire.update.PendingChanges;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class ModDeletes {
    private static final Logger LOGGER = LoggerFactory.getLogger(ModDeletes.class);

    private final InstalledMods installed;
    private final DisabledMods disabled;
    private final PendingChanges pending;
    private final Supplier<@Nullable JvmParts> parts;
    private final Path copies;

    ModDeletes(InstalledMods installed, DisabledMods disabled, PendingChanges pending,
            Supplier<@Nullable JvmParts> parts, Path copies) {
        this.installed = installed;
        this.disabled = disabled;
        this.pending = pending;
        this.parts = parts;
        this.copies = copies;
    }

    record Removed(List<String> gone, List<String> atClose, List<String> refusals) {
    }

    RemovalPlan plan(List<String> asked, Predicate<String> isRemovable, Predicate<String> isStayingOn) {
        Set<String> going = new LinkedHashSet<>(asked);
        List<String> needing = new ArrayList<>();
        for (List<String> more = this.findNeeding(going); !more.isEmpty(); more = this.findNeeding(going)) {
            for (String other : more) {
                if (!isRemovable.test(other)) {
                    return RemovalPlan.ofRefusal(asked, Lang.get("hotwire.delete.needed",
                            PlayerMessages.joinNames(asked, this.installed::nameOf), this.installed.nameOf(other)));
                }
                going.add(other);
                needing.add(other);
            }
        }
        needing.sort(Comparator.comparing(this.installed::nameOf, String.CASE_INSENSITIVE_ORDER));
        return new RemovalPlan(asked, needing, going.stream().filter(isStayingOn).collect(Collectors.toSet()), "");
    }

    /** Those that are off by now leave at once and the others once the game has closed. */
    Removed remove(List<String> ids, Predicate<String> isOn) {
        List<String> gone = new ArrayList<>();
        List<String> atClose = new ArrayList<>();
        List<String> refusals = new ArrayList<>();
        for (String id : this.sortUsersFirst(ids)) {
            if (this.installed.isDeleted(id) || this.installed.isRemovedAtClose(id)) {
                continue;
            }
            if (isOn.test(id)) {
                if (this.isLeavingAtClose(id)) {
                    atClose.add(id);
                } else {
                    refusals.add(Lang.get("hotwire.switch.not_installed", this.installed.nameOf(id)));
                }
                continue;
            }
            String said = this.delete(id);
            if (said.isEmpty()) {
                gone.add(id);
            } else if (this.installed.isDeleted(id)) {
                atClose.add(id);
            } else {
                refusals.add(said);
            }
        }
        return new Removed(gone, atClose, refusals);
    }

    private List<String> sortUsersFirst(List<String> ids) {
        ModGraph graph = this.installed.getGraph();
        List<String> left = new ArrayList<>(ids);
        List<String> sorted = new ArrayList<>();
        while (!left.isEmpty()) {
            String next = left.stream().filter(id -> left.stream().noneMatch(other -> !other.equals(id)
                    && graph.getUses(other).contains(id))).findFirst().orElse(left.getFirst());
            left.remove(next);
            sorted.add(next);
        }
        return sorted;
    }

    private boolean isLeavingAtClose(String id) {
        Path jar = this.installed.findFolderJarOf(id);
        Path now = jar == null ? null : DisabledJars.findNow(jar);
        if (now == null || !this.disabled.isLeftToTheClose(now, true)) {
            return false;
        }
        List<String> jars = new ArrayList<>(List.of(now.getFileName().toString()));
        for (Path other : this.disabled.findDoubles(id)) {
            if (this.disabled.isLeftToTheClose(other, true)) {
                jars.add(other.getFileName().toString());
            }
        }
        this.dropChanges(id);
        this.installed.getRemovedAtClose().add(new PendingChange.RemovedAtClose(id, this.installed.nameOf(id), jars));
        LauncherMods.onRemoved(id);
        GameLog.LOGGER.info("[Hotwire] {} stays on until the game closes, and then {} leaves the mods folder", id,
                jars);
        return true;
    }

    record Kept(List<String> ids, String refusal) {
    }

    /** What it needs stays with it, and without a mod that is gone already it could not start. */
    Kept keep(String id) {
        Set<String> kept = new LinkedHashSet<>(List.of(id));
        List<String> leaving = this.installed.getRemovedAtClose().stream().map(PendingChange.RemovedAtClose::modId)
                .toList();
        for (int before = 0; before < kept.size();) {
            before = kept.size();
            leaving.stream().filter(other -> this.isNeededBy(other, kept)).forEach(kept::add);
        }
        for (String gone : this.installed.getDeleted()) {
            if (this.isNeededBy(gone, kept)) {
                return new Kept(List.of(), Lang.get("hotwire.pending.not_kept", this.installed.nameOf(id),
                        this.installed.nameOf(gone)));
            }
        }
        for (PendingChange.RemovedAtClose one : this.installed.getRemovedAtClose()) {
            if (kept.contains(one.modId())) {
                one.jars().forEach(jar -> this.disabled.dropOffAtClose(Path.of(jar)));
            }
        }
        this.installed.getRemovedAtClose().removeIf(one -> kept.contains(one.modId()));
        LauncherMods.onBack(kept);
        GameLog.LOGGER.info("[Hotwire] {} not removed after all", kept);
        return new Kept(List.copyOf(kept), "");
    }

    private boolean isNeededBy(String id, Set<String> others) {
        ModGraph graph = this.installed.getGraph();
        Set<String> staying = new HashSet<>(this.installed.getTopLevel());
        staying.removeIf(this.installed::isGoneAtNextStart);
        Set<String> going = graph.findCarriedOnlyBy(id, staying);
        return others.stream().anyMatch(other -> !other.equals(id)
                && !Collections.disjoint(graph.getUses(other), going));
    }

    // Another jar of the mod beside the one that ran would take its place at the next start.
    private void deleteDoubles(String id) {
        for (Path jar : this.disabled.findDoubles(id)) {
            try {
                String where = JarBin.throwAway(jar);
                GameLog.LOGGER.info("[Hotwire] {} is another jar of {} and is deleted with it: it went to {}",
                        jar.getFileName(), id, where);
            } catch (IOException | RuntimeException e) {
                if (!this.disabled.isLeftToTheClose(jar, true)) {
                    LOGGER.warn("[Hotwire] {}, another jar of {}, could not be deleted with it", jar.getFileName(), id,
                            e);
                }
            }
        }
        this.disabled.forgetDoubles(id);
    }

    String delete(String id) {
        this.disabled.awaitRenames();
        String name = this.installed.nameOf(id);
        Path jar = this.installed.findFolderJarOf(id);
        if (jar == null) {
            return Lang.get("hotwire.switch.not_installed", name);
        }
        List<String> needing = this.findNeeding(Set.of(id));
        if (!needing.isEmpty()) {
            return Lang.get("hotwire.delete.needed", name, PlayerMessages.joinNames(needing, this.installed::nameOf));
        }

        Path now = DisabledJars.findNow(jar);
        if (now == null) {
            return this.markGone(id, jar, "had already left the mods folder");
        }
        String where;
        try {
            if (!this.installed.isDisabledSinceStart(id) && this.installed.isRunningFromFolderJar(id)) {
                this.readFromCopy(now, jar);
            }
            jar = now;
            where = JarBin.throwAway(jar);
        } catch (IOException | RuntimeException e) {
            if (DisabledJars.findNow(jar) == null) {
                return this.markGone(id, jar, "left the mods folder as it went to the bin (" + e.getMessage() + ")");
            }
            if (!this.disabled.isLeftToTheClose(jar, true)) {
                LOGGER.warn("[Hotwire] {} could not go to the bin", jar.getFileName(), e);
                return Lang.get("hotwire.delete.failed", name, String.valueOf(e.getMessage()));
            }
            this.dropChanges(id);
            this.deleteDoubles(id);
            this.installed.onDeleted(id);
            LauncherMods.onRemoved(id);
            GameLog.LOGGER.info("[Hotwire] {} is deleted once the game has closed: {} is in use in the game ({})", id,
                    jar.getFileName(), e.getMessage());
            return Lang.get("hotwire.delete.at_close", name);
        }
        this.dropChanges(id);
        this.deleteDoubles(id);
        this.installed.onDeleted(id);
        LauncherMods.onRemoved(id);
        GameLog.LOGGER.info("[Hotwire] {} is deleted: {} went to {}", id, jar.getFileName(), where);
        LastingMods.sync();
        return "";
    }

    private List<String> findNeeding(Set<String> ids) {
        ModGraph graph = this.installed.getGraph();
        Set<String> staying = new HashSet<>();
        for (String other : this.installed.getTopLevel()) {
            if (!ids.contains(other) && !this.installed.isGoneAtNextStart(other)) {
                staying.add(other);
            }
        }
        Set<String> going = new HashSet<>();
        ids.forEach(id -> going.addAll(graph.findCarriedOnlyBy(id, staying)));
        return staying.stream().filter(other -> !Collections.disjoint(graph.getUses(other), going)).sorted().toList();
    }

    private void readFromCopy(Path jar, Path onPath) throws IOException {
        Files.createDirectories(this.copies);
        Path copy = Files.copy(jar, Files.createTempFile(this.copies, "", "-" + onPath.getFileName()),
                StandardCopyOption.REPLACE_EXISTING);
        FabricLauncherBase.getLauncher().addToClassPath(copy);
        KnotInternals.dropFromClassPath(onPath);
    }

    private String markGone(String id, Path jar, String how) {
        this.dropChanges(id);
        this.deleteDoubles(id);
        this.installed.onDeleted(id);
        LauncherMods.onRemoved(id);
        GameLog.LOGGER.info("[Hotwire] {} is deleted: {} {}", id, jar.getFileName(), how);
        return "";
    }

    private void dropChanges(String id) {
        try {
            for (PendingChange change : this.pending.list()) {
                if (change instanceof PendingChange.Update && change.modId().equals(id)) {
                    this.pending.cancel(id);
                }
            }
            JvmParts found = this.parts.get();
            if (found != null) {
                found.adds().removeCopy(id);
            }
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] what waited for {} at the close could not be dropped", id, e);
        }
    }
}
