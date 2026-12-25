package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.fabric.ModViews;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.pipeline.RenderTarget;
import net.minecraft.client.render.platform.GlStateManager;
import org.lwjgl.LWJGLException;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HoldFrame {
    private static final Logger LOGGER = LoggerFactory.getLogger(HoldFrame.class);
    private static final long EVERY_NANOS = 16_000_000L;
    private static final long SLOW_DRAW_NANOS = 250_000_000L;
    private static long drawnAt;

    private static volatile boolean failed;

    private static volatile boolean changed;

    private static volatile long stoppedAt;

    private static final ReentrantLock DRAWING = new ReentrantLock();

    private static final long STOP_WAIT_MILLIS = 8_000L;
    private static final long SLOW_STOP_MILLIS = 1_000L;

    private HoldFrame() {
    }

    public static void begin() {
        failed = changed;
        drawnAt = System.nanoTime();
        if (LOGGER.isDebugEnabled()) {
            String at = StackWalker.getInstance().walk(frames -> frames
                    .filter(frame -> !frame.getClassName().startsWith("dev.moon.hotwire.")).limit(8)
                    .map(frame -> frame.getClassName() + "." + frame.getMethodName())
                    .reduce("", (all, one) -> all.isEmpty() ? one : all + " < " + one));
            LOGGER.debug("[Hotwire] the hold took the game's thread at {}", at);
        }
    }

    public static boolean stopForHold() {
        changed = true;
        failed = true;
        if (stoppedAt == 0) {
            stoppedAt = System.nanoTime();
        }
        long began = System.nanoTime();
        try {
            if (!DRAWING.tryLock(STOP_WAIT_MILLIS, TimeUnit.MILLISECONDS)) {
                LOGGER.warn("[Hotwire] the held frame was still being drawn {} ms after the switch asked it to stop",
                        STOP_WAIT_MILLIS);
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        DRAWING.unlock();
        long waited = (System.nanoTime() - began) / 1_000_000;
        if (waited >= SLOW_STOP_MILLIS) {
            LOGGER.info("[Hotwire] the switch waited {} ms for the held frame being drawn to finish", waited);
        }
        return true;
    }

    public static void onGameTick() {
        if (changed) {
            changed = false;
            long since = stoppedAt;
            stoppedAt = 0;
            if (since != 0) {
                LOGGER.info("[Hotwire] the screen was drawn again {} ms after a switch's classes began to change",
                        (System.nanoTime() - since) / 1_000_000);
            }
        }
    }

    public static void drawIfDue() {
        if (failed || System.nanoTime() - drawnAt < EVERY_NANOS || !Minecraft.getInstance().isOnSameThread()) {
            return;
        }
        if (!DRAWING.tryLock()) {
            return;
        }
        drawnAt = System.nanoTime();
        try {
            if (failed) {
                return;
            }
            draw();
            long took = System.nanoTime() - drawnAt;

            if (took > SLOW_DRAW_NANOS) {
                failed = true;
                LOGGER.info("[Hotwire] the screen is not drawn for the rest of this hold: a frame took {} ms",
                        took / 1_000_000);
            }
        } catch (Exception | LinkageError e) {
            failed = true;
            LOGGER.info("[Hotwire] the screen is not drawn while the game is held", e);
        } finally {
            DRAWING.unlock();
        }
    }

    public static void freeIfDue() {
    }

    public static void freeAll() {
    }

    private static void draw() throws LWJGLException {
        if (!(ModViews.openScreen() instanceof RootScreen screen)) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        RenderTarget target = game.getRenderTarget();
        GlStateManager.pushMatrix();
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_COLOR_BUFFER_BIT);
        target.bindWrite(true);
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        game.gameRenderer.setupGuiState();
        try {
            screen.drawInHold();
        } finally {
            target.unbindWrite();
            GlStateManager.popMatrix();
        }
        GlStateManager.pushMatrix();
        target.draw(game.width, game.height);
        GlStateManager.popMatrix();
        // Only the picture: Display.update would also read the keyboard and mouse, in the middle of a switch.
        Display.swapBuffers();
    }
}
