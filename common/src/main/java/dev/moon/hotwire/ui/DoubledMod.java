package dev.moon.hotwire.ui;

import java.nio.file.Path;
import java.util.List;

/** A mod whose folder holds more than one jar of it: the one the game runs and those it leaves where they lie. */
public record DoubledMod(String id, String name, Copy running, List<Copy> others) {
    public DoubledMod {
        others = List.copyOf(others);
    }

    public record Copy(Path jar, String version, long changedMillis) {
        public String getFileName() {
            return String.valueOf(this.jar.getFileName());
        }
    }
}
