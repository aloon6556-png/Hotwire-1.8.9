package dev.moon.hotwire.fabric.mixin.client.resource;

import java.util.Map;
import net.minecraft.client.resource.language.Locale;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Locale.class)
public interface LocaleAccessor {
    @Accessor("translations")
    Map<String, String> hotwire$getTranslations();
}
