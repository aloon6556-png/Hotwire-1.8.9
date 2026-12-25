package dev.moon.hotwire.fabric.mixin.osl;

import net.ornithemc.osl.config.api.ConfigManager;
import net.ornithemc.osl.config.api.config.Config;
import net.ornithemc.osl.config.impl.ScopedConfigManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ConfigManager.class, priority = 900, remap = false)
public abstract class ConfigManagerMixin {
    // Ahead of OneConfig's hook, which makes a mod's page of settings here from the options that are loaded by then.
    @Inject(method = "register", at = @At("HEAD"), require = 0)
    private static void hotwire$registerFirst(Config config, CallbackInfo ci) {
        ScopedConfigManager manager = ConfigManagerImplAccessor.hotwire$getManagers().get(config.getScope());
        if (manager != null) {
            manager.register(config);
        }
    }
}
