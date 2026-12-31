package dev.moon.hotwire.fabric.mixin.features.compat.oneconfig.ui;

import dev.moon.hotwire.fabric.screen.OneConfigTools;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the tool that was asked for in place of OneConfig's page for adding mods. */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.internal.ui.screens.HotwireAddKt", remap = false)
public abstract class OneConfigAddPageMixin {
    @Inject(method = "HotwireAdd(Lkotlinx/coroutines/CoroutineDispatcher;Landroidx/compose/runtime/Composer;II)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void hotwire$drawTool(@Coerce Object dispatcher, @Coerce Object composer, int changed, int defaults,
            CallbackInfo ci) {
        if (OneConfigTools.draw(composer)) {
            ci.cancel();
        }
    }
}
