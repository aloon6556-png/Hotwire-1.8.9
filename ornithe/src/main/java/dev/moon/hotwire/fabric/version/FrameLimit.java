package dev.moon.hotwire.fabric.version;

import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.Display;

/** Has the game draw as many frames as it can for a while, without a change to the player's own settings. */
public final class FrameLimit {
    // The game waits between two frames below the end of its slider, which mods move far beyond the 260 of 1.8.9.
    private static final int NONE = 100_000;
    private static volatile boolean lifted;

    private FrameLimit() {
    }

    /** To lift it again is of use too: another mod may have turned VSync back on. */
    public static void lift(boolean now) {
        if (now || lifted) {
            lifted = now;
            Display.setVSyncEnabled(!now && Minecraft.getInstance().options.vsync);
        }
    }

    public static int apply(int limit) {
        return lifted ? NONE : limit;
    }
}
