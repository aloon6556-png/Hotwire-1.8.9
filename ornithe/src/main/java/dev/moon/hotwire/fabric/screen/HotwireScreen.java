package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.fabric.OpenKey;
import dev.moon.hotwire.ui.ModScreen;
import dev.moon.hotwire.ui.Root;
import dev.moon.hotwire.ui.ScreenOpenTimer;
import dev.moon.hotwire.ui.ScreenScale;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.Window;
import org.jspecify.annotations.Nullable;

public final class HotwireScreen extends RootScreen {
    private @Nullable ModScreen screen;
    private final ScreenOpenTimer timer;
    private final Supplier<ModScreen> making;
    private float factor = 1;

    public HotwireScreen(ModScreen screen, ScreenOpenTimer timer) {
        this(() -> screen, timer);
    }

    public HotwireScreen(Supplier<ModScreen> making, ScreenOpenTimer timer) {
        this.making = making;
        this.timer = timer;
    }

    private ModScreen findScreen() {
        ModScreen made = this.screen;
        if (made == null) {
            made = this.making.get();
            made.playEntrance();
            this.screen = made;
        }
        return made;
    }

    public HotwireScreen makeAgain() {
        return new HotwireScreen(this.findScreen(), new ScreenOpenTimer());
    }

    @Override
    protected void onSideButton(boolean back) {
        this.findScreen().walk(back);
    }

    @Override
    protected boolean onKeyLeft(int key, int modifiers) {
        if (this.findScreen().pressShortcut(key, modifiers)) {
            return true;
        }
        if (modifiers == 0 && !this.getRoot().isTyping() && OpenKey.isOpenKey(key)) {
            this.onClose();
            return true;
        }
        return false;
    }

    @Override
    protected Root getRoot() {
        return this.findScreen().getRoot();
    }

    @Override
    protected void onResized(int width, int height) {
        this.factor = findFactor();
        this.findScreen().resize(Math.round(width / this.factor), Math.round(height / this.factor));
        this.timer.onSized();
    }

    @Override
    protected double toRoot(double screenUnits) {
        return screenUnits / this.factor;
    }

    private static float findFactor() {
        Minecraft shown = Minecraft.getInstance();
        int game = Math.max(1, new Window(shown).getScale());
        return (float) ScreenScale.find(game, shown.width, shown.height) / game;
    }

    @Override
    protected void drawFrame(GuiCanvas canvas, long nowNanos, int mouseX, int mouseY) {
        this.timer.onFrameBegun();
        if (findFactor() != this.factor) {
            this.onResized(this.width, this.height);
        }
        float f = this.factor;
        this.findScreen().setBackdropShown(this.findFade());
        canvas.pushScale(f, 0, 0);
        this.findScreen().drawFrame(canvas, nowNanos, mouseX < 0 ? mouseX : Math.round(mouseX / f),
                mouseY < 0 ? mouseY : Math.round(mouseY / f));
        canvas.popScale();
        this.timer.onFrameDrawn();
    }

    @Override
    public void onClose() {
        ModScreen closing = this.findScreen();
        closing.leave(() -> {
            super.onClose();
            closing.onClosed();
        });
    }

    @Override
    public float findFade() {
        return super.findFade() * this.findScreen().findStaying(System.nanoTime());
    }

    @Override
    protected boolean drawsWorldDarkening() {
        return false;
    }

    void onFilesDrop(List<Path> files) {
        this.findScreen().onFilesDropped(files);
    }
}
