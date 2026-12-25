package dev.moon.hotwire.fabric.mixin.client.network;

import dev.moon.hotwire.fabric.WorldCloseNotice;
import dev.moon.hotwire.fabric.registration.LoginMoment;
import dev.moon.hotwire.fabric.registration.WorldSetMoment;
import dev.moon.hotwire.redefine.StartArguments;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.LoginS2CPacket;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Group(name = "forgetLogin")
    @Inject(method = "closeWorld", at = @At("HEAD"))
    private void hotwire$forgetLogin(CallbackInfo ci) {
        WorldSetMoment.forget();
        StartArguments.forget(LoginMoment.KEY);
    }

    @Group(name = "saveLogin")
    @Inject(method = "handleLogin", at = @At("RETURN"))
    private void hotwire$saveLogin(LoginS2CPacket packet, CallbackInfo ci) {
        StartArguments.save(LoginMoment.KEY, packet);
    }

    @Inject(method = "onDisconnect", at = @At("HEAD"), require = 0)
    private void hotwire$onDisconnect(Text reason, CallbackInfo ci) {
        WorldCloseNotice.onDisconnect(reason.getString());
    }
}
