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

/**
 * Puts "Delete" beside "Clear" in the bar for the picked mods on OneConfig's page for Hotwire. The bar is named with
 * its whole descriptor: a OneConfig with another one gets no button, where a name alone would be an error.
 */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.internal.ui.screens.HotwireKt", remap = false)
public abstract class OneConfigSwitchBarMixin {
    // OneConfig 1.13.0.
    private static final String BAR = "SwitchBar(Lorg/polyfrost/oneconfig/internal/ui/api/HotwireBridge;"
            + "Ljava/util/List;Lkotlin/jvm/functions/Function1;Landroidx/compose/ui/Modifier;"
            + "Landroidx/compose/runtime/Composer;II)V";

    // OneConfig 1.12.1.
    private static final String OLD_BAR = "SwitchBar(Lorg/polyfrost/oneconfig/internal/ui/api/HotwireBridge;"
            + "Ljava/util/List;Landroidx/compose/ui/Modifier;Lkotlin/jvm/functions/Function1;"
            + "Landroidx/compose/runtime/Composer;II)V";

    // A pattern, as Mixin takes no name with a "-" in it, such as Kotlin's "TextButton-ReN1IOk". The first is "Clear".
    private static final String BUTTON = "/^TextButton-/";

    // The question stands beside OneConfig's own one, as in the row it would move the buttons.
    private static final String QUESTION = "/^SwitchBar\\$lambda\\$10$/";

    @Inject(method = BAR, at = @At(value = "INVOKE", target = BUTTON, ordinal = 0, shift = At.Shift.AFTER),
            require = 0)
    private static void hotwire$addDelete(@Coerce Object bridge, List<?> picked, Function1<Object, Object> onDeselect,
            @Coerce Object modifier, @Coerce Object composer, int changed, int defaults, CallbackInfo ci) {
        OneConfigDelete.show(picked, onDeselect, composer);
    }

    @Inject(method = BAR, at = @At(value = "INVOKE", target = QUESTION, ordinal = 0), require = 0)
    private static void hotwire$addQuestion(@Coerce Object bridge, List<?> picked,
            Function1<Object, Object> onDeselect, @Coerce Object modifier, @Coerce Object composer, int changed,
            int defaults, CallbackInfo ci) {
        OneConfigDelete.ask(composer);
    }

    @Inject(method = OLD_BAR, at = @At(value = "INVOKE", target = BUTTON, ordinal = 0, shift = At.Shift.AFTER),
            require = 0)
    private static void hotwire$addDeleteToOld(@Coerce Object bridge, List<?> picked, @Coerce Object modifier,
            Function1<Object, Object> onDeselect, @Coerce Object composer, int changed, int defaults,
            CallbackInfo ci) {
        OneConfigDelete.show(picked, onDeselect, composer);
    }

    @Inject(method = OLD_BAR, at = @At(value = "INVOKE", target = QUESTION, ordinal = 0), require = 0)
    private static void hotwire$addQuestionToOld(@Coerce Object bridge, List<?> picked, @Coerce Object modifier,
            Function1<Object, Object> onDeselect, @Coerce Object composer, int changed, int defaults,
            CallbackInfo ci) {
        OneConfigDelete.ask(composer);
    }
}
