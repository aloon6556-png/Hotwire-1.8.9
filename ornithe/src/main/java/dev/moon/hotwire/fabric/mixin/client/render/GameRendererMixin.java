package dev.moon.hotwire.fabric.mixin.client.render;

import dev.moon.hotwire.fabric.NoticeHud;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "render(FJ)V", at = @At("TAIL"), require = 0)
    private void hotwire$drawNotices(float partial, long began, CallbackInfo ci) {
        NoticeHud.drawIfAdded();
    }
}
