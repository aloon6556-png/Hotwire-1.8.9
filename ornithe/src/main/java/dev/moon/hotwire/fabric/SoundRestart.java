package dev.moon.hotwire.fabric;

import dev.moon.hotwire.fabric.registration.GameHold;
import dev.moon.hotwire.registration.Owners;
import dev.moon.hotwire.report.ThreadFrames;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sound.system.SoundEngine;
import net.minecraft.client.sound.system.SoundManager;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Type;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SoundRestart {
    private static final Logger LOGGER = LoggerFactory.getLogger(SoundRestart.class);

    private static final Set<String> SYSTEM = Stream.of(SoundEngine.class, SoundManager.class)
            .map(Type::getInternalName).collect(Collectors.toUnmodifiableSet());

    private static final String LOADER = "Sound Library Loader";
    private static final long LOADER_MILLIS = 3000;

    private static final @Nullable Field ENGINE = findEngineField();

    private static volatile Function<Collection<String>, Set<String>> changedBy = ids -> Set.of();

    private static volatile @Nullable SoundEngine before;
    private static volatile boolean closed;

    private SoundRestart() {
    }

    public static void findChangedWith(Function<Collection<String>, Set<String>> lookup) {
        changedBy = lookup;
    }

    @SuppressWarnings("FutureReturnValueIgnored")
    public static void restartIfChangedBy(Collection<String> mods) {
        SoundEngine other = before;
        SoundEngine old = other == findEngine() ? null : other;
        boolean changed = old != null || changedBy.apply(mods).stream().anyMatch(name -> {
            int nest = name.indexOf('$');
            return SYSTEM.contains(nest < 0 ? name : name.substring(0, nest));
        });
        if (!changed) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        GameHold.onGameBeforeNextFrame(() -> {
            LOGGER.info("[Hotwire] the sound system starts again for the hooks of {} in it", mods);
            if (old != null) {
                close(old);
            }
            game.getSoundManager().reload(game.getResourceManager());
        }, game);
    }

    // A mod can put an engine of its own in the place of the game's, as SoundFix does. The one the game gets back at
    // the off is new, and 1.8.9's plays nothing before it is started. Two must not run at once, so each is closed
    // before the other starts.
    public static void noteEngine() {
        before = findEngine();
    }

    public static boolean isEngineOf(String mod) {
        SoundEngine engine = findEngine();
        return engine != null && mod.equals(Owners.findModOf(engine.getClass()));
    }

    public static void closeEngine() {
        SoundEngine engine = findEngine();
        if (engine != null) {
            closed = true;
            close(engine);
        }
    }

    @SuppressWarnings("FutureReturnValueIgnored")
    public static void finishSwitch() {
        before = null;
        if (!closed) {
            return;
        }
        closed = false;
        Minecraft game = Minecraft.getInstance();
        GameHold.onGameBeforeNextFrame(() -> {
            LOGGER.info("[Hotwire] the sound system starts again, as its engine was a mod's own");
            game.getSoundManager().reload(game.getResourceManager());
        }, game);
    }

    private static void close(SoundEngine engine) {
        // The game's own starts on a thread of its own, and can only be closed once it has.
        Thread loader = ThreadFrames.findThread(LOADER);
        if (loader != null) {
            try {
                loader.join(LOADER_MILLIS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        engine.close();
    }

    private static @Nullable SoundEngine findEngine() {
        try {
            return ENGINE == null ? null : (SoundEngine) ENGINE.get(Minecraft.getInstance().getSoundManager());
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private static @Nullable Field findEngineField() {
        for (Field field : SoundManager.class.getDeclaredFields()) {
            if (field.getType() == SoundEngine.class) {
                field.setAccessible(true);
                return field;
            }
        }
        return null;
    }
}
