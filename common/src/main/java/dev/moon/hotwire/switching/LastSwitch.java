package dev.moon.hotwire.switching;

import java.util.List;
import org.jspecify.annotations.Nullable;

public final class LastSwitch {
    public record Entry(List<String> off, List<String> on, int run, String said) {
        public Entry {
            off = List.copyOf(off);
            on = List.copyOf(on);
        }
    }

    private static volatile @Nullable Entry last;

    private LastSwitch() {
    }

    public static Entry note(List<String> off, List<String> on, int run, String said) {
        Entry made = new Entry(off, on, run, said);
        last = made;
        return made;
    }

    public static @Nullable Entry find(int runNow) {
        Entry made = last;
        if (made != null && made.run() != runNow) {
            last = null;
            return null;
        }
        return made;
    }
}
