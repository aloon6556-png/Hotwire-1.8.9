package dev.moon.hotwire.ui.widgets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class Rows<T> extends Part {
    private static final int MARGIN = Scroll.GUTTER;
    private static final int UNPLACED = Integer.MIN_VALUE;

    private static final class Entry<T> {
        private final EasedValue slot = EasedValue.ofSpeed(14);
        private final EasedValue shown = EasedValue.ofSpeed(12);
        private final EasedValue lit = EasedValue.ofSpeed(16);
        private final EasedValue hot = EasedValue.ofSpeed(16);
        private T item;

        private @Nullable Part part;
        private boolean leaving;
        private int placedY = UNPLACED;

        Entry(T item) {
            this.item = item;
        }
    }

    private final Function<T, String> key;
    private final Function<T, Part> make;
    private int tall;
    private int pitch;

    private IntSupplier glowTop = () -> Integer.MAX_VALUE;
    private final Map<String, Entry<T>> live = new HashMap<>();

    private List<Entry<T>> entries = List.of();
    private final EasedValue scroll = EasedValue.ofSpeed(22);
    private final HoverMark mark = new HoverMark(this);
    private static final int ROW_RISE = 6;

    private float rowClock = -1;

    private int endRoom;

    private boolean across;
    private final EasedValue cut = EasedValue.ofSpeed(12);

    private float ownClock = -1;
    private static final float OWN_FOR = 2;

    private static final float OWN_MOST_FRAME = 1 / 30f;
    private long ownAt;
    private final Glide glide = new Glide();

    private float resumeAt = -1;
    private int count;
    private final Bar bar = new Bar();

    private @Nullable T pointed;
    private Predicate<T> lit = item -> false;
    private boolean pointing = true;
    private @Nullable Under under;

    private final List<Head> heads = new ArrayList<>();

    private static final class Head {
        private final Part part;
        private final BooleanSupplier wanted;
        private final EasedValue in = EasedValue.ofSpeed(14);
        private final EasedValue hot = EasedValue.ofSpeed(16);
        private int placedY = UNPLACED;

        Head(Part part, BooleanSupplier wanted) {
            this.part = part;
            this.wanted = wanted;
            this.in.snap(wanted.getAsBoolean() ? 1 : 0);
        }
    }

    public interface Under {
        void paint(Canvas canvas, float alpha, float scrolled);
    }

    public int getScrolledRounded() {
        return this.scroll.getRounded();
    }

    public Rows<T> under(Under under) {
        this.under = under;
        return this;
    }

    public Rows(Function<T, String> key, Function<T, Part> make, int tall, int gap) {
        this.key = key;
        this.make = make;
        this.tall = tall;
        this.pitch = tall + gap;
        this.grow(1);
    }

    public void set(List<T> items) {
        Map<String, Entry<T>> gone = new HashMap<>(this.live);
        List<Entry<T>> now = new ArrayList<>();
        this.live.clear();
        for (T item : items) {
            String name = this.key.apply(item);
            Entry<T> entry = gone.remove(name);
            if (entry == null) {
                entry = new Entry<>(item);
                entry.slot.snap(now.size());
            } else if (!entry.item.equals(item)) {
                this.drop(entry);
                entry.item = item;
                entry.placedY = UNPLACED;
            }
            entry.slot.to(now.size());
            entry.shown.to(1);
            this.live.put(name, entry);
            now.add(entry);
        }
        this.count = now.size();
        gone.values().forEach(entry -> entry.leaving = true);
        for (Entry<T> entry : this.entries) {
            if (entry.leaving) {
                entry.shown.to(0);
                now.add(entry);
            }
        }
        this.entries = now;
        this.glide.limit(this.findMost());
    }

    public Rows<T> head(Part part, BooleanSupplier wanted) {
        this.heads.forEach(head -> this.remove(head.part));
        this.heads.clear();
        return this.alsoHead(part, wanted);
    }

    /** One more row that stands above the list, below the ones given before. */
    public Rows<T> alsoHead(Part part, BooleanSupplier wanted) {
        this.heads.add(new Head(this.add(makeStill(part)), wanted));
        return this;
    }

    private float findHeadRoom() {
        float room = 0;
        for (Head head : this.heads) {
            room += head.in.getValue() * this.pitch;
        }
        return room;
    }

    public void setRowClock(float seconds) {
        this.rowClock = this.ownClock >= 0 ? this.ownClock : seconds;
    }

    public Rows<T> glowTo(IntSupplier top) {
        this.glowTop = top;
        return this;
    }

    public void setTall(int tall, int gap) {
        this.tall = tall;
        this.pitch = tall + gap;
        this.entries.forEach(this::drop);
        this.entries = List.of();
        this.live.clear();
        this.count = 0;
        markChanged();
    }

    public Rows<T> across() {
        this.across = true;
        return this;
    }

    public Rows<T> endRoom(int room) {
        this.endRoom = room;
        return this;
    }

    public void replay() {
        this.ownClock = 0;
        this.ownAt = 0;
        this.rowClock = 0;
    }

    public float getScrolled() {
        return this.glide.get();
    }

    public void resumeAt(float at) {
        this.resumeAt = at;
    }

    public void scrollToTop() {
        this.resumeAt = -1;
        this.glide.set(0);
        this.scroll.snap(0);
    }

    public @Nullable T findPointed() {
        return this.pointed;
    }

    public Rows<T> mark(Predicate<T> lit) {
        this.lit = lit;
        return this;
    }

    public Rows<T> hideMark() {
        this.pointing = false;
        return this;
    }

    private Part partOf(Entry<T> entry) {
        Part part = entry.part;
        if (part == null) {
            int changes = findChanges();
            part = this.add(makeStill(this.make.apply(entry.item)));
            forgetChangesSince(changes);
            entry.part = part;
        }
        return part;
    }

    private void drop(Entry<T> entry) {
        Part part = entry.part;
        if (part != null) {
            this.remove(part);
            entry.part = null;
        }
    }

    public @Nullable T findAt(double y) {
        for (Entry<T> entry : this.entries) {
            Part part = entry.part;
            if (!entry.leaving && part != null && part.isVisible() && y >= entry.placedY
                    && y < entry.placedY + this.pitch) {
                return entry.item;
            }
        }
        return null;
    }

    public @Nullable Part find(String name) {
        Entry<T> entry = this.live.get(name);
        return entry == null ? null : this.partOf(entry);
    }

    private static Part makeStill(Part part) {
        stillAll(part);
        return part;
    }

    private static void stillAll(Element element) {
        if (element instanceof Push push) {
            push.still();
        }
        element.getChildren().forEach(Rows::stillAll);
    }

    public float findLeftBelow() {
        return this.findMost() - this.glide.get();
    }

    private int findMost() {
        int rows = this.count * this.pitch + Math.round(this.findHeadRoom());
        return rows <= this.getHeight() ? 0 : rows + this.endRoom - this.getHeight();
    }

    @Override
    protected void place(Canvas canvas) {
        this.entries.forEach(entry -> entry.placedY = UNPLACED);
        this.heads.forEach(head -> head.placedY = UNPLACED);
        this.glide.limit(this.findMost());
    }

    @Override
    public void step(float dt) {
        this.bar.step(dt, this.isHovered() && this.isOnBar(this.getPointerX()));
        if (this.ownClock >= 0) {
            long now = System.nanoTime();
            float frame = this.ownAt == 0 ? 0 : Math.min(OWN_MOST_FRAME, (now - this.ownAt) / 1e9f);
            this.ownAt = now;
            this.ownClock = this.ownClock + frame > OWN_FOR ? -1 : this.ownClock + frame;
        }
        if (this.resumeAt > 0 && this.findMost() > 0) {
            float at = Math.min(this.resumeAt, this.findMost());
            this.resumeAt = -1;
            this.glide.set(at);
            this.scroll.snap(at);
        }
        this.glide.step(dt, this.findMost());
        float was = this.scroll.getValue();
        this.scroll.to(this.glide.get());
        this.scroll.step(dt);
        this.cut.to(Scroll.findCut(this.scroll.getValue()));
        this.cut.step(dt);

        Starfield.drift(was - this.scroll.getValue());
        for (Head head : this.heads) {
            head.in.to(head.wanted.getAsBoolean() ? 1 : 0);
            head.in.step(dt);
            head.hot.to(head.part.isHovered() ? 1 : 0);
            head.hot.step(dt);
            if (head.part.isVisible()) {
                head.part.step(dt);
            }
        }
        boolean left = false;
        for (Entry<T> entry : this.entries) {
            entry.slot.step(dt);
            entry.shown.step(dt);
            entry.lit.step(dt);
            entry.hot.to(this.pointing && !entry.leaving && entry.item.equals(this.pointed) ? 1 : 0);
            entry.hot.step(dt);
            Part part = entry.part;
            if (part != null && part.isVisible()) {
                part.step(dt);
            }
            if (entry.leaving && entry.shown.getValue() < 0.02f) {
                this.drop(entry);
                left = true;
            }
        }
        if (left) {
            this.entries = this.entries.stream().filter(entry -> !entry.leaving || entry.shown.getValue() >= 0.02f)
                    .toList();
        }
    }

    @Override
    protected void paint(Canvas canvas, float alpha) {
        int x = this.getX();
        int y = this.getY();
        int width = this.getWidth() - MARGIN;
        int bottom = Math.max(y + this.getHeight(), Element.findRestingBottom(canvas));

        int top = Element.isGlowing() ? Math.min(y, this.glowTop.getAsInt()) : y;
        canvas.pushClip(x, top, x + this.getWidth(), bottom);
        if (this.under != null) {
            this.under.paint(canvas, alpha, this.scroll.getValue());
        }

        if (this.pointing) {
            this.mark.paint(canvas, alpha, this.scroll.getValue());
        }
        Entry<T> under = null;
        int row = 0;
        float headRoom = 0;
        Part headUnder = null;
        for (Head head : this.heads) {
            Part first = head.part;
            float exact = y + headRoom - this.scroll.getValue() - (1 - head.in.getValue()) * this.pitch;
            headRoom += head.in.getValue() * this.pitch;
            int at = Math.round(exact);
            boolean seen = head.in.getValue() > 0.01f && at < bottom && at + this.tall > top;
            first.setVisible(seen);
            if (!seen) {
                continue;
            }
            float in = this.rowClock < 0 ? 1 : Entrance.ease((this.rowClock - row * Entrance.ROW_GAP)
                    / Entrance.ROW_IN);
            row++;
            float shown = head.in.getValue() * in;
            float lift = (this.rowClock >= 0 ? (1 - in) * ROW_RISE : 0) + exact - at;
            first.setAlpha(shown);
            first.setLift(lift);
            canvas.pushShift(first.getWobbleX(), lift + first.getWobbleY());

            if (Palette.textured) {
                Palette.card(canvas, x, at, x + width, at + this.tall, head.hot.getValue(), first.getHeldGlow(),
                        alpha * shown);
            }
            canvas.popShift();
            if (this.isHovered() && this.getPointerY() >= at && this.getPointerY() < at + this.pitch
                    && this.getPointerX() < x + width) {
                headUnder = first;
            }
            if (head.placedY != at) {
                head.placedY = at;
                first.measure(canvas, width);
                first.lay(canvas, x, at, width, this.tall);
            }
        }
        for (Entry<T> entry : this.entries) {
            float exact = y + headRoom + entry.slot.getValue() * this.pitch - this.scroll.getValue();
            int at = Math.round(exact);
            boolean seen = at < bottom && at + this.tall > top;
            Part made = entry.part;
            if (!seen) {
                if (made != null) {
                    made.setVisible(false);
                }
                continue;
            }
            Part part = made != null ? made : this.partOf(entry);
            part.setVisible(true);

            float in = this.rowClock < 0 ? 1 : Entrance.ease((this.rowClock - row * Entrance.ROW_GAP)
                    / Entrance.ROW_IN);
            row++;
            part.setAlpha(entry.shown.getValue() * in);
            float lift = (this.rowClock >= 0 ? (1 - in) * ROW_RISE : 0) + exact - at;
            part.setLift(lift);
            entry.lit.to(!entry.leaving && this.lit.test(entry.item) ? 1 : 0);

            canvas.pushShift(part.getWobbleX(), lift + part.getWobbleY());
            if (Palette.textured && this.pointing) {
                Palette.card(canvas, x, at, x + width, at + this.tall,
                        Math.max(entry.hot.getValue(), entry.lit.getValue()), part.getHeldGlow(),
                        alpha * entry.shown.getValue() * in);
            }
            float tint = alpha * entry.shown.getValue() * entry.lit.getValue() * in;
            if (tint > 0.01f) {
                Palette.picked(canvas, x, at, x + width, at + this.tall, tint);
            }
            canvas.popShift();
            if (entry.placedY != at) {
                if (entry.placedY == UNPLACED) {
                    part.measure(canvas, width);
                }
                entry.placedY = at;
                part.lay(canvas, x, at, width, this.tall);
            }

            if (this.isHovered() && !entry.leaving && this.getPointerY() >= at
                    && this.getPointerY() < at + this.pitch && this.getPointerX() < x + width) {
                under = entry;
            }
        }
        this.pointed = under == null ? null : under.item;
        this.mark.point(under != null ? under.part : headUnder);
    }

    @Override
    protected void paintOver(Canvas canvas, float alpha) {
        int most = this.findMost();
        if (most > 0) {
            int thumb = this.findThumb();
            Scroll.paintBar(canvas, this.getX() + this.getWidth() - Scroll.BAR, this.getY(), this.getHeight(), thumb,
                    this.scroll.getValue(), most, this.bar.findInk(alpha));
        }
        canvas.popClip();
        Scroll.paintCut(canvas, this.getX(), this.getX() + this.getWidth() - MARGIN, this.getY(),
                this.cut.getValue(), alpha, this.across);
    }

    private int findThumb() {
        int track = this.getHeight();
        return Math.max(12, track * track / Math.max(1, this.count * this.pitch + Math.round(this.findHeadRoom())));
    }

    private float findThumbTop() {
        int most = this.findMost();
        return this.getY() + (this.getHeight() - this.findThumb()) * Math.clamp(this.glide.get() / most, 0, 1);
    }

    private boolean isOnBar(double px) {
        return px >= this.getX() + this.getWidth() - MARGIN && this.findMost() > 0;
    }

    private void holdBarAt(double py) {
        int thumb = this.findThumb();
        this.glide.set(this.bar.findPart(py, this.getY(), this.getHeight(), thumb) * this.findMost());
    }

    @Override
    protected boolean onClick(double px, double py, int button, int modifiers) {
        if (button != 0 || !this.isOnBar(px)) {
            return false;
        }
        this.bar.hold(py, this.findThumbTop(), this.findThumb());
        this.holdBarAt(py);
        return true;
    }

    @Override
    public boolean onDrag(double px, double py, int button) {
        if (this.bar.isHeld()) {
            this.holdBarAt(py);
        }
        return this.bar.isHeld();
    }

    @Override
    public boolean onRelease(double px, double py, int button) {
        this.bar.letGo();
        return false;
    }

    @Override
    public void collectStops(List<Stop> found) {
        if (!this.open()) {
            return;
        }
        int first = found.size();
        this.heads.forEach(head -> head.part.collectStops(found));
        for (Entry<T> entry : this.entries) {
            Part part = entry.part;
            if (part != null && !entry.leaving) {
                part.collectStops(found);
            }
        }
        Stop.setScroller(found, first, this);
    }

    // One row more than asked for: rows are made once they come into view, and Tab goes to the next one.
    @Override
    public void reveal(int top, int bottom) {
        float coming = this.glide.get() - this.scroll.getValue();
        this.glide.set(Math.clamp(this.glide.get() + findReveal(top - coming, bottom - coming,
                this.getY() + this.pitch, this.getY() + this.getHeight() - Math.max(this.pitch, this.endRoom)), 0,
                this.findMost()));
    }

    @Override
    protected boolean onScroll(double amount) {
        if (this.findMost() > 0) {
            this.glide.scroll(-(float) amount * Scroll.STEP, this.findMost());
        }
        return true;
    }
}
