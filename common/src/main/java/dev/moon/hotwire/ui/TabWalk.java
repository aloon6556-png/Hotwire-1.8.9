package dev.moon.hotwire.ui;

import dev.moon.hotwire.ui.widgets.Canvas;
import dev.moon.hotwire.ui.widgets.Element;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Shapes;
import dev.moon.hotwire.ui.widgets.Stop;
import dev.moon.hotwire.ui.widgets.TextField;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The frame that Tab moves over everything that can be pressed, and that Space and Enter then press. A letter, a
 * click, the wheel or any move of the mouse takes it away.
 */
final class TabWalk {
    static final int TAB = 258;
    static final int SHIFT = 1;
    private static final int SPACE = 32;

    /** A row that is made anew after a switch looks like this much of the one before it. */
    private static final int ALIKE = 12;

    /** Where the frame stands in each open window or menu, and in the page. */
    private final Map<Element, Stop> stops = new IdentityHashMap<>();
    private boolean shown;
    private int pressedWith;
    private double mouseX;
    private double mouseY;

    /** Where the frame is now, or nothing while there is none. For each frame of the game. */
    @Nullable Stop follow(Element layer, double x, double y) {
        this.stops.keySet().removeIf(known -> !known.open());
        if (x >= 0 && (x != this.mouseX || y != this.mouseY)) {
            this.mouseX = x;
            this.mouseY = y;
            this.shown = false;
        }
        return this.shown ? this.find(layer) : null;
    }

    private @Nullable Stop find(Element layer) {
        Stop before = this.stops.get(layer);
        Stop now = before == null ? null : findAgain(collect(layer), before);
        if (now != null) {
            this.stops.put(layer, now);
        } else {
            this.stops.remove(layer);
        }
        return now;
    }

    /** Goes one place on or back, in turn, and says which it is. */
    @Nullable Stop move(Element layer, @Nullable Element focus, boolean back) {
        this.pressedWith = 0;
        List<Stop> all = collect(layer);
        if (all.isEmpty()) {
            return null;
        }
        int from = this.findStart(all, layer, focus, back);
        if (from >= 0 && all.get(from).owner() instanceof TextField field) {
            field.stopTyping();
        }
        Stop next = all.get(Math.floorMod(from + (back ? -1 : 1), all.size()));
        Element scroller = next.scroller();
        if (scroller != null) {
            scroller.reveal(next.y(), next.y() + next.height());
        }
        this.stops.put(layer, next);
        this.shown = !(next.owner() instanceof TextField);
        return next;
    }

    // Where the frame is, else where the player types, else where the frame was, else the search field, else before the
    // first of the page. A field can stay the one that is typed in after the frame has left it.
    @SuppressWarnings("ReferenceEquality")
    private int findStart(List<Stop> all, Element layer, @Nullable Element focus, boolean back) {
        int focused = -1;
        int first = 0;
        for (int i = all.size() - 1; i >= 0; i--) {
            focused = all.get(i).owner() == focus ? i : focused;
            first = all.get(i).isAside() ? first : i;
        }
        boolean typing = focused >= 0 && focus instanceof TextField field && field.isTyping();
        Stop before = this.stops.get(layer);
        Stop now = before == null || (typing && !this.shown) ? null : findAgain(all, before);
        if (now != null) {
            return all.indexOf(now);
        }
        return focused >= 0 ? focused : back ? first : first - 1;
    }

    private static List<Stop> collect(Element layer) {
        List<Stop> found = new ArrayList<>();
        layer.collectStops(found);
        return found;
    }

    private static @Nullable Stop findAgain(List<Stop> all, Stop before) {
        Stop alike = null;
        for (Stop stop : all) {
            if (stop.isSame(before)) {
                return stop;
            }
            if (stop.findGap(before) < (alike == null ? ALIKE : alike.findGap(before))) {
                alike = stop;
            }
        }
        return alike;
    }

    /** What this key presses, if it is one of the two and the frame is there. */
    @Nullable Stop findPressed(Element layer, int key) {
        this.pressedWith = 0;
        Stop stop = this.shown && (key == SPACE || key == TextField.ENTER) ? this.find(layer) : null;
        this.pressedWith = stop == null ? 0 : key;
        return stop;
    }

    /** Whether this key pressed something and was not let go since: held down, it presses only once. */
    boolean isHeld(int key) {
        return key == this.pressedWith;
    }

    /** Whether this letter is the space of a key that has pressed something. */
    boolean takesLetter(int codePoint) {
        boolean own = codePoint == SPACE && this.pressedWith == SPACE;
        this.shown &= own;
        return own;
    }

    /** Takes the frame away, and says whether there was one. */
    boolean end() {
        boolean was = this.shown;
        this.shown = false;
        return was;
    }

    static void paint(Canvas canvas, Stop stop) {
        Element scroller = stop.scroller();
        if (scroller != null) {
            canvas.pushClip(scroller.getX() - 1, scroller.getY() - 1, scroller.getX() + scroller.getWidth() + 1,
                    scroller.getY() + scroller.getHeight() + 1);
        }
        Shapes.boxOutline(canvas, stop.x() - 1, stop.y() - 1, stop.x() + stop.width(), stop.y() + stop.height(),
                Palette.TEXT);
        if (scroller != null) {
            canvas.popClip();
        }
    }
}
