package dev.moon.hotwire.fabric.mixin.features.compat.oneconfig.ui;

import dev.moon.hotwire.fabric.screen.OneConfigTiles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts Hotwire's tools at the top of OneConfig's page for it, as the first line of the page's column. */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.internal.ui.screens.HotwireKt", remap = false)
public abstract class OneConfigPageMixin {
    @Inject(method = "Hotwire(Landroidx/compose/runtime/Composer;I)V", at = @At(value = "FIELD",
            target = "Landroidx/compose/foundation/layout/ColumnScopeInstance;INSTANCE:"
                    + "Landroidx/compose/foundation/layout/ColumnScopeInstance;", ordinal = 0), require = 0)
    private static void hotwire$addTiles(@Coerce Object composer, int changed, CallbackInfo ci) {
        OneConfigTiles.show(composer);
    }
}
