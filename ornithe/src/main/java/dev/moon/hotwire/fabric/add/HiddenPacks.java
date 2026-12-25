package dev.moon.hotwire.fabric.add;

import dev.moon.hotwire.add.LoaderModList;
import dev.moon.hotwire.fabric.AssetNeeds;
import dev.moon.hotwire.fabric.mixin.osl.ModContainerResourcePackAccessor;
import dev.moon.hotwire.fabric.registration.LivePacks;
import dev.moon.hotwire.jar.ModRoots;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.resource.Identifier;
import net.ornithemc.osl.core.api.util.NamespacedIdentifier;
import net.ornithemc.osl.resource.loader.api.resource.ResourceType;
import net.ornithemc.osl.resource.loader.api.resource.pack.ResourcePack;
import net.ornithemc.osl.resource.loader.api.resource.repository.ResourcePackRepository;
import net.ornithemc.osl.resource.loader.impl.resource.manager.SimpleReloadableResourceManager;
import net.ornithemc.osl.resource.loader.impl.resource.pack.ModResourcePack;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The packs of the mods that are off. Their own assets stay listed, as 1.8.9 turns a texture it cannot read at a reload
 * into the missing one for good; their words and what they put over others' files leave.
 */
public final class HiddenPacks {
    private static final Logger LOGGER = LoggerFactory.getLogger(HiddenPacks.class);

    // Ornithe's packs of the mods read a mod's jar from its root; those with a folder are packs a mod brings besides.
    private static final String ROOT = ".";

    private final Map<ModContainer, Set<String>> assets = Collections.synchronizedMap(new WeakHashMap<>());

    private final Map<String, Set<String>> said = new ConcurrentHashMap<>();
    private volatile Function<String, Set<String>> containersOf = id -> Set.of();

    private volatile @Nullable Set<ModContainer> listed;
    private volatile Set<String> offAsListed = Set.of();

    /** The packs of the mods as Ornithe lists them, with those of the mods that are off below them all. */
    public List<ResourcePack> addHidden(List<ResourcePack> ofMods) {
        this.noteListed();
        List<ResourcePack> all = new ArrayList<>(this.makeHidden());
        all.addAll(ofMods);
        return all;
    }

    private List<HiddenModPack> makeHidden() {
        List<HiddenModPack> made = new ArrayList<>();
        LoaderModList.getHiddenContainers().forEach((id, container) -> {
            if (!this.findAssets(container).isEmpty()) {
                made.add(new HiddenModPack(container, this.findReplacing(id, container)));
            }
        });
        return made;
    }

    private void noteListed() {
        Set<ModContainer> now = Collections.newSetFromMap(new IdentityHashMap<>());
        now.addAll(FabricLoader.getInstance().getAllMods());
        now.addAll(LoaderModList.getHiddenContainers().values());
        this.listed = now;
        this.offAsListed = LoaderModList.getHidden();
    }

    private boolean isStale() {
        Set<ModContainer> before = this.listed;
        if (before == null) {
            return false;
        }
        Set<ModContainer> now = Collections.newSetFromMap(new IdentityHashMap<>());
        now.addAll(FabricLoader.getInstance().getAllMods());
        now.addAll(LoaderModList.getHiddenContainers().values());
        return !now.equals(before) || !LoaderModList.getHidden().equals(this.offAsListed);
    }

    /** Before the game reads its packs: Ornithe lists the mods' packs once and would keep that list. */
    public void bringUpToDate() {
        if (this.isStale()) {
            ResourcePackRepository.client().reload();
        }
    }

    /** Lists the packs of the mods as they are now, with nothing made again for it: that is up to the caller. */
    public void repack() {
        SimpleReloadableResourceManager resources = SimpleReloadableResourceManager.client();
        if (!((Object) resources instanceof LivePacks live)) {
            return;
        }
        List<ResourcePack> now = new ArrayList<>();
        Map<ModContainer, ResourcePack> made = new IdentityHashMap<>();
        int place = -1;
        for (ResourcePack pack : resources.getResourcePacks()) {
            ModContainer mod = findShownModOf(pack);
            if (mod == null && !(pack instanceof HiddenModPack)) {
                now.add(pack);
                continue;
            }
            place = place < 0 ? now.size() : place;
            if (mod != null) {
                made.putIfAbsent(mod, pack);
            }
        }
        List<ResourcePack> ofMods = new ArrayList<>(this.makeHidden());
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            if (!"builtin".equals(mod.getMetadata().getType())) {
                ofMods.add(made.computeIfAbsent(mod, ModResourcePack::new));
            }
        }
        now.addAll(place < 0 ? Math.min(1, now.size()) : place, ofMods);
        live.hotwire$setPacks(now);
    }

    private static @Nullable ModContainer findShownModOf(ResourcePack pack) {
        return pack.getClass() == ModResourcePack.class
                && (Object) pack instanceof ModContainerResourcePackAccessor of
                && ROOT.equals(of.hotwire$getDirectory()) ? of.hotwire$getMod() : null;
    }

    /** What the game has to make again as the mods go off or come back on. */
    public AssetNeeds findNeeds(Collection<String> mods) {
        Set<String> files = new TreeSet<>();
        for (String id : mods) {
            ModContainer container = LoaderModList.findContainer(id);
            if (container == null) {
                continue;
            }
            this.findAssets(container).stream().filter(HiddenPacks::isWords).forEach(files::add);
            files.addAll(this.findReplacing(id, container));
        }
        return AssetNeeds.of(files);
    }

    private static boolean isWords(String file) {
        return file.startsWith("lang/", file.indexOf('/') + 1);
    }

    public Set<String> findAssets(ModContainer container) {
        return this.assets.computeIfAbsent(container, HiddenPacks::readAssets);
    }

    private boolean isFamily(String namespace, String id) {
        return this.isInside(id, namespace, new HashSet<>()) || this.isInside(namespace, id, new HashSet<>());
    }

    private boolean isInside(String mod, String container, Set<String> seen) {
        for (String up : this.containersOf.apply(mod)) {
            if (up.equals(container) || (seen.add(up) && this.isInside(up, container, seen))) {
                return true;
            }
        }
        return false;
    }

    public void readContainersWith(Function<String, Set<String>> containers) {
        this.containersOf = containers;
    }

    // A mod adds files of its own under the game's name too, a shader among them, which 1.8.9 looks for nowhere else.
    // Those hide nothing and stay; one that another pack has as well stands over that pack's.
    private Set<String> findReplacing(String id, ModContainer container) {
        Set<String> replacing = new TreeSet<>();
        Map<String, List<ResourcePack>> byNamespace = new HashMap<>();
        for (String file : this.findAssets(container)) {
            int slash = file.indexOf('/');
            String namespace = file.substring(0, slash);
            if (namespace.equals(id) || isWords(file) || this.isFamily(namespace, id)) {
                continue;
            }
            NamespacedIdentifier location = (NamespacedIdentifier) (Object) new Identifier(namespace,
                    file.substring(slash + 1));
            if (byNamespace.computeIfAbsent(namespace, name -> findOthersWith(name, id)).stream()
                    .anyMatch(pack -> pack.hasResource(ResourceType.CLIENT_ASSETS, location))) {
                replacing.add(AssetNeeds.stripMeta(file));
            }
        }
        if (!replacing.equals(this.said.put(id, replacing)) && !replacing.isEmpty()) {
            LOGGER.info("[Hotwire] {} puts {} of its files over others'; they leave while the mod is off", id,
                    replacing.size());
        }
        return Set.copyOf(replacing);
    }

    private static List<ResourcePack> findOthersWith(String namespace, String id) {
        return SimpleReloadableResourceManager.client().getResourcePacks().stream()
                .filter(pack -> !(pack instanceof HiddenModPack))
                .filter(pack -> !((Object) pack instanceof ModContainerResourcePackAccessor of
                        && of.hotwire$getMod().getMetadata().getId().equals(id)))
                .filter(pack -> pack.getNamespaces(ResourceType.CLIENT_ASSETS).contains(namespace)).toList();
    }

    private static Set<String> readAssets(ModContainer container) {
        Set<String> found = new TreeSet<>();
        for (Path root : ModRoots.of(container)) {
            Path assets = root.resolve("assets");
            if (!Files.isDirectory(assets)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(assets)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    Path inside = assets.relativize(file);
                    if (inside.getNameCount() > 1) {
                        found.add(inside.toString().replace(file.getFileSystem().getSeparator(), "/"));
                    }
                }
            } catch (IOException | UncheckedIOException e) {
                LOGGER.info("[Hotwire] {}'s jar could not be read for its assets: {}",
                        container.getMetadata().getId(), e.toString());
            }
        }
        return Set.copyOf(found);
    }
}
