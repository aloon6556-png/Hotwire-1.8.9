package dev.moon.hotwire.fabric.mixin.client.options;

import java.util.List;
import java.util.Set;
import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyBinding.class)
public interface KeyBindingAccessor {
    @Accessor("ALL")
    static List<KeyBinding> hotwire$getAll() {
        throw new AssertionError();
    }

    @Accessor("CATEGORIES")
    static Set<String> hotwire$getCategories() {
        throw new AssertionError();
    }
}
