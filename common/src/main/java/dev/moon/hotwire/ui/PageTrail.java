package dev.moon.hotwire.ui;

import java.util.ArrayDeque;
import java.util.Deque;
import org.jspecify.annotations.Nullable;

/** The pages the player came through, so that there is a way back to them and forward again. */
final class PageTrail<P> {
    private static final int MOST = 50;

    private final Deque<P> before = new ArrayDeque<>();
    private final Deque<P> after = new ArrayDeque<>();
    private P at;

    PageTrail(P first) {
        this.at = first;
    }

    void visit(P page) {
        if (page.equals(this.at)) {
            return;
        }
        this.before.push(this.at);
        if (this.before.size() > MOST) {
            this.before.removeLast();
        }
        this.after.clear();
        this.at = page;
    }

    boolean canWalk(boolean back) {
        return !(back ? this.before : this.after).isEmpty();
    }

    /** The page one step back or forward, which is the one the player is on from now. */
    @Nullable P walk(boolean back) {
        P next = (back ? this.before : this.after).poll();
        if (next != null) {
            (back ? this.after : this.before).push(this.at);
            this.at = next;
        }
        return next;
    }
}
