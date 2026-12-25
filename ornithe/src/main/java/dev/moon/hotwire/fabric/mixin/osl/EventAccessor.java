package dev.moon.hotwire.fabric.mixin.osl;

import java.util.List;
import java.util.function.Function;
import net.ornithemc.osl.core.api.events.Event;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = Event.class, remap = false)
public interface EventAccessor {
    @Accessor("listeners")
    List<Object> hotwire$getListeners();

    @Accessor("invokerFactory")
    Function<List<Object>, Object> hotwire$getInvokerFactory();

    @Accessor("invoker")
    @Nullable Object hotwire$getInvoker();

    @Accessor("invoker")
    void hotwire$setInvoker(@Nullable Object invoker);
}
