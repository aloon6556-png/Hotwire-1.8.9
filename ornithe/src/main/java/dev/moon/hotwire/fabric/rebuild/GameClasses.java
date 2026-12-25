package dev.moon.hotwire.fabric.rebuild;

import com.google.common.collect.Sets;
import dev.moon.hotwire.add.FailedAddJars;
import dev.moon.hotwire.add.LoaderModList;
import dev.moon.hotwire.classfile.GameNames;
import dev.moon.hotwire.fabric.add.LivePlugins;
import dev.moon.hotwire.fabric.registration.WorldSetMoment;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.jvm.PrivateField;
import dev.moon.hotwire.rebuild.KnotInternals;
import dev.moon.hotwire.rebuild.PreMixinReads;
import dev.moon.hotwire.redefine.ConstructedFields;
import dev.moon.hotwire.redefine.FieldSlots;
import dev.moon.hotwire.redefine.InitHookRuns;
import dev.moon.hotwire.registration.Fields;
import dev.moon.hotwire.registration.Owners;
import dev.moon.hotwire.switching.SwitchApplier;
import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.SoftReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.model.block.BakedModel;
import net.minecraft.client.render.texture.TextureAtlasSprite;
import net.minecraft.client.render.world.RenderChunk;
import net.minecraft.client.render.world.RenderChunkList;
import net.minecraft.client.render.world.RenderChunkStorage;
import net.minecraft.client.sound.SoundPool;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.item.Item;
import net.minecraft.server.ChunkMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.chunk.WorldChunk;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

public final class GameClasses implements SwitchApplier.Game {
    private static final Logger LOGGER = LoggerFactory.getLogger(GameClasses.class);

    private static volatile @Nullable List<String> makingOrder;

    private final Map<String, byte[]> updatedConfigs = new ConcurrentHashMap<>();
    private final KnotInternals knot;
    private final ClassLoader game;

    private final Function<String, byte @Nullable []> made;

    private final BiFunction<String, byte[], byte[]> aimed;
    private final Map<String, SoftReference<byte[]>> originals = new ConcurrentHashMap<>();

    private final AtomicLong forgets = new AtomicLong();

    public GameClasses(KnotInternals knot, ClassLoader game, Function<String, byte @Nullable []> made,
            BiFunction<String, byte[], byte[]> aimed) {
        this.knot = knot;
        this.game = game;
        this.made = made;
        this.aimed = aimed;
    }

    @Override

    public @Nullable Class<?> findLoaded(String internalName) {
        return this.knot.findLoadedClass(internalName.replace('/', '.'));
    }

    public boolean isLoadedNamed(String name) {
        return this.knot.findLoadedClass(name) != null;
    }

    public @Nullable Class<?> findLoadedNamed(String name) {
        return this.knot.findLoadedNamed(name);
    }

    @Override
    public boolean hasLivePlugin(String config) {
        return LivePluginShapes.has(config);
    }

    @Override
    public @Nullable Boolean askPlugin(String config, String target, String mixin) {
        return LivePluginShapes.ask(config, target, mixin);
    }

    @Override
    public String findModId(String id) {
        ModContainer mod = LoaderModList.findContainer(id);
        return mod == null ? id : mod.getMetadata().getId();
    }

    @Override
    public Set<String> findMixinExtensions() {
        return MixinInternals.findModExtensions();
    }

    @Override
    public @Nullable Set<String> findPluginAnswers(String config) {
        return this.updatedConfigs.containsKey(config) ? null : LivePlugins.findAnswers(config);
    }

    @Override
    public boolean isRegistryEntry(Object value) {
        return (value instanceof Block block && Block.REGISTRY.getKey(block) != null)
                || (value instanceof Item item && Item.REGISTRY.getKey(item) != null);
    }

    private static volatile Function<String, byte @Nullable []> fallback = name -> null;

    public static void setOriginalsFallback(Function<String, byte @Nullable []> reader) {
        fallback = reader;
    }

    @Override
    public void forgetOriginalBytes() {
        this.originals.clear();
        this.forgets.incrementAndGet();
    }

    @Override
    public long getOriginalsVersion() {
        return this.forgets.get() + FailedAddJars.getVersion();
    }

    @Override
    public byte @Nullable [] findOriginalBytes(String internalName) {
        SoftReference<byte[]> retained = this.originals.get(internalName);
        byte[] bytes = retained == null ? null : retained.get();
        if (bytes == null) {
            bytes = this.readFresh(internalName);
            if (bytes != null) {
                this.originals.put(internalName, new SoftReference<>(bytes));
            }
        }
        return FailedAddJars.removeHiddenInterfaces(bytes);
    }

    private byte @Nullable [] readFresh(String internalName) {
        byte[] read = this.readSource(internalName);
        return read == null || read.length == 0 ? read : this.aimed.apply(internalName, read);
    }

    private byte @Nullable [] readSource(String internalName) {
        byte[] loader = this.knot.findPreMixinBytes(internalName, this.findLoaded(internalName));
        if (loader != null && loader.length > 0) {
            return loader;
        }
        byte[] jar = fallback.apply(internalName);
        if (jar != null && (jar.length > 0 || loader == null)) {
            return jar;
        }
        return loader != null ? loader : this.made.apply(internalName);
    }

    public boolean isReadAsFiled(String internalName) {
        return this.knot.isReadAsFiled(internalName);
    }

    public byte @Nullable [] readPoolBytes(String internalName) {
        SoftReference<byte[]> retained = this.originals.get(internalName);
        byte[] known = retained == null ? null : retained.get();
        if (known != null) {
            return known;
        }
        byte[] file = this.knot.findSamePoolBytes(internalName, this.findLoaded(internalName));
        return file != null ? file : this.readOriginalBytes(internalName);
    }

    @Override
    public byte @Nullable [] readOriginalBytes(String internalName) {
        SoftReference<byte[]> retained = this.originals.get(internalName);
        byte[] bytes = retained == null ? null : retained.get();
        if (bytes == null) {
            bytes = this.readFresh(internalName);
        }
        return FailedAddJars.removeHiddenInterfaces(bytes);
    }

    @Override
    public byte @Nullable [] findClassFile(String internalName) {
        SoftReference<byte[]> retained = this.originals.get(internalName);
        byte[] known = retained == null ? null : retained.get();
        if (known != null) {
            return known;
        }
        Class<?> loaded = this.findLoaded(internalName);
        byte[] raw = loaded == null ? null : PreMixinReads.readFile(internalName, loaded);
        return raw != null ? raw : this.findOriginalBytes(internalName);
    }

    @Override
    public Map<String, byte[]> useConfigs(Map<String, byte[]> configs) {
        Map<String, byte[]> before = new HashMap<>();
        configs.keySet().forEach(name -> {
            byte[] used = this.updatedConfigs.get(name);
            if (used != null) {
                before.put(name, used);
            }
        });
        this.updatedConfigs.putAll(configs);
        return before;
    }

    @Override
    public Runnable dropLaunchMixins(Set<String> configs) {
        return MixinInternals.dropMixinsOf(configs);
    }

    @Override
    public void restoreConfigs(Set<String> names, Map<String, byte[]> before) {
        names.forEach(this.updatedConfigs::remove);
        this.updatedConfigs.putAll(before);
    }

    @Override
    public @Nullable String findPluginRefmap(String config) {
        String asked = LivePlugins.findRefmap(config);
        if (asked != null) {
            return asked;
        }
        for (IMixinConfig live : MixinInternals.findLiveConfigs()) {
            if (live.getName().equals(config)) {
                try {
                    String named = PrivateField.of(live.getClass(), "refMapperConfig").get(live, String.class);
                    return named == null || named.equals(DEFAULT_REFMAP) ? null : named;
                } catch (RuntimeException e) {
                    return null;
                }
            }
        }
        return null;
    }

    private static final String DEFAULT_REFMAP = "mixin.refmap.json";

    @Override
    public @Nullable Set<String> findLaunchMixinsOf(String config, String target) {
        for (IMixinConfig live : MixinInternals.findLiveConfigs()) {
            if (live.getName().equals(config)) {
                try {
                    Object known = PrivateField.of(live.getClass(), "mixinMapping").get(live, Map.class)
                            .get(target.replace('/', '.'));
                    Set<String> names = new TreeSet<>();
                    if (known instanceof List<?> mixins) {
                        for (Object mixin : mixins) {
                            if (mixin instanceof IMixinInfo info) {
                                names.add(info.getClassName());
                            }
                        }
                    }
                    return names;
                } catch (RuntimeException e) {
                    return null;
                }
            }
        }
        return null;
    }

    @Override
    public byte @Nullable [] findConfigBytes(String config) {
        byte[] updated = this.updatedConfigs.get(config);
        if (updated != null) {
            return updated;
        }
        try {
            return readResource(config);
        } catch (IllegalStateException closed) {
            return readResource(config);
        }
    }

    private byte @Nullable [] readResource(String name) {
        InputStream found = this.game.getResourceAsStream(name);
        try (InputStream in = found != null ? found : MixinService.getService().getResourceAsStream(name)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            LOGGER.info("[Hotwire] {} could not be read from the game's jars: {}", name, e.toString());
            return null;
        }
    }

    @Override
    public String getSide() {
        return FabricLoader.getInstance().getEnvironmentType().name();
    }

    private static final int LONG_LIVED_DEPTH = 4;
    private static final int PARTS_DEPTH = 2;
    private static final Set<String> WORLD_OBJECTS = Set.of(
            "net.minecraft.entity.Entity", "net.minecraft.unmapped.C_42232651",
            "net.minecraft.block.entity.BlockEntity", "net.minecraft.unmapped.C_40735137",
            "net.minecraft.world.World", "net.minecraft.unmapped.C_64041439",
            "net.minecraft.world.chunk.WorldChunk", "net.minecraft.unmapped.C_14917579",
            "net.minecraft.world.chunk.WorldChunkSection", "net.minecraft.unmapped.C_56057114",
            "net.minecraft.world.chunk.storage.AnvilChunkStorage", "net.minecraft.unmapped.C_87593838",
            "net.minecraft.server.ChunkMap", "net.minecraft.unmapped.C_17889813",
            "net.minecraft.server.world.chunk.ServerChunkCache", "net.minecraft.unmapped.C_27018031",
            "net.minecraft.client.world.chunk.ClientChunkCache", "net.minecraft.unmapped.C_30731159",
            "net.minecraft.server.MinecraftServer",
            "net.minecraft.server.network.handler.ServerPlayNetworkHandler", "net.minecraft.unmapped.C_99660737",
            "net.minecraft.client.network.handler.ClientPlayNetworkHandler", "net.minecraft.unmapped.C_88014908",
            "net.minecraft.client.ClientPlayerInteractionManager", "net.minecraft.unmapped.C_34267874");

    private static final Set<String> WORLD_ROOTS = Set.of(
            "net.minecraft.world.World", "net.minecraft.unmapped.C_64041439",
            "net.minecraft.server.MinecraftServer",
            "net.minecraft.client.network.handler.ClientPlayNetworkHandler", "net.minecraft.unmapped.C_88014908",
            "net.minecraft.client.ClientPlayerInteractionManager", "net.minecraft.unmapped.C_34267874",
            "net.minecraft.entity.Entity", "net.minecraft.unmapped.C_42232651");

    private static final Set<String> SAVED_WITH_WORLD = Set.of(
            "net.minecraft.entity.Entity", "net.minecraft.unmapped.C_42232651",
            "net.minecraft.block.entity.BlockEntity", "net.minecraft.unmapped.C_40735137",
            "net.minecraft.world.saveddata.SavedData", "net.minecraft.unmapped.C_03515887");

    private static final Set<String> SERVER = Set.of("net.minecraft.server.MinecraftServer");
    private static final String SERVER_CLASS = "net/minecraft/server/MinecraftServer";

    public static boolean isServer(Class<?> type) {
        return isBelow(type, SERVER);
    }

    public static @Nullable MinecraftServer findServer(Minecraft client) {
        return Spellings.findServer();
    }

    public static List<String> findMisnamed(List<Class<?>> objects, List<Class<?>> roots, List<Class<?>> saved,
            List<Class<?>> server) {
        List<String> wrong = new ArrayList<>();
        findMisnamed(objects, WORLD_OBJECTS, "world objects", wrong);
        findMisnamed(roots, WORLD_ROOTS, "world roots", wrong);
        findMisnamed(saved, SAVED_WITH_WORLD, "saved with the world", wrong);
        findMisnamed(server, SERVER, "server", wrong);
        return wrong;
    }

    private static void findMisnamed(List<Class<?>> types, Set<String> names, String what, List<String> wrong) {
        for (Class<?> type : types) {
            if (!names.contains(type.getName())) {
                wrong.add(type.getName() + " is not among the " + what);
            }
            if (type.isInterface()) {
                wrong.add(type.getName() + " is an interface");
            }
        }
    }

    private static boolean isBelow(Class<?> type, Set<String> classes) {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            if (classes.contains(at.getName())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isMadeOnce(Class<?> type) {
        if (type == Minecraft.class) {
            return true;
        }
        Minecraft client = Minecraft.getInstance();
        for (Field field : Minecraft.class.getDeclaredFields()) {
            if (Modifier.isFinal(field.getModifiers()) && !Modifier.isStatic(field.getModifiers())
                    && !field.getType().isPrimitive() && field.getType().isAssignableFrom(type)
                    && field.getType() != Object.class) {
                try {
                    field.setAccessible(true);
                    if (type.isInstance(field.get(client))) {
                        return true;
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                }
            }
        }
        return false;
    }

    @Override
    public boolean isKnownAlive(Class<?> type) {
        Minecraft client = Minecraft.getInstance();
        if (type.isInstance(Spellings.findServer()) || type.isInstance(Spellings.findWorld())
                || type.isInstance(client.particleManager) || type.isInstance(client.worldRenderer)
                || type.isInstance(client.gameRenderer) || type.isInstance(Spellings.findPlayer())) {
            return true;
        }

        ClientWorld level = Spellings.findWorld();
        if (level != null && (type.isInstance(level.getChunkSource())
                || (type.isAssignableFrom(WorldChunk.class) && level.getChunkSource().size() > 0))) {
            return true;
        }

        MinecraftServer server = findServer(client);
        return server != null && server.worlds != null && server.worlds.length > 0
                && type.isAssignableFrom(ChunkMap.class);
    }

    @Override
    public @Nullable List<Object> findAllKnown(Class<?> type) {
        for (Object one : new Object[] {Spellings.findWorld(), Spellings.findPlayer(), Spellings.findConnection()}) {
            if (one != null && one.getClass() == type) {
                return List.of(one);
            }
        }
        return null;
    }

    @Override
    public boolean isWorldObject(Class<?> type) {
        return isBelow(type, WORLD_OBJECTS);
    }

    @Override
    public boolean isSavedWithWorld(Class<?> type) {
        return isBelow(type, SAVED_WITH_WORLD);
    }

    @Override
    public boolean isMadeByReload(Class<?> type) {
        return Reloaded.TYPES.stream().anyMatch(one -> one.isAssignableFrom(type));
    }

    // Everything else that reads the resources is made once in 1.8.9 and only told to read them again.
    private static final class Reloaded {
        private static final List<Class<?>> TYPES = List.of(net.minecraft.client.resource.pack.ResourcePack.class,
                net.ornithemc.osl.resource.loader.api.resource.pack.ResourcePack.class, BakedModel.class,
                TextureAtlasSprite.class, SoundPool.class);

        // The world's renderer makes these again at the end of each reload.
        private static final List<Class<?>> WITH_THE_WORLD = List.of(RenderChunk.class, RenderChunkStorage.class,
                RenderChunkList.class);
    }

    @Override
    public boolean isNeverMadeByReload(Class<?> type) {
        return !this.isMadeByReload(type)
                && Reloaded.WITH_THE_WORLD.stream().noneMatch(one -> one.isAssignableFrom(type));
    }

    public boolean isReachedFromWorld(String mod, List<String> frames) {
        for (String frame : frames) {
            int paren = frame.indexOf('(');
            String method = paren < 0 ? frame : frame.substring(0, paren);
            int slash = method.lastIndexOf('/');
            int dot = method.lastIndexOf('.');
            if (dot <= slash) {
                continue;
            }
            Class<?> type;
            try {
                type = Class.forName(method.substring(slash + 1, dot), false, this.game);
            } catch (ClassNotFoundException | LinkageError e) {
                continue;
            }
            if (!mod.equals(Owners.findModOf(type))) {
                return this.isWorldObject(type);
            }
        }
        return false;
    }

    public static List<Object> findLongLived() {
        Minecraft client = Minecraft.getInstance();
        Predicate<Class<?>> isOwn = type -> GameNames.isGame(type.getName()) && !isWorldRoot(type);
        List<Object> found = new ArrayList<>(List.of(client));
        found.addAll(Fields.findBelow(client, LONG_LIVED_DEPTH, isOwn));
        sortAsMade(client, found);
        addRenderers(client, isOwn, found);

        ClientPlayNetworkHandler connection = Spellings.findConnection();
        if (connection != null) {
            found.add(connection);
        }
        return found;
    }

    /** 1.8.9 makes a renderer for each kind of entity as it starts, slim players' too, and has most of them in maps. */
    private static void addRenderers(Minecraft client, Predicate<Class<?>> isOwn, List<Object> found) {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.addAll(found);
        for (Object dispatcher : new @Nullable Object[] {client.getEntityRenderDispatcher(),
                BlockEntityRenderDispatcher.INSTANCE}) {
            if (dispatcher == null) {
                continue;
            }
            for (Object renderer : Fields.findInCollectionsOf(dispatcher, GameClasses::isMadeFromGame)) {
                List<Object> parts = new ArrayList<>(List.of(renderer));
                parts.addAll(Fields.findBelow(renderer, PARTS_DEPTH, isOwn));
                for (Object layer : Fields.findInCollectionsOf(renderer, GameClasses::isMadeFromGame)) {
                    parts.add(layer);
                    parts.addAll(Fields.findBelow(layer, PARTS_DEPTH, isOwn));
                }
                parts.stream().filter(seen::add).forEach(found::add);
            }
        }
    }

    private static boolean isMadeFromGame(Class<?> type) {
        for (Class<?> at = type; at != null; at = at.getSuperclass()) {
            if (GameNames.isGame(at.getName())) {
                return !isWorldRoot(type);
            }
        }
        return false;
    }

    private static void sortAsMade(Minecraft client, List<Object> found) {
        List<String> order = getMakingOrder();
        IdentityHashMap<Object, Integer> places = new IdentityHashMap<>();
        places.put(client, -1);
        for (FieldSlots.Slot slot : Fields.getDeclared(Minecraft.class)) {
            int place = slot.isStatic() ? -1 : order.indexOf(slot.getName());
            try {
                Object held = place < 0 ? null : slot.get(client);
                if (held != null) {
                    places.putIfAbsent(held, place);
                }
            } catch (IllegalAccessException e) {
                LOGGER.debug("[Hotwire] {} could not be read for its place", slot.getName(), e);
            }
        }
        found.sort(Comparator.comparingInt(object -> places.getOrDefault(object, Integer.MAX_VALUE)));
    }

    private static List<String> getMakingOrder() {
        List<String> order = makingOrder;
        if (order == null) {
            try (InputStream file = Minecraft.class.getResourceAsStream(
                    "/" + Minecraft.class.getName().replace('.', '/') + ".class")) {
                order = file == null ? List.of() : ConstructedFields.findStoreOrder(file.readAllBytes());
            } catch (IOException e) {
                LOGGER.debug("[Hotwire] the game's class could not be read for the order it makes things in", e);
                order = List.of();
            }
            makingOrder = order;
        }
        return order;
    }

    public static List<Object> findHeldByWorld() {
        Minecraft client = Minecraft.getInstance();
        Predicate<Class<?>> isOwn = type -> GameNames.isGame(type.getName()) && !isWorldRoot(type);
        List<Object> held = new ArrayList<>();
        Object player = Spellings.findPlayer();
        if (player != null) {
            held.addAll(Fields.findBelow(player, 2, isOwn));
        }
        for (Object root : new @Nullable Object[] {findServer(client), Spellings.findConnection()}) {
            if (root != null) {
                held.addAll(Fields.findBelow(root, 1, isOwn));
            }
        }
        return held;
    }

    private static boolean isWorldRoot(Class<?> type) {
        return isBelow(type, WORLD_ROOTS);
    }

    public static Set<String> getStartupMethods(String internalName) {
        if (internalName.equals("net/minecraft/client/main/Main")) {
            return Set.of("main");
        }
        if (internalName.equals(Spellings.MINECRAFT_CLASS)) {
            return Sets.union(Spellings.LOAD_FINISHED_METHODS, Spellings.GAME_LOOP_METHODS);
        }
        return internalName.equals(Spellings.OPTIONS_CLASS) ? Spellings.OPTIONS_LOAD_METHODS
                : getWorldHandedOn(internalName);
    }

    private static Set<String> getWorldHandedOn(String internalName) {
        return Spellings.findWorld() == null ? Set.of() : WorldSetMoment.getHandedOn(internalName);
    }

    public static Set<String> getLoadFinishedMethods(String internalName) {
        return internalName.equals(Spellings.MINECRAFT_CLASS) ? Spellings.LOAD_FINISHED_METHODS : Set.of();
    }

    public static Set<String> getJoinMethods(String internalName) {
        if (internalName.equals(SERVER_CLASS)) {
            return InitHookRuns.isAdding() && Spellings.findServer() != null ? Spellings.SERVER_LOOP_METHODS : Set.of();
        }
        if (Spellings.findConnection() == null) {
            return Set.of();
        }
        if (internalName.equals(Spellings.MINECRAFT_CLASS)) {
            return Spellings.findWorld() == null ? Set.of() : Set.of(WorldSetMoment.NAME);
        }
        return internalName.equals(Spellings.PACKET_LISTENER_CLASS) ? Spellings.JOIN_METHODS
                : getWorldHandedOn(internalName);
    }

    @Override
    public boolean isInWorld() {
        return Spellings.findWorld() != null || Spellings.findServer() != null;
    }
}
