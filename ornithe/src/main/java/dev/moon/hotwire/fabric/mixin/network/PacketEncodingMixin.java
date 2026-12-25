package dev.moon.hotwire.fabric.mixin.network;

import dev.moon.hotwire.redefine.Tripwire;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.PacketEncoder;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PacketEncoder.class)
public abstract class PacketEncodingMixin {
    private static final String ENCODE = "encode(Lio/netty/channel/ChannelHandlerContext;"
            + "Lnet/minecraft/network/packet/Packet;Lio/netty/buffer/ByteBuf;)V";

    @Inject(method = ENCODE, at = @At("HEAD"), require = 0)
    private void hotwire$noteSending(ChannelHandlerContext context, Packet<?> packet, ByteBuf out,
            CallbackInfo info) {
        Tripwire.noteSending(packet.getClass().getName());
    }

    @Inject(method = ENCODE, at = @At("RETURN"), require = 0)
    private void hotwire$forgetSending(ChannelHandlerContext context, Packet<?> packet, ByteBuf out,
            CallbackInfo info) {
        Tripwire.noteSending(null);
    }
}
