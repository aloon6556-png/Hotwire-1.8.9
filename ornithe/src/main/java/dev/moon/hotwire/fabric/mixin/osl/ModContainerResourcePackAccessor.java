package dev.moon.hotwire.fabric.mixin.osl;

import net.fabricmc.loader.api.ModContainer;
import net.ornithemc.osl.resource.loader.impl.resource.pack.ModContainerResourcePack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ModContainerResourcePack.class, remap = false)
public interface ModContainerResourcePackAccessor {
    @Accessor("mod")
    ModContainer hotwire$getMod();

    @Accessor("directory")
    String hotwire$getDirectory();
}
