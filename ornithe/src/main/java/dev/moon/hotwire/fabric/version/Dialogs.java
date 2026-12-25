package dev.moon.hotwire.fabric.version;

import dev.moon.hotwire.report.ReportZips;
import dev.moon.hotwire.ui.Lang;
import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDLMessageBox;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.sdl.SDL_DialogFileFilter;
import org.lwjgl.sdl.SDL_MessageBoxButtonData;
import org.lwjgl.sdl.SDL_MessageBoxData;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The windows of the system's own. The Pylon of OneClient, which stands in for LWJGL 2, has SDL 3's, and it tells Java
 * to do without windows; where there is no Pylon, Java's are used.
 */
public final class Dialogs {
    private static final Logger LOGGER = LoggerFactory.getLogger(Dialogs.class);
    private static final AtomicBoolean PICKING = new AtomicBoolean();
    private static final boolean SDL = Dialogs.class.getClassLoader()
            .getResource("org/lwjgl/sdl/SDLDialog.class") != null;

    private Dialogs() {
    }

    public static void openUri(URI uri) {
        openAway(ReportZips.findLinkCommand(uri.toString()));
    }

    public static void openPath(Path folder) {
        openAway(ReportZips.findOpenCommand(folder));
    }

    // Starting a browser can take a second: it is asked on a thread of its own, and the game draws on.
    private static void openAway(List<String> command) {
        Thread.ofPlatform().daemon().name("hotwire-open").start(() -> {
            try {
                new ProcessBuilder(command).start();
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("[Hotwire] {} could not be opened: {}", command.getLast(), e.toString());
            }
        });
    }

    public static boolean showCrashBox(String title, String shown, String showFile, String close, String ask) {
        if (SDL) {
            return SdlWindows.showCrashBox(title, shown, showFile, close);
        }
        if (GraphicsEnvironment.isHeadless()) {
            return false;
        }
        if (showFile.equals(close)) {
            JOptionPane.showMessageDialog(null, shown, title, JOptionPane.ERROR_MESSAGE);
            return false;
        }
        Object[] choices = {showFile, close};
        return JOptionPane.showOptionDialog(null, shown + "\n\n" + ask, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.ERROR_MESSAGE, null, choices, close) == 0;
    }

    public static void pickJar(String start, Consumer<@Nullable String> answered, Runnable unavailable) {
        pick(start, false, answered, unavailable);
    }

    public static void pickFolder(String start, Consumer<@Nullable String> answered, Runnable unavailable) {
        pick(start, true, answered, unavailable);
    }

    private static void pick(String start, boolean folder, Consumer<@Nullable String> answered,
            Runnable unavailable) {
        if (!PICKING.compareAndSet(false, true)) {
            return;
        }
        if (SDL) {
            try {
                SdlWindows.pick(start, folder, answered, unavailable);
            } catch (RuntimeException | LinkageError e) {
                PICKING.set(false);
                LOGGER.warn("[Hotwire] the file chooser could not be opened: {}", e.toString());
                Spellings.execute(unavailable);
            }
            return;
        }
        Thread.ofPlatform().daemon().name("hotwire-file-chooser").start(() -> {
            String path;
            try {
                if (GraphicsEnvironment.isHeadless()) {
                    Spellings.execute(unavailable);
                    return;
                }
                path = folder ? askFolder(start) : askJar(start);
            } catch (RuntimeException | LinkageError e) {
                LOGGER.warn("[Hotwire] the file chooser could not be opened: {}", e.toString());
                Spellings.execute(unavailable);
                return;
            } finally {
                PICKING.set(false);
            }
            answered.accept(path);
        });
    }

    private static @Nullable String askJar(String start) {
        Frame above = makeFrame();
        try {
            FileDialog dialog = new FileDialog(above, Lang.get("hotwire.picker.title"), FileDialog.LOAD);
            dialog.setDirectory(start);
            dialog.setFile("*.jar;*.zip");
            dialog.setFilenameFilter((folder, name) -> {
                String low = name.toLowerCase(Locale.ROOT);
                return low.endsWith(".jar") || low.endsWith(".zip");
            });
            dialog.setVisible(true);
            String file = dialog.getFile();
            return file == null ? null : new File(dialog.getDirectory(), file).getPath();
        } finally {
            above.dispose();
        }
    }

    private static @Nullable String askFolder(String start) {
        Frame above = makeFrame();
        try {
            JFileChooser chooser = new JFileChooser(start);
            chooser.setDialogTitle(Lang.get("hotwire.settings.watched"));
            chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
            return chooser.showOpenDialog(above) == JFileChooser.APPROVE_OPTION
                    ? chooser.getSelectedFile().getPath() : null;
        } finally {
            above.dispose();
        }
    }

    private static Frame makeFrame() {
        Frame above = new Frame();
        above.setAlwaysOnTop(true);
        return above;
    }

    // A class of its own, as SDL's are only there with Pylon.
    private static final class SdlWindows {
        static boolean showCrashBox(String title, String shown, String showFile, String close) {
            boolean one = showFile.equals(close);
            try (MemoryStack stack = MemoryStack.stackPush()) {
                SDL_MessageBoxButtonData.Buffer buttons = SDL_MessageBoxButtonData.calloc(one ? 1 : 2, stack);
                buttons.get(0).flags(SDLMessageBox.SDL_MESSAGEBOX_BUTTON_RETURNKEY_DEFAULT
                        | (one ? SDLMessageBox.SDL_MESSAGEBOX_BUTTON_ESCAPEKEY_DEFAULT : 0)).buttonID(one ? 0 : 1)
                        .text(stack.UTF8(showFile));
                if (!one) {
                    buttons.get(1).flags(SDLMessageBox.SDL_MESSAGEBOX_BUTTON_ESCAPEKEY_DEFAULT).buttonID(0)
                            .text(stack.UTF8(close));
                }
                SDL_MessageBoxData box = SDL_MessageBoxData.calloc(stack).flags(SDLMessageBox.SDL_MESSAGEBOX_ERROR)
                        .window(0).title(stack.UTF8(title)).message(stack.UTF8(shown)).buttons(buttons);
                IntBuffer pressed = stack.mallocInt(1);
                return SDLMessageBox.SDL_ShowMessageBox(box, pressed) && pressed.get(0) == 1;
            }
        }

        static void pick(String start, boolean folder, Consumer<@Nullable String> answered, Runnable unavailable) {
            Minecraft game = Minecraft.getInstance();
            long window = SDLVideo.SDL_GL_GetCurrentWindow();
            boolean exclusive = game.isFullscreen() && SDLVideo.SDL_GetWindowFullscreenMode(window) != null;
            if (exclusive) {
                game.toggleFullscreen();
            }
            ByteBuffer name = MemoryUtil.memUTF8(Lang.get("hotwire.picker.filter"));
            ByteBuffer pattern = MemoryUtil.memUTF8("jar;zip");
            SDL_DialogFileFilter.Buffer filters = SDL_DialogFileFilter.calloc(1);
            filters.get(0).name(name).pattern(pattern);
            SDL_DialogFileCallback[] callback = new SDL_DialogFileCallback[1];
            callback[0] = SDL_DialogFileCallback.create((userdata, files, filter) -> {
                if (files == 0) {
                    Spellings.execute(unavailable);
                }
                String path = files == 0 ? null : MemoryUtil.memUTF8Safe(MemoryUtil.memGetAddress(files));
                filters.free();
                MemoryUtil.memFree(name);
                MemoryUtil.memFree(pattern);
                callback[0].free();
                if (exclusive) {
                    Spellings.execute(game::toggleFullscreen);
                }
                PICKING.set(false);
                answered.accept(path);
            });
            if (folder) {
                SDLDialog.SDL_ShowOpenFolderDialog(callback[0], 0, window, start, false);
            } else {
                SDLDialog.SDL_ShowOpenFileDialog(callback[0], 0, window, filters, start, false);
            }
        }
    }
}
