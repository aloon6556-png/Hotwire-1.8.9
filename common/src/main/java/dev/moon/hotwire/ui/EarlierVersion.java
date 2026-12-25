package dev.moon.hotwire.ui;

import java.nio.file.Path;

/** A version of a mod that ran here before the one there now, and the jar that was kept of it. */
public record EarlierVersion(String version, Path jar, long lastRanMillis) {
}
