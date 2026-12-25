package dev.moon.hotwire.fabric.mixin.util;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.util.TypeInstanceMultiMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// 1.8.9: the client and the world's own server share this list without a lock, and the server adds to it just as a
// world opens. A chunk that the client makes at that moment throws and stays empty.
@Mixin(TypeInstanceMultiMap.class)
public abstract class TypeInstanceMultiMapMixin {
    @Shadow
    @Final
    @Mutable
    private static Set<Class<?>> ALL_TYPES;

    @Inject(method = "<clinit>", at = @At("TAIL"), require = 0)
    private static void hotwire$shareTypes(CallbackInfo ci) {
        ALL_TYPES = ConcurrentHashMap.newKeySet();
    }
}
