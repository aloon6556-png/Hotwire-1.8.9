package dev.moon.hotwire.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * What it takes to remove mods: those that need them go too, and those the game cannot do without while it runs leave
 * as it closes. With a refusal nothing can go.
 */
public record RemovalPlan(List<String> asked, List<String> needing, Set<String> atClose, String refusal) {
    public RemovalPlan {
        asked = List.copyOf(asked);
        needing = List.copyOf(needing);
        atClose = Set.copyOf(atClose);
    }

    public static RemovalPlan ofRefusal(List<String> asked, String refusal) {
        return new RemovalPlan(asked, List.of(), Set.of(), refusal);
    }

    public List<String> findAll() {
        List<String> all = new ArrayList<>(this.asked);
        all.addAll(this.needing);
        return all;
    }
}
