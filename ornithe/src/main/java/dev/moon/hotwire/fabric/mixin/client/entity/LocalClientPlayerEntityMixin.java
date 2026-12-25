package dev.moon.hotwire.fabric.mixin.client.entity;

import dev.moon.hotwire.fabric.HotwireCommands;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalClientPlayerEntity.class)
public abstract class LocalClientPlayerEntityMixin {
    // 1.8.9 has no commands of the client's own: what is typed goes to the server from here.
    @Group(name = "takeCommand")
    @Inject(method = "sendChat", at = @At("HEAD"), cancellable = true)
    private void hotwire$takeCommand(String message, CallbackInfo ci) {
        if (HotwireCommands.isTaken(message)) {
            ci.cancel();
        }
    }
}
