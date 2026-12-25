package dev.moon.hotwire.ui;

import java.util.List;

/** How far the fetching of a friend's profile is; it waits for an answer while {@code reopening} names mods. */
public record ImportStep(int at, int all, String name, List<String> reopening) {
    public ImportStep {
        reopening = List.copyOf(reopening);
    }
}
