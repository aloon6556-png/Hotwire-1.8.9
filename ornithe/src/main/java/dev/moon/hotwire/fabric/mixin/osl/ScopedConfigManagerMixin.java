package dev.moon.hotwire.fabric.mixin.osl;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import net.ornithemc.osl.config.api.LoadingPhase;
import net.ornithemc.osl.config.api.config.Config;
import net.ornithemc.osl.config.impl.ScopedConfigManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Loads the options of a mod that is added to a running game: the library's own two moments for that are over. */
@Mixin(value = ScopedConfigManager.class, remap = false)
public abstract class ScopedConfigManagerMixin {
    @Unique
    private final Set<LoadingPhase> hotwire$passed = EnumSet.noneOf(LoadingPhase.class);

    @Shadow
    public abstract Collection<Config> getConfigs();

    @Shadow
    protected abstract void guardRead(Config config);

    @Inject(method = "load", at = @At("HEAD"), require = 0)
    private void hotwire$notePhase(LoadingPhase phase, CallbackInfo ci) {
        this.hotwire$passed.add(phase);
    }

    @WrapMethod(method = "register", require = 0)
    private void hotwire$loadLate(Config config, Operation<Void> original) {
        boolean isNew = !this.getConfigs().contains(config);
        original.call(config);
        if (isNew && this.hotwire$passed.contains(config.getLoadingPhase())) {
            config.load();
            config.resetAll();
            this.guardRead(config);
        }
    }
}
