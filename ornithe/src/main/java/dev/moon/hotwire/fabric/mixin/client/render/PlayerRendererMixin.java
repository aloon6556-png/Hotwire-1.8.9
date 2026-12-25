package dev.moon.hotwire.fabric.mixin.client.render;

import dev.moon.hotwire.redefine.StartArguments;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.PlayerRenderer;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Mods add their layers where a player renderer is built, and ask there for which arms it is. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(method = "<init>(Lnet/minecraft/client/render/entity/EntityRenderDispatcher;Z)V", at = @At("RETURN"),
            require = 0)
    private void hotwire$saveBuiltWith(EntityRenderDispatcher dispatcher, boolean thinArms, CallbackInfo ci) {
        StartArguments.saveOf(this, Type.getInternalName(PlayerRenderer.class) + ".<init>"
                + Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(EntityRenderDispatcher.class),
                Type.BOOLEAN_TYPE), dispatcher, thinArms);
    }
}
