package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.api.BrokenModPlan;
import dev.moon.hotwire.ui.FpsTest;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.ModScreenGame;
import dev.moon.hotwire.ui.list.ModCatalog;
import dev.moon.hotwire.ui.widgets.Kit;
import dev.moon.hotwire.ui.widgets.Line;
import dev.moon.hotwire.ui.widgets.Palette;
import dev.moon.hotwire.ui.widgets.Part;
import dev.moon.hotwire.ui.widgets.Sheet;
import dev.moon.hotwire.ui.widgets.TextField;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/** The FPS test: what it will measure, how far it is, and which mods cost frames. */
public final class FpsPanel extends Sheet {
    private static final int SKIPPED_TALL = 74;
    private static final int COSTS_TALL = 150;
    private static final int TURN_WIDE = 64;

    private final ModScreenGame game;
    private final ModCatalog catalog;
    private FpsTest.@Nullable Step shown;
    private FpsTest.@Nullable Result result;
    private boolean underWay;
    private boolean stopping;

    @SuppressWarnings("this-escape")
    public FpsPanel(ModScreenGame game) {
        super(440, null);
        this.game = game;
        this.catalog = game.getCatalog();
        this.setMark("fps");
    }

    /** Opens again what is going on, or what came of it while the screen was closed. */
    public void resume() {
        if (this.game.findFpsStep() != null) {
            this.follow();
            this.show();
            return;
        }
        FpsTest.Result found = this.game.takeFpsResult();
        if (found != null) {
            this.fillResult(found);
            this.show();
        }
    }

    public void present(Collection<String> picked) {
        if (this.game.findFpsStep() != null) {
            this.follow();
        } else {
            this.fillStart(this.game.planFpsTest(picked));
        }
        this.show();
    }

    /** Shows which of the mods are on now, as one was switched from here. */
    public void onSwitched() {
        if (this.open() && this.result != null) {
            this.fillResult(this.result);
        }
    }

    private void head(String title, String sub) {
        this.title.set(title);
        this.setSub(sub);
        this.body.clear();
        this.buttons.clear();
    }

    private void fillStart(FpsTest.Plan plan) {
        this.result = null;
        this.head(Lang.get("hotwire.fps.title"), Lang.get("hotwire.fps.sub"));
        FpsWords.describePlan(plan).forEach(line -> this.body.with(FindBrokenPanel.makeLine(line)));
        BrokenModRun.Line place = FpsWords.describePlace(this.game);
        if (place != null) {
            this.body.with(FindBrokenPanel.makeLine(place));
        }
        if (!plan.skipped().isEmpty()) {
            Line list = Kit.column().gap(4);
            plan.skipped().forEach(skip -> list.with(this.makeSkipped(skip)));
            this.body.with(Kit.dim(Lang.get("hotwire.fps.skipped", plan.skipped().size())),
                    Kit.column(Kit.scroll(list).capAt(SKIPPED_TALL)).pad(6, 4).face(Palette.HAIRLINE));
        }
        FpsTest.Result last = this.game.getFpsResult();
        if (last != null) {
            this.buttons.with(Kit.push(Lang.get("hotwire.fps.last"), () -> this.fillResult(last)));
        }
        this.buttons.with(Kit.space(), this.setLead(Kit.lead(Lang.get("hotwire.find.start"),
                () -> this.game.startFpsTest(plan))).active(FpsWords.canStart(this.game, plan)),
                Kit.push(Lang.get("hotwire.find.not_now"), this::dismiss));
    }

    private Part makeSkipped(BrokenModPlan.Skip skip) {
        String name = this.catalog.name(skip.modId());
        return Kit.row(Kit.picture(() -> this.game.findIcon(skip.modId()), name, 10), Kit.text(name).grow(1),
                Kit.text(skip.why(), Palette.FAINT)).gap(5).cross(Line.Cross.CENTER);
    }

    private void follow() {
        this.underWay = true;
        this.stopping = false;
        this.result = null;
        this.shown = this.game.findFpsStep();
        this.fillStep();
    }

    private void fillStep() {
        FpsTest.Step now = this.shown;
        this.head(Lang.get("hotwire.fps.title"), Lang.get(this.stopping ? "hotwire.find.restoring"
                : "hotwire.fps.waits"));
        if (now == null) {
            return;
        }
        this.body.with(Kit.text(now.describe()).wrap(), Kit.meter(now::part), Kit.dim(this.stopping ? ""
                : now.describeLeft()));
        this.buttons.with(Kit.push(Lang.get("hotwire.find.stop"), () -> {
            this.stopping = true;
            this.game.stopFpsTest();
            this.fillStep();
        }).active(!this.stopping), Kit.space(), this.setLead(Kit.lead(Lang.get("hotwire.fps.go_on"),
                this.game::goOnWithFpsTest)).active(!this.stopping));
    }

    @Override
    public void step(float dt) {
        if (this.underWay && this.open()) {
            FpsTest.Step now = this.game.findFpsStep();
            if (now == null) {
                this.underWay = false;
                FpsTest.Result found = this.game.takeFpsResult();
                if (found == null) {
                    this.dismiss();
                } else {
                    this.fillResult(found);
                }
            } else if (!Objects.equals(now, this.shown)) {
                this.shown = now;
                this.fillStep();
            }
        }
        super.step(dt);
    }

    private void fillResult(FpsTest.Result found) {
        this.result = found;
        this.head(FpsWords.findTitle(found), FpsWords.findSub(found));
        FpsWords.describeFirst(this.catalog, found)
                .forEach(line -> this.body.with(FindBrokenPanel.makeLine(line)));
        if (!found.held() && !found.costs().isEmpty()) {
            Line list = Kit.column().gap(4);
            this.fillCosts(list, "hotwire.fps.costing", found, cost -> cost.share() > 0);
            this.fillCosts(list, "hotwire.fps.helping", found, cost -> cost.share() <= 0);
            this.body.with(Kit.scroll(list).capAt(COSTS_TALL));
        }
        FpsWords.describeRest(this.catalog, found).forEach(line -> this.body.with(FindBrokenPanel.makeLine(line)));
        this.buttons.with(Kit.push(Lang.get("hotwire.fps.again"), () -> this.present(found.plan().picked())),
                Kit.space(),
                this.setLead(Kit.lead(Lang.get("hotwire.button.done"), this::dismiss)));
    }

    private void fillCosts(Line list, String title, FpsTest.Result found, Predicate<FpsTest.Cost> wanted) {
        List<FpsTest.Cost> costs = found.costs().stream().filter(wanted).toList();
        if (!costs.isEmpty()) {
            list.with(Kit.dim(Lang.get(title)));
            costs.forEach(cost -> list.with(this.makeRow(cost)));
        }
    }

    private Part makeRow(FpsTest.Cost cost) {
        FpsTest.Tested mod = cost.mod();
        String id = mod.id();
        boolean on = this.catalog.isOn(id);
        Line words = Kit.column(Kit.text(mod.name(), on ? Palette.TEXT : Palette.FAINT)).gap(3);
        String with = FpsWords.describeWith(this.catalog, cost);
        if (!with.isEmpty()) {
            words.with(Kit.dim(with));
        }
        Line figures = Kit.column(Kit.text(FpsWords.describeFrames(cost), cost.share() > 0 ? Palette.WARN
                : Palette.GOOD), Kit.dim(FpsWords.describeShare(cost))).gap(3).cross(Line.Cross.END);
        Part turn = Kit.push(Lang.get(on ? "hotwire.screen.turn_off" : "hotwire.screen.turn_on"), () -> {
            if (on) {
                this.game.turnOff(List.of(id));
            } else {
                this.game.turnOn(List.of(id));
            }
        }).width(TURN_WIDE);
        return Kit.row(Kit.picture(() -> this.game.findIcon(id), mod.name(), 16), words.grow(1), figures, turn)
                .gap(8).pad(2, 2).cross(Line.Cross.CENTER);
    }

    @Override
    public boolean onKey(int key, int modifiers) {
        if (key == TextField.ESCAPE) {
            if (this.underWay && !this.stopping) {
                this.game.goOnWithFpsTest();
            } else if (!this.underWay) {
                this.dismiss();
            }
            return true;
        }
        return super.onKey(key, modifiers);
    }
}
