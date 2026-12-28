package dannypx.foe.handler.logic;

/**
 * Your own fish, followed by where its splashes are as well as how far out: each tick it's a tenth of a block nearer
 * the bobber and has turned no more than 9.2 degrees round it (the game's own numbers). {@link TrailTracker} goes by
 * distance alone, so beside other bobbers it can lose a fish to someone else's trail; this one finds it again, and so
 * knows a fish the server holds still (no splash where it should be) from one that was only lost sight of. Pure logic,
 * so it can be tested.
 */
public final class FishFollow {
    /// Not yours; yours, swimming as it should (about); yours for certain, and where it is now's known.
    static final int NO = 0, SWIMS = 1, HERE = 2;
    /// The most it turns in a tick (degrees), and the room given on top.
    private static final double TURN = 9.2, ROOM = 4;
    /// How long it's looked for without a splash of its own.
    private static final long GIVE_UP_MS = 2_500;

    private boolean on = false;
    private double dist, angle;
    private long at, angleAt;

    void clear() { on = false; }

    /// A splash known to be yours, `d` blocks out in this direction (degrees).
    void here(double d, double turn, long now) {
        on = true;
        dist = d;
        angle = turn;
        at = angleAt = now;
    }

    boolean on(long now) { return on && now - at < GIVE_UP_MS; }

    /// A splash `d` blocks from your bobber in this direction, that the trails say isn't (or may not be) yours.
    int offer(double d, double turn, long now) {
        if (!on(now)) return NO;
        double off = Math.abs(((turn - angle) % 360 + 540) % 360 - 180);
        double step = dist - d;
        long k = Math.round(step / 0.1);
        // the next place it can be, whenever that comes (it may have been held still since the last)
        if (k >= 1 && k <= 3 && Math.abs(step - 0.1 * k) < TrailTracker.TOLERANCE && off <= TURN * k + ROOM) {
            here(d, turn, now);
            return HERE;
        }
        double ticks = (now - at) / 50.0, turned = (now - angleAt) / 50.0;
        // splashing on the spot
        if (Math.abs(step) < 0.02 && ticks > 0.8 && off <= TURN * Math.max(1, turned) + ROOM) {
            angle = turn;
            angleAt = now;
            return NO;
        }
        // about where it would be by now, had it swum on
        if (ticks >= 1 && Math.abs(dist - 0.1 * ticks - d) < 0.2 && off <= Math.min(75, TURN * Math.max(1, turned) + 2 * ROOM)) {
            angle = turn;
            angleAt = now;
            return SWIMS;
        }
        return NO;
    }

    /// How far out it is by now if it swims on, and which way (degrees).
    double distance(long now) { return Math.max(0, dist - 0.1 * (now - at) / 50.0); }
    double direction() { return angle; }
    /// How far out it was last seen for certain.
    double last() { return dist; }
}
