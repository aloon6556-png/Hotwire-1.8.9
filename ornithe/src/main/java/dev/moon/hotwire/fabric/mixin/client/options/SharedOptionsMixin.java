package dev.moon.hotwire.fabric.mixin.client.options;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.moon.hotwire.fabric.version.SharedOptions;
import java.io.File;
import java.util.List;
import net.minecraft.client.options.GameOptions;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.8.9: goes in last, so it reads the file before every other hook of a save and sees what they made of it. */
@Mixin(value = GameOptions.class, priority = 2000)
public abstract class SharedOptionsMixin {
    @Shadow
    private File file;

    @Unique
    private @Nullable List<String> hotwire$before;

    @Inject(method = "save", at = @At("HEAD"), require = 0)
    private void hotwire$readBeforeSave(CallbackInfo ci) {
        this.hotwire$before = SharedOptions.beginSave(this.file.toPath());
    }

    @Inject(method = "save", at = @At("RETURN"), require = 0)
    private void hotwire$writeForNewer(CallbackInfo ci) {
        List<String> before = this.hotwire$before;
        this.hotwire$before = null;
        SharedOptions.endSave(this.file.toPath(), before);
    }

    @Inject(method = "load", at = @At("HEAD"), require = 0)
    private void hotwire$lookAhead(CallbackInfo ci) {
        SharedOptions.beginLoad(this.file.toPath());
    }

    @ModifyExpressionValue(method = "load", at = @At(value = "INVOKE",
            target = "Ljava/io/BufferedReader;readLine()Ljava/lang/String;", remap = false), require = 0)
    private @Nullable String hotwire$readNewer(@Nullable String line) {
        return SharedOptions.readLine(line);
    }
}
