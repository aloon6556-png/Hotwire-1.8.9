package dev.moon.hotwire.ui;

import java.util.List;

/** What became of a friend's profile. {@code profile} is the name it was saved under, or nothing if it wasn't. */
public record TakenProfile(String profile, List<String> added, List<String> later, List<Problem> problems) {
    public record Problem(String name, String why) {
    }

    public TakenProfile {
        added = List.copyOf(added);
        later = List.copyOf(later);
        problems = List.copyOf(problems);
    }

    public boolean isSaved() {
        return !this.profile.isEmpty();
    }
}
