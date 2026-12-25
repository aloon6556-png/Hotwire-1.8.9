package dev.moon.hotwire.fabric.version;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

/** The machine's processor and graphics card. The oshi 1.8.9 ships knows no graphics cards, so OpenGL is asked. */
public final class HardwareNames {
    private static volatile String gpu = "unknown";

    private HardwareNames() {
    }

    /** Asks OpenGL once, on the thread that draws; a report is written on another. */
    public static void noteGraphics() {
        try {
            String name = GL11.glGetString(GL11.GL_RENDERER);
            String version = GL11.glGetString(GL11.GL_VERSION);
            if (name != null) {
                gpu = name.strip() + (version == null ? "" : ", OpenGL " + version.strip());
            }
        } catch (RuntimeException | LinkageError e) {
            gpu = "unknown";
        }
    }

    public static List<String> find() {
        Minecraft game = Minecraft.getInstance();
        if (game != null && game.isOnSameThread() && gpu.equals("unknown")) {
            noteGraphics();
        }
        List<String> found = new ArrayList<>();
        found.add(Stream.of(System.getenv("PROCESSOR_IDENTIFIER"), System.getProperty("os.arch"))
                .filter(name -> name != null && !name.isBlank()).findFirst().orElse("unknown"));
        found.add(gpu);
        return found;
    }
}
