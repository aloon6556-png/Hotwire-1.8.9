package dev.moon.hotwire.fabric.mixin.client.gui;

import dev.moon.hotwire.engine.AntiCrashOffer;
import dev.moon.hotwire.engine.CrashNotice;
import dev.moon.hotwire.fabric.HotwireClient;
import dev.moon.hotwire.fabric.UrgentNotice;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.report.StartWatch;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
    @Group(name = "showCrashNotice")
    @Inject(method = "init", at = @At("TAIL"))
    private void hotwire$showCrashNotice(CallbackInfo ci) {
        StartWatch.reachMenu();
        HotwireClient.onTitleScreen();
        CrashNotice.showIfDue();
        UrgentNotice.showIfDue();
        if (Spellings.openScreen() == (Object) this) {
            AntiCrashOffer.showIfDue();
        }
    }
}
