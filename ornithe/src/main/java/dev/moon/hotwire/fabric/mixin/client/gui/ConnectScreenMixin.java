package dev.moon.hotwire.fabric.mixin.client.gui;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.moon.hotwire.fabric.HotwireClient;
import dev.moon.hotwire.fabric.ModViews;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.multiplayer.ConnectScreen;
import net.minecraft.client.options.ServerListEntry;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;

/**
 * Every way of joining makes this screen, the server list as much as a mod's own menu, and 1.8.9 connects as it is
 * made. So a held join leaves it waiting, and a new one takes its place once the mods are switched. The priority puts
 * the hold around what other mods do with the call, which may connect later and past it.
 */
@Mixin(value = ConnectScreen.class, priority = 1500)
public abstract class ConnectScreenMixin {
    @Shadow
    private boolean aborted;

    @Shadow
    @Final
    private @Nullable Screen parent;

    @Group(name = "profileBeforeJoin")
    @WrapOperation(method = "<init>(Lnet/minecraft/client/gui/screen/Screen;Lnet/minecraft/client/Minecraft;"
            + "Lnet/minecraft/client/options/ServerListEntry;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screen/menu/multiplayer/ConnectScreen;"
                    + "connect(Ljava/lang/String;I)V"))
    private void hotwire$switchProfileFirst(ConnectScreen screen, String host, int port, Operation<Void> connect,
            @Local(argsOnly = true) ServerListEntry server) {
        if (!HotwireClient.holdJoin(server.ip, () -> this.hotwire$joinNow(server), this::hotwire$goBack)) {
            connect.call(screen, host, port);
        }
    }

    @Unique
    private void hotwire$joinNow(ServerListEntry server) {
        if (!this.aborted) {
            ModViews.show(new ConnectScreen(this.parent, Minecraft.getInstance(), server));
        }
    }

    @Unique
    private void hotwire$goBack() {
        if (!this.aborted) {
            ModViews.show(this.parent);
        }
    }
}
