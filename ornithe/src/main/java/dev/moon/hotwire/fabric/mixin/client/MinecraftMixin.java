package dev.moon.hotwire.fabric.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.moon.hotwire.add.TickEnd;
import dev.moon.hotwire.engine.CrashGuard;
import dev.moon.hotwire.fabric.CrashReports;
import dev.moon.hotwire.fabric.FirstMenu;
import dev.moon.hotwire.fabric.FrameRecovery;
import dev.moon.hotwire.fabric.GameParts;
import dev.moon.hotwire.fabric.ModViews;
import dev.moon.hotwire.fabric.ResourceReload;
import dev.moon.hotwire.fabric.WorldLossWarning;
import dev.moon.hotwire.fabric.add.WorldReopen;
import dev.moon.hotwire.fabric.registration.ClosedWorldHolders;
import dev.moon.hotwire.fabric.registration.FrameEdge;
import dev.moon.hotwire.fabric.registration.GameHold;
import dev.moon.hotwire.fabric.registration.WorldSetMoment;
import dev.moon.hotwire.fabric.screen.HoldFrame;
import dev.moon.hotwire.fabric.screen.RootScreen;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.redefine.StartArguments;
import dev.moon.hotwire.report.StartWatch;
import dev.moon.hotwire.switching.CrashPolicy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.main.RunArgs;
import net.minecraft.client.render.ProgressRenderError;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.util.crash.CrashReport;
import net.minecraft.world.WorldSettings;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Unique
    private static final int MENU_LIMIT = 30;

    @Shadow
    private boolean crashed;

    @Shadow
    private @Nullable CrashReport crashReport;

    @Group(name = "saveConfig")
    @Inject(method = "<init>", at = @At("RETURN"))
    private void hotwire$saveConfig(RunArgs config, CallbackInfo ci) {
        StartArguments.save(Type.getInternalName(Minecraft.class) + ".<init>"
                + Type.getMethodDescriptor(Type.VOID_TYPE, Type.getType(RunArgs.class)), config);
    }

    @Group(name = "saveLevel")
    @Inject(method = "setWorld(Lnet/minecraft/client/world/ClientWorld;Ljava/lang/String;)V", at = @At("HEAD"))
    private void hotwire$saveLevel(@Nullable ClientWorld world, String message, CallbackInfo ci) {
        if (world == null) {
            WorldSetMoment.forget();
        } else {
            WorldSetMoment.save(world, message);
        }
    }

    @Group(name = "noteWorld")
    @Inject(method = "setWorld(Lnet/minecraft/client/world/ClientWorld;Ljava/lang/String;)V", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/Minecraft;world:Lnet/minecraft/client/world/ClientWorld;",
            opcode = Opcodes.PUTFIELD))
    private void hotwire$noteWorld(@Nullable ClientWorld world, String message, CallbackInfo ci) {
        Spellings.noteWorld(world);
    }

    // The game's own end: run() closes with it, as does a mod's loop in the place of run()'s.
    @Group(name = "markClosed")
    @Inject(method = "shutdown", at = @At("HEAD"))
    private void hotwire$markClosed(CallbackInfo ci) {
        if (!CrashReports.isGoingDown()) {
            StartWatch.noteStop();
        }
        CrashReports.markClosing();
    }

    // Around the frame itself and not its call in run(): a mod may run the loop in the place of the game.
    @Group(name = "catchFrameThrow")
    @WrapMethod(method = "runGame")
    @SuppressWarnings("checkstyle:IllegalCatch")
    private void hotwire$catchFrameThrow(Operation<Void> original) {
        this.hotwire$catchFrameThrow$before();
        try {
            original.call();
        } catch (RuntimeException | Error e) {
            this.hotwire$catchFrameThrow$threw(e);
        }
    }

    @Unique
    private void hotwire$catchFrameThrow$before() {
        Minecraft game = (Minecraft) (Object) this;
        GameParts.getHoldWork().runAtFrameEdge();
        FrameEdge.onFrame();
        FirstMenu.check();

        FrameRecovery.leaveIfHalfJoined(game);
    }

    @Unique
    private void hotwire$catchFrameThrow$threw(Throwable e) {
        // How the game ends its loop from under a progress screen.
        if (e instanceof ProgressRenderError || !FrameRecovery.recover((Minecraft) (Object) this, e)) {
            hotwire$giveBack(e);
        }
    }

    @Unique
    private static void hotwire$giveBack(Throwable e) {
        if (e instanceof RuntimeException unchecked) {
            throw unchecked;
        }
        throw (Error) e;
    }

    @Group(name = "catchTickThrow")
    @WrapOperation(method = "runGame", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;tick()V"))
    @SuppressWarnings("checkstyle:IllegalCatch")
    private void hotwire$catchTickThrow(Minecraft game, Operation<Void> original) {
        if (this.hotwire$catchTickThrow$before()) {
            return;
        }
        try {
            original.call(game);
            this.hotwire$catchTickThrow$after();
        } catch (RuntimeException | Error e) {
            this.hotwire$catchTickThrow$threw(e);
        }
        this.hotwire$catchTickThrow$end();
    }

    @Unique
    private boolean hotwire$catchTickThrow$before() {
        return FrameRecovery.leaveIfHalfJoined((Minecraft) (Object) this);
    }

    @Unique
    private void hotwire$catchTickThrow$after() {
        HoldFrame.onGameTick();
    }

    @Unique
    private void hotwire$catchTickThrow$threw(Throwable e) {
        if (e instanceof ProgressRenderError || (!FrameRecovery.leaveIfHalfJoined((Minecraft) (Object) this)
                && !CrashGuard.handle(e, CrashPolicy.Site.FRAME))) {
            hotwire$giveBack(e);
        }
    }

    @Unique
    private void hotwire$catchTickThrow$end() {
        TickEnd.runDue();
        ClosedWorldHolders.tick((Minecraft) (Object) this);
    }

    @Group(name = "catchServerCrash")
    @Inject(method = "integratedServerCrashed", at = @At("HEAD"), cancellable = true)
    private void hotwire$catchServerCrash(@Nullable CrashReport report, CallbackInfo ci) {
        if (report != null && CrashGuard.handle(report.getException(), CrashPolicy.Site.FRAME)) {
            FrameRecovery.noteServerCrash();
            ci.cancel();
        }
    }

    @WrapOperation(method = "startGame", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/integrated/IntegratedServer;isLoading()Z"), require = 0)
    private boolean hotwire$endWaitForEnded(IntegratedServer server, Operation<Boolean> original) {
        boolean loading = original.call(server);
        if (!loading && server.hasStopped()) {
            CrashReport report = this.crashed ? this.crashReport : null;
            this.crashed = false;
            this.crashReport = null;
            throw FrameRecovery.endStart((Minecraft) (Object) this, server, report);
        }
        return loading;
    }

    @Group(name = "refuseHalfStarted")
    @Inject(method = "startGame", at = @At("HEAD"), cancellable = true)
    private void hotwire$refuseHalfStarted(String save, String name, @Nullable WorldSettings settings,
            CallbackInfo ci) {
        // A world that is there already is opened without settings, which are read from its folder then.
        if (WorldReopen.refuseOpen(() -> { }) || (settings == null && WorldLossWarning.isAsking(save))) {
            ci.cancel();
        }
    }

    // run()'s own way down with a crash. A mod that runs the loop itself may go on after one, and is not hooked.
    @WrapOperation(method = "run", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;"
            + "populateCrashReport(Lnet/minecraft/util/crash/CrashReport;)Lnet/minecraft/util/crash/CrashReport;"),
            require = 0)
    private CrashReport hotwire$saveReportFirst(Minecraft game, CrashReport report, Operation<CrashReport> original) {
        CrashReports.markGoingDown();
        CrashReport filled = original.call(game, report);
        GameHold.releaseForCrash();
        CrashReports.saveBeforeWorld(filled, game.gameDir);
        return filled;
    }

    @Inject(method = "run", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;gameCrashed(Lnet/minecraft/util/crash/CrashReport;)V"),
            require = 0)
    private void hotwire$tellAfterWorld(CallbackInfo ci) {
        CrashReports.markGoingDown();
        CrashReports.tellAfterWorld();
    }

    @Group(name = "runReload")
    @WrapMethod(method = "reloadResources")
    private void hotwire$runReload(Operation<Void> original) {
        ResourceReload.runReload(() -> original.call());
    }

    @Inject(method = "reloadResources", at = @At(value = "INVOKE",
            target = "Lorg/apache/logging/log4j/Logger;info(Ljava/lang/String;Ljava/lang/Throwable;)V",
            remap = false), require = 0)
    private void hotwire$noteFailedReload(CallbackInfo ci, @Local RuntimeException thrown) {
        ResourceReload.onFailed(thrown);
    }

    @ModifyVariable(method = "openScreen", at = @At("HEAD"), argsOnly = true, require = 0)
    private @Nullable Screen hotwire$skipOffScreen(@Nullable Screen screen) {
        return ModViews.skipOff(screen);
    }

    @ModifyReturnValue(method = "getMaxFramerate", at = @At("RETURN"), require = 0)
    private int hotwire$uncapScreens(int limit) {
        return limit == MENU_LIMIT && Spellings.openScreen() instanceof RootScreen
                ? ((Minecraft) (Object) this).options.fpsLimit : limit;
    }
}
