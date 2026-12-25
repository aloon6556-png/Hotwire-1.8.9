package dev.moon.hotwire.ui;

import java.util.List;

/**
 * The code of a profile and what its owner should know about it: {@code normal} are mods whose own jar isn't on
 * Modrinth while the mod is, and {@code unlisted} those that aren't there at all.
 */
public record SharedProfile(String code, int mods, List<String> normal, List<String> unlisted) {
    public SharedProfile {
        normal = List.copyOf(normal);
        unlisted = List.copyOf(unlisted);
    }
}
