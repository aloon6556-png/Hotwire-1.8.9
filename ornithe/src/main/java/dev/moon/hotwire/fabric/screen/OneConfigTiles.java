package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.HotwireClient;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Ink;
import dev.moon.hotwire.fabric.screen.OneConfigTools.Tool;
import dev.moon.hotwire.ui.FpsTest;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.widgets.Colors;
import dev.moon.hotwire.ui.widgets.Palette;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * "Find mod conflicts", "FPS test" and "Updates" at the top of OneConfig's page for Hotwire, as in Hotwire's own menu.
 * Each opens as a page of OneConfig's menu.
 */
public final class OneConfigTiles {
    // Compose tells the parts of a page apart by such numbers.
    private static final int WHOLE = 0x48570011;
    private static final int TILES = 0x48570012;

    // The measures of the rows below.
    private static final float HEIGHT = 56;
    private static final float ICON_BOX = 36;
    private static final float ICON = 20;
    private static final float INSET = 10;
    private static final float LINE_GAP = 2;

    private static List<String> picked = List.of();
    private static @Nullable Object pickedBy;

    private OneConfigTiles() {
    }

    private record Tile(String icon, int tint, String title, String note, Runnable click) {
    }

    /** The mods picked on the page, told by the bar that shows them whenever it is drawn. */
    static void setPicked(Object bar, List<String> ids) {
        pickedBy = bar;
        picked = List.copyOf(ids);
    }

    /** That bar is gone, and with it what was picked, unless another one has told since. */
    static void forgetPicked(Object bar) {
        if (pickedBy == bar) {
            pickedBy = null;
            picked = List.of();
        }
    }

    public static void show(Object composer) {
        HotwireEngine engine = HotwireClient.findEngine();
        OneConfigKit ui = OneConfigTools.findKit(composer);
        if (engine != null && ui != null) {
            OneConfigKit.run((scope, inner) -> draw(ui, engine, inner), composer, composer);
        }
    }

    private static void draw(OneConfigKit ui, HotwireEngine engine, Object composer)
            throws ReflectiveOperationException {
        ui.group(composer, WHOLE, (any, whole) -> {
            // As in Hotwire's own menu, they make room for what a search finds.
            if (ui.getSearch(whole).isBlank()) {
                ui.group(whole, TILES, (same, inner) -> drawTiles(ui, engine, inner));
            }
        });
    }

    private static void drawTiles(OneConfigKit ui, HotwireEngine engine, Object composer)
            throws ReflectiveOperationException {
        String run = OneConfigFind.describeRun();
        List<Tile> tiles = List.of(
                new Tile("bug", Palette.ON, Lang.get("hotwire.find.title"), run.isEmpty()
                        ? Lang.get("hotwire.find.sub") : run,
                        () -> OneConfigTools.openFromPage(Tool.FIND, engine)),
                new Tile("lightning-01", Palette.GOLD, Lang.get("hotwire.fps.title"), Lang.get(
                        FpsTest.isUnderWay() ? "hotwire.fps.runs" : "hotwire.fps.tile"), () -> {
                            OneConfigTools.getFps().setPicked(picked.stream().filter(engine::isOn).toList());
                            OneConfigTools.openFromPage(Tool.FPS, engine);
                        }),
                new Tile("refresh", Palette.PINK, Lang.get("hotwire.screen.updates"),
                        OneConfigTools.getUpdates().describe(engine),
                        () -> OneConfigTools.openFromPage(Tool.UPDATES, engine)));
        ui.row(composer, ui.acrossPage(), OneConfigPieces.GAP, (row, inner) -> {
            for (Tile tile : tiles) {
                ui.card(inner, ui.high(ui.share(row), HEIGHT), tile.click(), tile.title() + ", " + tile.note(),
                        (card, within) -> drawInside(ui, tile, within));
            }
        });
    }

    private static void drawInside(OneConfigKit ui, Tile tile, Object composer) throws ReflectiveOperationException {
        ui.row(composer, ui.padded(ui.high(ui.wide(ui.plain()), HEIGHT), INSET, 0), INSET, (row, inner) -> {
            ui.sign(inner, tile.icon(), Colors.mix(tile.tint(), 0xFF000000, 0.6F), Palette.TEXT, ICON_BOX, ICON);
            ui.column(inner, ui.share(row), LINE_GAP, (column, lines) -> {
                ui.line(lines, tile.title(), Ink.TEXT, OneConfigPieces.TEXT);
                ui.line(lines, tile.note(), Ink.DIM, OneConfigPieces.NOTE);
            });
        });
    }
}
