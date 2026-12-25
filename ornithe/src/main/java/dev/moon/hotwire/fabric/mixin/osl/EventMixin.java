package dev.moon.hotwire.fabric.mixin.osl;

import dev.moon.hotwire.fabric.registration.EventRecorder;
import net.ornithemc.osl.core.api.events.Event;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Event.class, remap = false)
public abstract class EventMixin {
    @Group(name = "record")
    @Inject(method = "register", at = @At("RETURN"))
    private void hotwire$record(Object listener, CallbackInfo ci) {
        EventRecorder.onAdded(this, listener);
    }
}
