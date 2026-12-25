package dev.moon.hotwire.ui.widgets;

public final class Overlay extends Part {
    private final Part under;
    private final Line over;
    private boolean high;

    public Overlay(Part under, Line over) {
        this.under = this.add(under);
        this.over = this.add(over.seeThrough());
        this.grow(1);
    }

    /** Lays the line along the top instead of the bottom, and is as wide as what lies under it. */
    public Overlay onTop() {
        this.high = true;
        this.grow(0);
        return this;
    }

    @Override
    public void measure(Canvas canvas, int room) {
        this.under.measure(canvas, room);
        this.over.measure(canvas, room);
        this.hugWidth = this.high ? this.under.findWidth()
                : Math.max(this.under.findWidth(), this.over.findWidth());
        this.hugHeight = this.under.findHeight();
    }

    @Override
    protected void place(Canvas canvas) {
        int tall = this.over.findHeight();
        this.under.lay(canvas, this.getX(), this.getY(), this.getWidth(), this.getHeight());
        this.over.lay(canvas, this.getX(), this.getY() + (this.high ? 0 : this.getHeight() - tall), this.getWidth(),
                tall);
    }
}
