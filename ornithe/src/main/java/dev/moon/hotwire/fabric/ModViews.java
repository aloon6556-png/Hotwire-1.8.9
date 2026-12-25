package dev.moon.hotwire.fabric;

import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.registration.GameHold;
import dev.moon.hotwire.fabric.screen.HotwireScreen;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.redefine.FieldSlots;
import dev.moon.hotwire.registration.Fields;
import dev.moon.hotwire.registration.Owners;
import dev.moon.hotwire.telemetry.Telemetry;
import dev.moon.hotwire.ui.notices.Notices;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.particle.Particle;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.GameMenuScreen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.text.Formatting;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ModViews {
    private static final Logger LOGGER = LoggerFactory.getLogger(ModViews.class);

    /** Shown in place of a mod's screen while the mod goes off: with none at all the game would open its menu again. */
    private static final class StandIn extends Screen {
        private final Screen before;

        StandIn(Screen before) {
            this.before = before;
        }

        @Override
        public boolean shouldPauseGame() {
            return this.before.shouldPauseGame();
        }

        @Override
        public void render(int mouseX, int mouseY, float tickDelta) {
            if (Spellings.findWorld() == null) {
                this.renderBackground();
            }
        }
    }

    private static boolean skipped;

    private ModViews() {
    }

    public static @Nullable Screen openScreen() {
        return Spellings.openScreen();
    }

    public static void clearParticlesOf(Collection<String> mods) {
        Minecraft game = Minecraft.getInstance();
        if (Spellings.findWorld() == null || !hasParticlesOf(game.particleManager, Set.copyOf(mods))) {
            return;
        }
        GameHold.onGameAndWait(() -> game.particleManager.setWorld(Spellings.findWorld()));
        LOGGER.info("[Hotwire] the particles were cleared: some were {}'s", mods);
    }

    private static boolean hasParticlesOf(Object engine, Set<String> mods) {
        for (Object item : findContentsOf(engine)) {
            List<Object> particles = item instanceof Particle ? List.of(item)
                    : item instanceof Collection<?> collection ? List.copyOf(collection) : findContentsOf(item);
            for (Object particle : particles) {
                String mod = particle instanceof Particle ? Owners.findModOf(particle.getClass()) : null;
                if (mod != null && mods.contains(mod)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<Object> findContentsOf(Object holder) {
        List<Object> found = new ArrayList<>();
        for (Class<?> at = holder.getClass(); at != null && at != Object.class; at = at.getSuperclass()) {
            for (FieldSlots.Slot field : Fields.getDeclared(at)) {
                try {
                    Object value = field.isStatic() ? null : field.get(holder);
                    Collection<?> items = value instanceof Map<?, ?> map ? map.values()
                            : value instanceof Collection<?> collection ? collection
                            : value instanceof Object[] array ? flatten(array) : List.of();
                    items.stream().filter(Objects::nonNull).forEach(found::add);
                } catch (IllegalAccessException | RuntimeException e) {
                }
            }
        }
        return found;
    }

    // 1.8.9 keeps its particles in lists by layer and by blending, in arrays of arrays.
    private static List<Object> flatten(Object[] array) {
        List<Object> found = new ArrayList<>();
        for (Object one : array) {
            if (one instanceof Object[] inner) {
                found.addAll(flatten(inner));
            } else if (one != null) {
                found.add(one);
            }
        }
        return found;
    }

    public static void rebuild() {
        Screen screen = openScreen();
        if (screen == null || screen instanceof HotwireScreen) {
            return;
        }

        String owner = Owners.findModOf(screen.getClass());
        HotwireEngine engine = HotwireClient.findEngine();
        if (owner != null && engine != null && !engine.isOnAndStaying(owner)) {
            return;
        }

        try {
            Spellings.resize(screen);
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("[Hotwire] the open screen {} threw as it was built again and is closed; the last mixin to"
                    + " stop a class's load: {}", screen.getClass().getName(),
                    new Telemetry.Plain(LostHooks.findFailed()), e);
            try {
                show(Spellings.findWorld() == null ? new TitleScreen() : null);
            } catch (RuntimeException | LinkageError closing) {
                LOGGER.warn("[Hotwire] and it threw as it was closed", closing);
            }
        }
    }

    static void reopenScreen() {
        Screen screen = openScreen();
        if (screen == null) {
            return;
        }

        if (screen.width == 0 && screen.height == 0) {
            Spellings.open(screen);
        }
        if (screen instanceof HotwireScreen hotwire) {
            show(hotwire.makeAgain());
            return;
        }
        show(Spellings.findWorld() == null ? new TitleScreen() : null);
    }

    /** The menus keep the words their buttons were made with, so an open one is laid out again, as by a resize. */
    static void renewWords() {
        Minecraft game = Minecraft.getInstance();
        Screen screen = openScreen();
        if (screen instanceof TitleScreen || screen instanceof GameMenuScreen) {
            screen.resize(game, screen.width, screen.height);
        }
    }

    static void showBack(@Nullable Screen back, Collection<String> off) {
        if (back != null && isShownBy(back, off)) {
            show(Spellings.findWorld() == null ? new TitleScreen() : null);
        } else {
            show(back);
        }
    }

    public static void show(@Nullable Screen screen) {
        Spellings.show(screen);
    }

    /**
     * Another screen's way back can lead to one whose mod went off in the meantime, which would draw nothing: the
     * title screen or the game takes its place. Amid a switch a mod's hooks can run while it still counts as off, so
     * nothing is replaced then, and no more than one screen a frame ever is.
     */
    public static @Nullable Screen skipOff(@Nullable Screen screen) {
        HotwireEngine engine = HotwireClient.findEngine();
        if (screen == null || engine == null || skipped || engine.getProgress().isBusy()) {
            return screen;
        }
        String owner = Owners.findModOf(screen.getClass());
        if (owner == null || owner.equals(HotwireClient.ID) || engine.isOn(owner)) {
            return screen;
        }
        LOGGER.info("[Hotwire] the screen {} is not opened: {} is off", screen.getClass().getName(), owner);
        skipped = true;
        Spellings.runSoon(() -> skipped = false);
        return Spellings.findWorld() == null ? new TitleScreen() : null;
    }

    // A screen that closes after its mod is off has none of the mod's code left to close with, and what it had running
    // (OneClient's menus are Compose scenes) would go on.
    static void closeBefore(Collection<String> ids) {
        Screen screen = openScreen();
        if (screen != null && isShownBy(screen, ids)) {
            show(new StandIn(screen));
        }
    }

    static List<String> close(Collection<String> ids) {
        List<String> closed = new ArrayList<>();
        Screen screen = openScreen();
        Screen shown = screen instanceof StandIn standIn ? standIn.before : screen;
        if (shown != null && isShownBy(shown, ids)) {
            closed.add("the screen " + shown.getClass().getSimpleName());
            show(Spellings.findWorld() == null ? new TitleScreen() : null);
        } else if (screen instanceof StandIn) {
            show(shown);
        }
        return closed;
    }

    static boolean isHotwireShown() {
        return openScreen() instanceof HotwireScreen;
    }

    static void showChat(String line, boolean bad) {
        showChat(line, bad, "");
    }

    static void showChat(String line, boolean bad, String hint) {
        Spellings.execute(() -> {
            if (Spellings.findPlayer() == null) {
                Notices.show("Hotwire", hint.isEmpty() ? line : line + " " + hint);
                return;
            }
            Text text = color("[Hotwire] " + line, bad ? Formatting.RED : Formatting.GRAY);
            if (!hint.isEmpty()) {
                text.append(color(" " + hint, Formatting.RED));
            }
            Spellings.tellPlayer(text);
        });
    }

    private static Text color(String line, Formatting color) {
        Text text = new LiteralText(line);
        text.getStyle().setColor(color);
        return text;
    }

    private static boolean isShownBy(Object shown, Collection<String> ids) {
        for (Class<?> type = shown.getClass(); type != null; type = type.getSuperclass()) {
            String owner = Owners.findModOf(type);
            if (owner != null && ids.contains(owner)) {
                return true;
            }
        }
        return false;
    }

    public static void runSoon(Runnable opening) {
        Spellings.runSoon(opening);
    }

    static List<KeyBinding> registerKeys(Map<String, Integer> defaults) {
        return Spellings.registerKeys("key.category." + HotwireClient.ID + "." + HotwireClient.ID, defaults);
    }

    static void setKey(KeyBinding mapping, int code) {
        Spellings.setKey(mapping, code);
    }
}
