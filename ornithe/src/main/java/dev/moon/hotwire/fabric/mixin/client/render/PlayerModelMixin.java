package dev.moon.hotwire.fabric.mixin.client.render;

import dev.moon.hotwire.redefine.StartArguments;
import net.minecraft.client.render.model.entity.PlayerModel;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What a player model was built with is in none of its fields, and mods that change its parts (capes, ears) ask. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Inject(method = "<init>(FZ)V", at = @At("RETURN"), require = 0)
    private void hotwire$saveBuiltWith(float grown, boolean thinArms, CallbackInfo ci) {
        StartArguments.saveOf(this, Type.getInternalName(PlayerModel.class) + ".<init>(FZ)V", grown, thinArms);
    }
}
