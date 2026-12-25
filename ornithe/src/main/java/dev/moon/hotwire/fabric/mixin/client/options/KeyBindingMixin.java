package dev.moon.hotwire.fabric.mixin.client.options;

import dev.moon.hotwire.fabric.OpenKey;
import dev.moon.hotwire.fabric.registration.KeyBindingRecorder;
import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyBinding.class)
public abstract class KeyBindingMixin {
    // The game takes a key's presses from its making on, so a mod's key counts from here, however it is listed.
    @Group(name = "record")
    @Inject(method = "<init>", at = @At("RETURN"))
    private void hotwire$record(String name, int keyCode, String category, CallbackInfo ci) {
        KeyBindingRecorder.onMade((KeyBinding) (Object) this);
    }

    // The game counts a press for one binding of each key only, so Hotwire's own may not be the one it was for.
    @Group(name = "pressInWorld")
    @Inject(method = "click", at = @At("HEAD"))
    private static void hotwire$pressInWorld(int keyCode, CallbackInfo ci) {
        OpenKey.pressInWorld(key -> key.getKeyCode() == keyCode);
        OpenKey.pressHotkey(keyCode);
    }

    @Group(name = "onPressed")
    @Inject(method = "click", at = @At("TAIL"))
    private static void hotwire$onPressed(int keyCode, CallbackInfo ci) {
        OpenKey.onPressed();
    }
}
