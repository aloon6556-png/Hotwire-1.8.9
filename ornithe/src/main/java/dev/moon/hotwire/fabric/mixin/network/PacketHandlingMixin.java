package dev.moon.hotwire.fabric.mixin.network;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.moon.hotwire.engine.CrashGuard;
import dev.moon.hotwire.switching.CrashPolicy;
import net.minecraft.network.handler.PacketHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.network.handler.ServerPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The task a packet is handled in on the game's thread, a class without a name in the game's source: the mappings
// number those. 1.8.9 logs what it throws and goes on.
@Mixin(targets = "net.minecraft.network.PacketUtils$48215440")
public abstract class PacketHandlingMixin {
    @WrapOperation(method = "run", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/packet/Packet;handle(Lnet/minecraft/network/handler/PacketHandler;)V"),
            require = 0)
    @SuppressWarnings("checkstyle:IllegalCatch")
    private void hotwire$catchPacketThrow(Packet<?> packet, PacketHandler listener, Operation<Void> original) {
        try {
            original.call(packet, listener);
        } catch (RuntimeException | Error e) {
            if (listener instanceof ServerPlayNetworkHandler || !CrashGuard.handleLogged(e, CrashPolicy.Site.PACKET)) {
                throw e;
            }
        }
    }
}
