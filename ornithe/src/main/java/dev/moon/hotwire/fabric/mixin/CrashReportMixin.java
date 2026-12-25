package dev.moon.hotwire.fabric.mixin;

import dev.moon.hotwire.engine.AntiCrashOffer;
import dev.moon.hotwire.fabric.CrashReports;
import dev.moon.hotwire.report.Causes;
import dev.moon.hotwire.report.GameReports;
import java.io.File;
import net.minecraft.util.crash.CrashReport;
import net.minecraft.util.crash.CrashReportCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CrashReport.class)
public abstract class CrashReportMixin {
    @Shadow
    public abstract CrashReportCategory getSystemDetails();

    @Shadow
    public abstract Throwable getException();

    @Inject(method = "writeToFile", at = @At("RETURN"), require = 0)
    private void hotwire$onSaved(File file, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()) {
            GameReports.onCrashSaved(file.toPath(), this.getException());
            AntiCrashOffer.onCrashSaved(this.getException());
        }
    }

    @Unique
    private boolean hotwire$detailed;

    @Group(name = "addSection")
    @Inject(method = "<init>", at = @At("TAIL"))
    private void hotwire$noteReported(CallbackInfo ci) {
        CrashReports.noteReported(this.getException());
        Causes.dropCatchFrames(this.getException());
    }

    @Inject(method = "addDetails", at = @At("HEAD"), require = 0)
    private void hotwire$addSection(StringBuilder builder, CallbackInfo ci) {
        if (this.hotwire$detailed) {
            return;
        }
        this.hotwire$detailed = true;
        GameReports.listCrashDetails(this.getException())
                .forEach((name, value) -> this.getSystemDetails().add(name, value));
    }
}
