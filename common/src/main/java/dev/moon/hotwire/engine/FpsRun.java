package dev.moon.hotwire.engine;

import dev.moon.hotwire.api.BrokenModPlan;
import dev.moon.hotwire.api.SwitchResult;
import dev.moon.hotwire.plan.BrokenModSearch;
import dev.moon.hotwire.plan.FpsFigures;
import dev.moon.hotwire.seam.Game;
import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.ui.FpsTest.Stage;
import dev.moon.hotwire.ui.FpsTest.Tested;
import dev.moon.hotwire.ui.FpsTest;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.list.ModCatalog;
import dev.moon.hotwire.ui.notices.Notice;
import dev.moon.hotwire.ui.notices.Notices;
import dev.moon.hotwire.ui.panels.BrokenModRun;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The FPS test. A thread of its own has one mod after the other turned off and back on, and counts the frames in
 * between. What stands out is measured again several times before it is called a cost.
 */
final class FpsRun {
    private static final Logger LOGGER = LoggerFactory.getLogger(FpsRun.class);
    private static final String CARD = "fps-test";
    // All of them at once, which no mod can be called.
    private static final String ALL = "*";

    private static final int COUNTED_MILLIS = 2000;
    private static final int LOOK_IN_MILLIS = 100;
    private static final int PARTS = 20;
    // Other programs only ever slow the game down, so its fastest moments say most about the game itself.
    private static final int FASTEST_PARTS = 5;
    // Classes that were just changed run slowly until the JVM has compiled them again.
    private static final int SETTLE_MILLIS = 900;
    private static final int SETTLE_SAMPLE_MILLIS = 300;
    private static final int LONGEST_SETTLE_MILLIS = 6000;
    private static final double SETTLED = 0.06;
    private static final int WARM_UP_MILLIS = 4000;
    private static final int LOOK_MILLIS = 200;
    private static final int BACK_MILLIS = 1500;
    private static final int OVER_SECONDS = 20;

    private static final int MOST_REPEATS = 25;
    // So few are measured several times each from the start.
    private static final int FEW = 5;
    private static final int MOST_AGAIN = 14;
    private static final int TOGETHER_ONES = 3;
    private static final int MOST_WITH = 3;
    private static final double LIKELY_SHOWN = 3.5;
    // With all mods on again it can't be a mod, so for now something else keeps the game from running as it did.
    private static final double SLOWED = 0.5;
    private static final int MOST_SLOWED = 6;

    // For the time that is left: how many are looked at again, by chance and for a reason, and how often each.
    private static final double AGAIN_BY_CHANCE = 0.16;
    private static final int AGAIN_FOR_REASON = 4;
    private static final double TIMES_AGAIN = 3.6;
    private static final int TIMES_ALONE = 6;
    private static final double FIRST_SECONDS = 8;
    private static final double NEWER = 0.2;

    /** What goes off for a measurement: one mod, or all of them. */
    private record Subject(String id, String name, List<String> mods) {
        static Subject of(Tested mod) {
            return new Subject(mod.id(), mod.name(), List.of(mod.id()));
        }
    }

    /** Notes when each frame begins, until it is ended. */
    private static final class FrameTimes implements Runnable {
        private static final int MOST = 1 << 16;
        private final Game game;
        private final long[] at = new long[MOST];
        private int count;
        private boolean ended;

        FrameTimes(Game game) {
            this.game = game;
            game.runSoon(this);
        }

        synchronized long[] end() {
            this.ended = true;
            return Arrays.copyOf(this.at, this.count);
        }

        @Override
        public synchronized void run() {
            if (!this.ended && this.count < MOST) {
                this.at[this.count++] = System.nanoTime();
                this.game.runSoon(this);
            }
        }
    }

    /** The test can't go on. The message is for the player. */
    private static final class Ended extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Ended(String why) {
            super(why, null, false, false);
        }
    }

    private final HotwireEngine engine;
    private final SwitchRequests switches;
    private final FpsTest.Plan plan;
    private final Game game = Games.getNow();
    private final FpsFigures figures = new FpsFigures();
    private final List<Double> usual = new ArrayList<>();
    private final Map<String, String> failed = new LinkedHashMap<>();
    private final Set<String> offNow = new LinkedHashSet<>();
    private final long began = System.nanoTime();
    private @Nullable Object world;
    private String view = "";
    private int repeatsLeft = MOST_REPEATS;
    private int slowedLeft = MOST_SLOWED;
    private double secondsEach = FIRST_SECONDS;
    private double left;
    private boolean moved;
    private boolean seen;
    private volatile boolean stopped;
    private volatile FpsTest.Step step = new FpsTest.Step(Stage.WARMING_UP, 0, 0, "", 0, 0, false);
    private volatile FpsTest.@Nullable Result result;

    private FpsRun(HotwireEngine engine, SwitchRequests switches, FpsTest.Plan plan) {
        this.engine = engine;
        this.switches = switches;
        this.plan = plan;
    }

    /**
     * The mods whose cost can be told apart: neither those that stay on, nor those many others can't do without.
     *
     * @param picked the only ones to test, or none for all of them
     */
    static FpsTest.Plan plan(HotwireEngine engine, Collection<String> picked) {
        ModCatalog catalog = engine.getCatalog();
        BrokenModPlan search = BrokenModRun.plan(engine, Set.of());
        Function<String, Set<String>> goingWith = BrokenModRun.findGoingWith(catalog);
        List<Tested> tested = new ArrayList<>();
        List<BrokenModPlan.Skip> skipped = new ArrayList<>(search.skipped());
        JvmParts parts = engine.findParts();
        for (String id : search.tested()) {
            Set<String> going = BrokenModSearch.findAllGoing(id, goingWith);
            List<String> with = going.stream()
                    .filter(other -> !other.equals(id) && !catalog.isHidden(other) && catalog.isOn(other)).toList();
            if (parts != null && going.stream().anyMatch(parts.runner().getSwitcher()::isWorldBound)) {
                skipped.add(new BrokenModPlan.Skip(id, Lang.get("hotwire.fps.skip.world")));
            } else if (with.size() > MOST_WITH) {
                skipped.add(new BrokenModPlan.Skip(id, Lang.get("hotwire.fps.skip.needed", with.size())));
            } else {
                tested.add(new Tested(id, catalog.name(id), with));
            }
        }
        if (!picked.isEmpty()) {
            tested.removeIf(mod -> !picked.contains(mod.id()));
            skipped.removeIf(skip -> !picked.contains(skip.modId()));
        }
        double seconds = countAll(tested.size()) * FIRST_SECONDS;
        return new FpsTest.Plan(List.copyOf(picked), tested, skipped, (int) Math.ceil(seconds / 60));
    }

    private static double countAll(int mods) {
        return mods == 0 ? 0 : mods <= FEW ? countFew(mods) + (mods > 1 ? TOGETHER_ONES : 0)
                : mods + countAgain(mods);
    }

    private static double countFew(int mods) {
        return Math.max(TIMES_ALONE, mods * TIMES_AGAIN);
    }

    private static double countAgain(int mods) {
        return Math.min(MOST_AGAIN, mods * AGAIN_BY_CHANCE + AGAIN_FOR_REASON) * TIMES_AGAIN + TOGETHER_ONES;
    }

    static FpsRun start(HotwireEngine engine, SwitchRequests switches, FpsTest.Plan plan) {
        FpsRun run = new FpsRun(engine, switches, plan);
        FpsTest.setUnderWay(true);
        engine.holdCacheFill(true);
        run.game.liftFrameLimit(true);
        LOGGER.info("[Hotwire] the FPS test begins with {} mods, {} are left out", plan.tested().size(),
                plan.skipped().size());
        Thread.ofPlatform().name("hotwire-fps-test").daemon().start(run::run);
        return run;
    }

    FpsTest.Step getStep() {
        return this.step;
    }

    /** What it found, once everything is back on. */
    FpsTest.@Nullable Result getResult() {
        return this.result;
    }

    /** The same, but only for the first who asks. */
    FpsTest.@Nullable Result takeResult() {
        FpsTest.Result found = this.seen ? null : this.result;
        this.seen |= found != null;
        return found;
    }

    void stop() {
        this.stopped = true;
    }

    @SuppressWarnings("checkstyle:IllegalCatch")
    private void run() {
        String why = "";
        try {
            this.measureAll();
        } catch (Ended e) {
            why = String.valueOf(e.getMessage());
        } catch (RuntimeException | LinkageError e) {
            LOGGER.warn("[Hotwire] the FPS test ended early", e);
            why = e.toString();
        }
        this.note(Stage.PUTTING_BACK, 0, 0, "");
        List<String> lost = this.putBack();
        String ended = why;
        this.game.runOnGame(() -> this.end(ended, lost));
    }

    private void measureAll() {
        List<Subject> tested = this.plan.tested().stream().map(Subject::of).toList();
        Map<String, Subject> byId = new LinkedHashMap<>();
        tested.forEach(mod -> byId.put(mod.id(), mod));
        this.left = countAll(tested.size());

        this.note(Stage.WARMING_UP, 0, 0, "");
        this.sleep(BACK_MILLIS);
        this.world = this.game.getWorld();
        this.awaitPlaying();
        // The first stretch comes after a switch, like all the others.
        if (this.turnOff(tested.getFirst())) {
            this.turnBackOn(tested.getFirst().name());
        }
        this.sleep(WARM_UP_MILLIS);
        this.addOn(this.count());

        boolean few = tested.size() <= FEW;
        for (int at = 0; at < tested.size() && !few; at++) {
            this.note(Stage.FIRST_LOOK, at + 1, tested.size(), tested.get(at).name());
            this.measure(tested.get(at), false);
            this.left = tested.size() - at - 1 + countAgain(tested.size());
        }
        List<Subject> open = few ? tested : this.figures.findWorthALook(MOST_AGAIN).stream().map(byId::get).toList();
        if (!few) {
            LOGGER.info("[Hotwire] the FPS test measures {} again, one stretch is off by {}%",
                    open.stream().map(Subject::id).toList(), toPercent(this.figures.findNoise()));
        }
        for (int at = 0; at < open.size(); at++) {
            Subject mod = open.get(at);
            this.left = (few ? countFew(tested.size()) / tested.size() : TIMES_AGAIN) * (open.size() - at)
                    + (tested.size() > 1 ? TOGETHER_ONES : 0);
            while (!this.figures.isDone(mod.id()) && !this.failed.containsKey(mod.id())) {
                this.note(few ? Stage.FIRST_LOOK : Stage.AGAIN, at + 1, open.size(), mod.name());
                this.measure(mod, true);
                this.left = Math.max(0, this.left - 1);
            }
        }
        List<String> all = tested.stream().map(Subject::id)
                .filter(id -> this.engine.isOn(id) && !this.failed.containsKey(id)).toList();
        for (int at = 1; at <= TOGETHER_ONES && all.size() > 1; at++) {
            this.left = TOGETHER_ONES + 1 - at;
            this.note(Stage.TOGETHER, at, TOGETHER_ONES, "");
            this.measure(new Subject(ALL, "", all), true);
        }
    }

    private void measure(Subject mod, boolean again) {
        long from = System.nanoTime();
        while (true) {
            String before = this.view;
            if (!this.turnOff(mod)) {
                break;
            }
            Rate without = this.count();
            String during = this.view;
            this.turnBackOn(mod.name());
            Rate with = this.count();
            // Whoever looks elsewhere sees another frame rate, so all three have to be of one view.
            boolean still = before.equals(during) && during.equals(this.view);
            boolean slowed = still && with.whole() < SLOWED * this.findUsual() && this.slowedLeft-- > 0;
            if (!slowed && (still || !this.mayRepeat())) {
                if (again) {
                    this.figures.addAgain(mod.id(), without.fastest(), with.fastest());
                    this.usual.add(with.whole());
                } else {
                    this.figures.addLook(mod.id(), without.fastest());
                    this.addOn(with);
                }
                LOGGER.info("[Hotwire] the FPS test: {} without {}, {} with it", without, mod.id(), with);
                break;
            }
            LOGGER.info("[Hotwire] the FPS test measures {} once more, {}", mod.id(),
                    still ? "something slowed the game down: " + with : "the view changed");
            if (!still) {
                this.figures.restart(mod.id());
                this.usual.clear();
                this.addOn(with);
            }
        }
        this.secondsEach += ((System.nanoTime() - from) / 1e9 - this.secondsEach) * NEWER;
    }

    private void addOn(Rate with) {
        this.figures.addOn(with.fastest());
        this.usual.add(with.whole());
    }

    private double findUsual() {
        return this.usual.stream().sorted().skip(this.usual.size() / 2).findFirst().orElse(0.0);
    }

    // Somebody who plays on would keep it going for ever.
    private boolean mayRepeat() {
        if (this.repeatsLeft == 0) {
            this.moved = true;
            return false;
        }
        this.repeatsLeft--;
        return true;
    }

    private boolean turnOff(Subject mod) {
        if (this.failed.containsKey(mod.id())) {
            return false;
        }
        if (!mod.mods().stream().allMatch(this.engine::isOn)) {
            this.failed.put(mod.id(), Lang.get("hotwire.fps.went_off"));
            return false;
        }
        SwitchResult off = this.change(true, mod.mods());
        if (off.isDone() && mod.mods().stream().noneMatch(this.engine::isOn)) {
            return true;
        }
        this.failed.put(mod.id(), off.message());
        LOGGER.info("[Hotwire] the FPS test leaves {} out: {}", mod.id(), off.message());
        this.turnBackOn(mod.name());
        return false;
    }

    private void turnBackOn(String name) {
        if (this.offNow.isEmpty()) {
            return;
        }
        SwitchResult on = this.change(false, List.copyOf(this.offNow));
        if (!this.offNow.isEmpty()) {
            throw new Ended(Lang.get("hotwire.fps.ended.stays_off", name, on.message()));
        }
    }

    private List<String> putBack() {
        if (!this.offNow.isEmpty()) {
            this.change(false, List.copyOf(this.offNow));
        }
        // One that can't come back mustn't keep the others off.
        for (String id : List.copyOf(this.offNow)) {
            this.change(false, List.of(id));
        }
        return List.copyOf(this.offNow);
    }

    private SwitchResult change(boolean off, List<String> ids) {
        CompletableFuture<SwitchResult> ended = new CompletableFuture<>();
        this.game.runOnGame(() -> {
            try {
                this.switches.switchFor(off, ids, true).whenComplete((done, error) -> ended.complete(done != null ? done
                        : new SwitchResult(SwitchResult.Kind.FAILED, List.of(), String.valueOf(error))));
            } catch (RuntimeException e) {
                ended.complete(new SwitchResult(SwitchResult.Kind.FAILED, List.of(), e.toString()));
            }
        });
        SwitchResult done = ended.join();
        this.offNow.addAll(off ? done.appliedNow() : List.of());
        this.offNow.removeIf(this.engine::isOn);
        return done;
    }

    // The frame rate of a stretch in which the player looked on and did nothing.
    private Rate count() {
        while (true) {
            this.awaitPlaying();
            this.game.runOnGame(() -> this.game.liftFrameLimit(true));
            this.settle();
            String from = this.game.findView();
            Rate rate = this.countFrames();
            this.view = this.game.findView();
            if (rate != null && (from.equals(this.view) || !this.mayRepeat())) {
                return rate;
            }
        }
    }

    // None when the player left the game for a moment.
    private @Nullable Rate countFrames() {
        long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(COUNTED_MILLIS);
        FrameTimes times = new FrameTimes(this.game);
        boolean played = true;
        while (played && System.nanoTime() < until) {
            this.sleep(LOOK_IN_MILLIS);
            played = this.game.isPlaying();
        }
        long[] at = times.end();
        return played ? Rate.of(at) : null;
    }

    /**
     * How many frames there were in a second.
     *
     * @param whole of all of the stretch
     * @param fastest of the fastest quarter of it
     */
    private record Rate(double whole, double fastest) {
        static @Nullable Rate of(long[] at) {
            int each = (at.length - 1) / PARTS;
            if (each < 1) {
                return null;
            }
            double[] parts = new double[PARTS];
            for (int part = 0; part < PARTS; part++) {
                parts[part] = findRate(at, part * each, each);
            }
            Arrays.sort(parts);
            return new Rate(findRate(at, 0, at.length - 1), Arrays.stream(parts, PARTS - FASTEST_PARTS, PARTS)
                    .average().orElse(0));
        }

        private static double findRate(long[] at, int from, int frames) {
            return frames * 1e9 / (at[from + frames] - at[from]);
        }

        @Override
        public String toString() {
            return Math.round(this.whole) + " (" + Math.round(this.fastest) + ")";
        }
    }

    private void settle() {
        long until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(LONGEST_SETTLE_MILLIS);
        this.sleep(SETTLE_MILLIS);
        double before = this.look();
        double now = this.look();
        while (Math.abs(now - before) > SETTLED * before && System.nanoTime() < until) {
            before = now;
            now = this.look();
        }
    }

    private double look() {
        long frames = this.game.countFrames();
        long from = System.nanoTime();
        this.sleep(SETTLE_SAMPLE_MILLIS);
        return (this.game.countFrames() - frames) * 1e9 / (System.nanoTime() - from);
    }

    // It measures the game as it is played: with no menu open, in front, and in the world it began in.
    private void awaitPlaying() {
        boolean waited = false;
        while (true) {
            if (this.stopped) {
                throw new Ended(Lang.get("hotwire.fps.ended.stopped"));
            }
            if (this.world == null || this.game.getWorld() != this.world) {
                throw new Ended(Lang.get("hotwire.fps.ended.left"));
            }
            boolean busy = this.engine.getProgress().isBusy();
            if (this.game.isPlaying() && !busy) {
                break;
            }
            if (!waited && !busy) {
                waited = true;
                this.setWaiting(true);
            }
            this.sleep(LOOK_MILLIS);
        }
        if (waited) {
            this.setWaiting(false);
            this.sleep(BACK_MILLIS);
        }
    }

    private void sleep(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Ended(e.toString());
        }
    }

    private void note(Stage stage, int at, int all, String name) {
        double gone = (System.nanoTime() - this.began) / 1e9;
        double seconds = stage == Stage.PUTTING_BACK ? 0 : this.left * this.secondsEach;
        this.step = new FpsTest.Step(stage, at, all, name, (int) Math.ceil(seconds / 60),
                gone / (gone + seconds + 1), false);
        this.showCard();
    }

    private void setWaiting(boolean waits) {
        FpsTest.Step now = this.step;
        this.step = new FpsTest.Step(now.stage(), now.at(), now.all(), now.name(), now.minutesLeft(), now.part(),
                waits);
        this.showCard();
    }

    private void showCard() {
        FpsTest.Step now = this.step;
        Notices.show(new Notice(now.waits() ? Notice.Kind.ASK : Notice.Kind.ON, now.waits()
                ? Lang.get("hotwire.fps.card.waits") : now.describe(), now.waits()
                ? Lang.get("hotwire.fps.card.waits_for") : now.describeLeft(), CARD, (float) now.part()));
    }

    private void end(String why, List<String> lost) {
        this.game.liftFrameLimit(false);
        this.engine.holdCacheFill(false);
        FpsTest.Result found = this.makeResult(why, lost);
        this.result = found;
        FpsTest.setUnderWay(false);
        Notices.drop(new Notice(Notice.Kind.ON, CARD, "", CARD));
        LOGGER.info("[Hotwire] the FPS test is over after {} s{}: {} FPS, {} without all of them, one stretch is off "
                + "by {}%, {}", (System.nanoTime() - this.began) / 1_000_000_000,
                why.isEmpty() ? "" : " (" + why + ")", found.usual(), found.together(),
                toPercent(this.figures.findNoise()), this.figures.findCosts());
        boolean plays = this.game.isPlaying();
        this.engine.getScreens().openOnFpsResult(plays);
        if (plays) {
            return;
        }
        if (!this.game.isHotwireShown()) {
            Notices.show(Notice.ofDone(Lang.get("hotwire.fps.over"), Lang.get("hotwire.fps.over.detail"))
                    .makeResting(OVER_SECONDS));
        }
    }

    private FpsTest.Result makeResult(String why, List<String> lost) {
        Map<String, Tested> byId = new LinkedHashMap<>();
        this.plan.tested().forEach(mod -> byId.put(mod.id(), mod));
        double usual = this.findUsual();
        List<FpsFigures.Cost> costs = new ArrayList<>(this.figures.findCosts());
        Optional<FpsFigures.Cost> together = costs.stream().filter(cost -> cost.id().equals(ALL)).findFirst();
        costs.removeIf(cost -> cost.id().equals(ALL));
        this.failed.remove(ALL);
        Function<FpsFigures.Cost, FpsTest.Cost> shown = cost -> new FpsTest.Cost(byId.get(cost.id()),
                (int) Math.round(cost.gain() * usual), cost.gain(), cost.range());
        List<FpsTest.Cost> sure = costs.stream().filter(FpsFigures.Cost::sure).map(shown).toList();
        List<FpsTest.Cost> open = why.isEmpty() ? List.of()
                : costs.stream().filter(FpsFigures.Cost::open).map(shown).toList();
        double noise = this.figures.findNoise();
        return new FpsTest.Result(this.plan, (int) Math.round(usual), sure, open,
                costs.size() - sure.size() - open.size(), Double.isNaN(noise) ? 0 : LIKELY_SHOWN * noise,
                together.map(cost -> (int) Math.round(usual * (1 + cost.gain()))).orElse(0),
                together.filter(cost -> Math.abs(cost.gain()) > cost.range()).isPresent(),
                this.failed.entrySet().stream().map(one -> new BrokenModPlan.Skip(one.getKey(), one.getValue()))
                        .toList(),
                why, this.figures.isHeld(), this.moved, lost);
    }

    private static String toPercent(double share) {
        return Double.isNaN(share) ? "?" : String.valueOf(Math.round(share * 1000) / 10.0);
    }
}
