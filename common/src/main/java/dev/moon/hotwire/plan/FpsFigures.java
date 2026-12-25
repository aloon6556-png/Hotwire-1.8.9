package dev.moon.hotwire.plan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the frame rates of a test say. Every stretch with a mod off lies between two with all mods on, so a frame rate
 * that wanders over the minutes is no cost of a mod. How far the stretches with all mods on are apart says how much of
 * a difference is chance.
 *
 * <p>A first look at sixty mods always finds something by chance, so a mod that stands out is measured again, several
 * times in a row. Other programs only ever slow the game down, now for a moment and now for a minute. The first is
 * told by the better half of the stretches, the second by each stretch and its own two neighbours, so a cost is only
 * believed where both say so.
 */
public final class FpsFigures {
    private static final double WORTH_A_LOOK = 1.4;
    private static final int BESIDE = 2;

    private static final int EARLY_PAIRS = 2;
    private static final int LEAST_PAIRS = 4;
    private static final int MOST_PAIRS = 6;
    private static final double HOPELESS_EARLY = 0.6;
    private static final double HOPELESS = 1;
    private static final double CLEAR = 5;
    private static final double SURE = 2.8;

    private static final double LEAST = 0.005;
    private static final double LEAST_NOISE = 0.002;
    private static final int LEAST_STRETCHES = 7;
    private static final double DISTURBED = 3;
    private static final double OF_NORMAL = 1.4826;
    // The one in the middle and the better half are a little less exact than the average of all.
    private static final double OF_MIDDLE = 1.15;

    /** A stretch without a mod, after so many with all of them. */
    private record Look(double rate, int after) {
    }

    /** The stretches of a mod that was measured again: each one without it between two with it. */
    private static final class Again {
        private final List<Double> on = new ArrayList<>();
        private final List<Double> off = new ArrayList<>();

        double findByHalf() {
            return findBetterHalf(this.off) - findBetterHalf(this.on);
        }

        double findByPairs(double noise) {
            List<Double> gains = new ArrayList<>();
            for (int at = 0; at < this.off.size(); at++) {
                double before = this.on.get(at);
                double after = this.on.get(at + 1);
                double beside = Math.abs(before - after) < DISTURBED * Math.sqrt(2) * noise ? (before + after) / 2
                        : Math.max(before, after);
                gains.add(this.off.get(at) - beside);
            }
            return findMiddle(gains);
        }

        /** What both ways agree on, or nothing. */
        double findAgreed(double noise) {
            double half = this.findByHalf();
            double pairs = this.findByPairs(noise);
            return half * pairs <= 0 ? 0 : Math.abs(half) < Math.abs(pairs) ? half : pairs;
        }

        double findError(double noise) {
            return noise * OF_MIDDLE * Math.sqrt(1.0 / this.off.size() + 1.0 / this.on.size());
        }

        double findOwnError() {
            return Math.sqrt(Math.pow(findScatter(this.off), 2) / this.off.size()
                    + Math.pow(findScatter(this.on), 2) / this.on.size());
        }
    }

    /**
     * What the frame rate gains, as a share of it, while the mod is off, and how far off that can be.
     *
     * @param sure whether that is more than chance explains
     * @param open whether it stood out and was not measured often enough to know
     */
    public record Cost(String id, double gain, double range, boolean sure, boolean open) {
    }

    // All as logarithms, whose differences are shares.
    private final List<Double> on = new ArrayList<>();
    private final Map<String, Look> looks = new LinkedHashMap<>();
    private final Map<String, Again> again = new LinkedHashMap<>();

    /** A stretch with all mods on. */
    public void addOn(double fps) {
        this.on.add(Math.log(fps));
    }

    /** The first look at a mod: the stretch without it that follows the last one added. */
    public void addLook(String id, double fps) {
        this.looks.put(id, new Look(Math.log(fps), this.on.size()));
    }

    /** One more stretch without the mod, and the one with all mods on that came right after. */
    public void addAgain(String id, double without, double with) {
        Again own = this.again.computeIfAbsent(id, key -> new Again());
        if (own.on.isEmpty()) {
            own.on.add(this.on.getLast());
        }
        this.addOn(with);
        own.off.add(Math.log(without));
        own.on.add(this.on.getLast());
    }

    /** Forgets what was measured again of a mod, as the player looks at something else now. */
    public void restart(String id) {
        this.again.remove(id);
    }

    /** How far one stretch is off by chance, as a share of the frame rate, or not a number after too few of them. */
    public double findNoise() {
        List<Double> steps = new ArrayList<>();
        for (int at = 1; at < this.on.size(); at++) {
            steps.add(Math.abs(this.on.get(at) - this.on.get(at - 1)));
        }
        return this.on.size() < LEAST_STRETCHES ? Double.NaN
                : Math.max(LEAST_NOISE, OF_NORMAL * findMiddle(steps) / Math.sqrt(2));
    }

    /** The mods whose first look says that measuring them again is worth it, the one that stood out most first. */
    public List<String> findWorthALook(int most) {
        double least = this.findLeast();
        return this.looks.entrySet().stream()
                .map(one -> Map.entry(one.getKey(), Math.abs(this.findGain(one.getValue()))))
                .filter(one -> one.getValue() > least).sorted(Comparator.comparingDouble(one -> -one.getValue()))
                .limit(most).map(Map.Entry::getKey).toList();
    }

    /** Whether one more measurement of the mod would not change what is known of it. */
    public boolean isDone(String id) {
        Again own = this.again.get(id);
        double noise = this.findNoise();
        if (own == null || own.off.size() < EARLY_PAIRS || Double.isNaN(noise)) {
            return false;
        }
        int pairs = own.off.size();
        double gain = own.findAgreed(noise);
        double error = own.findError(noise);
        if (pairs < LEAST_PAIRS) {
            Look first = this.looks.get(id);
            return pairs == EARLY_PAIRS && (Math.abs(gain) < HOPELESS_EARLY * error
                    || (first != null && this.findGain(first) * gain < 0));
        }
        return pairs >= MOST_PAIRS || Math.abs(gain) < HOPELESS * error || Math.abs(gain) > CLEAR * error;
    }

    /** Every mod that was measured, the one that costs most first. */
    public List<Cost> findCosts() {
        double noise = this.findNoise();
        double least = this.findLeast();
        List<Cost> costs = new ArrayList<>();
        this.looks.forEach((id, look) -> {
            if (!this.again.containsKey(id)) {
                double gain = this.findGain(look);
                costs.add(new Cost(id, Math.expm1(gain), 2 * noise * findLookSpread(), false, Math.abs(gain) > least));
            }
        });
        this.again.forEach((id, own) -> {
            double error = Math.max(own.findError(noise), own.findOwnError());
            double agreed = Math.abs(own.findAgreed(noise));
            boolean sure = own.off.size() >= LEAST_PAIRS && agreed > Math.max(LEAST, SURE * error);
            // Those with a first look are only here because it stood out. The others have to do so by now.
            boolean stoodOut = this.looks.containsKey(id) || agreed > Math.max(LEAST, HOPELESS * error);
            costs.add(new Cost(id, Math.expm1((own.findByHalf() + own.findByPairs(noise)) / 2), 2 * error, sure,
                    !sure && stoodOut && !this.isDone(id)));
        });
        costs.sort(Comparator.comparingDouble(cost -> -cost.gain()));
        return costs;
    }

    /** Whether the frame rate hardly moved at all, as it does when something outside the game holds it. */
    public boolean isHeld() {
        List<Double> all = new ArrayList<>(this.on);
        this.looks.values().forEach(look -> all.add(look.rate()));
        this.again.values().forEach(own -> all.addAll(own.off));
        all.sort(null);
        return all.size() >= LEAST_STRETCHES && all.getLast() - all.getFirst() < 2 * LEAST;
    }

    private double findLeast() {
        return Math.max(LEAST, this.findNoise() * findLookSpread() * WORTH_A_LOOK);
    }

    // One stretch against the middle one of those around it.
    private static double findLookSpread() {
        return Math.sqrt(1 + 1.5 / (2 * BESIDE));
    }

    private double findGain(Look look) {
        return look.rate() - findMiddle(this.on.subList(Math.max(0, look.after() - BESIDE),
                Math.min(this.on.size(), look.after() + BESIDE)));
    }

    private static double findBetterHalf(List<Double> all) {
        return all.stream().sorted(Comparator.reverseOrder()).limit(Math.ceilDiv(all.size(), 2))
                .mapToDouble(Double::doubleValue).average().orElse(0);
    }

    private static double findScatter(List<Double> all) {
        double middle = findMiddle(all);
        return OF_NORMAL * findMiddle(all.stream().map(one -> Math.abs(one - middle)).toList());
    }

    private static double findMiddle(List<Double> all) {
        if (all.isEmpty()) {
            return 0;
        }
        List<Double> sorted = all.stream().sorted().toList();
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
    }
}
