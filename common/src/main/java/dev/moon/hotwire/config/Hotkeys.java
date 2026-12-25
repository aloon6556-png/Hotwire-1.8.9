package dev.moon.hotwire.config;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The keys the player gave to mods and to profiles, each to switch that one while they play. */
public final class Hotkeys {
    public static final int SHIFT = 1;
    public static final int CONTROL = 2;
    public static final int ALT = 4;

    private static final int MODIFIERS = SHIFT | CONTROL | ALT;
    // The game tells the mouse's buttons from its keys this way too: a button is its number less this.
    private static final int BUTTONS_FROM = -100;

    /** A key, or a button of the mouse, with those of Shift, Control and Alt that are held for it. */
    public record Press(int key, int modifiers) {
        public Press {
            modifiers &= MODIFIERS;
        }

        public static Press ofButton(int button, int modifiers) {
            return new Press(BUTTONS_FROM + button, modifiers);
        }

        private boolean isHeldFor(Press wanted) {
            return this.key == wanted.key && (this.modifiers & wanted.modifiers) == wanted.modifiers;
        }
    }

    /** What a hotkey switches: a mod by its id or a profile by its name. */
    public record Target(boolean isProfile, String name) {
        public static Target ofMod(String id) {
            return new Target(false, id);
        }

        public static Target ofProfile(String name) {
            return new Target(true, name);
        }
    }

    @SuppressWarnings("FieldCanBeFinal")
    private static final class HotkeysJson {
        @Nullable List<@Nullable HotkeyJson> hotkeys = List.of();
    }

    private static final class HotkeyJson {
        int key;
        int modifiers;
        @Nullable String mod;
        @Nullable String profile;
    }

    private record Hotkey(Press press, Target target) {
    }

    private final JsonFile<HotkeysJson> file;
    private @Nullable List<Hotkey> known;

    Hotkeys(Path path) {
        this.file = new JsonFile<>(path, HotkeysJson.class, HotkeysJson::new);
    }

    public synchronized @Nullable Press find(Target target) {
        return this.load().stream().filter(one -> one.target().equals(target)).map(Hotkey::press).findFirst()
                .orElse(null);
    }

    /** Who sprints holds Control, so a key set alone counts with any of them held, but one set with them goes first. */
    public synchronized @Nullable Target findFor(Press pressed) {
        Hotkey found = null;
        for (Hotkey one : this.load()) {
            if (pressed.isHeldFor(one.press()) && (found == null || Integer.bitCount(one.press().modifiers())
                    > Integer.bitCount(found.press().modifiers()))) {
                found = one;
            }
        }
        return found == null ? null : found.target();
    }

    /** Gives a mod or a profile its key, or none; the one that had the key until now is the answer. */
    public synchronized @Nullable Target set(Target target, @Nullable Press press) throws IOException {
        List<Hotkey> now = new ArrayList<>(this.load());
        now.removeIf(one -> one.target().equals(target));
        Target before = null;
        if (press != null) {
            before = now.stream().filter(one -> one.press().equals(press)).map(Hotkey::target).findFirst().orElse(null);
            now.removeIf(one -> one.press().equals(press));
            now.add(new Hotkey(press, target));
        }
        this.save(now);
        return before;
    }

    synchronized void renameProfile(String from, String to) throws IOException {
        this.save(this.load().stream().map(one -> one.target().equals(Target.ofProfile(from))
                ? new Hotkey(one.press(), Target.ofProfile(to)) : one).toList());
    }

    synchronized void dropProfile(String name) throws IOException {
        this.save(this.load().stream().filter(one -> !one.target().equals(Target.ofProfile(name))).toList());
    }

    private void save(List<Hotkey> now) throws IOException {
        if (now.equals(this.load())) {
            return;
        }
        HotkeysJson json = new HotkeysJson();
        json.hotkeys = now.stream().map(Hotkeys::write).toList();
        this.file.save(json);
        this.known = List.copyOf(now);
    }

    private static HotkeyJson write(Hotkey one) {
        HotkeyJson json = new HotkeyJson();
        json.key = one.press().key();
        json.modifiers = one.press().modifiers();
        if (one.target().isProfile()) {
            json.profile = one.target().name();
        } else {
            json.mod = one.target().name();
        }
        return json;
    }

    // Asked at every key the player presses, so the file is read once only.
    private List<Hotkey> load() {
        List<Hotkey> read = this.known;
        if (read == null) {
            List<Hotkey> found = new ArrayList<>();
            List<@Nullable HotkeyJson> saved = this.file.load().hotkeys;
            for (HotkeyJson one : saved == null ? List.<@Nullable HotkeyJson>of() : saved) {
                if (one != null && (one.mod != null || one.profile != null)) {
                    found.add(new Hotkey(new Press(one.key, one.modifiers), one.profile != null
                            ? Target.ofProfile(one.profile) : Target.ofMod(String.valueOf(one.mod))));
                }
            }
            read = List.copyOf(found);
            this.known = read;
        }
        return read;
    }
}
