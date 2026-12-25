package dev.moon.hotwire.fabric.mixin.server;

import com.llamalad7.mixinextras.sugar.Local;
import dev.moon.hotwire.engine.CrashGuard;
import dev.moon.hotwire.switching.CrashPolicy;
import net.minecraft.server.entity.living.player.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
    @Inject(method = "tickPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/crash/CrashReport;of"
            + "(Ljava/lang/Throwable;Ljava/lang/String;)Lnet/minecraft/util/crash/CrashReport;"), cancellable = true,
            require = 0)
    private void hotwire$catchPlayerThrow(CallbackInfo ci, @Local Throwable thrown) {
        if (CrashGuard.handle(thrown, CrashPolicy.Site.PLAYER)) {
            ci.cancel();
        }
    }
}
