package dannypx.foe.handler.logic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Whose bobber each fish trail is swimming to. Before a bite the server puts a fish's splashes a tenth of a block from
 * its bobber for every tick left, so a trail closes in on its own bobber at exactly a tenth of a block a tick (two in
 * the rain), wherever it wanders. Each splash is measured from every bobber nearby and goes to the trail it carries
 * on most exactly: a fish swimming to someone else's bobber closes in on that one at the right speed and on yours
 * unevenly. Pure logic (no game types), so it can be tested.
 */
public final class TrailTracker {
    /// The farthest a trail starts (80 ticks at a tenth of a block), with some room.
    static final double MAX_START = 9.0;
    /// How many ticks running a trail must close in at the right speed to count.
    static final int SURE = 4;
    /// A trail splashes every tick: one missing for more than this many ticks (packets can come a little late) is gone.
    static final int GONE_TICKS = 3;
    /// One known to be coming to a bobber is kept through a longer gap (a lag spike), so the ring doesn't drop it.
    static final int SURE_GONE_TICKS = 10;
    /// With no other bobber around, longer still: the server can hold a fish where it is for up to a second, and it then
    /// swims on from there (nobody else's fish could be taken for it).
    static final int ALONE_GONE_TICKS = 24;
    /// How near a tenth (or two) of a block a tick a splash must close in.
    static final double TOLERANCE = 0.03;

    /// One trail: where it started and is now from its bobber, when last seen, how many ticks it closed in right.
    public static final class Trail {
        public double start, last;
        long lastTick;
        /// The tick its first splash came.
        final long startTick;
        public int steps;

        Trail(double d, long tick) {
            start = d;
            last = d;
            lastTick = tick;
            startTick = tick;
        }

        /// How fast this fish has really been coming, in blocks a tick: a tenth when the bobber sees the sky, often
        /// about half that under a roof or trees (the game's wait then skips ticks), more in rain; -1 before it's
        /// known (its first splash).
        public double speed() {
            long ticks = lastTick - startTick;
            if (ticks <= 0 || start <= last) return -1;
            return (start - last) / ticks;
        }
    }

    /// Per bobber (its entity id), the trails that might be coming to it.
    private final Map<Integer, List<Trail>> trails = new HashMap<>();

    public void clear() {
        trails.clear();
    }

    /// A splash at these distances from the bobbers around (bobber id → blocks) at game tick `tick`. Returns the
    /// bobber whose trail it carries on, or -1 when it starts a trail (or is nobody's, as yet).
    public int offer(Map<Integer, Double> distances, long tick) {
        return offer(distances, tick, Integer.MIN_VALUE);
    }

    /// As {@link #offer(Map, long)}, but the splash can't carry on or start a trail to bobber `not` (it's still
    /// counted as there, so its trails are kept).
    public int offer(Map<Integer, Double> distances, long tick, int not) {
        // (only trails that ran out go: a splash far from a bobber says nothing about that bobber's fish. Dropping the
        // trails of every bobber not near this splash wiped your fish's trail whenever any fish splashed 24+ blocks
        // away, which in a busy spot was all the time: the accuracy log's misses, "the best trail to yours got 0 steps")
        int sureGone = distances.size() == 1 ? ALONE_GONE_TICKS : SURE_GONE_TICKS;
        for (List<Trail> list : trails.values()) list.removeIf(t -> tick - t.lastTick > (t.steps >= SURE ? sureGone : GONE_TICKS));
        trails.values().removeIf(List::isEmpty);
        int bestHook = -1;
        Trail best = null;
        double bestErr = Double.MAX_VALUE;
        for (var e : distances.entrySet()) {
            if (e.getKey() == not) continue;
            List<Trail> list = trails.get(e.getKey());
            if (list == null) continue;
            double d = e.getValue();
            for (Trail t : list) {
                // the second splash of the same tick, at the same place: the same trail
                if (tick == t.lastTick && Math.abs(t.last - d) < 0.02) return t.steps >= SURE ? e.getKey() : -1;
                // each tick's place is a tenth of a block nearer than the last (whenever its packet arrives); a
                // splash or two missed (or the rain's double steps) makes it two to four tenths
                double step = t.last - d;
                long k = Math.round(step / 0.1);
                if (k < 1 || k > 4) continue;
                double err = Math.abs(step - 0.1 * k);
                if (err < TOLERANCE && err < bestErr) { bestErr = err; best = t; bestHook = e.getKey(); }
            }
        }
        if (best != null) {
            best.last = distances.get(bestHook);
            best.lastTick = tick;
            best.steps++;
            return best.steps >= SURE ? bestHook : -1;
        }
        // a new trail, maybe coming to any of the bobbers it's near
        for (var e : distances.entrySet()) {
            if (e.getKey() == not) continue;
            double d = e.getValue();
            if (d > MAX_START || d < 0.3) continue;
            List<Trail> list = trails.computeIfAbsent(e.getKey(), k -> new ArrayList<>());
            if (list.size() < 16) list.add(new Trail(d, tick));
            else full.merge(e.getKey(), 1, Integer::sum);
        }
        return -1;
    }

    /// The trail coming to bobber `hook` (the surest), or null.
    public Trail coming(int hook, long tick) {
        List<Trail> list = trails.get(hook);
        if (list == null) return null;
        Trail best = null;
        for (Trail t : list) {
            if (t.steps < SURE || tick - t.lastTick > SURE_GONE_TICKS) continue;
            if (best == null || t.steps > best.steps) best = t;
        }
        return best;
    }

    /// Whether a splash `d` blocks from bobber `hook` is where its fish should be by now, had it swum on unseen (in a
    /// crowd a splash can be taken for someone else's).
    boolean expected(int hook, double d, long tick) {
        Trail t = coming(hook, tick);
        return t != null && tick > t.lastTick && Math.abs(t.last - 0.1 * (tick - t.lastTick) - d) < 0.12;
    }

    /// Whether a fish is surely coming to bobber `hook` now.
    public boolean sure(int hook, long tick) {
        return coming(hook, tick) != null;
    }

    /// Whether bobber `hook` has a trail that might be coming to it (not sure yet, or sure).
    public boolean maybe(int hook, long tick) {
        List<Trail> list = trails.get(hook);
        if (list == null) return false;
        for (Trail t : list) if (tick - t.lastTick <= GONE_TICKS) return true;
        return false;
    }

    /// For the accuracy log: how often a bobber's list of maybe-trails was full, so a new one couldn't start.
    final Map<Integer, Integer> full = new HashMap<>();

    /// For the accuracy log: the most steps any trail to bobber `hook` has now, and how many it has.
    int[] stats(int hook) {
        List<Trail> list = trails.get(hook);
        if (list == null) return new int[]{0, 0};
        int best = 0;
        for (Trail t : list) best = Math.max(best, t.steps);
        return new int[]{best, list.size()};
    }
}
