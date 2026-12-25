package dev.moon.hotwire.fabric.mixin.server;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.moon.hotwire.concurrent.Tasks;
import dev.moon.hotwire.engine.CrashGuard;
import dev.moon.hotwire.switching.CrashPolicy;
import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.FutureTask;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Group(name = "catchTickThrow")
    @WrapOperation(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;tick()V"))
    @SuppressWarnings("checkstyle:IllegalCatch")
    private void hotwire$catchTickThrow(MinecraftServer server, Operation<Void> original) {
        try {
            original.call(server);
        } catch (RuntimeException | Error e) {
            if (!CrashGuard.handle(e, CrashPolicy.Site.SERVER_TICK)) {
                throw e;
            }
        }
    }

    // What was handed to the server once it no longer ticked: whoever waits for it would wait for ever.
    @Group(name = "runWhatIsLeft")
    @Inject(method = "exit", at = @At("HEAD"))
    private void hotwire$runWhatIsLeft(CallbackInfo ci) {
        Queue<FutureTask<?>> pending = ((MinecraftServerAccessor) this).hotwire$getPendingEvents();
        Queue<Runnable> left = new ArrayDeque<>();
        synchronized (pending) {
            left.addAll(pending);
            pending.clear();
        }
        Tasks.runLeft(left);
    }
}
