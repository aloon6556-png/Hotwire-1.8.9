package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Block;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Ink;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Style;
import dev.moon.hotwire.fabric.screen.OneConfigPieces.Mod;
import dev.moon.hotwire.ui.FpsTest;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.list.ModCatalog;
import dev.moon.hotwire.ui.panels.BrokenModRun;
import dev.moon.hotwire.ui.panels.FpsWords;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/** The FPS test in OneConfig's menu: what it will measure, how far it is, and which mods cost frames. */
final class OneConfigFps implements OneConfigTools.Page {
    private static final int START = 1;
    private static final int STEP = 2;
    private static final int RESULT = 3;
    private static final float COST_HIGH = 52;
    private static final int COST_ICON = 32;
    private static final float ACROSS = 12;
    private static final float FIGURES = 90;

    private List<String> picked = List.of();
    private FpsTest.@Nullable Plan plan;
    private FpsTest.@Nullable Result result;
    private boolean stopping;
    private boolean underWay;
    private String before = "";

    /** The mods it is to test when it opens next, or none for all of them. */
    void setPicked(List<String> ids) {
        this.picked = List.copyOf(ids);
    }

    @Override
    public String getTitle() {
        return Lang.get("hotwire.fps.title");
    }

    @Override
    public void open(HotwireEngine engine) {
        this.stopping = false;
        this.underWay = engine.findFpsStep() != null;
        this.result = this.underWay ? null : engine.takeFpsResult();
        this.plan = this.underWay || this.result != null ? null : engine.planFpsTest(this.picked);
    }

    @Override
    public void openElsewhere(HotwireEngine engine) {
        engine.getScreens().openOnFpsTest(this.picked);
    }

    @Override
    public boolean isDue(HotwireEngine engine) {
        return this.underWay && engine.findFpsStep() != null;
    }

    @Override
    public void tick(HotwireEngine engine, boolean shown) {
        FpsTest.Step step = engine.findFpsStep();
        if (!shown) {
            return;
        }
        if (step == null && this.underWay) {
            this.open(engine);
        }
        this.underWay = step != null;
        StringBuilder now = new StringBuilder(step + " " + (FpsWords.describePlace(engine) == null));
        FpsTest.Result found = this.result;
        if (found != null) {
            found.costs().forEach(cost -> now.append(engine.isOn(cost.mod().id()) ? '1' : '0'));
        }
        if (!now.toString().equals(this.before)) {
            this.before = now.toString();
            OneConfigTools.redraw();
        }
    }

    @Override
    public void draw(OneConfigKit ui, HotwireEngine engine, Object composer) throws ReflectiveOperationException {
        String typed = ui.getSearch(composer);
        FpsTest.Step step = engine.findFpsStep();
        FpsTest.Result found = this.result;
        List<Block> blocks = new ArrayList<>();
        int part = step != null ? STEP : found != null ? RESULT : START;
        if (step != null) {
            blocks.add(OneConfigPieces.panel(ui, "step", (panel, inner) -> this.drawStep(ui, engine, step, inner)));
        } else if (found != null) {
            this.addResult(ui, engine, found, typed, blocks);
        } else {
            this.addStart(ui, engine, typed, blocks);
        }
        ui.group(composer, part, (any, inner) -> ui.page(inner, OneConfigPieces.GAP, blocks));
    }

    private void addStart(OneConfigKit ui, HotwireEngine engine, String typed, List<Block> blocks) {
        FpsTest.Plan now = this.plan == null ? engine.planFpsTest(this.picked) : this.plan;
        this.plan = now;
        if (typed.isBlank()) {
            blocks.add(OneConfigPieces.panel(ui, "start", (panel, inner) -> this.drawStart(ui, engine, now, inner)));
        }
        if (now.skipped().isEmpty()) {
            return;
        }
        ModCatalog catalog = engine.getCatalog();
        blocks.add(OneConfigPieces.heading(ui, "skipped", Lang.get("hotwire.fps.skipped", now.skipped().size())));
        blocks.addAll(OneConfigPieces.mods(ui, "mod", now.skipped().stream().map(skip -> new Mod(skip.modId(),
                catalog.name(skip.modId()), findVersion(engine, skip.modId()), skip.why(), null, null))
                .filter(mod -> mod.matches(typed)).toList()));
    }

    private static String findVersion(HotwireEngine engine, String id) {
        return engine.getMods().stream().filter(mod -> mod.id().equals(id)).map(mod -> mod.version()).findFirst()
                .orElse("");
    }

    private void drawStart(OneConfigKit ui, HotwireEngine engine, FpsTest.Plan now, Object composer)
            throws ReflectiveOperationException {
        ui.words(composer, Lang.get("hotwire.fps.sub"), Ink.TEXT, OneConfigPieces.TITLE);
        List<BrokenModRun.Line> lines = new ArrayList<>(FpsWords.describePlan(now));
        BrokenModRun.Line place = FpsWords.describePlace(engine);
        if (place != null) {
            lines.add(place);
        }
        OneConfigPieces.lines(ui, composer, lines);
        FpsTest.Result last = engine.getFpsResult();
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            ui.button(inner, Lang.get("hotwire.find.start"), null, Style.Primary, FpsWords.canStart(engine, now),
                    () -> this.start(engine));
            if (last != null) {
                ui.button(inner, Lang.get("hotwire.fps.last"), null, Style.Secondary, true, () -> {
                    this.result = last;
                    OneConfigTools.redraw();
                });
            }
        });
    }

    private void start(HotwireEngine engine) {
        // Mods may have been switched since the plan was shown.
        FpsTest.Plan now = engine.planFpsTest(this.picked);
        this.plan = now;
        if (engine.getProgress().isBusy() || BrokenModRun.isUnderWay()) {
            engine.showMessage(Lang.get("hotwire.screen.still_switching"), true);
        } else if (FpsWords.canStart(engine, now)) {
            this.underWay = true;
            this.stopping = false;
            engine.getScreens().showFpsResultIn(() -> OneConfigTools.open(OneConfigTools.Tool.FPS, engine));
            engine.startFpsTest(now);
        }
        OneConfigTools.redraw();
    }

    private void drawStep(OneConfigKit ui, HotwireEngine engine, FpsTest.Step step, Object composer)
            throws ReflectiveOperationException {
        ui.words(composer, step.describe(), Ink.TEXT, OneConfigPieces.TITLE);
        ui.words(composer, Lang.get(this.stopping ? "hotwire.find.restoring" : "hotwire.fps.waits"), Ink.DIM,
                OneConfigPieces.NOTE);
        ui.progress(composer, (float) step.part());
        ui.words(composer, this.stopping ? "" : step.describeLeft(), Ink.DIM, OneConfigPieces.NOTE);
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            ui.button(inner, Lang.get("hotwire.fps.go_on"), null, Style.Primary, !this.stopping,
                    engine::goOnWithFpsTest);
            ui.button(inner, Lang.get("hotwire.find.stop"), null, Style.Danger, !this.stopping, () -> {
                this.stopping = true;
                engine.stopFpsTest();
                OneConfigTools.redraw();
            });
        });
    }

    private void addResult(OneConfigKit ui, HotwireEngine engine, FpsTest.Result found, String typed,
            List<Block> blocks) {
        if (typed.isBlank()) {
            blocks.add(OneConfigPieces.panel(ui, "result", (panel, inner) ->
                    this.drawResult(ui, engine, found, inner)));
        }
        if (!found.held()) {
            addCosts(ui, engine, found, "hotwire.fps.costing", typed, cost -> cost.share() > 0, blocks);
            addCosts(ui, engine, found, "hotwire.fps.helping", typed, cost -> cost.share() <= 0, blocks);
        }
    }

    private void drawResult(OneConfigKit ui, HotwireEngine engine, FpsTest.Result found, Object composer)
            throws ReflectiveOperationException {
        ModCatalog catalog = engine.getCatalog();
        ui.words(composer, FpsWords.findTitle(found), Ink.TEXT, OneConfigPieces.TITLE);
        if (!FpsWords.findSub(found).isEmpty()) {
            ui.words(composer, FpsWords.findSub(found), Ink.DIM, OneConfigPieces.NOTE);
        }
        OneConfigPieces.lines(ui, composer, FpsWords.describeFirst(catalog, found));
        OneConfigPieces.lines(ui, composer, FpsWords.describeRest(catalog, found));
        OneConfigPieces.buttons(ui, composer, (row, inner) -> ui.button(inner, Lang.get("hotwire.fps.again"), null,
                Style.Primary, true, () -> {
                    this.result = null;
                    this.picked = found.plan().picked();
                    this.plan = engine.planFpsTest(this.picked);
                    OneConfigTools.redraw();
                }));
    }

    private static void addCosts(OneConfigKit ui, HotwireEngine engine, FpsTest.Result found, String title,
            String typed, Predicate<FpsTest.Cost> wanted, List<Block> blocks) {
        List<FpsTest.Cost> costs = found.costs().stream().filter(wanted)
                .filter(cost -> new Mod("", cost.mod().name(), "", "", null, null).matches(typed)).toList();
        if (costs.isEmpty()) {
            return;
        }
        blocks.add(OneConfigPieces.heading(ui, title, Lang.get(title)));
        for (FpsTest.Cost cost : costs) {
            blocks.add(new Block("cost " + cost.mod().id(), (item, composer) -> ui.card(composer,
                    ui.wide(ui.plain()), null, null, (card, inner) -> drawCost(ui, engine, cost, inner))));
        }
    }

    private static void drawCost(OneConfigKit ui, HotwireEngine engine, FpsTest.Cost cost, Object composer)
            throws ReflectiveOperationException {
        String id = cost.mod().id();
        boolean on = engine.isOn(id);
        String with = FpsWords.describeWith(engine.getCatalog(), cost);
        ui.row(composer, ui.padded(ui.high(ui.wide(ui.plain()), COST_HIGH), ACROSS, 0), ACROSS, (row, inner) -> {
            ui.modIcon(inner, id, findVersion(engine, id), COST_ICON);
            ui.column(inner, ui.share(row), 1, (column, words) -> {
                ui.line(words, cost.mod().name(), on ? Ink.TEXT : Ink.DIM, OneConfigPieces.TEXT);
                if (!with.isEmpty()) {
                    ui.line(words, with, Ink.DIM, OneConfigPieces.NOTE);
                }
            });
            ui.columnToEnd(inner, ui.narrow(ui.plain(), FIGURES), 1, (column, words) -> {
                ui.line(words, FpsWords.describeFrames(cost), cost.share() > 0 ? Ink.WARN : Ink.GOOD,
                        OneConfigPieces.TEXT);
                ui.line(words, FpsWords.describeShare(cost), Ink.DIM, OneConfigPieces.NOTE);
            });
            ui.button(inner, Lang.get(on ? "hotwire.screen.turn_off" : "hotwire.screen.turn_on"), null,
                    on ? Style.Secondary : Style.Primary, true, () -> {
                        if (on) {
                            engine.turnOff(List.of(id));
                        } else {
                            engine.turnOn(List.of(id));
                        }
                    });
        });
    }
}
