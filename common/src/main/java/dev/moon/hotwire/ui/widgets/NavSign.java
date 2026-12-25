package dev.moon.hotwire.ui.widgets;

import java.util.function.BooleanSupplier;

/** One of the small signs over the side bar: a page back, a page forward, or close the menu. */
public final class NavSign extends Part {
    public enum Kind { BACK, FORWARD, CLOSE }

    private static final int BOX = 15;
    private static final int SIDE = 7;
    private static final float UNUSABLE = 0.35f;

    private final Kind kind;
    private final BooleanSupplier usable;
    private final Runnable action;
    private final EasedValue hot = EasedValue.ofSpeed(20);
    private final EasedValue shown = EasedValue.ofSpeed(14);

    public NavSign(Kind kind, BooleanSupplier usable, Runnable action) {
        this.kind = kind;
        this.usable = usable;
        this.action = action;
        this.shown.snap(usable.getAsBoolean() ? 1 : UNUSABLE);
        this.width(BOX).height(BOX);
    }

    @Override
    public void step(float dt) {
        boolean usable = this.usable.getAsBoolean();
        this.hot.to(usable && this.isHovered() ? 1 : 0);
        this.hot.step(dt);
        this.shown.to(usable ? 1 : UNUSABLE);
        this.shown.step(dt);
    }

    @Override
    protected void paint(Canvas canvas, float alpha) {
        int warm = this.kind == Kind.CLOSE ? Palette.BAD : Palette.TEXT;
        int ink = Colors.fade(Colors.mix(Palette.DIM, warm, this.hot.getValue()), alpha * this.shown.getValue());
        int shadow = (Colors.mix(0xFF000000, ink, 0.25f) & 0xFFFFFF) | (ink & 0xFF000000);
        int left = this.getX() + (BOX - SIDE) / 2;
        int top = this.getY() + (BOX - SIDE) / 2;
        this.paintSign(canvas, left + 1, top + 1, shadow);
        this.paintSign(canvas, left, top, ink);
    }

    private void paintSign(Canvas canvas, int left, int top, int ink) {
        int last = SIDE - 1;
        if (this.kind == Kind.CLOSE) {
            for (int i = 0; i < SIDE; i++) {
                dot(canvas, left + i, top + i, ink);
                if (i != last - i) {
                    dot(canvas, left + last - i, top + i, ink);
                }
            }
            return;
        }
        int middle = top + SIDE / 2;
        canvas.fill(left, middle, left + SIDE, middle + 1, ink);
        for (int i = 1; i <= SIDE / 2; i++) {
            int x = left + (this.kind == Kind.BACK ? i : last - i);
            dot(canvas, x, middle - i, ink);
            dot(canvas, x, middle + i, ink);
        }
    }

    private static void dot(Canvas canvas, int x, int y, int ink) {
        canvas.fill(x, y, x + 1, y + 1, ink);
    }

    @Override
    protected boolean isStop() {
        return this.usable.getAsBoolean();
    }

    @Override
    protected boolean onClick(double px, double py, int button) {
        if (button == 0 && this.usable.getAsBoolean()) {
            Clicks.play();
            this.action.run();
        }
        return true;
    }
}
