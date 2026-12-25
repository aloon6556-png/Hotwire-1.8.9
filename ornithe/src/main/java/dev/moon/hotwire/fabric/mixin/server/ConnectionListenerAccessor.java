package dev.moon.hotwire.fabric.mixin.server;

import java.util.List;
import net.minecraft.network.Connection;
import net.minecraft.server.network.ConnectionListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ConnectionListener.class)
public interface ConnectionListenerAccessor {
    @Accessor("connections")
    List<Connection> hotwire$getConnections();
}
