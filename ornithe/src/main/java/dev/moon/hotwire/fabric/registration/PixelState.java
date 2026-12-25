package dev.moon.hotwire.fabric.registration;

import net.minecraft.client.Minecraft;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;

public final class PixelState {
    private static final int[][] DEFAULTS = {
            {GL11.GL_UNPACK_SWAP_BYTES, 0}, {GL11.GL_UNPACK_LSB_FIRST, 0}, {GL11.GL_UNPACK_ROW_LENGTH, 0},
            {GL11.GL_UNPACK_SKIP_ROWS, 0}, {GL11.GL_UNPACK_SKIP_PIXELS, 0}, {GL11.GL_UNPACK_ALIGNMENT, 4},

            {0x806E, 0}, {0x806D, 0},
            {GL11.GL_PACK_SWAP_BYTES, 0}, {GL11.GL_PACK_LSB_FIRST, 0}, {GL11.GL_PACK_ROW_LENGTH, 0},
            {GL11.GL_PACK_SKIP_ROWS, 0}, {GL11.GL_PACK_SKIP_PIXELS, 0}, {GL11.GL_PACK_ALIGNMENT, 4}};

    private static final int[][] BUFFERS = {{GL21.GL_PIXEL_UNPACK_BUFFER, GL21.GL_PIXEL_UNPACK_BUFFER_BINDING},
            {GL21.GL_PIXEL_PACK_BUFFER, GL21.GL_PIXEL_PACK_BUFFER_BINDING}};

    private PixelState() {
    }

    private static boolean hasContext() {
        Minecraft game = Minecraft.getInstance();
        try {
            return game != null && game.isOnSameThread() && Display.isCreated() && Display.isCurrent();
        } catch (LWJGLException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    public static void runAsAtStart(Runnable work) {
        if (!hasContext()) {
            work.run();
            return;
        }
        int[] had = new int[DEFAULTS.length];
        int[] bound = new int[BUFFERS.length];
        for (int at = 0; at < DEFAULTS.length; at++) {
            had[at] = GL11.glGetInteger(DEFAULTS[at][0]);
            GL11.glPixelStorei(DEFAULTS[at][0], DEFAULTS[at][1]);
        }
        for (int at = 0; at < BUFFERS.length; at++) {
            bound[at] = GL11.glGetInteger(BUFFERS[at][1]);
            GL15.glBindBuffer(BUFFERS[at][0], 0);
        }
        try {
            work.run();
        } finally {
            for (int at = 0; at < DEFAULTS.length; at++) {
                GL11.glPixelStorei(DEFAULTS[at][0], had[at]);
            }
            for (int at = 0; at < BUFFERS.length; at++) {
                GL15.glBindBuffer(BUFFERS[at][0], bound[at]);
            }
        }
    }
}
