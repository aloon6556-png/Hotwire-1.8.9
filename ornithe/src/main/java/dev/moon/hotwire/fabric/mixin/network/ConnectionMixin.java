package dev.moon.hotwire.fabric.mixin.network;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.moon.hotwire.fabric.WorldCloseNotice;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.local.LocalChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.NetworkProtocol;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Unique
    private static final long SET_UP_MILLIS = 1000;

    @Shadow
    private Channel channel;

    // A connect counts as done before Netty's thread tells the connection of it. The thread that waited for it then
    // sends while the connection is still being set up, and 1.8.9 has no lock between the two: about one join in a
    // hundred hangs at "logging in", as the connection never reads again, or fails. So it waits for the set-up as well.
    @ModifyExpressionValue(method = "connect", at = @At(value = "INVOKE",
            target = "Lio/netty/channel/ChannelFuture;syncUninterruptibly()Lio/netty/channel/ChannelFuture;",
            remap = false), require = 0)
    private static ChannelFuture hotwire$awaitSetUp(ChannelFuture connected) {
        connected.channel().eventLoop().submit(() -> { }).awaitUninterruptibly(SET_UP_MILLIS);
        return connected;
    }

    // 1.8.9 stops the reading on the thread that sends and starts it again on Netty's. The newer Netty that comes with
    // OneClient's mods hands the stop to its own thread, where it can come in after the start: then nothing is read
    // though the setting says so, and a host drops its guest after 30 s. So it is asked to read once more, after the
    // step under way: the listener of the new protocol is only set next. A world's own connection has no such stop, and
    // would read the next packet right here.
    @Inject(method = "setProtocol", at = @At("TAIL"), require = 0)
    private void hotwire$readOn(NetworkProtocol protocol, CallbackInfo ci) {
        Channel channel = this.channel;
        if (!(channel instanceof LocalChannel)) {
            channel.eventLoop().execute(channel::read);
        }
    }

    @Inject(method = "exceptionCaught", at = @At("HEAD"), require = 0)
    private void hotwire$onExceptionCaught(ChannelHandlerContext context, Throwable thrown, CallbackInfo ci) {
        WorldCloseNotice.noteThrown(thrown);
    }
}
