package dev.moon.hotwire.fabric.mixin.client.resource;

import dev.moon.hotwire.fabric.registration.PackIcons;
import java.awt.image.BufferedImage;
import java.io.File;
import net.minecraft.client.resource.pack.ResourcePacks;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ResourcePacks.UnopenedPack.class)
public abstract class UnopenedPackMixin {
    @Shadow
    @Final
    private File file;

    @ModifyArg(method = "bindIcon", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/texture/"
            + "DynamicTexture;<init>(Ljava/awt/image/BufferedImage;)V"), require = 0)
    private BufferedImage hotwire$readMissingIcon(@Nullable BufferedImage icon) {
        return icon != null ? icon : PackIcons.read(this.file);
    }
}
