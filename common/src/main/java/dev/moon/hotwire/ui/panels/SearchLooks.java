package dev.moon.hotwire.ui.panels;

import dev.moon.hotwire.plan.BrokenModSearch;
import dev.moon.hotwire.ui.Lang;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** How each mod of a search is drawn, one square for each, in Hotwire's menu and in OneConfig's. */
public final class SearchLooks {
    public enum Look { GONE, OFF, ON, FOUND }

    /** For how many seconds a step of the explanation stays. */
    public static final float BEAT = 2.6f;
    private static final int SHOWN = 16;
    private static final int SHOWN_FOUND = 10;
    private static final List<String> BEATS = List.of("hotwire.find.beat.half", "hotwire.find.beat.check",
            "hotwire.find.beat.again", "hotwire.find.beat.one");

    private SearchLooks() {
    }

    public static int countBeats() {
        return BEATS.size();
    }

    public static String describeBeat(int beat, int tested) {
        return Lang.get(BEATS.get(beat), BrokenModSearch.countRounds(Math.max(2, tested)));
    }

    public static List<Look> findBeat(int beat) {
        List<Look> looks = new ArrayList<>();
        for (int index = 0; index < SHOWN; index++) {
            boolean first = index < SHOWN / 2;
            looks.add(switch (beat) {
                case 0, 1 -> first ? Look.OFF : Look.ON;
                case 2 -> first ? Look.GONE : findLook(true, index < SHOWN * 3 / 4);
                default -> index == SHOWN_FOUND ? Look.FOUND : Look.GONE;
            });
        }
        return looks;
    }

    public static List<Look> findRun(BrokenModRun run) {
        BrokenModSearch search = run.getSearch();
        Set<String> off = new HashSet<>(search.getOff());
        Set<String> suspects = new HashSet<>(search.getSuspects());
        BrokenModSearch.Result result = search.getResult();
        List<Look> looks = new ArrayList<>();
        for (String id : search.getOrder()) {
            if (result != null) {
                looks.add(run.getPhase() == BrokenModRun.Phase.DONE && !run.isFailed() && !run.isStopped()
                        && isNamed(result, id) ? Look.FOUND : Look.GONE);
            } else {
                looks.add(findLook(suspects.contains(id), off.contains(id)));
            }
        }
        return looks;
    }

    private static Look findLook(boolean suspect, boolean off) {
        if (!suspect) {
            return Look.GONE;
        }
        return off ? Look.OFF : Look.ON;
    }

    private static boolean isNamed(BrokenModSearch.Result result, String id) {
        return switch (result) {
            case BrokenModSearch.Result.Found found -> found.id().equals(id);
            case BrokenModSearch.Result.Tied tied -> tied.ids().contains(id);
            case BrokenModSearch.Result.NotAmong ignored -> false;
        };
    }
}
