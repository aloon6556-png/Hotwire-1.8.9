package dev.moon.hotwire.fabric.mixin.features.compat.oneconfig.ui;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.moon.hotwire.fabric.screen.OneConfigTools;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/** Names the tool of Hotwire's that is shown in OneConfig's header, in place of "Add mods". */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.internal.ui.components.HeaderKt", remap = false)
public abstract class OneConfigHeaderMixin {
    @ModifyExpressionValue(method = "headerTitle(Landroidx/navigation/NavBackStackEntry;)"
            + "Lorg/polyfrost/oneconfig/internal/ui/components/HeaderTitle;",
            at = @At(value = "INVOKE", target = "Lorg/polyfrost/oneconfig/internal/ui/components/I18nKt;translated("
                    + "Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", ordinal = 0),
            slice = @Slice(from = @At(value = "CONSTANT",
                    args = "stringValue=oneconfig.page.hotwire.add_mods")), require = 0)
    private static String hotwire$nameTool(String usual) {
        return OneConfigTools.findTitle(usual);
    }
}
