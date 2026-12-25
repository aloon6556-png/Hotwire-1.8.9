package dev.moon.hotwire.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.moon.hotwire.fabric.version.FrameLimit;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Lifts the frame limit while the FPS test runs, also the one of another mod: Dynamic FPS holds the game at 15 frames
 * once nobody has moved for five minutes, as the test asks for. An injection at the end of the method wouldn't see
 * that, since such a mod leaves the method at its start.
 */
@Mixin(value = Minecraft.class, priority = 10_000)
public abstract class FrameLimitMixin {
    @WrapMethod(method = "getMaxFramerate", require = 0)
    private int hotwire$lift(Operation<Integer> original) {
        return FrameLimit.apply(original.call());
    }
}
