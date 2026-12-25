package dev.moon.hotwire.fabric.mixin.osl;

import java.util.Map;
import net.ornithemc.osl.config.api.ConfigScope;
import net.ornithemc.osl.config.impl.ConfigManagerImpl;
import net.ornithemc.osl.config.impl.ScopedConfigManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ConfigManagerImpl.class, remap = false)
public interface ConfigManagerImplAccessor {
    @Accessor("MANAGERS")
    static Map<ConfigScope, ScopedConfigManager> hotwire$getManagers() {
        throw new AssertionError();
    }
}
