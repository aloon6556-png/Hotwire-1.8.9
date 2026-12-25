package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.fabric.version.Keys;
import dev.moon.hotwire.fabric.version.Spellings;
import dev.moon.hotwire.ui.Root;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.TitleScreen;
import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public abstract class RootScreen extends Screen {

    private static volatile BooleanSupplier pausing = () -> false;

    private static final float FADE_SPEED = 8;
    private static final double WHEEL_NOTCH = 120;
    private static final int SIDE_BACK = 3;
    private static final int SIDE_FORWARD = 4;

    private boolean drawn;

    private int quads;

    private final boolean fadesIn;
    private long fadeFrom;

    protected RootScreen() {
        Screen before = Spellings.openScreen();
        this.fadesIn = before == null || before instanceof TitleScreen;
    }

    public float findFade() {
        if (!this.fadesIn) {
            return 1;
        }
        long now = System.nanoTime();
        if (this.fadeFrom == 0) {
            this.fadeFrom = now;
        }
        float shown = 1 - (float) Math.exp(-FADE_SPEED * (now - this.fadeFrom) / 1e9);
        return shown > 0.995f ? 1 : shown;
    }

    protected abstract Root getRoot();

    protected void onKeyUp(int key) {
    }

    public static @Nullable Root findRootOf(@Nullable Screen screen) {
        return screen instanceof RootScreen hotwire ? hotwire.getRoot() : null;
    }

    protected abstract void drawFrame(GuiCanvas canvas, long nowNanos, int mouseX, int mouseY);

    private void frame(GuiCanvas canvas, long nowNanos, int mouseX, int mouseY) {
        canvas.expectQuads(this.quads);
        try {
            this.drawFrame(canvas, nowNanos, mouseX, mouseY);
        } finally {
            this.quads = canvas.finish();
        }
    }

    protected abstract void onResized(int width, int height);

    protected double toRoot(double screenUnits) {
        return screenUnits;
    }

    protected boolean onKeyLeft(int key, int modifiers) {
        return false;
    }

    /** One of the two buttons at the side of a mouse. */
    protected void onSideButton(boolean back) {
    }

    @Override
    public void init() {
        Keyboard.enableRepeatEvents(true);
        this.onResized(this.width, this.height);
    }

    @Override
    public void removed() {
        Keyboard.enableRepeatEvents(false);
        super.removed();
    }

    @Override
    public boolean shouldPauseGame() {
        return pausing.getAsBoolean();
    }

    public static void pauseWith(BooleanSupplier choice) {
        pausing = choice;
    }

    public void onClose() {
        Minecraft game = Minecraft.getInstance();
        game.openScreen(null);
        if (game.screen == null) {
            game.lockMouse();
        }
    }

    // Hotwire's own frame alone, drawn while a switch holds the game (HoldFrame): no other mod's screen hooks run.
    public void drawInHold() {
        if (this.textRenderer != null) {
            this.frame(new GuiCanvas(this.textRenderer), System.nanoTime(), -1, -1);
        }
    }

    @Override
    public void render(int mouseX, int mouseY, float tickDelta) {
        if (this.isBackgroundShown()) {
            this.renderBackground();
        }
        super.render(mouseX, mouseY, tickDelta);
        this.drawn = true;
        this.frame(new GuiCanvas(this.textRenderer), System.nanoTime(), mouseX, mouseY);
    }

    @Override
    public void renderBackground(int offset) {
        if (Spellings.findWorld() == null || this.drawsWorldDarkening()) {
            super.renderBackground(offset);
        }
    }

    protected boolean isBackgroundShown() {
        return true;
    }

    protected boolean drawsWorldDarkening() {
        return true;
    }

    // Where the pointer was at the event being handled, finer than the whole GUI pixels the game hands on.
    private double findEventX() {
        return this.toRoot(Mouse.getEventX() * (double) this.width / Math.max(1, this.minecraft.width));
    }

    private double findEventY() {
        return this.toRoot(this.height - (Mouse.getEventY() + 1) * (double) this.height
                / Math.max(1, this.minecraft.height));
    }

    private static int findModifiers() {
        return Keys.findModifiers(isShiftDown(), isControlDown(), isAltDown());
    }

    @Override
    public void handleMouse() {
        super.handleMouse();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            double notches = Math.abs(wheel) < 10 ? wheel : wheel / WHEEL_NOTCH;
            this.getRoot().scroll(this.findEventX(), this.findEventY(), notches);
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button == SIDE_BACK || button == SIDE_FORWARD) {
            this.onSideButton(button == SIDE_BACK);
            return;
        }
        int modifiers = findModifiers() & 3;
        if (!this.getRoot().click(this.findEventX(), this.findEventY(), button, modifiers)) {
            super.mouseClicked(mouseX, mouseY, button);
        }
    }

    @Override
    protected void mouseDragged(int mouseX, int mouseY, int button, long duration) {
        if (!this.getRoot().drag(this.findEventX(), this.findEventY(), button)) {
            super.mouseDragged(mouseX, mouseY, button, duration);
        }
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int button) {
        if (!this.getRoot().release(this.findEventX(), this.findEventY(), button)) {
            super.mouseReleased(mouseX, mouseY, button);
        }
    }

    // A key without a number is a letter an input method wrote; the game itself takes those from 1.9 on.
    @Override
    public void handleKeyboard() {
        int key = Keyboard.getEventKey();
        char typed = Keyboard.getEventCharacter();
        if (Keyboard.getEventKeyState() || (key == Keyboard.KEY_NONE && typed >= ' ')) {
            this.keyPressed(typed, key);
        } else {
            this.onKeyUp(Keys.toModern(key));
        }
        this.minecraft.handleGuiKeyBindings();
    }

    @Override
    protected void keyPressed(char typed, int key) {
        int code = Keys.toModern(key);
        if (Keyboard.isRepeatEvent() && this.getRoot().isHeldFromPress(code)) {
            return;
        }
        int modifiers = findModifiers();
        boolean taken = code != Keys.UNKNOWN
                && (this.getRoot().pressKey(code, modifiers) || this.onKeyLeft(code, modifiers));
        if (!taken && key == Keyboard.KEY_ESCAPE) {
            this.onClose();
            return;
        }
        if (this.drawn && Keys.isTyped(typed, modifiers) && this.isStillOpen()) {
            this.getRoot().typeChar(typed);
        }
    }

    @SuppressWarnings("ReferenceEquality")
    private boolean isStillOpen() {
        return Spellings.openScreen() == this;
    }
}
