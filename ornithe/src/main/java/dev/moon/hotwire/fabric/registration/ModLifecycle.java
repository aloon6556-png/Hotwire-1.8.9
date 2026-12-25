package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.add.HostLists;
import dev.moon.hotwire.add.StartFaults;
import dev.moon.hotwire.engine.LifecycleListeners;
import dev.moon.hotwire.fabric.ModViews;
import dev.moon.hotwire.fabric.SoundRestart;
import dev.moon.hotwire.fabric.rebuild.GameClasses;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.plan.SwitchPlan;
import dev.moon.hotwire.registration.ArchitecturyEventRegistration;
import dev.moon.hotwire.registration.OneConfigEventRecorder;
import dev.moon.hotwire.registration.Owners;
import dev.moon.hotwire.registration.Registration;
import dev.moon.hotwire.registration.RegistrationJournal;
import dev.moon.hotwire.report.ThreadFrames;
import dev.moon.hotwire.switching.ModSwitcher;
import dev.moon.hotwire.telemetry.Telemetry;
import java.lang.ref.WeakReference;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.client.options.ServerListEntry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import net.ornithemc.osl.keybinds.api.KeyBindingEvents;
import net.ornithemc.osl.keybinds.api.KeybindEvents;
import net.ornithemc.osl.lifecycle.api.LifecycleEvents;
import net.ornithemc.osl.lifecycle.api.client.MinecraftClientEvents;
import net.ornithemc.osl.lifecycle.api.server.MinecraftServerEvents;
import net.ornithemc.osl.networking.api.client.ClientConnectionEvents;
import net.ornithemc.osl.networking.api.server.ServerConnectionEvents;
import net.ornithemc.osl.resource.loader.api.client.ClientResourceLoaderEvents;
import net.ornithemc.osl.resource.loader.api.resource.repository.ResourcePackRepository;
import net.ornithemc.osl.resource.loader.impl.resource.manager.SimpleReloadableResourceManager;
import net.ornithemc.osl.text.api.TextComponent;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ModLifecycle {
    private static final Logger LOGGER = LoggerFactory.getLogger(ModLifecycle.class);
    private static final Duration WAIT = Duration.ofSeconds(10);

    private final Map<String, CompletableFuture<?>> stuck = new ConcurrentHashMap<>();

    private final Queue<CompletableFuture<?>> stops = new ConcurrentLinkedQueue<>();

    private record LastStop(@Nullable WeakReference<MinecraftServer> server, boolean ofServer, boolean ofPlayers,
            boolean ofClient, @Nullable Set<String> serverParts) {
        @SuppressWarnings("ReferenceEquality")
        boolean isOf(@Nullable MinecraftServer now) {
            return now != null && this.server != null && this.server.get() == now;
        }
    }

    private static final LastStop EVERYTHING = new LastStop(null, true, true, true, null);

    private final Map<String, List<String>> clientStops = new ConcurrentHashMap<>();
    private final Map<String, LastStop> lastStops = new ConcurrentHashMap<>();

    public List<String> stop(String id, RegistrationJournal journal, Minecraft client) {
        this.stopClient(id, journal, client);
        return this.stopServer(id, journal, client);
    }

    void stopClient(String id, RegistrationJournal journal, Minecraft client) {
        List<String> ofClient = new ArrayList<>();
        this.clientStops.put(id, ofClient);
        if (!LifecycleListeners.isUnstarted(id)
                && listensTo(id, journal, ClientConnectionEvents.DISCONNECT)) {
            this.onThread(work -> GameHold.onGameBeforeNextFrame(work, client), () -> {
                ClientPlayNetworkHandler connection = Spellings.findConnection();
                if (connection != null) {
                    callEach(id, journal, ClientConnectionEvents.DISCONNECT, ofClient, listener ->
                            tell(listener, new ClientContext(client)));
                }
            }, "client", true);
        }
    }

    List<String> stopServer(String id, RegistrationJournal journal, Minecraft client) {
        List<String> told = this.clientStops.remove(id);
        List<String> ofClient = told == null ? new ArrayList<>() : told;
        if (LifecycleListeners.isUnstarted(id)) {
            this.lastStops.remove(id);
            LOGGER.info("[Hotwire] {} never started through; its stop listeners are not run", id);
            return List.of();
        }
        List<String> ofPlayers = new ArrayList<>();
        List<String> ofServer = new ArrayList<>();
        MinecraftServer server = GameClasses.findServer(client);
        Set<String> serverParts = ConcurrentHashMap.newKeySet();
        Predicate<Object> noted = listener -> {
            serverParts.add(findPartOf(id, listener));
            return true;
        };
        if (server != null && !server.hasStopped() && listensTo(id, journal, ServerConnectionEvents.DISCONNECT,
                MinecraftServerEvents.STOP,
                ArchitecturyEventRegistration.findLifecycleEvent("SERVER_STOPPING"),
                ArchitecturyEventRegistration.findLifecycleEvent("SERVER_STOPPED"))) {
            this.onThread(work -> GameHold.onServer(server, work), () -> {
                for (ServerPlayerEntity player : findPlayers(server)) {
                    callEach(id, journal, ServerConnectionEvents.DISCONNECT, ofPlayers, listener ->
                            tell(listener, new ServerContext(server, player)));
                }

                List<String> threw = new ArrayList<>();
                callEach(id, journal, MinecraftServerEvents.STOP, ofServer, threw, listener ->
                        tell(listener, server), noted);
                callArchitectury(id, journal, "SERVER_STOPPING", ofServer, threw, server);
                if (!threw.isEmpty()) {
                    LOGGER.info("[Hotwire] {} is not told the server stopped, as its stop threw: {}", id, threw);
                    return;
                }
                callArchitectury(id, journal, "SERVER_STOPPED", ofServer, new ArrayList<>(), server);
            }, "server", true);
        }
        this.lastStops.put(id, new LastStop(server == null ? null : new WeakReference<>(server), !ofServer.isEmpty(),
                !ofPlayers.isEmpty(), !ofClient.isEmpty(), Set.copyOf(serverParts)));
        List<String> ran = new ArrayList<>(ofPlayers);
        ran.addAll(ofServer);
        ran.addAll(ofClient);
        return ran;
    }

    public List<String> start(String id, RegistrationJournal journal, Minecraft client) {
        return this.start(id, journal, client, new ArrayList<>());
    }

    private List<String> start(String id, RegistrationJournal journal, Minecraft client, List<String> threw) {
        List<String> ran = new ArrayList<>();
        MinecraftServer server = GameClasses.findServer(client);
        LastStop before = this.lastStops.remove(id);
        LastStop last = before != null && before.isOf(server) ? before : EVERYTHING;

        if (server != null ? server.isRunning() : Spellings.findWorld() != null) {
            HostLists.openServerConfigs(server);
        }

        if (server != null && server.isRunning() && listensTo(id, journal, MinecraftServerEvents.START,
                MinecraftServerEvents.READY, MinecraftServerEvents.LOAD_WORLD, MinecraftServerEvents.PREPARE_WORLD,
                MinecraftServerEvents.READY_WORLD, ServerConnectionEvents.LOGIN, ServerConnectionEvents.PLAY_READY,
                ArchitecturyEventRegistration.findLifecycleEvent("SERVER_STARTING"),
                ArchitecturyEventRegistration.findLifecycleEvent("SERVER_STARTED"))) {
            Set<String> parts = last.serverParts();
            Predicate<Object> stopped = parts == null ? listener -> true
                    : listener -> parts.contains(findPartOf(id, listener));
            this.onThread(work -> GameHold.onServer(server, work), () -> {
                if (last.ofServer()) {
                    // In the order a server's start runs them.
                    callEach(id, journal, MinecraftServerEvents.START, ran, threw, listener ->
                            tell(listener, server), stopped);
                    callArchitectury(id, journal, "SERVER_STARTING", ran, threw, server);
                    for (Object event : List.of(MinecraftServerEvents.LOAD_WORLD, MinecraftServerEvents.PREPARE_WORLD,
                            MinecraftServerEvents.READY_WORLD, MinecraftServerEvents.READY)) {
                        callEach(id, journal, event, ran, threw, listener -> tell(listener, server), stopped);
                    }
                    callArchitectury(id, journal, "SERVER_STARTED", ran, threw, server);
                }
                for (ServerPlayerEntity player : last.ofPlayers() ? findPlayers(server)
                        : List.<ServerPlayerEntity>of()) {
                    for (Object event : List.of(ServerConnectionEvents.LOGIN, ServerConnectionEvents.PLAY_READY)) {
                        callEach(id, journal, event, ran, threw, listener ->
                                tell(listener, new ServerContext(server, player)), listener -> true);
                    }
                }
            }, "server", false);
        }

        if (!last.ofClient() || !listensTo(id, journal, ClientConnectionEvents.LOGIN,
                ClientConnectionEvents.PLAY_READY)) {
            return ran;
        }
        this.onThread(work -> GameHold.onGameBeforeNextFrame(work, client), () -> {
            ClientPlayNetworkHandler connection = Spellings.findConnection();
            if (connection == null) {
                return;
            }
            for (Object event : List.of(ClientConnectionEvents.LOGIN, ClientConnectionEvents.PLAY_READY)) {
                callEach(id, journal, event, ran, threw, listener -> tell(listener, new ClientContext(client)),
                        listener -> true);
            }
        }, "client", false);
        return ran;
    }

    public List<String> startAdded(String id, RegistrationJournal journal, Minecraft client) {
        List<String> threw = new ArrayList<>();
        List<String> ran = this.start(id, journal, client, threw);
        if (!threw.isEmpty()) {
            throw new IllegalStateException("its start listeners threw: " + String.join(", ", threw));
        }
        return ran;
    }

    // Ornithe's lifecycle and connection events all take a consumer of the one thing they are about.
    @SuppressWarnings("unchecked")
    private static void tell(Object listener, Object about) {
        ((Consumer<Object>) listener).accept(about);
    }

    private static List<ServerPlayerEntity> findPlayers(MinecraftServer server) {
        return server.getPlayerManager() == null ? List.of() : List.copyOf(server.getPlayerManager().getAll());
    }

    private record ClientContext(Minecraft minecraft) implements ClientConnectionEvents.LoginContext,
            ClientConnectionEvents.PlayReadyContext, ClientConnectionEvents.DisconnectContext {
        @Override
        public @Nullable String worldName() {
            MinecraftServer server = Spellings.findServer();
            return server == null ? null : server.getWorldName();
        }

        @Override
        public @Nullable String serverAddress() {
            return this.isServerLocal() ? null : this.findAddress().getAddress();
        }

        @Override
        public int serverPort() {
            return this.isServerLocal() ? -1 : this.findAddress().getPort();
        }

        private ServerAddress findAddress() {
            ServerListEntry entry = this.minecraft.getCurrentServerEntry();
            return ServerAddress.parse(entry == null ? "" : entry.ip);
        }

        @Override
        public boolean isMultiplayer() {
            return !this.minecraft.isIntegratedServerRunning();
        }

        @Override
        public @Nullable TextComponent disconnectReason() {
            return null;
        }
    }

    private record ServerContext(MinecraftServer server, ServerPlayerEntity player)
            implements ServerConnectionEvents.LoginContext, ServerConnectionEvents.PlayReadyContext,
            ServerConnectionEvents.DisconnectContext {
        @Override
        public @Nullable TextComponent disconnectReason() {
            return null;
        }
    }

    private static boolean listensTo(String id, RegistrationJournal journal, @Nullable Object... events) {
        return journal.getLive(id).stream().anyMatch(entry -> Arrays.stream(events).filter(Objects::nonNull).anyMatch(
                event -> entry.registration() instanceof EventRegistration fabric
                        ? fabric.listensTo(event)
                        : entry.registration() instanceof ArchitecturyEventRegistration architectury
                                && architectury.listensTo(event)));
    }

    private static void callEach(String id, RegistrationJournal journal, Object event, List<String> ran,
            Consumer<Object> call) {
        callEach(id, journal, event, ran, call, listener -> true);
    }

    private static void callEach(String id, RegistrationJournal journal, Object event, List<String> ran,
            Consumer<Object> call, Predicate<Object> runs) {
        callEach(id, journal, event, ran, new ArrayList<>(), call, runs);
    }

    private static void callEach(String id, RegistrationJournal journal, Object event, List<String> ran,
            List<String> threw, Consumer<Object> call, Predicate<Object> runs) {
        for (RegistrationJournal.Entry entry : journal.getLive(id)) {
            if (!(entry.registration() instanceof EventRegistration registration) || !registration.listensTo(event)) {
                continue;
            }
            Object listener = registration.findListener();
            if (listener == null || !runs.test(listener)) {
                continue;
            }
            try {
                call.accept(listener);
                ran.add(registration.describe());
            } catch (RuntimeException | LinkageError e) {
                Runnable tell = () -> LOGGER.warn("[Hotwire] {}'s listener {} threw while the mod was stopped or"
                        + " started", id, registration.describe(), e);
                if (StartFaults.isFailingAtLaunchToo(e, ModLifecycle.class.getClassLoader())) {
                    Telemetry.runUnsent(tell);
                } else {
                    tell.run();
                }
                threw.add(registration.describe());
            }
        }
    }

    private static String findPartOf(String id, Object listener) {
        Class<?> type = listener.getClass();
        int lambda = type.isHidden() ? type.getName().indexOf("$$Lambda") : -1;
        if (lambda >= 0) {
            try {
                type = Class.forName(type.getName().substring(0, lambda), false, type.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                return id;
            }
        }
        String nested = Owners.findNestedModOf(type);
        return nested != null ? nested : id;
    }

    private static void callArchitectury(String id, RegistrationJournal journal, String name, List<String> ran,
            List<String> threw, Object... arguments) {
        Object event = ArchitecturyEventRegistration.findLifecycleEvent(name);
        if (event == null) {
            return;
        }
        for (RegistrationJournal.Entry entry : journal.getLive(id)) {
            if (entry.registration() instanceof ArchitecturyEventRegistration registration
                    && registration.listensTo(event)) {
                try {
                    registration.call(arguments);
                    ran.add("Architectury's " + name);
                } catch (RuntimeException | LinkageError e) {
                    LOGGER.warn("[Hotwire] {}'s listener on Architectury's {} threw as the mod stopped or started", id,
                            name, e);
                    threw.add("Architectury's " + name);
                }
            }
        }
    }

    public static void onGameStopping(Set<String> off, RegistrationJournal journal, Minecraft client) {
        for (String id : off) {
            List<String> ran = onGameStopping(id, journal, client);
            if (!ran.isEmpty()) {
                LOGGER.info("[Hotwire] {}, off, stopped with the game: {}", id, ran);
            }
        }
    }

    private static List<String> onGameStopping(String id, RegistrationJournal journal, Minecraft client) {
        List<String> ran = new ArrayList<>();
        for (RegistrationJournal.Entry entry : journal.getEntries(id)) {
            if (entry.registration() instanceof EventRegistration registration
                    && registration.listensTo(MinecraftClientEvents.STOP)
                    && !journal.isLive(entry.sequence())
                    && registration.findListener() instanceof Consumer<?> listener) {
                try {
                    tell(listener, client);
                    ran.add(registration.describe());
                } catch (RuntimeException | LinkageError e) {
                    LOGGER.warn("[Hotwire] {}'s listener {} threw as the game closed", new Telemetry.Plain(id),
                            registration.describe(), e);
                }
            }
        }
        return ran;
    }

    public List<String> runSetup(String id, RegistrationJournal journal, Minecraft client) {
        List<String> ran = new ArrayList<>();
        this.onThread(work -> GameHold.onGameBeforeNextFrame(work, client), () -> {
            // What a launch runs between the entrypoints and the first frame, in its order.
            callEach(id, journal, LifecycleEvents.BOOTSTRAP_START, ran, listener -> ((Runnable) listener).run());
            callEach(id, journal, LifecycleEvents.BOOTSTRAP_END, ran, listener -> ((Runnable) listener).run());
            callEach(id, journal, MinecraftClientEvents.START, ran, listener -> tell(listener, client));
            callEach(id, journal, KeyBindingEvents.REGISTER_KEYBINDS, ran, listener ->
                    tell(listener, KeyBindingRecorder.LATE));
            callEach(id, journal, KeybindEvents.REGISTER_KEYBINDS, ran, listener -> ((Runnable) listener).run());
            callEach(id, journal, MinecraftClientEvents.READY, ran, listener -> tell(listener, client));
            callArchitectury(id, journal, "SETUP", ran, new ArrayList<>());
            callOneConfigInitialization(id, journal, ran);
        }, "client", false);
        return ran;
    }

    /** Asks a mod for its packs, as the game's start does, and says whether it was listening. */
    public boolean addPacks(String id, RegistrationJournal journal) {
        List<String> ran = new ArrayList<>();
        callEach(id, journal, ClientResourceLoaderEvents.INIT_RESOURCE_PACK_REPOSITORY, ran, listener ->
                tell(listener, ResourcePackRepository.client()));
        return !ran.isEmpty();
    }

    /** Asks a mod for its listeners to the resources' reloads, as the game's start does. */
    public void addReloaders(String id, RegistrationJournal journal) {
        callEach(id, journal, ClientResourceLoaderEvents.INIT_RESOURCE_MANAGER, new ArrayList<>(), listener ->
                tell(listener, SimpleReloadableResourceManager.client()));
    }

    public boolean awaitsReload(String id, RegistrationJournal journal) {
        return listensTo(id, journal, ClientResourceLoaderEvents.START_RESOURCE_RELOAD,
                ClientResourceLoaderEvents.END_RESOURCE_RELOAD);
    }

    private static void callOneConfigInitialization(String id, RegistrationJournal journal, List<String> ran) {
        List<Registration> live = journal.getLive(id).stream().map(RegistrationJournal.Entry::registration).toList();
        for (Registration handler : OneConfigEventRecorder.findOnInitialization(live, (one, e) -> LOGGER.warn(
                "[Hotwire] {}'s handler {} on OneConfig's bus threw as it was asked its event", id, one.describe(),
                e))) {
            try {
                OneConfigEventRecorder.runInitialization(handler);
                ran.add("OneConfig's InitializationEvent");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LOGGER.warn("[Hotwire] {}'s handler on OneConfig's InitializationEvent threw as the mod started", id,
                        e);
            }
        }
    }

    private void onThread(Function<Runnable, CompletableFuture<?>> submit, Runnable work, String thread,
            boolean stop) {
        boolean paused = thread.equals("server") && GameHold.isServerPaused();

        CompletableFuture<?> handed = paused ? GameHold.runModsOwnOnPausedServer(work) : null;
        CompletableFuture<?> running = handed != null ? handed : submit.apply(work);
        if (stop) {
            this.stops.add(running);
        }
        CompletableFuture<?> waiting = this.stuck.get(thread);
        if (waiting != null && !waiting.isDone()) {
            return;
        }
        this.stuck.remove(thread);
        try {
            GameHold.await(running, WAIT.toSeconds(), thread.equals("server") ? GameHold.SERVER_THREAD : GameHold.GAME_THREAD,
                    "a mod's lifecycle listeners");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            LOGGER.warn("[Hotwire] the mod's lifecycle listeners failed on the {} thread", thread, e.getCause());
        } catch (TimeoutException e) {
            this.stuck.put(thread, running);

            LOGGER.info("[Hotwire] the mod's lifecycle listeners did not finish on the {} thread in {} s; the rest"
                    + " run there without waiting until it answers", thread, WAIT.toSeconds(), findFrames(thread));
        }
    }

    private static @Nullable ThreadFrames findFrames(String thread) {
        String name = thread.equals("server") ? GameHold.SERVER_THREAD : GameHold.GAME_THREAD;

        Thread found = ThreadFrames.findThread(name);
        return found == null ? null : ThreadFrames.chain(List.<StackTraceElement[]>of(found.getStackTrace()));
    }

    public ModSwitcher.Lifecycle makeLifecycle(RegistrationJournal journal,
            Minecraft client) {
        return new ModSwitcher.Lifecycle() {
            @Override
            public void onStopping(String id) {
                ModLifecycle.this.stopClient(id, journal, client);
                if (SoundRestart.isEngineOf(id)) {
                    ModLifecycle.this.onThread(work -> GameHold.onGameBeforeNextFrame(work, client),
                            SoundRestart::closeEngine, "client", true);
                }
            }

            @Override
            public void onServerStopping(String id) {
                List<String> ran = ModLifecycle.this.stopServer(id, journal, client);
                if (!ran.isEmpty()) {
                    LOGGER.info("[Hotwire] {} stopped through its own listeners: {}", id, ran);
                }
            }

            @Override
            public void onStarted(String id) {
                List<String> ran = ModLifecycle.this.start(id, journal, client);
                if (!ran.isEmpty()) {
                    LOGGER.info("[Hotwire] {} started through its own listeners: {}", id, ran);
                }
            }

            @Override
            public CompletableFuture<?> whenStopped() {
                List<CompletableFuture<?>> ran = new ArrayList<>();
                for (CompletableFuture<?> one = ModLifecycle.this.stops.poll(); one != null;
                        one = ModLifecycle.this.stops.poll()) {
                    ran.add(one);
                }
                return CompletableFuture.allOf(ran.toArray(CompletableFuture[]::new));
            }

            @Override
            public void tellBackOn(List<String> order) {
                LifecycleListeners.finishOnNow(order);

                Set<String> starting = LifecycleListeners.findStarting();
                SoundRestart.restartIfChangedBy(order.stream().filter(id -> !starting.contains(id)).toList());
            }

            @Override
            public void prepareSwitch(SwitchPlan plan) {
                LifecycleListeners.begin();
                SoundRestart.noteEngine();
                if (plan.direction() == SwitchPlan.Direction.OFF) {
                    LifecycleListeners.prepareOff(plan.order());
                }
            }

            @Override
            public void finishSwitch(SwitchPlan plan, boolean done, Predicate<String> isOn) {
                if (done && plan.direction() == SwitchPlan.Direction.ON) {
                    LifecycleListeners.markOn(plan.order());
                    HostLists.listMissing(plan.order(), Spellings::execute);
                }
                if (done && plan.direction() == SwitchPlan.Direction.OFF) {
                    LifecycleListeners.finishOff(plan.order().stream().filter(id -> !isOn.test(id)).toList());
                    HostLists.dropHidden(ModViews::openScreen, Spellings::execute);
                }
                LifecycleListeners.end(isOn);
                SoundRestart.finishSwitch();
            }
        };
    }
}
