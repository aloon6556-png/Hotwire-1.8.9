package dev.moon.hotwire.fabric;

import dev.moon.hotwire.add.WorldBackups;
import dev.moon.hotwire.concurrent.Tasks;
import dev.moon.hotwire.config.HotwireSettings;
import dev.moon.hotwire.config.ProfileLooks;
import dev.moon.hotwire.config.ProfileStore;
import dev.moon.hotwire.dev.DevSession;
import dev.moon.hotwire.engine.DevControls;
import dev.moon.hotwire.engine.EngineGame;
import dev.moon.hotwire.engine.SettingsScreens;
import dev.moon.hotwire.fabric.add.WorldReopen;
import dev.moon.hotwire.fabric.registration.ModLifecycle;
import dev.moon.hotwire.fabric.registration.WorldContent;
import dev.moon.hotwire.fabric.screen.HotwireScreen;
import dev.moon.hotwire.fabric.screen.ModFileChooser;
import dev.moon.hotwire.fabric.screen.ModIcons;
import dev.moon.hotwire.fabric.screen.PromptGameScreen;
import dev.moon.hotwire.fabric.store.PackFolders;
import dev.moon.hotwire.fabric.store.ProfileLookSide;
import dev.moon.hotwire.fabric.version.Saves;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.modrinth.Downloads;
import dev.moon.hotwire.modrinth.ModrinthClient;
import dev.moon.hotwire.modrinth.StoreModel;
import dev.moon.hotwire.registration.GameRegistrations;
import dev.moon.hotwire.ui.LoadingScreen;
import dev.moon.hotwire.ui.ModScreen;
import dev.moon.hotwire.ui.PromptScreen;
import dev.moon.hotwire.ui.ScreenOpenTimer;
import dev.moon.hotwire.update.UrgentUpdate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.options.ServerListEntry;
import net.minecraft.resource.Identifier;
import net.minecraft.server.integrated.IntegratedServer;
import org.jspecify.annotations.Nullable;

final class EngineGameSide implements EngineGame {
    private final Early early;

    EngineGameSide(Early early) {
        this.early = early;
    }

    @Override
    public @Nullable Object findOpenScreen() {
        return ModViews.openScreen();
    }

    @Override
    public Object wrapScreen(Supplier<ModScreen> build, ScreenOpenTimer timer) {
        return new HotwireScreen(build, timer);
    }

    @Override
    public Object wrapScreen(ModScreen screen, ScreenOpenTimer timer) {
        return new HotwireScreen(screen, timer);
    }

    @Override
    public void showBack(@Nullable Object back, Collection<String> off) {
        ModViews.showBack((Screen) back, off);
    }

    @Override
    public void showChat(String line, boolean bad, String hint) {
        ModViews.showChat(line, bad, hint);
    }

    @Override
    public void playSound(LoadingScreen.Cue cue, float pitch) {
        String sound = switch (cue) {
            case ONE_OFF -> "mob.guardian.curse";
            case ONE_ON, MOD -> "random.orb";
            case BATCH_END -> "random.levelup";
            case ADDED -> "random.pop";
        };
        Spellings.playInterfaceSound(new Identifier(sound), pitch, cue == LoadingScreen.Cue.MOD ? 0.35f : 0.6f);
    }

    @Override
    public void stopGame() {
        Minecraft.getInstance().stop();
    }

    @Override
    public @Nullable String findJoinedAddress() {
        Minecraft game = Minecraft.getInstance();
        // Asked first: 1.8.9 keeps the server of a join that failed until the next world is left.
        if (game.isIntegratedServerRunning()) {
            return ProfileStore.SINGLEPLAYER;
        }
        ServerListEntry server = game.getCurrentServerEntry();
        return server == null ? null : server.ip;
    }

    @Override
    public void tellWorldClosedTo(Consumer<Boolean> listener) {
        WorldReopen.tellClosedTo(listener);
    }

    @Override
    public WorldBackups.@Nullable Copies findWorldBackups() {
        IntegratedServer server = Spellings.findServer();
        if (server == null) {
            return null;
        }
        return WorldBackups.findCopies(Saves.findBackups(), server.getWorldSaveName());
    }

    @Override
    public void setBackupWanted(boolean backup) {
        WorldReopen.setBackupWanted(backup);
    }

    @Override
    public boolean isWorldLeftOnly() {
        return WorldReopen.isLeftOnly();
    }

    @Override
    public void markClosing() {
        CrashReports.markClosing();
    }

    @Override
    public void runGameStopping(Set<String> off) {
        ModLifecycle.onGameStopping(off, GameRegistrations.getJournal(), Minecraft.getInstance());
    }

    @Override
    public SettingsScreens makeSettingsScreens(Predicate<String> isOn, Function<String, String> nameOf,
            Consumer<String> sayBad, Consumer<Map<String, byte[]>> addClasses) {
        return new ConfigScreens(isOn, nameOf, sayBad);
    }

    @Override
    public DevControls makeDevControls(HotwireSettings settings, Tasks tasks, DevSession.Engine engine,
            UnaryOperator<@Nullable Object> settingsScreen) {
        return new DevMode(settings, tasks, engine, settingsScreen);
    }

    @Override
    public void chooseJar(Consumer<Path> picked, Runnable unavailable) {
        ModFileChooser.choose(picked, unavailable);
    }

    @Override
    public void chooseFolder(Consumer<Path> picked, Runnable unavailable) {
        ModFileChooser.chooseFolder(picked, unavailable);
    }

    @Override
    public Set<String> findWorldContentKinds(List<String> mods) {
        Set<String> kinds = new TreeSet<>();
        WorldContent.find(mods).values().forEach(kinds::addAll);
        return kinds;
    }

    @Override
    public StoreModel.Packs makePacks(ModrinthClient client, Downloads downloads, BiConsumer<String, Boolean> say) {
        return new PackFolders(client, downloads, say);
    }

    @Override
    public void tellUrgent(Optional<UrgentUpdate> found) {
        UrgentNotice.onChecked(found);
    }

    @Override
    public boolean showUpdateReadyInChat(String version) {
        if (Spellings.findPlayer() == null) {
            return false;
        }
        UpdateChat.showReady(version);
        return true;
    }

    @Override
    public boolean showUpdateInChat(String newer, boolean urgent) {
        if (Spellings.findPlayer() == null) {
            return false;
        }
        if (urgent) {
            UpdateChat.showUrgent(newer);
        } else {
            UpdateChat.show(newer);
        }
        return true;
    }

    @Override
    public Object wrapPrompt(PromptScreen prompt) {
        return new PromptGameScreen(prompt);
    }

    @Override
    public void stopEarlyLoads() {
        EarlyDefinitions.stop(this.early);
    }

    @Override
    public ProfileLooks.Side makeLookSide() {
        return new ProfileLookSide();
    }

    @Override
    public Optional<byte[]> readIconFile(Path jar, String id, Optional<String> declared) throws IOException {
        Optional<Path> own = FabricLoader.getInstance().getModContainer(id)
                .flatMap(mod -> mod.getMetadata().getIconPath(64).flatMap(mod::findPath));
        if (own.isPresent() && Files.isRegularFile(own.get())) {
            return Optional.of(Files.readAllBytes(own.get()));
        }
        return ModIcons.readFile(jar, id, declared);
    }

    @Override
    public @Nullable UrgentUpdate findUrgent() {
        return UrgentNotice.find();
    }
}
