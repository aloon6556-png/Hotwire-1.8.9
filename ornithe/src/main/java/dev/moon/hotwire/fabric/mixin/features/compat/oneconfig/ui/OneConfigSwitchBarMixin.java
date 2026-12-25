package dev.moon.hotwire.fabric.mixin.features.compat.oneconfig.ui;

import dev.moon.hotwire.fabric.screen.OneConfigDelete;
import java.util.List;
import kotlin.jvm.functions.Function1;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts "Delete" beside "Clear" in the bar for the picked mods on OneConfig's page for Hotwire. */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.internal.ui.screens.HotwireKt", remap = false)
public abstract class OneConfigSwitchBarMixin {
    // A pattern, as Mixin takes no name with a "-" in it, such as Kotlin's "TextButton-ReN1IOk". The first is "Clear".
    @Inject(method = "SwitchBar", at = @At(value = "INVOKE", target = "/^TextButton-/", ordinal = 0,
            shift = At.Shift.AFTER), require = 0)
    private static void hotwire$addDelete(@Coerce Object bridge, List<?> picked, @Coerce Object modifier,
            Function1<Object, Object> onDeselect, @Coerce Object composer, int changed, int defaults,
            CallbackInfo ci) {
        OneConfigDelete.show(picked, onDeselect, composer);
    }

    // The question stands beside OneConfig's own one, as in the row it would move the buttons.
    @Inject(method = "SwitchBar", at = @At(value = "INVOKE", target = "/^SwitchBar\\$lambda\\$10$/", ordinal = 0),
            require = 0)
    private static void hotwire$addQuestion(@Coerce Object bridge, List<?> picked, @Coerce Object modifier,
            Function1<Object, Object> onDeselect, @Coerce Object composer, int changed, int defaults,
            CallbackInfo ci) {
        OneConfigDelete.ask(composer);
    }
}
