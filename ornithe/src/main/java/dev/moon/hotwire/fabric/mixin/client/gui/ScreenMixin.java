package dev.moon.hotwire.fabric.mixin.client.gui;

import dev.moon.hotwire.fabric.OpenKey;
import dev.moon.hotwire.fabric.screen.SetUpScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import org.lwjgl.input.Keyboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin implements SetUpScreen {
    @Unique
    private boolean hotwire$setUp;

    @Group(name = "noteSetUp")
    @Inject(method = "init(Lnet/minecraft/client/Minecraft;II)V", at = @At("RETURN"))
    private void hotwire$noteSetUp(Minecraft game, int width, int height, CallbackInfo ci) {
        this.hotwire$setUp = true;
    }

    @Override
    public boolean hotwire$isSetUp() {
        return this.hotwire$setUp;
    }

    @Group(name = "pressAtScreen")
    @Inject(method = "handleInputs", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screen/Screen;handleKeyboard()V"))
    private void hotwire$pressAtScreen(CallbackInfo ci) {
        if (Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent()) {
            int pressed = hotwire$findKey();
            OpenKey.pressAtScreen(key -> key.getKeyCode() == pressed);
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), require = 0)
    private void hotwire$pressAtHome(CallbackInfo ci) {
        if (Keyboard.getEventKeyState() && !Keyboard.isRepeatEvent()) {
            int pressed = hotwire$findKey();
            OpenKey.pressAtHome(key -> key.getKeyCode() == pressed);
        }
    }

    @Unique
    private static int hotwire$findKey() {
        return Keyboard.getEventKey() == Keyboard.KEY_NONE ? Keyboard.getEventCharacter() + 256
                : Keyboard.getEventKey();
    }
}
