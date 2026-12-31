package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.api.BrokenModPlan;
import dev.moon.hotwire.seam.Games;
import dev.moon.hotwire.ui.FpsTest;
import dev.moon.hotwire.ui.Lang;
import dev.moon.hotwire.ui.ModScreenGame;
import dev.moon.hotwire.ui.list.ModCatalog;
import dev.moon.hotwire.ui.panels.BrokenModRun.Line;
import dev.moon.hotwire.ui.panels.BrokenModRun.Tone;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** What the FPS test says before and after it, for Hotwire's menu and for OneConfig's. */
public final class FpsWords {
    private static final double RESTLESS = 0.15;

    private FpsWords() {
    }

    public static List<Line> describePlan(FpsTest.Plan plan) {
        List<FpsTest.Tested> tested = plan.tested();
        if (tested.isEmpty()) {
            return List.of(new Line(Lang.get("hotwire.find.nothing"), Tone.TEXT));
        }
        String how = tested.size() == 1 ? Lang.get("hotwire.fps.how_one", tested.getFirst().name())
                : Lang.get("hotwire.fps.how", tested.size());
        return List.of(new Line(how + " " + (plan.minutes() == 1 ? Lang.get("hotwire.fps.takes_one")
                : Lang.get("hotwire.fps.takes", plan.minutes())), Tone.TEXT),
                new Line(Lang.get("hotwire.fps.still"), Tone.TEXT));
    }

    /** What the player should know about where they are, or null. */
    public static @Nullable Line describePlace(ModScreenGame game) {
        if (game.findImportStep() != null) {
            return new Line(Lang.get("hotwire.fps.importing"), Tone.WARN);
        } else if (Games.getNow().getWorld() == null) {
            return new Line(Lang.get("hotwire.fps.no_world"), Tone.WARN);
        }
        return game.isWorldLeftOnly() ? new Line(Lang.get("hotwire.fps.on_server"), Tone.WARN) : null;
    }

    public static boolean canStart(ModScreenGame game, FpsTest.Plan plan) {
        return Games.getNow().getWorld() != null && game.findImportStep() == null && !plan.tested().isEmpty();
    }

    public static String findTitle(FpsTest.Result found) {
        return Lang.get(!found.costs().isEmpty() ? "hotwire.fps.found" : found.ended().isEmpty()
                ? "hotwire.fps.none" : "hotwire.fps.title");
    }

    public static String findSub(FpsTest.Result found) {
        return found.usual() == 0 ? "" : Lang.get("hotwire.fps.usual", found.usual());
    }

    /** What stands above the mods that make a difference. */
    public static List<Line> describeFirst(ModCatalog catalog, FpsTest.Result found) {
        List<Line> lines = new ArrayList<>();
        if (!found.ended().isEmpty()) {
            lines.add(new Line(found.ended(), Tone.WARN));
        }
        if (!found.lost().isEmpty()) {
            lines.add(new Line(Lang.get("hotwire.find.not_back", BrokenModRun.joinNames(catalog, found.lost())),
                    Tone.BAD));
        }
        if (found.held()) {
            lines.add(new Line(Lang.get("hotwire.fps.held"), Tone.WARN));
        }
        return lines;
    }

    /** What stands below them. */
    public static List<Line> describeRest(ModCatalog catalog, FpsTest.Result found) {
        List<Line> lines = new ArrayList<>();
        if (!found.held()) {
            addFigures(catalog, found, lines);
        }
        for (BrokenModPlan.Skip skip : found.failed()) {
            lines.add(new Line(Lang.get("hotwire.fps.failed", catalog.name(skip.modId()), skip.why()), Tone.DIM));
        }
        if (found.moved()) {
            lines.add(new Line(Lang.get("hotwire.fps.moved"), Tone.DIM));
        }
        return lines;
    }

    private static void addFigures(ModCatalog catalog, FpsTest.Result found, List<Line> lines) {
        int tested = found.plan().tested().size() - found.failed().size();
        if (found.together() > 0) {
            lines.add(new Line(found.togetherShows()
                    ? Lang.get("hotwire.fps.all_off", tested, found.together(), found.usual())
                    : Lang.get("hotwire.fps.all_off.alike", tested), Tone.TEXT));
        }
        if (!found.open().isEmpty()) {
            lines.add(new Line(Lang.get("hotwire.fps.open", BrokenModRun.joinNames(catalog,
                    found.open().stream().map(cost -> cost.mod().id()).toList())), Tone.TEXT));
        }
        if (found.least() == 0 && (found.alike() > 0 || !found.ended().isEmpty())) {
            lines.add(new Line(Lang.get("hotwire.fps.unknown"), Tone.DIM));
        } else if (found.alike() > 0) {
            lines.add(new Line(describeAlike(found) + " " + Lang.get("hotwire.fps.alike.least",
                    Math.max(1, Math.round(found.least() * 100))), Tone.DIM));
        }
        if (found.least() > RESTLESS) {
            lines.add(new Line(Lang.get("hotwire.fps.restless"), Tone.WARN));
        }
    }

    private static String describeAlike(FpsTest.Result found) {
        List<FpsTest.Tested> tested = found.plan().tested();
        boolean all = found.alike() == tested.size();
        if (!all && !found.ended().isEmpty()) {
            return Lang.get("hotwire.fps.alike_measured", found.alike());
        }
        if (found.alike() == 1) {
            return all ? Lang.get("hotwire.fps.alike_only", tested.getFirst().name())
                    : Lang.get("hotwire.fps.alike_one");
        }
        return Lang.get(all ? "hotwire.fps.alike_all" : "hotwire.fps.alike", found.alike());
    }

    public static String describeFrames(FpsTest.Cost cost) {
        return Lang.get(cost.share() > 0 ? "hotwire.fps.costs" : "hotwire.fps.gives", Math.abs(cost.frames()));
    }

    public static String describeShare(FpsTest.Cost cost) {
        return Lang.get("hotwire.fps.share", (int) Math.round(Math.abs(cost.share()) * 100),
                Math.max(1, Math.round(cost.range() * 100)));
    }

    /** The mods that went off with it, or nothing. */
    public static String describeWith(ModCatalog catalog, FpsTest.Cost cost) {
        List<String> with = cost.mod().with();
        return with.isEmpty() ? "" : Lang.get("hotwire.fps.with", BrokenModRun.joinNames(catalog, with));
    }
}
