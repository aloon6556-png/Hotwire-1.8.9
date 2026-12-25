package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.fabric.version.Spellings;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDL_DropEvent;
import org.lwjgl.sdl.SDL_EventFilterI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The files dropped onto the window. LWJGL 2 tells of none, but the Pylon of OneClient, which stands in for it, makes
 * the window with SDL 3, and that does.
 */
public final class FileDrops {
    private static final Logger LOGGER = LoggerFactory.getLogger(FileDrops.class);
    private static final String SDL = "org/lwjgl/sdl/SDLEvents.class";

    private FileDrops() {
    }

    public static void listen() {
        if (FileDrops.class.getClassLoader().getResource(SDL) == null) {
            return;
        }
        try {
            SdlWatch.start();
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("[Hotwire] files dropped onto the window are not seen: {}", e.toString());
        }
    }

    private static void deliver(List<Path> files) {
        if (Spellings.openScreen() instanceof HotwireScreen shown) {
            shown.onFilesDrop(files);
        }
    }

    // A class of its own, as SDL's are only there with Pylon.
    private static final class SdlWatch implements SDL_EventFilterI {
        private final List<Path> files = new ArrayList<>();

        static void start() {
            if (!SDLEvents.SDL_AddEventWatch(new SdlWatch(), 0)) {
                throw new IllegalStateException(SDLError.SDL_GetError());
            }
        }

        // SDL calls this for every event of the window, and one that throws would end the game.
        @Override
        public boolean invoke(long userData, long event) {
            int type = SDL_DropEvent.ntype(event);
            if (type != SDLEvents.SDL_EVENT_DROP_FILE && type != SDLEvents.SDL_EVENT_DROP_COMPLETE) {
                return true;
            }
            try {
                if (type == SDLEvents.SDL_EVENT_DROP_FILE) {
                    this.files.add(Path.of(SDL_DropEvent.ndataString(event)));
                } else if (!this.files.isEmpty()) {
                    List<Path> dropped = List.copyOf(this.files);
                    this.files.clear();
                    Spellings.execute(() -> deliver(dropped));
                }
            } catch (RuntimeException e) {
                LOGGER.info("[Hotwire] a file dropped onto the window could not be taken: {}", e.toString());
            }
            return true;
        }
    }
}
