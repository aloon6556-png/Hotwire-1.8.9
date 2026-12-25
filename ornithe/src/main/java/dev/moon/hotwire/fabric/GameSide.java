package dev.moon.hotwire.fabric;

import dev.moon.hotwire.fabric.add.WorldReopen;
import dev.moon.hotwire.fabric.mixin.client.MinecraftAccessor;
import dev.moon.hotwire.fabric.mixin.osl.EventAccessor;
import dev.moon.hotwire.fabric.rebuild.GameClasses;
import dev.moon.hotwire.fabric.registration.GameHold;
import dev.moon.hotwire.fabric.registration.LevelEntities;
import dev.moon.hotwire.fabric.registration.NetworkHandlers;
import dev.moon.hotwire.fabric.registration.RegisteredContent;
import dev.moon.hotwire.fabric.screen.HoldFrame;
import dev.moon.hotwire.fabric.screen.WebLinks;
import dev.moon.hotwire.fabric.version.FrameLimit;
import dev.moon.hotwire.fabric.version.Keys;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.seam.Game;
import dev.moon.hotwire.seam.GameTables;
import dev.moon.hotwire.seam.Reloads;
import dev.moon.hotwire.seam.SharedChange;
import dev.moon.hotwire.update.LiveUpdates;
import io.netty.channel.Channel;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.block.state.BlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.model.ModelManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.data.SyncedData;
import net.minecraft.network.NetworkProtocol;
import net.minecraft.network.packet.Packet;
import net.minecraft.resource.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.registry.Registry;
import net.minecraft.world.World;
import net.ornithemc.osl.entrypoints.api.ModInitializer;
import net.ornithemc.osl.entrypoints.api.client.ClientModInitializer;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.Display;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

public final class GameSide implements Game {
    private static final Identifier CLICK = new Identifier("gui.button.press");
    private final GameReloads reloads = new GameReloads();

    @Override
    public int findBitsOf(Class<?> type) {
        int bits = 0;
        if (Registry.class.isAssignableFrom(type)) {
            bits |= REGISTRY;
        }

        if (ModelManager.class.isAssignableFrom(type) || EventAccessor.class.isAssignableFrom(type)
                || ClassInfo.class.isAssignableFrom(type)) {
            bits |= LEFT_TO_OTHERS;
        }
        if (Identifier.class.isAssignableFrom(type)) {
            bits |= ID;
        }
        if (Entity.class.isAssignableFrom(type)) {
            bits |= ENTITY;
        }

        if (World.class.isAssignableFrom(type) || Entity.class.isAssignableFrom(type)
                || BlockState.class.isAssignableFrom(type) || Minecraft.class.isAssignableFrom(type)
                || GameClasses.isServer(type) || Channel.class.isAssignableFrom(type)) {
            bits |= NOT_ENTERED;
        }
        if (Packet.class.isAssignableFrom(type) || NetworkProtocol.class.isAssignableFrom(type)
                || type == SyncedData.class) {
            bits |= NETWORK;
        }
        return bits;
    }

    @Override
    public @Nullable String findNamespaceOf(Object named) {
        return named instanceof Identifier id ? id.getNamespace() : null;
    }

    @Override
    public Object getRoot() {
        return Minecraft.getInstance();
    }

    @Override
    public @Nullable Object getWorld() {
        return Spellings.findWorld();
    }

    @Override
    public <T> T reopenAround(Supplier<T> work, boolean byPlayer) throws InterruptedException {
        return WorldReopen.runAround(work, byPlayer);
    }

    @Override
    public <T> T closeAround(Supplier<T> work, boolean byPlayer, Predicate<T> staysClosed)
            throws InterruptedException {
        return WorldReopen.runAround(work, byPlayer, staysClosed);
    }

    @Override
    public Object getModelManager() {
        return ((MinecraftAccessor) Minecraft.getInstance()).hotwire$getModelManager();
    }

    @Override
    public List<Object> getEntities() {
        return LevelEntities.findAll();
    }

    @Override
    public List<Object> getPipelineObjects() {
        return NetworkHandlers.findPipelineObjects();
    }

    @Override
    public Set<Object> getRegistered() {
        return RegisteredContent.find();
    }

    @Override
    public long findRegistrySizes() {
        return RegisteredContent.findSizes();
    }

    @Override
    public boolean isStoppedSound(@Nullable Object sound) {
        return GameParts.getSounds().isStopped(sound);
    }

    @Override
    public GameTables getTables() {
        return TABLES;
    }

    private static final GameTables TABLES = new GameTables() {
        @Override
        public boolean isPacketList(String className) {
            return Type.getInternalName(NetworkProtocol.class).equals(className);
        }

        @Override
        public void redrawChunks(boolean anew) {
            if (anew) {
                Minecraft game = Minecraft.getInstance();
                Spellings.execute(() -> {
                    if (Spellings.findWorld() != null) {
                        Spellings.markAllChanged(game);
                    }
                });
                return;
            }
            ChunkRedraw.run();
        }
    };

    @Override
    public Iterable<?> getCreativeTabs() {
        return List.of();
    }

    // 1.8.9's tabs ask for their items each time they are shown.
    @Override
    public void forgetCreativeTabItems() {
    }

    @Override
    public boolean isOnGameThread() {
        return Minecraft.getInstance().isOnSameThread();
    }

    @Override
    public void collectOtherStarts(String id, Set<String> added, List<Runnable> into) {
        LiveUpdates.collectAdded(id, ModInitializer.ENTRYPOINT_KEY, ModInitializer.class, ModInitializer::init, added,
                into);
        LiveUpdates.collectAdded(id, ClientModInitializer.ENTRYPOINT_KEY, ClientModInitializer.class,
                ClientModInitializer::initClient, added, into);
    }

    @Override
    public void runOnGame(Runnable work) {
        Spellings.execute(work);
    }

    static void playClick() {
        Spellings.playInterfaceSound(CLICK, 1);
    }

    @Override
    public String readClipboard() {
        String text = Screen.getClipboard();
        return text == null ? "" : text;
    }

    @Override
    public void copyToClipboard(String text) {
        Spellings.execute(() -> Screen.setClipboard(text));
    }

    @Override
    public int getFrameRate() {
        return Minecraft.getCurrentFps();
    }

    @Override
    public void liftFrameLimit(boolean lifted) {
        FrameLimit.lift(lifted);
    }

    @Override
    public String findView() {
        Entity player = Spellings.findPlayer();
        return player == null ? "" : Math.round(player.x * 8) + " " + Math.round(player.y * 8) + " "
                + Math.round(player.z * 8) + " " + Math.round(player.yaw) + " " + Math.round(player.pitch) + " "
                + Minecraft.getInstance().options.perspective;
    }

    @Override
    public double findServerTickMillis() {
        MinecraftServer server = GameClasses.findServer(Minecraft.getInstance());
        return server == null ? 0 : MathHelper.average(server.averageTickTimes) / 1_000_000.0;
    }

    @Override
    public void openFolder(Path folder) {
        WebLinks.openFolder(folder);
    }

    @Override
    public String describeFlipKey() {
        return OpenKey.describeFlipKey();
    }

    @Override
    public String nameKey(int key) {
        return OpenKey.nameKey(Keys.toOld(key));
    }

    @Override
    public List<String> findUsesOf(int key) {
        return OpenKey.findUsesOf(Keys.toOld(key));
    }

    @Override
    public void setFlipKey(int code) {
        OpenKey.setFlipKey(code);
    }

    @Override
    public void setOriginalsFallback(Function<String, byte @Nullable []> reader) {
        GameClasses.setOriginalsFallback(reader);
    }

    @Override
    public boolean isShippedUnderOtherNames() {
        return Spellings.isShippedUnderOtherNames();
    }

    @Override
    public void runOnGameAndWait(Runnable work) {
        GameHold.onGameAndWait(work);
    }

    @Override
    public Runnable hold() {
        return GameHold.begin(Minecraft.getInstance())::release;
    }

    @Override
    public @Nullable Runnable holdOrRefuse() {
        GameHold hold = GameHold.beginOrRefuse(Minecraft.getInstance());
        return hold == null ? null : hold::release;
    }

    @Override
    public void runUnheld(Runnable work) {
        GameHold.runUnheld(work);
    }

    @Override
    public boolean isHoldOverBudget() {
        return GameHold.isOverBudget();
    }

    @Override
    public <T> T runUnbudgeted(Supplier<T> work) {
        return GameHold.runUnbudgeted(work);
    }

    @Override
    public Runnable runAtNextHold(Runnable work) {
        GameParts.getHoldWork().runAtNextHold(work);
        return GameParts.getHoldWork()::dropNextHold;
    }

    @Override
    public Reloads getReloads() {
        return this.reloads;
    }

    @Override
    public void drawHoldFrame() {
        HoldFrame.drawIfDue();
    }

    @Override
    public boolean isGamePaused() {
        return GameHold.isGamePaused();
    }

    @Override
    public long countFrames() {
        return GameParts.getHoldWork().countFrames();
    }

    @Override
    public boolean runBeforeFrameAndWait(Runnable work, String what) {
        return GameHold.onGameBeforeFrameAndWait(work, what);
    }

    @Override
    public void runSoon(Runnable work) {
        ModViews.runSoon(work);
    }

    @Override
    public Optional<String> findReopenRefusal() {
        return WorldReopen.findRefusal();
    }

    @Override
    public boolean isWorldShared() {
        return OtherPlayers.isShared();
    }

    @Override
    public int countOthers() {
        return OtherPlayers.count();
    }

    @Override
    public boolean isUsedByOthers(String mod) {
        return OtherPlayers.count() > 0 && OtherPlayers.isReachedBy(mod);
    }

    @Override
    public void tellOthers(String line) {
        OtherPlayers.tell(line);
    }

    // Hotwire does not run on 1.8.9's servers, so there is nobody to offer them to.
    @Override
    public void offerOthers(List<SharedChange> changes) {
    }

    @Override
    public boolean isPlaying() {
        return Spellings.findWorld() != null && ModViews.openScreen() == null && Display.isActive();
    }

    @Override
    public void showScreen(@Nullable Object screen) {
        ModViews.show((Screen) screen);
    }

    @Override
    public boolean isHotwireShown() {
        return ModViews.isHotwireShown();
    }

    @Override
    public boolean isServerSaving() {
        // One that is open saves on its own thread between two ticks, where a switch holds it.
        return Spellings.findServer() == null && HotwireClient.isServerEnding();
    }

    @Override
    public @Nullable Object findWorldServer() {
        return Spellings.findServer();
    }

    @Override
    public void openLink(String link) {
        WebLinks.open(link);
    }

    @Override
    public List<Object> findLongLived() {
        return GameClasses.findLongLived();
    }

    @Override
    public Set<String> getStartupMethods(String className) {
        return GameClasses.getStartupMethods(className);
    }

    @Override
    public Set<String> getJoinMethods(String className) {
        return GameClasses.getJoinMethods(className);
    }

    @Override
    public Set<String> getLoadFinishedMethods(String className) {
        return GameClasses.getLoadFinishedMethods(className);
    }

    @Override
    @SuppressWarnings("ReferenceEquality")
    public boolean isOfClosedWorld(Object made) {
        if (GameClasses.isServer(made.getClass())) {
            return ((MinecraftServer) made).hasStopped();
        }
        return switch (made) {
            case ServerWorld level -> level.getServer().hasStopped();
            case ClientWorld level -> level != Spellings.findWorld();
            case Entity entity -> entity.world != null && this.isOfClosedWorld(entity.world);
            default -> false;
        };
    }

    @Override
    public boolean isReloadMaking() {
        return ResourceReload.isMakingHere();
    }

    @Override
    public List<String> findHealthProblems() {
        return GameHealth.findProblems();
    }
}
