package dev.moon.hotwire.fabric.mixin.client.resource;

import net.minecraft.client.resource.language.LanguageManager;
import net.minecraft.client.resource.language.Locale;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LanguageManager.class)
public interface LanguageManagerAccessor {
    @Accessor("LOCALE")
    static Locale hotwire$getLocale() {
        throw new AssertionError();
    }
}
