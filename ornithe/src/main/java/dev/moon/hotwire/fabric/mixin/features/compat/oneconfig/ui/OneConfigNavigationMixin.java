package dev.moon.hotwire.fabric.mixin.features.compat.oneconfig.ui;

import dev.moon.hotwire.fabric.screen.OneConfigTools;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells when OneConfig's menu goes to its page for adding mods by itself, which is no tool of Hotwire's then. */
@Pseudo
@Mixin(targets = "org.polyfrost.oneconfig.internal.ui.shell.ShellNavigation", remap = false)
public abstract class OneConfigNavigationMixin {
    @Inject(method = "navigate(Ljava/lang/Object;ZZ)V", at = @At("HEAD"), require = 0)
    private void hotwire$noteRoute(Object route, boolean clears, boolean instant, CallbackInfo ci) {
        OneConfigTools.onNavigate(route);
    }
}
