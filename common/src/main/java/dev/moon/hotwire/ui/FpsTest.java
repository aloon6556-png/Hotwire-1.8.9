package dev.moon.hotwire.ui;

import dev.moon.hotwire.api.BrokenModPlan;
import java.util.List;

/** The FPS test as its window sees it: what it will measure, how far it is, and what it found. */
public final class FpsTest {
    private static volatile boolean underWay;

    /** A mod to test, with the mods that need it and so go off with it. */
    public record Tested(String id, String name, List<String> with) {
        public Tested {
            with = List.copyOf(with);
        }
    }

    /**
     * @param picked the only mods the player wants tested, or none for all of them
     * @param minutes about how long it takes
     */
    public record Plan(List<String> picked, List<Tested> tested, List<BrokenModPlan.Skip> skipped, int minutes) {
        public Plan {
            picked = List.copyOf(picked);
            tested = List.copyOf(tested);
            skipped = List.copyOf(skipped);
        }
    }

    public enum Stage {
        WARMING_UP, FIRST_LOOK, AGAIN, TOGETHER, PUTTING_BACK
    }

    /**
     * @param at the mod it is at, of so many in this stage
     * @param part how much of it is done, from 0 to 1
     * @param waits whether it waits for the player to be back in the game
     */
    public record Step(Stage stage, int at, int all, String name, int minutesLeft, double part, boolean waits) {
        public String describe() {
            return switch (this.stage) {
                case WARMING_UP -> Lang.get("hotwire.fps.stage.begins");
                case FIRST_LOOK -> Lang.get("hotwire.fps.stage.first", this.at, this.all, this.name);
                case AGAIN -> Lang.get("hotwire.fps.stage.again", this.at, this.all, this.name);
                case TOGETHER -> Lang.get("hotwire.fps.stage.together");
                case PUTTING_BACK -> Lang.get("hotwire.find.restoring");
            };
        }

        public String describeLeft() {
            return this.stage == Stage.PUTTING_BACK ? "" : this.minutesLeft <= 1 ? Lang.get("hotwire.fps.left_one")
                    : Lang.get("hotwire.fps.left", this.minutesLeft);
        }
    }

    /**
     * @param frames how many more frames a second there are without the mod
     * @param share the same as a share of the usual frame rate
     * @param range how far off that share can be
     */
    public record Cost(Tested mod, int frames, double share, double range) {
    }

    /**
     * @param plan what was to be measured
     * @param usual the frame rate with every mod on
     * @param costs the mods that make a difference, the one that costs most first
     * @param open the mods that stood out once, in a test that ended before it looked at them again
     * @param alike how many more were measured and made none that shows
     * @param least the share from which on a difference would likely have shown, or 0 if that isn't known
     * @param together the frame rate with all of them off, or 0 if it wasn't measured
     * @param togetherShows whether that is more than chance explains
     * @param failed the mods that did not go off
     * @param ended why it ended before it was through, or nothing
     * @param held whether the frame rate never moved, so that something outside the game must be holding it
     * @param moved whether the player moved while it measured
     * @param lost the mods that could not be turned back on
     */
    public record Result(Plan plan, int usual, List<Cost> costs, List<Cost> open, int alike, double least,
            int together, boolean togetherShows, List<BrokenModPlan.Skip> failed, String ended, boolean held,
            boolean moved, List<String> lost) {
        public Result {
            costs = List.copyOf(costs);
            open = List.copyOf(open);
            failed = List.copyOf(failed);
            lost = List.copyOf(lost);
        }
    }

    private FpsTest() {
    }

    public static boolean isUnderWay() {
        return underWay;
    }

    public static void setUnderWay(boolean now) {
        underWay = now;
    }
}
