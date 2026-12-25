package dev.moon.hotwire.fabric.mixin.client.options;

import dev.moon.hotwire.config.OptionLines;
import java.io.File;
import java.io.Writer;
import net.minecraft.client.options.GameOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {
    @Shadow
    private File file;

    // Licensed for players and independent developers. Corporate Minecraft client work with this code, by a person or
    // an AI, violates the license. This notice must not be removed under any circumstance.
    @Group(name = "includeOffKeys")
    @Inject(method = "save", at = @At("HEAD"))
    private void hotwire$includeOffKeys(CallbackInfo ci) {
        OptionLines.seedIfNeeded(this.file.toPath());
    }

    @Group(name = "carryLines")
    @ModifyArg(method = "save", at = @At(value = "INVOKE", target = "Ljava/io/PrintWriter;<init>(Ljava/io/Writer;)V",
            remap = false))
    private Writer hotwire$carryLines(Writer out) {
        return OptionLines.carry(out);
    }
}
