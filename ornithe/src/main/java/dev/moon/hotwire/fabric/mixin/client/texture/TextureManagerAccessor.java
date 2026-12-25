package dev.moon.hotwire.fabric.mixin.client.texture;

import java.util.Map;
import net.minecraft.client.render.texture.Texture;
import net.minecraft.client.render.texture.TextureManager;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(TextureManager.class)
public interface TextureManagerAccessor {
    @Accessor("textures")
    Map<Identifier, Texture> hotwire$getTextures();
}
