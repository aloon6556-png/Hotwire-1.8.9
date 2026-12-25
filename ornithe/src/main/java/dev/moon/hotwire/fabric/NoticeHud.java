package dev.moon.hotwire.fabric;

import dev.moon.hotwire.dev.DevCompare;
import dev.moon.hotwire.dev.DevExtras;
import dev.moon.hotwire.fabric.screen.DevGameScreen;
import dev.moon.hotwire.fabric.screen.GuiCanvas;
import dev.moon.hotwire.fabric.screen.HotwireScreen;
import dev.moon.hotwire.ui.dev.BuildMark;
import dev.moon.hotwire.ui.dev.CompareHud;
import dev.moon.hotwire.ui.notices.NoticeLayer;
import dev.moon.hotwire.ui.notices.Notices;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.Window;
import org.jspecify.annotations.Nullable;

public final class NoticeHud {
    private static final NoticeLayer LAYER = new NoticeLayer();
    private static volatile boolean added;

    private static volatile Supplier<List<String>> markLines = List::of;
    private static volatile Supplier<double @Nullable []> markAt = () -> null;
    private static volatile boolean marking;

    private static volatile Supplier<@Nullable DevCompare> compare = () -> null;
    private static volatile Supplier<String> compareKey = () -> "";
    private static volatile Supplier<DevExtras> compareExtras = () -> DevExtras.ALL;

    private NoticeHud() {
    }

    public static void register() {
        Notices.onShown(notice -> addWhenShown());
    }

    public static void markWith(Supplier<List<String>> lines, Supplier<double @Nullable []> at) {
        markLines = lines;
        markAt = at;
        marking = true;
        addWhenShown();
    }

    public static void compareWith(Supplier<@Nullable DevCompare> running, Supplier<String> key,
            Supplier<DevExtras> extras) {
        compare = running;
        compareKey = key;
        compareExtras = extras;
        marking = true;
        addWhenShown();
    }

    private static void addWhenShown() {
        added = true;
    }

    /** Draws what is showing over the finished frame; the game asks this after its own screen is drawn. */
    public static void drawIfAdded() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!added || minecraft.textRenderer == null) {
            return;
        }
        minecraft.gameRenderer.setupGuiState();
        draw(new GuiCanvas(minecraft.textRenderer));
    }

    public static void draw(GuiCanvas canvas) {
        Minecraft minecraft = Minecraft.getInstance();
        Screen screen = ModViews.openScreen();
        if (screen instanceof HotwireScreen || screen instanceof DevGameScreen) {
            if (Notices.getShowing().isEmpty()) {
                takeOut();
            }
            return;
        }
        Window window = new Window(minecraft);
        int width = window.getWidth();
        int height = window.getHeight();
        if (marking) {
            BuildMark.paintOn(canvas, width, height, markLines.get(), markAt.get(), 1);
            CompareHud.paintOn(canvas, width, compare.get(), compareKey.get(), compareExtras.get(), 1);
        }
        LAYER.draw(canvas, width, height, System.nanoTime());
        canvas.finish();
        if (LAYER.isEmpty() && !marking) {
            takeOut();
        }
    }

    private static void takeOut() {
        if (added && Notices.getShowing().isEmpty() && !marking) {
            added = false;
        }
    }

    public static boolean isAdded() {
        return added;
    }
}
