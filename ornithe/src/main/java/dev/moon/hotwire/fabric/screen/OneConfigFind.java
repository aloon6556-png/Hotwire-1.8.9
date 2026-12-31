package dev.moon.hotwire.fabric.screen;

import dev.moon.hotwire.api.BrokenModPlan;
import dev.moon.hotwire.engine.EngineScreens;
import dev.moon.hotwire.engine.HotwireEngine;
import dev.moon.hotwire.fabric.ModViews;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Block;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Ink;
import dev.moon.hotwire.fabric.screen.OneConfigKit.Style;
import dev.moon.hotwire.fabric.screen.OneConfigPieces.Mod;
import dev.moon.hotwire.ui.FpsTest;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.list.ModCatalog;
import dev.moon.hotwire.ui.list.ModStatus;
import dev.moon.hotwire.ui.notices.Notice;
import dev.moon.hotwire.ui.notices.Notices;
import dev.moon.hotwire.ui.panels.BrokenModRun;
import dev.moon.hotwire.ui.panels.FindBrokenPanel;
import dev.moon.hotwire.ui.panels.SearchLooks;
import dev.moon.hotwire.ui.panels.SearchLooks.Look;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** "Find mod conflicts" in OneConfig's menu. The search itself is the one of Hotwire's own menu. */
final class OneConfigFind implements OneConfigTools.Page {
    private static final int TICKS = 20;
    private static final int STUCK = 3 * TICKS;
    private static final int BEAT = Math.round(SearchLooks.BEAT * TICKS);
    private static final int MOST_BIG = 48;
    private static final float BIG = 16;
    private static final float SMALL = 9;
    private static final float GONE = 0.4F;
    private static final float APART = 4;

    private @Nullable BrokenModPlan plan;
    private final Set<String> pins = new LinkedHashSet<>();
    private int clock;
    private int idle;
    private boolean ours;
    private boolean told;
    private String before = "";
    private int askedRound;

    @Override
    public String getTitle() {
        return Lang.get("hotwire.find.title");
    }

    @Override
    public void open(HotwireEngine engine) {
        dropCard();
        if (BrokenModRun.getCurrent() != null) {
            this.ours = true;
            return;
        }
        this.clock = 0;
        this.pins.clear();
        this.pins.addAll(engine.getSearchPins());
        if (!FpsTest.isUnderWay() && !engine.getSearchSetup().isEmpty() && BrokenModRun.findCutOff(engine).isEmpty()) {
            engine.setSearchSetup(List.of());
        }
        this.planAgain(engine);
    }

    @Override
    public void openElsewhere(HotwireEngine engine) {
        engine.getScreens().openOnFindBroken();
    }

    @Override
    public boolean isDue(HotwireEngine engine) {
        BrokenModRun run = BrokenModRun.getCurrent();
        return this.ours && run != null && (run.needsWorldReopen() || run.getPhase() == BrokenModRun.Phase.ASKING
                || run.getPhase() == BrokenModRun.Phase.DONE);
    }

    private static void dropCard() {
        Notices.drop(new Notice(Notice.Kind.ASK, FindBrokenPanel.CARD, "", FindBrokenPanel.CARD));
    }

    private BrokenModPlan planAgain(HotwireEngine engine) {
        BrokenModPlan made = BrokenModRun.plan(engine, this.pins);
        this.plan = made;
        engine.prepareAhead(BrokenModRun.findFirstOff(engine, made), true);
        return made;
    }

    @Override
    public void tick(HotwireEngine engine, boolean shown) {
        BrokenModRun run = BrokenModRun.getCurrent();
        if (run == null) {
            if (this.told) {
                dropCard();
            }
            this.ours = false;
            this.told = false;
            this.askedRound = 0;
            this.idle = 0;
            if (shown && ++this.clock % BEAT == 0) {
                OneConfigTools.redraw();
            }
            this.before = "";
            return;
        }
        boolean switching = isSwitching(run) && !engine.getProgress().isBusy();
        this.idle = switching ? this.idle + 1 : 0;
        String now = run.getPhase() + " " + run.getRound() + " " + run.needsWorldReopen() + " " + this.isStuck() + " "
                + engine.getProgress().isBusy();
        if (!now.equals(this.before)) {
            this.before = now;
            if (shown) {
                dropCard();
                OneConfigTools.redraw();
            }
        }
        if (this.ours && run.getPhase() == BrokenModRun.Phase.ASKING && run.getRound() != this.askedRound) {
            this.askedRound = run.getRound();
            leave(engine, run);
        }
        if (this.ours && !this.told && run.getPhase() == BrokenModRun.Phase.DONE && ModViews.openScreen() == null) {
            this.told = true;
            tellEnd(engine, run);
        }
        if (shown && run.needsWorldReopen()) {
            // The page asks for that itself.
            dropCard();
        }
    }

    // It may be among the mods that are off for the search.
    private static boolean isMenuOn(HotwireEngine engine) {
        return engine.isOn("oneconfig");
    }

    /** Says what came out where the menu closed on the way there, as when the world was opened again. */
    private static void tellEnd(HotwireEngine engine, BrokenModRun run) {
        Notices.show(new Notice(Notice.Kind.ASK, run.findEnd().title(), Lang.get(isMenuOn(engine)
                ? "hotwire.oneconfig.result" : "hotwire.oneconfig.result_off"), FindBrokenPanel.CARD));
    }

    private static boolean isSwitching(BrokenModRun run) {
        return !run.needsWorldReopen() && (run.getPhase() == BrokenModRun.Phase.SWITCHING
                || run.getPhase() == BrokenModRun.Phase.RESTORING);
    }

    private boolean isStuck() {
        return this.idle > STUCK;
    }

    /** Lets the player look whether the problem is still there, with a card that reminds them to answer. */
    private static void leave(HotwireEngine engine, BrokenModRun run) {
        int round = run.getRound();
        int rounds = run.getRounds();
        Notices.show(new Notice(Notice.Kind.ASK, Lang.get("hotwire.find.card", round, rounds),
                Lang.get(isMenuOn(engine) ? "hotwire.oneconfig.answer" : "hotwire.find.card_detail"), FindBrokenPanel.CARD, (round - 1) / (float) rounds));
        OneConfigTools.close(engine);
    }

    @Override
    public void draw(OneConfigKit ui, HotwireEngine engine, Object composer) throws ReflectiveOperationException {
        String typed = ui.getSearch(composer);
        BrokenModRun run = BrokenModRun.getCurrent();
        List<Block> blocks = new ArrayList<>();
        if (run != null) {
            blocks.add(OneConfigPieces.panel(ui, "run", (panel, inner) -> this.drawRun(ui, engine, run, inner)));
        } else if (FpsTest.isUnderWay()) {
            blocks.add(OneConfigPieces.panel(ui, "fps", (panel, inner) ->
                    ui.words(inner, Lang.get("hotwire.fps.runs"), Ink.TEXT, OneConfigPieces.TEXT)));
        } else {
            this.addOpening(ui, engine, typed, blocks);
        }
        ui.page(composer, OneConfigPieces.GAP, blocks);
    }

    private void addOpening(OneConfigKit ui, HotwireEngine engine, String typed, List<Block> blocks) {
        List<String> off = BrokenModRun.findCutOff(engine);
        if (!off.isEmpty()) {
            blocks.add(OneConfigPieces.panel(ui, "cut off", (panel, inner) -> drawCutOff(ui, engine, off, inner)));
            return;
        }
        BrokenModPlan made = this.plan == null ? this.planAgain(engine) : this.plan;
        if (typed.isBlank()) {
            blocks.add(OneConfigPieces.panel(ui, "start", (panel, inner) -> this.drawStart(ui, engine, made, inner)));
        }
        blocks.add(OneConfigPieces.heading(ui, "keep", Lang.get("hotwire.find.keep")));
        blocks.addAll(OneConfigPieces.mods(ui, "mod", this.findMods(engine, made).stream()
                .filter(mod -> mod.matches(typed)).toList()));
    }

    private void drawStart(OneConfigKit ui, HotwireEngine engine, BrokenModPlan made, Object composer)
            throws ReflectiveOperationException {
        int beat = this.clock / BEAT % SearchLooks.countBeats();
        int count = made.tested().size();
        drawSquares(ui, SearchLooks.findBeat(beat), composer);
        ui.words(composer, SearchLooks.describeBeat(beat, count), Ink.DIM, OneConfigPieces.NOTE);
        String facts = count == 1 ? Lang.get("hotwire.find.facts_one")
                : Lang.get("hotwire.find.facts", count, made.rounds());
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            ui.column(inner, ui.share(row), 0, (column, words) -> ui.words(words, count == 0
                    ? Lang.get("hotwire.find.nothing") : facts, Ink.TEXT, OneConfigPieces.TEXT));
            ui.button(inner, Lang.get("hotwire.find.start"), null, Style.Primary, count > 0,
                    () -> this.start(engine));
        });
    }

    private void start(HotwireEngine engine) {
        if (engine.getProgress().isBusy() || FpsTest.isUnderWay() || BrokenModRun.getCurrent() != null) {
            engine.showMessage(Lang.get("hotwire.screen.still_switching"), true);
            return;
        }
        // Mods may have been switched since the plan was shown.
        BrokenModPlan now = this.planAgain(engine);
        if (!now.tested().isEmpty()) {
            this.ours = true;
            this.askedRound = 0;
            this.idle = 0;
            BrokenModRun.start(engine, now);
        }
        OneConfigTools.redraw();
    }

    private List<Mod> findMods(HotwireEngine engine, BrokenModPlan made) {
        Map<String, String> staying = new HashMap<>();
        made.skipped().forEach(skip -> staying.put(skip.modId(), skip.why()));
        ModCatalog catalog = engine.getCatalog();
        List<Mod> mods = new ArrayList<>();
        for (ModStatus mod : engine.getMods()) {
            String id = mod.id();
            if (catalog.isHidden(id) || !catalog.isOn(id)) {
                continue;
            }
            String why = staying.get(id);
            boolean pinned = this.pins.contains(id);
            mods.add(why == null || pinned ? new Mod(id, mod.name(), mod.version(), "", pinned,
                    () -> this.turnPin(engine, id)) : new Mod(id, mod.name(), mod.version(), why, null, null));
        }
        mods.sort(Comparator.comparing(mod -> mod.name().toLowerCase(Locale.ROOT)));
        return mods;
    }

    private void turnPin(HotwireEngine engine, String id) {
        if (!this.pins.remove(id)) {
            this.pins.add(id);
        }
        engine.setSearchPins(List.copyOf(this.pins));
        this.planAgain(engine);
        OneConfigTools.redraw();
    }

    private static void drawCutOff(OneConfigKit ui, HotwireEngine engine, List<String> off, Object composer)
            throws ReflectiveOperationException {
        ui.line(composer, Lang.get("hotwire.find.cut_off.title"), Ink.TEXT, OneConfigPieces.TITLE);
        ui.words(composer, Lang.get("hotwire.find.cut_off.line", off.size()), Ink.TEXT, OneConfigPieces.TEXT);
        ui.words(composer, BrokenModRun.joinNames(engine.getCatalog(), off), Ink.DIM, OneConfigPieces.NOTE);
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            ui.button(inner, Lang.get("hotwire.find.cut_off.turn_on"), null, Style.Primary, true, () -> {
                engine.setSearchSetup(List.of());
                engine.turnOn(off);
                OneConfigTools.redraw();
            });
            ui.button(inner, Lang.get("hotwire.find.cut_off.leave"), null, Style.Secondary, true, () -> {
                engine.setSearchSetup(List.of());
                OneConfigTools.redraw();
            });
        });
    }

    private static void drawSquares(OneConfigKit ui, List<Look> looks, Object composer)
            throws ReflectiveOperationException {
        float side = looks.size() <= MOST_BIG ? BIG : SMALL;
        ui.flow(composer, ui.wide(ui.plain()), APART, (flow, inner) -> {
            for (Look look : looks) {
                ui.square(inner, switch (look) {
                    case ON -> Ink.ACCENT;
                    case OFF -> Ink.DIM;
                    case GONE -> Ink.TRACK;
                    case FOUND -> Ink.BAD;
                }, side, look == Look.GONE ? GONE : 1);
            }
        });
    }

    private void drawRun(OneConfigKit ui, HotwireEngine engine, BrokenModRun run, Object composer)
            throws ReflectiveOperationException {
        String round = Lang.get("hotwire.find.round", run.getRound(), run.getRounds());
        // Every state of it is a group of its own, as Compose would take one's button for another's.
        int part = run.needsWorldReopen() ? BrokenModRun.Phase.values().length : run.getPhase().ordinal();
        ui.group(composer, part, (any, inner) -> {
            if (run.needsWorldReopen()) {
                this.drawReopen(ui, engine, run, inner);
                return;
            }
            switch (run.getPhase()) {
                case SWITCHING -> this.drawSwitching(ui, run, round, inner);
                case RESTORING -> this.drawSwitching(ui, run, Lang.get("hotwire.find.restoring"), inner);
                case ASKING -> this.drawQuestion(ui, engine, run, round, inner);
                case DONE -> drawEnd(ui, engine, run, inner);
            }
        });
    }

    private static void head(OneConfigKit ui, BrokenModRun run, String title, Object composer)
            throws ReflectiveOperationException {
        ui.words(composer, title, Ink.TEXT, OneConfigPieces.TITLE);
        drawSquares(ui, SearchLooks.findRun(run), composer);
    }

    private void drawSwitching(OneConfigKit ui, BrokenModRun run, String title, Object composer)
            throws ReflectiveOperationException {
        head(ui, run, title, composer);
        ui.words(composer, Lang.get("hotwire.find.switching"), Ink.DIM, OneConfigPieces.NOTE);
        ui.progress(composer, null);
        if (this.isStuck()) {
            ui.button(composer, Lang.get("hotwire.find.stop"), null, Style.Danger, true, () -> {
                if (run.getPhase() == BrokenModRun.Phase.SWITCHING) {
                    run.stop();
                } else {
                    run.checkSwitch();
                }
                this.idle = 0;
                OneConfigTools.redraw();
            });
        }
    }

    private void drawReopen(OneConfigKit ui, HotwireEngine engine, BrokenModRun run, Object composer)
            throws ReflectiveOperationException {
        // A server is left, not saved and opened again, so the words are the ones of a switch that leaves it.
        boolean leaves = engine.isWorldLeftOnly();
        boolean restoring = run.getPhase() == BrokenModRun.Phase.RESTORING;
        head(ui, run, Lang.get(leaves ? "hotwire.reopen.title.leave" : "hotwire.find.reopen.title"), composer);
        ui.words(composer, Lang.get(leaves ? "hotwire.reopen.plan.leave" : "hotwire.find.reopen.line"), Ink.TEXT,
                OneConfigPieces.TEXT);
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            ui.button(inner, Lang.get(leaves ? "hotwire.reopen.leave_and_switch" : "hotwire.find.reopen.yes"), null,
                    Style.Primary, true, () -> {
                        run.allowWorldReopen();
                        OneConfigTools.redraw();
                    });
            ui.button(inner, Lang.get(restoring ? "hotwire.find.cut_off.leave" : "hotwire.find.stop"), null,
                    Style.Secondary, true, () -> {
                        if (restoring) {
                            run.leaveWorldClosed();
                            OneConfigTools.redraw();
                        } else {
                            stop(engine, run);
                        }
                    });
        });
    }

    private static void stop(HotwireEngine engine, BrokenModRun run) {
        if (!engine.getProgress().isBusy()) {
            run.stop();
            OneConfigTools.redraw();
        }
    }

    private void drawQuestion(OneConfigKit ui, HotwireEngine engine, BrokenModRun run, String round, Object composer)
            throws ReflectiveOperationException {
        List<String> question = run.getQuestion();
        head(ui, run, round, composer);
        ui.words(composer, question.get(0), Ink.DIM, OneConfigPieces.NOTE);
        ui.words(composer, question.get(1), Ink.TEXT, OneConfigPieces.TITLE);
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            ui.button(inner, Lang.get("hotwire.find.still"), "close", Style.Primary, true,
                    () -> answer(engine, run, true));
            ui.button(inner, Lang.get("hotwire.find.fixed"), "tick", Style.Primary, true,
                    () -> answer(engine, run, false));
            ui.button(inner, Lang.get("hotwire.find.unsure"), null, Style.Secondary, true, () -> leave(engine, run));
            ui.space(inner, ui.share(row));
            ui.button(inner, Lang.get("hotwire.find.stop"), null, Style.Danger, true, () -> stop(engine, run));
        });
    }

    private static void answer(HotwireEngine engine, BrokenModRun run, boolean stillThere) {
        if (!engine.getProgress().isBusy()) {
            run.answer(stillThere);
            OneConfigTools.redraw();
        }
    }

    private static void drawEnd(OneConfigKit ui, HotwireEngine engine, BrokenModRun run, Object composer)
            throws ReflectiveOperationException {
        BrokenModRun.End end = run.findEnd();
        head(ui, run, end.title(), composer);
        OneConfigPieces.lines(ui, composer, end.lines());
        List<String> named = run.getNamed();
        OneConfigPieces.buttons(ui, composer, (row, inner) -> {
            if (named.isEmpty()) {
                ui.button(inner, Lang.get("hotwire.button.close"), null, Style.Primary, true,
                        () -> finish(engine, run));
                return;
            }
            String name = run.findNamedName();
            ui.button(inner, Lang.get("hotwire.find.leave_off"), null, Style.Primary, true,
                    () -> finish(engine, run));
            ui.button(inner, Lang.get("hotwire.find.turn_on"), null, Style.Secondary, true, () -> {
                run.restoreNamed();
                OneConfigTools.redraw();
            });
            ui.space(inner, ui.share(row));
            ui.button(inner, Lang.get("hotwire.find.report"), null, Style.Ghost, true, () -> {
                finish(engine, run);
                EngineScreens screens = engine.getScreens();
                screens.openOnSearchReport(name);
            });
        });
    }

    private static void finish(HotwireEngine engine, BrokenModRun run) {
        run.leaveOff();
        BrokenModRun.end();
        OneConfigTools.getFind().planAgain(engine);
        OneConfigTools.redraw();
    }

    /** What its tile says in place of what it is, while a search goes on, or nothing. */
    static String describeRun() {
        BrokenModRun run = BrokenModRun.getCurrent();
        return run == null || run.getPhase() == BrokenModRun.Phase.DONE ? ""
                : Lang.get("hotwire.find.round", run.getRound(), run.getRounds());
    }
}
