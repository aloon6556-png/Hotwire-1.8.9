package dev.moon.hotwire.ui;

import dev.moon.hotwire.config.ProfileCode;
import java.util.List;

/** A friend's profile, mod by mod, before anything of it is fetched. */
public record ProfileOffer(String name, String game, List<Item> mods) {
    public enum State {
        MISSING, NO_VERSION, GONE, NOT_LISTED, HERE
    }

    /** {@code id} is empty as long as nobody knows it, which is so for a mod that isn't here. */
    public record Item(String id, String name, State state, ProfileCode.Entry entry) {
    }

    public ProfileOffer {
        mods = List.copyOf(mods);
    }

    public List<Item> find(State state) {
        return this.mods.stream().filter(mod -> mod.state() == state).toList();
    }
}
