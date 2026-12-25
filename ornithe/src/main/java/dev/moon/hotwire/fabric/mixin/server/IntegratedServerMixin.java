package dev.moon.hotwire.fabric.mixin.server;

import dev.moon.hotwire.fabric.registration.FrameEdge;
import dev.moon.hotwire.fabric.registration.GameHold;
import net.minecraft.server.integrated.IntegratedServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
    // Also while the game is paused, when the server ticks without its worlds.
    @Group(name = "edgeOfTick")
    @Inject(method = "tick", at = @At("HEAD"))
    private void hotwire$edgeOfTick(CallbackInfo ci) {
        FrameEdge.onServerTick();
    }

    @Group(name = "releaseServer")
    @Inject(method = "stop", at = @At("HEAD"))
    private void hotwire$releaseServer(CallbackInfo ci) {
        GameHold.onServerHalting();
    }

    @Group(name = "edgeOfEnd")
    @Inject(method = "shutdown", at = @At("HEAD"))
    private void hotwire$edgeOfEnd(CallbackInfo ci) {
        FrameEdge.onServerTick();
    }
}
