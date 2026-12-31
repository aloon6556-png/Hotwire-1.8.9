package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.fabric.screen.OneConfigKit.Block;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Drawing;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Ink;
import dev.moon.hotwire.ui.panels.BrokenModRun;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** What Hotwire's tools in OneConfig's menu are made of. */
final class OneConfigPieces {
    static final float GAP = 8;
    static final int TITLE = 16;
    static final int TEXT = 14;
    static final int NOTE = 12;
    private static final float ACROSS = 14;
    private static final float DOWN = 12;
    private static final float MOD_HIGH = 52;
    private static final float MOD_ACROSS = 10;
    private static final int MOD_ICON = 26;
    private static final float LINE_GAP = 1;
    private static final int ACROSS_PAGE = 2;

    /**
     * A mod in a list of them.
     *
     * @param note what stands below its name, or nothing
     * @param checked whether its box is checked, or null for none
     */
    record Mod(String id, String name, String version, String note, @Nullable Boolean checked,
            @Nullable Runnable click) {
        boolean matches(String typed) {
            return this.name.toLowerCase(Locale.ROOT).contains(typed.strip().toLowerCase(Locale.ROOT));
        }
    }

    private OneConfigPieces() {
    }

    /** A card across the page with one thing below the other. */
    static Block panel(OneConfigKit ui, String key, Drawing inside) {
        return new Block(key, (item, composer) -> ui.card(composer, ui.wide(ui.plain()), null, null,
                (card, inner) -> ui.column(inner, ui.padded(ui.wide(ui.plain()), ACROSS, DOWN), GAP, inside)));
    }

    static Block heading(OneConfigKit ui, String key, String text) {
        return new Block(key, (item, composer) -> ui.row(composer, ui.padded(ui.wide(ui.plain()), 2, 2), GAP,
                (row, inner) -> ui.line(inner, text, Ink.DIM, TEXT)));
    }

    static void lines(OneConfigKit ui, Object composer, List<BrokenModRun.Line> lines)
            throws ReflectiveOperationException {
        for (BrokenModRun.Line line : lines) {
            ui.words(composer, line.text(), switch (line.tone()) {
                case TEXT -> Ink.TEXT;
                case DIM, FAINT -> Ink.DIM;
                case WARN -> Ink.WARN;
                case BAD -> Ink.BAD;
            }, line.tone() == BrokenModRun.Tone.TEXT ? TEXT : NOTE);
        }
    }

    /** The buttons of a card. */
    static void buttons(OneConfigKit ui, Object composer, Drawing inside) throws ReflectiveOperationException {
        ui.row(composer, ui.wide(ui.plain()), GAP, inside);
    }

    /** Mods beside and below each other. */
    static List<Block> mods(OneConfigKit ui, String key, List<Mod> mods) {
        List<Block> blocks = new ArrayList<>();
        for (int at = 0; at < mods.size(); at += ACROSS_PAGE) {
            List<Mod> beside = mods.subList(at, Math.min(at + ACROSS_PAGE, mods.size()));
            blocks.add(new Block(key + " " + beside.getFirst().id(), (item, composer) -> ui.row(composer,
                    ui.wide(ui.plain()), GAP, (row, inner) -> {
                        for (Mod mod : beside) {
                            drawMod(ui, mod, ui.high(ui.share(row), MOD_HIGH), inner);
                        }
                        if (beside.size() < ACROSS_PAGE) {
                            ui.space(inner, ui.share(row));
                        }
                    })));
        }
        return blocks;
    }

    private static void drawMod(OneConfigKit ui, Mod mod, Object place, Object composer)
            throws ReflectiveOperationException {
        Runnable click = mod.click();
        Boolean checked = mod.checked();
        String label = mod.note().isEmpty() ? mod.name() : mod.name() + ", " + mod.note();
        ui.card(composer, place, click, label, (card, inner) -> ui.row(inner,
                ui.padded(ui.high(ui.wide(ui.plain()), MOD_HIGH), MOD_ACROSS, 0), GAP, (row, within) -> {
                    ui.modIcon(within, mod.id(), mod.version(), MOD_ICON);
                    ui.column(within, ui.share(row), LINE_GAP, (column, words) -> {
                        ui.line(words, mod.name(), click == null ? Ink.DIM : Ink.TEXT, TEXT);
                        if (!mod.note().isEmpty()) {
                            ui.line(words, mod.note(), Ink.DIM, NOTE);
                        }
                    });
                    if (checked != null && click != null) {
                        ui.checkbox(within, checked, true, mod.name(), click);
                    }
                }));
    }
}
