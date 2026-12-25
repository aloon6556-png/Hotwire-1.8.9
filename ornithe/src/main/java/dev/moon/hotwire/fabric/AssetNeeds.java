package dev.moon.hotwire.fabric;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the game has to make again for assets that came, changed or left, each named {@code namespace/path}. 1.8.9 reads
 * most of them when it uses them, and its whole reload stands the game still, so only what it holds on to is asked for.
 */
public record AssetNeeds(boolean whole, boolean words, boolean sounds, Set<String> textures) {
    static final AssetNeeds NOTHING = new AssetNeeds(false, false, false, Set.of());

    private static final Set<String> READ_ON_USE = Set.of("shaders", "texts");
    private static final Set<String> IN_THE_ATLAS = Set.of("textures/blocks/", "textures/items/");
    private static final Set<String> HELD = Set.of("textures/colormap/", "textures/font/", "font/");

    public static AssetNeeds of(Collection<String> files) {
        boolean whole = false;
        boolean words = false;
        boolean sounds = false;
        Set<String> textures = new TreeSet<>();
        for (String file : files) {
            int slash = file.indexOf('/');
            if (slash < 0) {
                continue;
            }
            boolean isGames = file.substring(0, slash).equals("minecraft");
            String path = file.substring(slash + 1);
            if (path.startsWith("lang/")) {
                words = true;
            } else if (path.equals("sounds.json") || path.startsWith("sounds/")) {
                sounds = true;
            } else if (path.startsWith("models/") || path.startsWith("blockstates/")
                    || IN_THE_ATLAS.stream().anyMatch(path::startsWith)) {
                whole = true;
            } else if (isGames && HELD.stream().anyMatch(path::startsWith)) {
                whole = true;
            } else if (path.startsWith("textures/")) {
                textures.add(stripMeta(file));
            } else if (isGames && path.indexOf('/') > 0
                    && !READ_ON_USE.contains(path.substring(0, path.indexOf('/')))) {
                whole = true;
            }
        }
        return new AssetNeeds(whole, words, sounds, Set.copyOf(textures));
    }

    /** A texture's own settings come and go with it. */
    public static String stripMeta(String file) {
        return file.endsWith(".mcmeta") ? file.substring(0, file.length() - ".mcmeta".length()) : file;
    }

    /** The same with the game's own whole reload, which makes every other part too. */
    public AssetNeeds withWhole() {
        return new AssetNeeds(true, this.words, this.sounds, this.textures);
    }

    boolean isNothing() {
        return !this.whole && !this.words && !this.sounds && this.textures.isEmpty();
    }

    String describe() {
        if (this.whole) {
            return "every resource";
        }
        List<String> parts = new ArrayList<>();
        if (this.words) {
            parts.add("the words");
        }
        if (this.sounds) {
            parts.add("the sounds");
        }
        if (!this.textures.isEmpty()) {
            parts.add(this.textures.size() + " textures");
        }
        return parts.isEmpty() ? "nothing" : String.join(", ", parts);
    }
}
