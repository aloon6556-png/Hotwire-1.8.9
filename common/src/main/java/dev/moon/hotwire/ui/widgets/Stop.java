package dev.moon.hotwire.ui.widgets;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** A place that Tab goes to and that Space presses: a part of the screen, or one entry of such a part. */
public record Stop(Element owner, int entry, int x, int y, int width, int height, @Nullable Element scroller) {
    private static final int PRESS_INSET = 12;

    static Stop of(Element owner) {
        return new Stop(owner, 0, owner.getX(), owner.getY(), owner.getWidth(), owner.getHeight(), null);
    }

    /** Notes for all from this one on which list scrolls them, unless one inside of it does. */
    static void setScroller(List<Stop> found, int first, Element scroller) {
        found.subList(first, found.size()).replaceAll(stop -> stop.scroller != null ? stop
                : new Stop(stop.owner, stop.entry, stop.x, stop.y, stop.width, stop.height, scroller));
    }

    /** Whether both are the same place, wherever it stands by now. */
    @SuppressWarnings("ReferenceEquality")
    public boolean isSame(Stop other) {
        return this.owner == other.owner && this.entry == other.entry;
    }

    /** How far the two are from looking the same. */
    public int findGap(Stop other) {
        return Math.abs(this.x - other.x) + Math.abs(this.y - other.y) + Math.abs(this.width - other.width)
                + Math.abs(this.height - other.height);
    }

    /** Whether this belongs to the side bar, which is there on every page. */
    public boolean isAside() {
        return this.owner instanceof NavSign || (this.owner instanceof Tabs tabs && tabs.isRail());
    }

    // Near the left end: the buttons of a row stand at its right end.
    public double findPressX() {
        return this.x + Math.min(this.width / 2.0, PRESS_INSET);
    }

    public double findPressY() {
        return this.y + this.height / 2.0;
    }
}
