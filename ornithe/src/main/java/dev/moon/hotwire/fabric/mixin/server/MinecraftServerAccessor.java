package dev.moon.hotwire.fabric.mixin.server;

import java.util.Queue;
import java.util.concurrent.FutureTask;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MinecraftServer.class)
public interface MinecraftServerAccessor {
    @Accessor("pendingEvents")
    Queue<FutureTask<?>> hotwire$getPendingEvents();

    // Its own getter is only in the server that is run without a client.
    @Accessor("thread")
    @Nullable Thread hotwire$getThread();
}
