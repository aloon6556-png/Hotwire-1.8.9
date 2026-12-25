package dev.moon.hotwire.fabric.add;

import dev.moon.hotwire.add.ModAdder;
import dev.moon.hotwire.add.TickEnd;
import dev.moon.hotwire.add.WorldBackups;
import dev.moon.hotwire.fabric.ModViews;
import dev.moon.hotwire.fabric.OtherPlayers;
import dev.moon.hotwire.fabric.WorldLossWarning;
import dev.moon.hotwire.fabric.mixin.client.gui.DisconnectedScreenAccessor;
import dev.moon.hotwire.fabric.mixin.client.gui.ScreenAccessor;
import dev.moon.hotwire.fabric.registration.GameHold;
import dev.moon.hotwire.fabric.registration.NetworkHandlers;
import dev.moon.hotwire.fabric.version.AlertScreen;
import dev.moon.hotwire.fabric.version.MessageScreen;
import dev.moon.hotwire.fabric.version.Saves;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.jvm.JarChannels;
import dev.moon.hotwire.report.LoggedThrows;
import dev.moon.hotwire.report.ThreadFrames;
import dev.moon.hotwire.telemetry.Telemetry;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.notices.Notices;
import io.netty.channel.Channel;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.gui.screen.menu.multiplayer.DisconnectedScreen;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.server.integrated.IntegratedServer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WorldReopen {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldReopen.class);
    private static final Duration WAIT = Duration.ofMinutes(2);

    private static final Duration SLOW = Duration.ofSeconds(30);

    private static final Duration SHUTDOWN_WAIT = Duration.ofMinutes(10);

    private static final Duration GIVEN_UP = Duration.ofSeconds(10);
    private static final Duration RELEASED_GRACE = Duration.ofSeconds(2);
    private static final long MB = 1024 * 1024;

    private static final String SLOW_LOGIN = "Took too long to log in";

    private static final int BACKUP_TRIES = 2;

    private static final long BACKUP_PAUSE_MILLIS = 1000;

    private static volatile @Nullable String halfStarted;

    private static volatile @Nullable Screen waitingMenu;

    private WorldReopen() {
    }

    private static volatile boolean closed;

    public static boolean isClosed() {
        return closed;
    }

    private static void tellClosed(boolean now) {
        closed = now;
        closedFor.accept(now);
    }

    private static volatile Consumer<Boolean> closedFor = closed -> { };

    public static void tellClosedTo(Consumer<Boolean> listener) {
        closedFor = listener;
    }

    public static Optional<String> findRefusal() {
        if (findOwnServer() == null) {
            return Optional.of(Lang.get("hotwire.reopen.single_player_only"));
        }
        return Optional.empty();
    }

    public static boolean isLeftOnly() {
        return (Spellings.findWorld() != null || Spellings.findServer() != null) && findOwnServer() == null;
    }

    private static @Nullable IntegratedServer findOwnServer() {
        IntegratedServer server = Spellings.findServer();
        return server != null && server.getClass() == IntegratedServer.class ? server : null;
    }

    private static volatile boolean backupWanted = true;

    public static void setBackupWanted(boolean backup) {
        backupWanted = backup;
    }

    private static Optional<String> findNoRoom(Minecraft client, String level, boolean byPlayer) {
        try {
            long needed = WorldBackups.findRoomNeeded(WorldBackups.findSize(Saves.findFolder().resolve(level)));
            long free = WorldBackups.findFreeSpace(Saves.findBackups());
            if (free >= needed) {
                return Optional.empty();
            }

            long neededMb = Math.ceilDiv(needed, MB);
            long freeMb = free / MB;

            LOGGER.info("[Hotwire] the world {} needs {} MB for its backup and the disk has {} MB free, so it is not"
                    + " backed up", level, neededMb, freeMb);
            String key = byPlayer ? "hotwire.reopen.backup_no_room" : "hotwire.reopen.backup_skipped_no_room";
            return Optional.of(Lang.get(key, level, neededMb, freeMb));
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("[Hotwire] the room for the world {}'s backup could not be measured: {}", level, e.toString());
            return Optional.empty();
        }
    }

    private static Optional<String> findRoomRefusal(Minecraft client, String level, boolean backup,
            boolean byPlayer) {
        if (!backup || !byPlayer) {
            return Optional.empty();
        }
        return findNoRoom(client, level, true);
    }

    private static void backUpIfAsked(Minecraft client, String level, boolean backup, boolean byPlayer)
            throws InterruptedException {
        if (!backup) {
            return;
        }
        Optional<String> noRoom = findNoRoom(client, level, byPlayer);
        if (noRoom.isPresent()) {
            Notices.show("Hotwire", noRoom.get());
            if (byPlayer) {
                openOrSay(client, level);
                throw new IllegalStateException(noRoom.get());
            }
            return;
        }
        Path backups = Saves.findBackups();
        long size;

        boolean interrupted = Thread.interrupted();
        boolean filled = false;
        try {
            Set<Path> before = WorldBackups.list(backups);
            try {
                for (int tried = 1; ; tried++) {
                    try {
                        size = Saves.backUp(level);
                        break;
                    } catch (IOException | RuntimeException e) {
                        filled = WorldBackups.isFull(backups);
                        deleteFailedBackup(backups, before, level);

                        if (filled || tried >= BACKUP_TRIES || !(e instanceof IOException)) {
                            throw e;
                        }
                        LOGGER.info("[Hotwire] the backup of {} could not read {}; it is made again in a second", level,
                                WorldBackups.findUnread(level, e));
                        Thread.sleep(BACKUP_PAUSE_MILLIS);
                    }
                }
            } finally {
                if (interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        } catch (IOException | RuntimeException e) {
            Runnable tell = () -> LOGGER.warn("[Hotwire] the world {} could not be backed up at {}", level,
                    new Telemetry.Plain(WorldBackups.findUnread(level, e)), e);
            if (filled) {
                Telemetry.runUnsent(tell);
            } else {
                tell.run();
            }
            if (!byPlayer) {
                Notices.show("Hotwire", Lang.get("hotwire.reopen.backup_skipped_failed", level, e.getMessage()));
                return;
            }
            Notices.show("Hotwire", Lang.get("hotwire.reopen.backup_failed", e.getMessage()));
            openOrSay(client, level);
            String failed = Lang.get("hotwire.reopen.backup_failed", e.getMessage());
            throw filled ? new DiskFull(failed, e) : new IllegalStateException(failed, e);
        }
        LOGGER.info("[Hotwire] the world {} was backed up, {} MB", level, size / MB);
        Notices.show("Hotwire", Lang.get("hotwire.reopen.backed_up", level));
    }

    private static void deleteFailedBackup(Path backups, Set<Path> before, String level) {
        try {
            for (Path gone : WorldBackups.deleteNewZips(backups, before, level)) {
                LOGGER.info("[Hotwire] deleted the failed backup {}", gone);
            }
        } catch (IOException e) {
            LOGGER.warn("[Hotwire] the failed backup in {} could not be deleted", backups, e);
        }
    }

    public static ModAdder.Result add(Supplier<ModAdder.Result> add, boolean byPlayer,
            BiFunction<ModAdder.Result.Added, String, ModAdder.Result> takeBack) {
        if (isLeftOnly()) {
            try {
                return runAround(add, byPlayer);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new ModAdder.Result.Refused("the add was interrupted while the server was being left");
            }
        }
        Optional<String> cannot = findRefusal();
        if (cannot.isPresent()) {
            return new ModAdder.Result.Refused(cannot.get());
        }
        Minecraft client = Minecraft.getInstance();
        boolean backup = backupWanted;
        try {
            String level = getFolderOf(Objects.requireNonNull(Spellings.findServer()));
            Optional<String> noRoom = findRoomRefusal(client, level, backup, byPlayer);
            if (noRoom.isPresent()) {
                Notices.show("Hotwire", noRoom.get());
                return new ModAdder.Result.Refused(noRoom.get());
            }
            leave(client);
            tellClosed(true);
            try {
                backUpIfAsked(client, level, backup, byPlayer);
                ModAdder.Result result = add.get();
                if (result instanceof ModAdder.Result.Failed failed && failed.leftBehind()) {
                    return new ModAdder.Result.Failed(failed.reason() + " " + Lang.get("hotwire.reopen.stays_closed"),
                            failed.cause(), true);
                }
                if (!(result instanceof ModAdder.Result.Added added)) {
                    openOrSay(client, level);
                    return result;
                }
                try {
                    WorldLossWarning.allowOnce(level);
                    open(client, level);
                    return result;
                } catch (WorldRefusal e) {
                    LOGGER.warn("[Hotwire] the world {} would not open with {}: {}", level, added.ids(),
                            e.getMessage(), e.getCause());
                    ModAdder.Result back = takeBack.apply(added, e.getMessage());
                    openOrSay(client, level);

                    showStopped(added.name(), ModAdder.isRestartOnly(back));
                    return back;
                } catch (IllegalStateException e) {
                    tellNotReopened(level, e);
                    Notices.show("Hotwire", Lang.get("hotwire.reopen.not_reopened", e.getMessage()));
                    WorldBackups.noteNotReopened(String.valueOf(e.getMessage()));
                    return result;
                }
            } finally {
                tellClosed(false);
                showWaitingMenu(client);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new ModAdder.Result.Refused("the add was interrupted while the world was closing or opening");
        } catch (IllegalStateException e) {
            Runnable tell = () -> LOGGER.warn("[Hotwire] Save and add could not finish", e);
            if (e instanceof DiskFull) {
                Telemetry.runUnsent(tell);
            } else {
                tell.run();
            }
            return new ModAdder.Result.Failed(Lang.get("hotwire.reopen.add_failed", e.getMessage()), e);
        }
    }

    public static <T> T runAround(Supplier<T> add, boolean byPlayer) throws InterruptedException {
        return runAround(add, byPlayer, result -> false);
    }

    public static <T> T runAround(Supplier<T> add, boolean byPlayer, Predicate<T> staysClosed)
            throws InterruptedException {
        Minecraft client = Minecraft.getInstance();
        if (isLeftOnly()) {
            leave(client);
            try {
                return add.get();
            } finally {
                showWaitingMenu(client);
            }
        }
        IntegratedServer server = Spellings.findServer();
        if (server == null) {
            throw new IllegalStateException("no single-player world is open");
        }
        String level = getFolderOf(server);
        boolean backup = backupWanted;
        Optional<String> noRoom = findRoomRefusal(client, level, backup, byPlayer);
        if (noRoom.isPresent()) {
            Notices.show("Hotwire", noRoom.get());
            throw new IllegalStateException(noRoom.get());
        }
        leave(client);
        tellClosed(true);
        try {
            backUpIfAsked(client, level, backup, byPlayer);
            T result;
            try {
                result = add.get();
            } catch (RuntimeException e) {
                openOrSay(client, level);
                throw e;
            }
            if (staysClosed.test(result)) {
                LOGGER.info("[Hotwire] the world {} stays closed after the switch", level);
            } else {
                openOrSay(client, level);
            }
            return result;
        } finally {
            tellClosed(false);
            showWaitingMenu(client);
        }
    }

    private static void showWaitingMenu(Minecraft client) {
        Screen waiting = waitingMenu;
        waitingMenu = null;
        if (waiting != null) {
            Spellings.execute(() -> {
                if (Spellings.findWorld() == null && ModViews.openScreen() instanceof MessageScreen) {
                    ModViews.show(waiting);
                }
            });
        }
    }

    public static void showStopped(String name) {
        showStopped(name, false);
    }

    private static void showStopped(String name, boolean atStart) {
        String title = Lang.get(atStart ? "hotwire.reopen.needs_start.title" : "hotwire.reopen.refused_add.title",
                name);
        String said = Lang.get(atStart ? "hotwire.reopen.needs_start" : "hotwire.reopen.refused_add", name);
        Spellings.execute(() -> {
            Screen under = ModViews.openScreen();
            ModViews.show(new AlertScreen(() -> ModViews.show(under), title, said));
        });
    }

    public static synchronized void refuseWorldsFor(String name) {
        String before = halfStarted;
        halfStarted = before == null ? name : before + ", " + name;
    }

    public static boolean refuseOpen(Runnable onFail) {
        String half = halfStarted;
        if (half == null) {
            return false;
        }

        LOGGER.info("[Hotwire] a world was not opened: {} stays half started until the game restarts", half);
        onFail.run();
        Screen back = ModViews.openScreen();
        String title = Lang.get("hotwire.reopen.half_started.title");
        String text = Lang.get("hotwire.reopen.half_started", half);
        ModViews.show(new AlertScreen(() -> ModViews.show(back), title, text));
        return true;
    }

    private static void openOrSay(Minecraft client, String level) throws InterruptedException {
        try {
            WorldLossWarning.allowOnce(level);
            open(client, level);
        } catch (IllegalStateException e) {
            tellNotReopened(level, e);
            Notices.show("Hotwire", Lang.get("hotwire.reopen.not_reopened", e.getMessage()));
            WorldBackups.noteNotReopened(String.valueOf(e.getMessage()));
        }
    }

    private static String getFolderOf(IntegratedServer server) {
        return server.getWorldSaveName();
    }

    public static void leave(Minecraft client) throws InterruptedException {
        JarChannels.makeUninterruptible();
        IntegratedServer leaving = Spellings.findServer();
        if (leaving != null && OtherPlayers.count() > 0) {
            OtherPlayers.sendAway(leaving, Lang.get("hotwire.shared.others_closed"));
        }
        ClientPlayNetworkHandler listener = Spellings.findConnection();
        Channel channel = listener == null ? null
                : NetworkHandlers.findChannel(listener.getConnection());
        // Asked for before the leaving, as the game forgets its server while that is still saving the world.
        Thread serverThread = leaving == null ? null : ThreadFrames.findThread(GameHold.SERVER_THREAD);
        TickEnd.run(() -> {
            Spellings.leaveWorld(client);

            waitingMenu = ModViews.openScreen();
            ModViews.show(new MessageScreen(Lang.get("hotwire.find.switching")));
        });
        long deadline = System.nanoTime() + WAIT.toNanos();
        long slow = System.nanoTime() + SLOW.toNanos();
        long released = 0;
        boolean asked = false;

        while (Spellings.findWorld() != null || Spellings.findServer() != null
                || (serverThread != null && serverThread.isAlive())) {
            if (released == 0 && leaving != null && Spellings.findServer() == null) {
                released = System.nanoTime();
            }
            if (!asked && leaving != null && released != 0
                    && System.nanoTime() - released > RELEASED_GRACE.toNanos() && leaving.isRunning()) {
                asked = true;
                leaving.stop();
            }
            if (slow != 0 && System.nanoTime() > slow) {
                slow = 0;
                Thread.getAllStackTraces().forEach((thread, stack) -> LOGGER.info("[Hotwire] the close is slow; {} {}"
                        + " at {}", thread.getName(), thread.getState(), Arrays.stream(stack).limit(12)
                        .map(String::valueOf).collect(Collectors.joining(" < "))));
            }
            boolean shuttingDown = Spellings.findWorld() == null && Spellings.findServer() == null && leaving != null
                    && !leaving.isRunning();
            if (System.nanoTime() > deadline + (shuttingDown ? SHUTDOWN_WAIT.minus(WAIT).toNanos() : 0)) {
                throw new IllegalStateException("the world or its server did not close in "
                        + (shuttingDown ? SHUTDOWN_WAIT : WAIT).toSeconds() + " s"
                        + (serverThread == null ? "" : "; its thread is at " + describeWhere(serverThread)));
            }
            Thread.sleep(200);
        }

        awaitClosed(channel);
    }

    private static void awaitClosed(@Nullable Channel channel) throws InterruptedException {
        if (channel == null || channel.eventLoop().inEventLoop()) {
            return;
        }
        try {
            if (channel.closeFuture().await(WAIT.toMillis())) {
                for (int round = 0; round < 2; round++) {
                    channel.eventLoop().submit(() -> { }).get(WAIT.toMillis(), TimeUnit.MILLISECONDS);
                }
            }
        } catch (ExecutionException | TimeoutException | RejectedExecutionException e) {
            LOGGER.warn("[Hotwire] the old connection's last events were not waited for: {}", e.toString());
        }
    }

    private static String describeWhere(Thread thread) {
        StringBuilder out = new StringBuilder(thread.getState().toString());
        StackTraceElement[] stack = thread.getStackTrace();
        for (int at = 0; at < Math.min(14, stack.length); at++) {
            out.append(" < ").append(stack[at]);
        }
        return out.toString();
    }

    public static void open(Minecraft client, String level) throws InterruptedException {
        try (LoggedThrows said = LoggedThrows.listen()) {
            try {
                openAndAwait(client, level, said);
            } catch (IllegalStateException e) {
                Throwable why = said.getLast();
                if (why != null && e.getCause() == null) {
                    e.initCause(why);
                }
                throw e;
            }
        } finally {
            WorldLossWarning.endAllowance(level);
        }
    }

    @SuppressWarnings("ReferenceEquality")
    private static void openAndAwait(Minecraft client, String level, LoggedThrows said) throws InterruptedException {
        long deadline = System.nanoTime() + WAIT.toNanos();

        if (Spellings.findWorld() != null) {
            LOGGER.info("[Hotwire] the world {} is not opened by Hotwire: the player is in a world already", level);
            return;
        }
        boolean[] refused = new boolean[1];
        boolean[] declined = new boolean[1];
        boolean[] asked = new boolean[1];
        Object before = ModViews.openScreen();

        showWaitingMenu(client);
        Spellings.runSoon(() -> {
            Screen menu = ModViews.openScreen();
            asked[0] = true;
            try {
                client.startGame(level, Saves.findName(level), null);
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("[Hotwire] the game threw as it opened the world {}", level, e);
                leaveUnopened(client);
            }
            // The game holds a server once it opens a world, and none where the open was stopped or threw.
            if (Spellings.findServer() == null) {
                refused[0] = true;
                Screen question = ModViews.openScreen();
                declined[0] = question instanceof ConfirmScreen;
                if (!declined[0] && !(question instanceof AlertScreen)) {
                    ModViews.show(menu instanceof MessageScreen ? null : menu);
                }
            }
        });
        boolean questioned = false;
        long atTitle = 0;
        long told = System.nanoTime();
        Set<String> screens = new LinkedHashSet<>();
        while (Spellings.findPlayer() == null || Spellings.findWorld() == null) {
            if (System.nanoTime() - told > 10_000_000_000L) {
                told = System.nanoTime();
                Object shown = ModViews.openScreen();
                LOGGER.debug("[Hotwire] the world {} is not open yet; the game shows {}", level,
                        shown == null ? "no screen" : shown.getClass().getName());
            }
            Screen now = ModViews.openScreen();
            questioned |= now != before && isQuestion(now);
            if (now != null) {
                screens.add(now.getClass().getName());
            }
            if (refused[0]) {
                LOGGER.info("[Hotwire] the game refused the world {} after the screens {}", level, screens);

                if (declined[0] || (questioned && said.getLast() == null)) {
                    throw new Declined("the world " + level + " was left closed at the game's question");
                }
                throw new WorldRefusal("the game would not open the world " + level + " again");
            }
            if (WorldLossWarning.isShown(ModViews.openScreen())) {
                throw new WorldRefusal("the world " + level + " waits for the player: it would open without mods it"
                        + " holds content of");
            }

            if (ModViews.openScreen() instanceof DisconnectedScreen dropped && dropped != before) {
                String reason = ((DisconnectedScreenAccessor) dropped).hotwire$getReason().getString();
                String why = "the join of the world " + level + " was disconnected: " + reason;
                closeAfterDrop(client, dropped);

                if (reason.contains(SLOW_LOGIN)) {
                    throw new IllegalStateException(why);
                }
                throw new WorldRefusal(why);
            }

            boolean isGivenUp = asked[0] && now instanceof TitleScreen && Spellings.findServer() == null;
            atTitle = !isGivenUp ? 0 : atTitle == 0 ? System.nanoTime() : atTitle;
            if (atTitle != 0 && System.nanoTime() - atTitle > GIVEN_UP.toNanos()) {
                throw new IllegalStateException("the game went back to the title in place of opening the world "
                        + level);
            }
            if (System.nanoTime() > deadline) {
                Object shown = ModViews.openScreen();
                String why = "the world " + level + " did not open again in " + WAIT.toSeconds()
                        + " s; the game shows " + (shown == null ? "no screen" : shown.getClass().getName());

                if (isQuestion(ModViews.openScreen())) {
                    throw new WaitsOnPlayer(why);
                }
                throw new IllegalStateException(why);
            }
            Thread.sleep(200);
        }
    }

    private static void leaveUnopened(Minecraft client) {
        if (Spellings.findServer() == null) {
            return;
        }
        try {
            Spellings.leaveWorld(client);
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("[Hotwire] the world that did not open could not be left", e);
        }
    }

    private static void closeAfterDrop(Minecraft client, DisconnectedScreen dropped) throws InterruptedException {
        IntegratedServer server = Spellings.findServer();
        if (server == null) {
            return;
        }
        try {
            leave(client);
        } catch (IllegalStateException e) {
            LOGGER.warn("[Hotwire] the world whose join was dropped did not close", e);
        }
        waitingMenu = dropped;
        showWaitingMenu(client);
    }

    private static boolean isQuestion(@Nullable Screen screen) {
        return screen != null && !(screen instanceof TitleScreen)
                && !((ScreenAccessor) screen).hotwire$getButtons().isEmpty();
    }

    static final class WorldRefusal extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        WorldRefusal(String message) {
            super(message);
        }
    }

    static final class Declined extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        Declined(String message) {
            super(message);
        }
    }

    private static void tellNotReopened(String level, IllegalStateException e) {
        if (e instanceof Declined) {
            LOGGER.info("[Hotwire] {}", e.getMessage());
        } else if (e instanceof WaitsOnPlayer) {
            LOGGER.warn("[Hotwire] the world {} waits on the player: {}", level, e.getMessage());
        } else {
            if (e.getCause() != null) {
                LOGGER.warn("[Hotwire] the world {} did not open again: {}", level, e.getMessage(), e.getCause());
            } else {
                LOGGER.warn("[Hotwire] the world {} did not open again: {}", level, e.getMessage());
            }
        }
    }

    static final class WaitsOnPlayer extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        WaitsOnPlayer(String message) {
            super(message);
        }
    }

    private static final class DiskFull extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        DiskFull(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
