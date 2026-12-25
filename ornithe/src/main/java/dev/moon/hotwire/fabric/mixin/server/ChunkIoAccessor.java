package dev.moon.hotwire.fabric.mixin.server;

import java.util.List;
import net.minecraft.world.chunk.storage.io.ChunkIo;
import net.minecraft.world.chunk.storage.io.ChunkIoTask;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkIo.class)
public interface ChunkIoAccessor {
    @Accessor("registered")
    long hotwire$getRegistered();

    @Accessor("completed")
    long hotwire$getCompleted();

    @Accessor("tasks")
    List<ChunkIoTask> hotwire$getTasks();

    @Accessor("waiting")
    boolean hotwire$isWaiting();

    @Accessor("waiting")
    void hotwire$setWaiting(boolean waiting);
}
