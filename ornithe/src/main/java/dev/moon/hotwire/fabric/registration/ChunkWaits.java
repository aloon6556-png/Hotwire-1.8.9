package dev.moon.hotwire.fabric.registration;

import dev.moon.hotwire.fabric.mixin.server.ChunkIoAccessor;
import dev.moon.hotwire.fabric.mixin.world.AnvilChunkStorageAccessor;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.locks.LockSupport;
import java.util.function.IntSupplier;
import net.minecraft.world.chunk.storage.io.ChunkIo;
import net.minecraft.world.chunk.storage.io.ChunkIoTask;

/** The chunk saves on their way to the disk, which 1.8.9 writes on one thread for every world. */
final class ChunkWaits {
    private ChunkWaits() {
    }

    static int countWriting() {
        ChunkIoAccessor io = (ChunkIoAccessor) ChunkIo.getInstance();
        if (io.hotwire$getRegistered() <= io.hotwire$getCompleted()) {
            return 0;
        }
        List<ChunkIoTask> worlds = io.hotwire$getTasks();
        int chunks = 1;
        synchronized (worlds) {
            for (ChunkIoTask world : worlds) {
                if ((Object) world instanceof AnvilChunkStorageAccessor storage) {
                    chunks += storage.hotwire$getSaveQueue().size();
                }
            }
        }
        return chunks;
    }

    // The game's thread for this rests after each chunk unless someone waits, and a new world has hundreds of them.
    static boolean awaitWrites(IntSupplier writing, Duration still, Duration longest) {
        if (writing.getAsInt() == 0) {
            return true;
        }
        ChunkIoAccessor io = (ChunkIoAccessor) ChunkIo.getInstance();
        boolean waited = io.hotwire$isWaiting();
        io.hotwire$setWaiting(true);
        try {
            return awaitNone(writing, still, longest);
        } finally {
            io.hotwire$setWaiting(waited);
        }
    }

    private static boolean awaitNone(IntSupplier writing, Duration still, Duration longest) {
        long began = System.nanoTime();
        long fell = began;
        int least = Integer.MAX_VALUE;
        for (int left = writing.getAsInt(); left > 0; left = writing.getAsInt()) {
            long now = System.nanoTime();
            if (left < least) {
                least = left;
                fell = now;
            }
            if (now - fell > still.toNanos() || now - began > longest.toNanos()) {
                return false;
            }

            LockSupport.parkNanos(1_000_000L);
        }
        return true;
    }
}
