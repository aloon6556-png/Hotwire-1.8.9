package dev.moon.hotwire.fabric.registration;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The work that waits for a thread of the game's. 1.8.9 runs what {@code executeTask} is given while it holds the lock
 * of its own queue, so a thread parked in there would stop every other thread that hands the game work. These queues
 * are run out before a frame and before a server tick instead, with no lock held.
 */
public final class FrameEdge {
    private static final Logger LOGGER = LoggerFactory.getLogger(FrameEdge.class);
    private static final FrameEdge GAME = new FrameEdge();
    private static final FrameEdge SERVER = new FrameEdge();

    private final Queue<Runnable> waiting = new ConcurrentLinkedQueue<>();
    private boolean running;

    private FrameEdge() {
    }

    /** Runs the work now on the game thread, or before the next frame from anywhere else. */
    public static void execute(Runnable work) {
        Minecraft game = Minecraft.getInstance();
        if (game != null && game.isOnSameThread() && !GAME.running) {
            work.run();
        } else {
            GAME.waiting.add(work);
        }
    }

    /** Runs the work before the next frame, also when asked on the game thread. */
    public static void runSoon(Runnable work) {
        GAME.waiting.add(work);
    }

    /** Runs the work before the server's next tick. */
    public static void runOnServer(Runnable work) {
        SERVER.waiting.add(work);
    }

    public static void onFrame() {
        GAME.runWaiting();
    }

    public static void onServerTick() {
        SERVER.runWaiting();
    }

    // Work that hands on more work has it run a frame later, so this ends.
    @SuppressWarnings("checkstyle:IllegalCatch")
    private void runWaiting() {
        if (this.running) {
            return;
        }
        this.running = true;
        try {
            for (int left = this.waiting.size(); left > 0; left--) {
                Runnable work = this.waiting.poll();
                if (work == null) {
                    return;
                }
                try {
                    work.run();
                } catch (RuntimeException | LinkageError e) {
                    LOGGER.error("[Hotwire] work handed to the game threw", e);
                }
            }
        } finally {
            this.running = false;
        }
    }
}
