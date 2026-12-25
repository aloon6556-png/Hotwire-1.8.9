package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.config.Hotkeys;
import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.widgets.Kit;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Sheet;
import dev.moon.hotwire.ui.widgets.TextField;
import java.io.IOException;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/** Gives a mod or a profile its hotkey: the next key the player presses, whichever it is. */
public final class HotkeyPanel extends Sheet {
    private static final int FIRST_BUTTON = 2;
    private static final int FIRST_HELD_KEY = 340;
    private static final int LAST_HELD_KEY = 347;

    private final Hotkeys hotkeys;
    private final Function<Hotkeys.Target, String> nameOf;
    private final Runnable onChange;
    private Hotkeys.Target target = Hotkeys.Target.ofMod("");

    public HotkeyPanel(Hotkeys hotkeys, Function<Hotkeys.Target, String> nameOf, Runnable onChange) {
        super(300, null);
        this.hotkeys = hotkeys;
        this.nameOf = nameOf;
        this.onChange = onChange;
        this.setMark("key", null);
    }

    public void present(Hotkeys.Target wanted) {
        this.target = wanted;
        this.title.set(Lang.get("hotwire.hotkey.title", this.nameOf.apply(wanted)));
        this.setSub(Lang.get(wanted.isProfile() ? "hotwire.hotkey.sub_profile" : "hotwire.hotkey.sub_mod"));
        this.fill("");
        this.show();
    }

    /** "Ctrl + G", or nothing when there is no key. */
    public static String describe(Hotkeys.@Nullable Press press) {
        if (press == null) {
            return "";
        }
        String named = Games.getNow().nameKey(press.key());
        named = (press.modifiers() & Hotkeys.ALT) != 0 ? Lang.get("hotwire.hotkey.alt", named) : named;
        named = (press.modifiers() & Hotkeys.SHIFT) != 0 ? Lang.get("hotwire.hotkey.shift", named) : named;
        return (press.modifiers() & Hotkeys.CONTROL) != 0 ? Lang.get("hotwire.hotkey.ctrl", named) : named;
    }

    /** The words of a button or a menu line that leads here. */
    public static String describeButton(Hotkeys hotkeys, Hotkeys.Target target) {
        Hotkeys.Press press = hotkeys.find(target);
        return press == null ? Lang.get("hotwire.hotkey.menu") : Lang.get("hotwire.hotkey.menu_set", describe(press));
    }

    private void fill(String note) {
        Hotkeys.Press press = this.hotkeys.find(this.target);
        this.body.clear().with(Kit.row(Kit.space(), press == null ? Kit.dim(Lang.get("hotwire.hotkey.waiting"))
                : Kit.text(describe(press), Palette.ACCENT), Kit.space()).pad(8, 12).face(Palette.HAIRLINE));
        List<String> uses = press == null ? List.of() : Games.getNow().findUsesOf(press.key());
        if (!uses.isEmpty()) {
            this.body.with(Kit.text(Lang.get("hotwire.hotkey.also", describe(press), String.join(", ", uses)),
                    Palette.WARN).wrap());
        }
        if (!note.isEmpty()) {
            this.body.with(Kit.text(note, Palette.WARN).wrap());
        }
        this.body.with(Kit.dim(press == null ? Lang.get("hotwire.hotkey.how") : Lang.get("hotwire.hotkey.change"))
                .wrap());
        this.buttons.clear().with(Kit.push(Lang.get("hotwire.hotkey.clear"), () -> this.set(null)).ink(Palette.BAD)
                .show(press != null), Kit.space(), this.setLead(Kit.lead(Lang.get("hotwire.button.done"),
                this::dismiss)));
    }

    private void set(Hotkeys.@Nullable Press press) {
        String note = "";
        try {
            Hotkeys.Target before = this.hotkeys.set(this.target, press);
            note = before == null ? "" : Lang.get("hotwire.hotkey.moved", this.nameOf.apply(before));
        } catch (IOException e) {
            note = Lang.get("hotwire.hotkey.failed", String.valueOf(e.getMessage()));
        }
        this.fill(note);
        this.onChange.run();
    }

    // Shift, Control and Alt are held for another key, and that one is still to come.
    @Override
    public boolean onKey(int key, int modifiers) {
        if (key == TextField.ESCAPE) {
            this.dismiss();
        } else if (key < FIRST_HELD_KEY || key > LAST_HELD_KEY) {
            this.set(new Hotkeys.Press(key, modifiers));
        }
        return true;
    }

    @Override
    public boolean takesEveryKey() {
        return true;
    }

    @Override
    public boolean onTyped(int codePoint) {
        return true;
    }

    @Override
    protected boolean onClick(double px, double py, int button, int modifiers) {
        if (button >= FIRST_BUTTON) {
            this.set(Hotkeys.Press.ofButton(button, modifiers));
        }
        return true;
    }
}
