package dev.moon.hotwire.fabric.mixin.osl;

import dev.moon.hotwire.fabric.GameParts;
import java.util.List;
import net.ornithemc.osl.resource.loader.api.resource.pack.ResourcePack;
import net.ornithemc.osl.resource.loader.impl.resource.repository.BundledModResourcePacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = BundledModResourcePacks.class, remap = false)
public abstract class BundledModResourcePacksMixin {
    // Inside Ornithe's one pack of all mods, as a pack of its own would be a line in the player's list of packs.
    @Group(name = "addHiddenPacks")
    @ModifyArg(method = "loadResourcePacks", at = @At(value = "INVOKE", target = "Lnet/ornithemc/osl/resource/loader/"
            + "impl/resource/pack/BuiltInModResourcesPack;<init>(Ljava/util/List;)V"))
    private List<ResourcePack> hotwire$addHiddenPacks(List<ResourcePack> packs) {
        return GameParts.getPacks().addHidden(packs);
    }
}
