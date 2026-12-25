package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.ui.DoubledMod;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.ModScreen;
import dev.moon.hotwire.ui.widgets.Canvas;
import dev.moon.hotwire.ui.widgets.Kit;
import dev.moon.hotwire.ui.widgets.Line;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Part;
import dev.moon.hotwire.ui.widgets.Sheet;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** The mods that are in the mods folder more than once, which jar of each runs, and what to do with the others. */
public final class DoubledPanel extends Sheet {
    private static final int VERSION = 74;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withZone(ZoneId.systemDefault());

    private final Supplier<List<DoubledMod>> find;
    private final Consumer<Path> use;
    private final BiConsumer<String, Path> remove;
    private final Runnable onClose;
    private final Function<String, Canvas.@Nullable Image> icons;
    private @Nullable Path removing;

    @SuppressWarnings("this-escape")
    public DoubledPanel(Supplier<List<DoubledMod>> find, Consumer<Path> use, BiConsumer<String, Path> remove,
            Runnable onClose, Function<String, Canvas.@Nullable Image> icons) {
        super(440, onClose);
        this.find = find;
        this.use = use;
        this.remove = remove;
        this.onClose = onClose;
        this.icons = icons;
        this.setMark(ModScreen.Icons.MODS);
    }

    public void present() {
        this.removing = null;
        this.fill();
        this.show();
    }

    /** Shows what is there now, as a jar was removed or another one was picked. */
    public void refresh() {
        if (this.open()) {
            this.removing = null;
            this.fill();
        }
    }

    private void fill() {
        List<DoubledMod> mods = this.find.get();
        this.title.set(Lang.get("hotwire.doubled.title"));
        this.setSub(Lang.get("hotwire.doubled.sub"));
        this.body.clear();
        if (mods.isEmpty()) {
            this.body.with(Kit.dim(Lang.get("hotwire.doubled.none")));
        } else {
            Line list = Kit.column().gap(6);
            for (DoubledMod mod : mods) {
                list.with(this.makeMod(mod));
            }
            this.body.with(list, Kit.text(Lang.get("hotwire.doubled.rule"), Palette.FAINT).wrap());
        }
        this.buttons.clear().with(Kit.space(), this.setLead(Kit.push(Lang.get("hotwire.button.done"), this.onClose)));
    }

    private Part makeMod(DoubledMod mod) {
        Line lines = Kit.column(Kit.row(Kit.picture(() -> this.icons.apply(mod.id()), mod.name(), 14),
                Kit.text(mod.name()).grow(1)).gap(6).cross(Line.Cross.CENTER),
                makeCopy(mod.running(), Palette.ON).with(Kit.text(Lang.get("hotwire.doubled.runs"), Palette.ON)))
                .gap(5).pad(8, 6).face(Palette.HAIRLINE);
        for (DoubledMod.Copy copy : mod.others()) {
            boolean sure = copy.jar().equals(this.removing);
            lines.with(makeCopy(copy, Palette.DIM).with(
                    Kit.push(Lang.get("hotwire.doubled.use"), () -> this.use.accept(copy.jar())),
                    Kit.push(Lang.get(sure ? "hotwire.doubled.sure" : "hotwire.row.remove"),
                            () -> this.pressRemove(mod.id(), copy.jar())).ink(Palette.BAD)));
        }
        return lines;
    }

    private static Line makeCopy(DoubledMod.Copy copy, int ink) {
        String day = copy.changedMillis() == 0 ? "" : DAY.format(Instant.ofEpochMilli(copy.changedMillis()));
        return Kit.row(Kit.text(copy.version(), ink).width(VERSION), Kit.column(Kit.dim(copy.getFileName()),
                Kit.text(day, Palette.FAINT)).gap(2).grow(1)).gap(6).cross(Line.Cross.CENTER);
    }

    private void pressRemove(String id, Path jar) {
        if (jar.equals(this.removing)) {
            this.removing = null;
            this.remove.accept(id, jar);
        } else {
            this.removing = jar;
        }
        this.fill();
    }
}
