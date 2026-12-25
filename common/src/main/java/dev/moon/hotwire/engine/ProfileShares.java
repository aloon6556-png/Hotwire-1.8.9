package dev.moon.hotwire.engine;

import dev.moon.hotwire.api.ChangePlan;
import dev.moon.hotwire.api.ChangeRequest;
import dev.moon.hotwire.api.SwitchResult;
import dev.moon.hotwire.config.ProfileCode;
import dev.moon.hotwire.config.ProfileStore;
import dev.moon.hotwire.jar.FileHashes;
import dev.moon.hotwire.jar.JarLookup;
import dev.moon.hotwire.jar.ModManifest;
import dev.moon.hotwire.modrinth.ModrinthClient;
import dev.moon.hotwire.plan.ModGraph;
import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.store.UpdateCheck;
import dev.moon.hotwire.ui.ImportStep;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.ModScreen;
import dev.moon.hotwire.ui.ProfileOffer;
import dev.moon.hotwire.ui.SharedProfile;
import dev.moon.hotwire.ui.TakenProfile;
import dev.moon.hotwire.ui.list.ModCatalog;
import dev.moon.hotwire.ui.list.ModStatus;
import dev.moon.hotwire.ui.notices.Notice;
import dev.moon.hotwire.ui.notices.Notices;
import dev.moon.hotwire.update.PendingChange;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Makes a profile into a code for a friend, and a friend's code into a profile whose mods come from Modrinth. */
final class ProfileShares {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProfileShares.class);
    private static final String SLUG = "[a-z0-9_-]{3,64}";
    private static final float REST_SECONDS = 20;

    private record Waiting(String id, String name, ChangeRequest request) {
    }

    // What the thread that fetches has so far; only that thread touches it until it is done.
    private static final class Collected {
        private final Set<String> ids = new LinkedHashSet<>();
        private final List<String> added = new ArrayList<>();
        private final List<String> later = new ArrayList<>();
        private final List<TakenProfile.Problem> problems = new ArrayList<>();
        private final List<Waiting> waiting = new ArrayList<>();
    }

    private final HotwireEngine engine;
    private final InstalledMods installed;
    private final ProfileStore profiles;
    private final ModrinthClient client = LoadedMods.makeStoreClient();
    private volatile @Nullable ImportStep step;
    private volatile @Nullable TakenProfile taken;
    private volatile @Nullable CompletableFuture<Boolean> reopen;
    private volatile boolean stopped;

    ProfileShares(HotwireEngine engine, InstalledMods installed, ProfileStore profiles) {
        this.engine = engine;
        this.installed = installed;
        this.profiles = profiles;
    }

    CompletableFuture<SharedProfile> share(String profile) {
        Set<String> in = this.profiles.getModsIn(profile);
        ModCatalog catalog = this.engine.getCatalog();
        // Everybody who can read the code has Hotwire and what it needs. Those that can't be turned off are in no
        // profile's list, but a friend wants the same mods and not only those that can be switched.
        List<String> ids = this.engine.getMods().stream().map(ModStatus::id).filter(id -> !catalog.isHidden(id)
                && !catalog.isLibrary(id) && !ModPolicy.isHotwire(id) && !ModPolicy.isFabricApi(id)
                && (in.contains(id) || (catalog.isProtected(id) && this.engine.isOn(id)))).toList();
        return run("hotwire-profile-code", () -> this.makeCode(profile, ids));
    }

    private SharedProfile makeCode(String profile, List<String> ids) throws IOException {
        Map<String, String> projects = this.findProjects(ids);
        List<String> unlisted = new ArrayList<>(ids.stream().filter(id -> !projects.containsKey(id)).toList());
        Map<String, String> byName = this.findProjectsByName(unlisted);
        unlisted.removeAll(byName.keySet());
        List<ProfileCode.Entry> mods = new ArrayList<>();
        for (String id : ids) {
            String project = projects.getOrDefault(id, byName.get(id));
            if (project != null) {
                mods.add(ProfileCode.Entry.ofProject(project, id));
            } else if (ProfileCode.isModId(id)) {
                mods.add(ProfileCode.Entry.ofId(id));
            }
        }
        String code = new ProfileCode(profile, LoadedMods.findVersion("minecraft", ""), mods).write();
        LOGGER.info("[Hotwire] the profile {} is a code of {} letters for {} mods; found on Modrinth by name: {}, "
                + "not there: {}", profile, code.length(), mods.size(), byName.keySet(), unlisted);
        return new SharedProfile(code, mods.size(), this.nameAll(byName.keySet()), this.nameAll(unlisted));
    }

    private List<String> nameAll(Collection<String> ids) {
        return ids.stream().map(this.installed::nameOf).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private Map<String, String> findKnownProjects() {
        UpdateCheck check = this.engine.storeJars.getCheck();
        Map<String, String> known = new HashMap<>(check.findProjectById());
        check.getIdByProject().forEach((project, id) -> known.putIfAbsent(id, project));
        known.values().removeIf(project -> !ProfileCode.isProject(project));
        return known;
    }

    /** Which project each mod's jar is from, as far as Modrinth knows the jar. */
    private Map<String, String> findProjects(Collection<String> ids) throws IOException {
        Map<String, String> known = this.findKnownProjects();
        Map<String, Path> unknown = new LinkedHashMap<>();
        for (String id : ids) {
            Path jar = known.containsKey(id) ? null : this.installed.findJarNow(id);
            if (jar != null) {
                unknown.put(id, jar);
            }
        }
        Map<String, String> hashes = unknown.isEmpty() ? Map.of() : FileHashes.findSha512ByName(unknown);
        if (!hashes.isEmpty()) {
            this.client.findByHashes(hashes).forEach((id, version) -> {
                if (ProfileCode.isProject(version.projectId())) {
                    known.put(id, version.projectId());
                }
            });
        }
        return known;
    }

    // Somebody's own build of a mod is a jar Modrinth has never seen, while the mod itself is there under its name.
    private Map<String, String> findProjectsByName(List<String> ids) throws IOException {
        Map<String, Set<String>> spellings = new LinkedHashMap<>();
        for (String id : ids) {
            String name = this.installed.nameOf(id).toLowerCase(Locale.ROOT);
            Set<String> spelled = new LinkedHashSet<>(List.of(id, id.replace('_', '-'), flatten(name),
                    name.replaceAll("[^a-z0-9]+", "-")));
            spelled.removeIf(slug -> !slug.matches(SLUG));
            spellings.put(id, spelled);
        }
        Set<String> asked = spellings.values().stream().flatMap(Set::stream).collect(Collectors.toSet());
        if (asked.isEmpty()) {
            return Map.of();
        }
        List<ModrinthClient.Listing> listings = this.client.findListings(asked);
        Map<String, String> found = new LinkedHashMap<>();
        for (String id : ids) {
            Set<String> own = new HashSet<>(List.of(flatten(id), flatten(this.installed.nameOf(id))));
            own.remove("");
            listings.stream().filter(listing -> listing.fits() && ProfileCode.isProject(listing.id())
                    && (own.contains(flatten(listing.slug())) || own.contains(flatten(listing.title()))))
                    .findFirst().ifPresent(listing -> found.put(id, listing.id()));
        }
        return found;
    }

    private static String flatten(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
    }

    CompletableFuture<ProfileOffer> look(ProfileCode code) {
        ModCatalog catalog = this.engine.getCatalog();
        List<String> here = this.engine.getMods().stream().map(ModStatus::id).filter(id -> !catalog.isHidden(id))
                .toList();
        Map<String, String> queued = this.engine.getPendingChanges().stream()
                .filter(change -> change instanceof PendingChange.Update coming && coming.oldJar().isEmpty())
                .collect(Collectors.toMap(PendingChange::modId, PendingChange::name, (one, other) -> one));
        return run("hotwire-profile-look", () -> this.makeOffer(code, here, queued));
    }

    private ProfileOffer makeOffer(ProfileCode code, List<String> here, Map<String, String> queued)
            throws IOException {
        Map<String, String> projects;
        try {
            projects = this.findProjects(here);
        } catch (IOException e) {
            LOGGER.info("[Hotwire] Modrinth was not asked about the jars that are here: {}", e.toString());
            projects = this.findKnownProjects();
        }
        Map<String, String> known = projects;
        Map<String, String> idOf = new HashMap<>();
        here.stream().filter(known::containsKey).forEach(id -> idOf.putIfAbsent(known.get(id), id));

        List<ProfileOffer.Item> mods = new ArrayList<>();
        List<ProfileCode.Entry> missing = new ArrayList<>();
        for (ProfileCode.Entry entry : code.mods()) {
            String id = idOf.get(entry.project());
            if (id == null) {
                id = here.stream().filter(mod -> !known.containsKey(mod) && entry.isMod(mod)).findFirst().orElse(null);
            }
            if (id == null && here.contains(entry.id())) {
                id = entry.id();
            }
            if (id == null) {
                id = queued.keySet().stream().filter(entry::isMod).findFirst().orElse(null);
            }
            if (id != null) {
                String name = queued.containsKey(id) ? queued.get(id) : this.installed.nameOf(id);
                mods.add(new ProfileOffer.Item(id, name, ProfileOffer.State.HERE, entry));
            } else if (entry.isOnModrinth()) {
                missing.add(entry);
            } else {
                mods.add(new ProfileOffer.Item("", entry.id(), ProfileOffer.State.NOT_LISTED, entry));
            }
        }
        if (!missing.isEmpty()) {
            Map<String, ModrinthClient.Listing> listings = this.client.findListings(missing.stream()
                    .map(ProfileCode.Entry::project).toList()).stream().collect(Collectors.toMap(
                    ModrinthClient.Listing::id, Function.identity(), (one, other) -> one));
            for (ProfileCode.Entry entry : missing) {
                ModrinthClient.Listing listing = listings.get(entry.project());
                mods.add(listing == null
                        ? new ProfileOffer.Item("", entry.project(), ProfileOffer.State.GONE, entry)
                        : new ProfileOffer.Item("", listing.title(), listing.fits() ? ProfileOffer.State.MISSING
                                : ProfileOffer.State.NO_VERSION, entry));
            }
        }
        mods.sort(Comparator.comparing(ProfileOffer.Item::state).thenComparing(ProfileOffer.Item::name,
                String.CASE_INSENSITIVE_ORDER));
        ProfileOffer offer = new ProfileOffer(code.name(), code.game(), mods);
        LOGGER.info("[Hotwire] a shared profile was read: {} with {} mods, {}", code.name(), mods.size(),
                mods.stream().collect(Collectors.groupingBy(ProfileOffer.Item::state, Collectors.counting())));
        return offer;
    }

    @Nullable ImportStep getStep() {
        return this.step;
    }

    /** What the last import came to, once. */
    @Nullable TakenProfile takeResult() {
        TakenProfile made = this.taken;
        this.taken = null;
        return made;
    }

    void stop() {
        this.stopped = true;
    }

    void answerReopen(boolean yes) {
        CompletableFuture<Boolean> asked = this.reopen;
        if (asked != null) {
            asked.complete(yes);
        }
    }

    @SuppressWarnings("checkstyle:IllegalCatch")
    void take(ProfileOffer offer) {
        if (this.step != null) {
            return;
        }
        offer.find(ProfileOffer.State.HERE).stream().map(ProfileOffer.Item::id)
                .filter(this.engine::isRemovedAtClose).forEach(this.engine::keepMod);
        List<ProfileOffer.Item> missing = offer.find(ProfileOffer.State.MISSING);
        this.stopped = false;
        this.taken = null;
        this.step = new ImportStep(0, missing.size(), "", List.of());
        Thread.ofPlatform().name("hotwire-profile-import").daemon().start(() -> {
            Collected got = new Collected();
            offer.find(ProfileOffer.State.HERE).forEach(mod -> got.ids.add(mod.id()));
            // They belong to the profile from the moment the player gets their jars from somewhere.
            offer.find(ProfileOffer.State.NOT_LISTED).forEach(mod -> got.ids.add(mod.entry().id()));
            try {
                this.fetchAll(missing, got);
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("[Hotwire] the fetching of the shared profile {} ended early", offer.name(), e);
                got.problems.add(new TakenProfile.Problem(offer.name(), Lang.get("hotwire.failed", e.toString())));
            }
            Games.getNow().runOnGame(() -> this.end(offer, got));
        });
    }

    private void fetchAll(List<ProfileOffer.Item> missing, Collected got) {
        for (int at = 0; at < missing.size() && !this.stopped; at++) {
            ProfileOffer.Item mod = missing.get(at);
            this.step = new ImportStep(at + 1, missing.size(), mod.name(), List.of());
            this.fetch(mod, got);
        }
        if (got.waiting.isEmpty() || this.stopped) {
            return;
        }

        List<String> names = got.waiting.stream().map(Waiting::name).toList();
        boolean yes = false;
        // On somebody else's server or with guests in the world nobody is thrown out for this.
        if (Games.getNow().findWorldServer() != null && Games.getNow().countOthers() == 0) {
            CompletableFuture<Boolean> asked = new CompletableFuture<>();
            this.reopen = asked;
            this.step = new ImportStep(missing.size(), missing.size(), "", names);
            Games.getNow().runOnGame(() -> {
                if (!this.isWatched()) {
                    Notices.show(Notice.ofAsk(Lang.get("hotwire.import.notice_waits"),
                            Lang.get("hotwire.import.reopen", String.join(", ", names))).makeResting(REST_SECONDS));
                }
            });
            yes = asked.join();
            this.reopen = null;
        }
        if (yes && got.waiting.size() > 1) {
            this.addInOneGo(missing.size(), got);
        } else {
            this.addWaiting(missing.size(), yes, got);
        }
    }

    // Each on its own, all of them would save the world, back it up and open it again.
    private void addInOneGo(int all, Collected got) {
        String why = "";
        try {
            Games.getNow().reopenAround(() -> {
                this.addWaiting(all, true, got);
                return true;
            }, true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            why = e.toString();
        } catch (IllegalStateException e) {
            LOGGER.warn("[Hotwire] the world could not be closed for the shared profile", e);
            why = String.valueOf(e.getMessage());
        }
        for (Waiting left : got.waiting) {
            got.problems.add(new TakenProfile.Problem(left.name(), why));
        }
    }

    private void addWaiting(int all, boolean reopens, Collected got) {
        while (!got.waiting.isEmpty()) {
            Waiting mod = got.waiting.removeFirst();
            this.step = new ImportStep(all, all, mod.name(), List.of());
            ChangePlan plan = ApiChanges.plan(mod.request(), ApiChanges.PLAYER).join();
            this.note(mod.id(), mod.name(), !plan.needsReopen() || reopens ? plan.accept().join()
                    : plan.acceptAtNextStart().join(), got);
        }
    }

    private void fetch(ProfileOffer.Item mod, Collected got) {
        StoreApiAdd.ProjectJars fetched = StoreApiAdd.fetchJars(mod.entry().project(), "").join();
        Map<String, Path> jars = new LinkedHashMap<>();
        String own = null;
        List<String> names = new ArrayList<>();
        for (Path jar : fetched.jars()) {
            ModManifest manifest = JarLookup.findManifest(jar);
            if (manifest != null) {
                own = manifest.id();
                names.add(manifest.name());
                jars.put(own, jar);
            }
        }
        if (own == null) {
            got.problems.add(new TakenProfile.Problem(mod.name(), fetched.why()));
            return;
        }

        // The mod itself comes last, behind those it needs.
        if (!mod.entry().isMod(own)) {
            got.problems.add(new TakenProfile.Problem(mod.name(), Lang.get("hotwire.import.other_mod")));
            return;
        }
        String id = own;
        jars.keySet().removeIf(this::isHere);
        ChangeRequest request = new ChangeRequest();
        for (Path jar : jars.values()) {
            request = request.jar(jar);
        }
        if (!jars.containsKey(id)) {
            got.ids.add(id);
            return;
        }
        ChangePlan plan = ApiChanges.plan(request, ApiChanges.PLAYER).join();
        if (!plan.canApply()) {
            got.problems.add(new TakenProfile.Problem(mod.name(), findWhy(plan, names)));
        } else if (plan.needsReopen()) {
            got.waiting.add(new Waiting(id, mod.name(), request));
        } else {
            this.note(id, mod.name(), plan.accept().join(), got);
        }
    }

    // One that was removed earlier in this session is still among the installed.
    private boolean isHere(String id) {
        return (this.installed.isInstalled(id) || this.installed.isDisabled(id)) && !this.installed.isDeleted(id);
    }

    // Of the jars that would have come in it also says when.
    private static String findWhy(ChangePlan plan, List<String> names) {
        List<String> why = new ArrayList<>(plan.getBlockers());
        for (String name : names) {
            why.remove(Lang.get("hotwire.api.add_later", name));
            why.remove(Lang.get("hotwire.api.add_reopen", name));
        }
        return String.join(" ", why);
    }

    private void note(String id, String name, SwitchResult result, Collected got) {
        LOGGER.info("[Hotwire] {} of the shared profile: {} {}", id, result.kind(), result.message());
        if (!result.isDone()) {
            got.problems.add(new TakenProfile.Problem(name, result.message()));
            return;
        }
        got.ids.add(id);
        result.appliedNow().stream().filter(this.installed::isTopLevel).forEach(got.ids::add);
        got.ids.addAll(result.atNextStart());
        (result.atNextStart().contains(id) ? got.later : got.added).add(name);
    }

    private void end(ProfileOffer offer, Collected got) {
        String name = "";
        if (!this.stopped) {
            try {
                name = this.profiles.add(offer.name(), this.addNeeded(got.ids));
            } catch (IOException e) {
                LOGGER.warn("[Hotwire] the shared profile {} could not be saved", offer.name(), e);
                got.problems.add(new TakenProfile.Problem(offer.name(), Lang.get("hotwire.profiles.failed",
                        String.valueOf(e.getMessage()))));
            }
        }
        LOGGER.info("[Hotwire] the shared profile {} is saved as '{}': added {}, at the next start {}, not {}",
                offer.name(), name, got.added, got.later, got.problems);
        this.taken = new TakenProfile(name, got.added, got.later, got.problems);
        this.step = null;
        if (!name.isEmpty() && !this.isWatched()) {
            Notices.show(Notice.ofDone(Lang.get("hotwire.import.saved", name), got.problems.isEmpty()
                    ? Lang.get("hotwire.import.notice") : Lang.get("hotwire.import.notice_without",
                    got.problems.stream().map(TakenProfile.Problem::name).collect(Collectors.joining(", "))))
                    .makeResting(REST_SECONDS));
        }
        this.engine.refreshScreen();
    }

    // Whether the player has the window open that shows how far it is, and what came of it.
    private boolean isWatched() {
        ModScreen screen = this.engine.screen;
        return screen != null && Games.getNow().isHotwireShown() && screen.isImportWatched();
    }

    // A mod that another in the list needs would be turned off for not being in it, and the other one with it.
    private Set<String> addNeeded(Set<String> ids) {
        Set<String> all = new LinkedHashSet<>(ids);
        ModGraph graph = this.installed.getGraph();
        Set<String> rest = new LinkedHashSet<>(this.engine.findProfileMods());
        rest.removeAll(all);
        for (Optional<String> needed = Optional.of(""); needed.isPresent();) {
            Set<String> staying = new HashSet<>(this.installed.getTopLevel());
            staying.removeAll(rest);
            Set<String> used = new HashSet<>();
            all.forEach(id -> used.addAll(graph.getUses(id)));
            needed = rest.stream().filter(id -> !Collections.disjoint(used, graph.findCarriedOnlyBy(id, staying)))
                    .findFirst();
            needed.ifPresent(all::add);
            needed.ifPresent(rest::remove);
        }
        return all;
    }

    @SuppressWarnings("checkstyle:IllegalCatch")
    private static <T> CompletableFuture<T> run(String thread, Callable<T> work) {
        CompletableFuture<T> made = new CompletableFuture<>();
        Thread.ofPlatform().name(thread).daemon().start(() -> {
            try {
                made.complete(work.call());
            } catch (Exception | LinkageError e) {
                LOGGER.info("[Hotwire] {} came to nothing: {}", thread, e.toString());
                made.completeExceptionally(e);
            }
        });
        return EngineApi.onGame(made);
    }
}
