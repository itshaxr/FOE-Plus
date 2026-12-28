package dannypx.foe.handler.renderer;

/**
 * How full the catch ring's blue part is. It always heads for full just as the fish gets to the bobber, at whatever pace
 * that takes from where it is now, so it never fills early and waits there.
 * <p>
 * A fish coming splashes every tick. Now and then the server holds it still for up to a second (about 1 cast in 80 in
 * 23,700 logged ones): the ring used to swim on without it to 96% and sit there. Now it slows to a crawl as soon as the
 * splashes stop, and picks its pace up again when they do.
 * <p>
 * It only waits when it's known where the fish should be splashing ({@link dannypx.foe.handler.logic.FishFollow}):
 * beside other bobbers, splashes that stop can also be a trail lost sight of, and the fish then swims on. In a storm the
 * server held the fish still 0.6s on 4 casts in 70 seconds, all beside others. Pure logic, so it can be tested.
 */
public final class RingPace {
    /// How long the splashes can be missing before the fish counts as stopped (they come every 50ms, some a bit late).
    static final long STOPPED_MS = 90;
    /// Its pace while the fish is stopped: a crawl, as if there were this long to go.
    static final float CRAWL_MS = 4_000f;
    /// The most it fills before the fish has really bitten, and how long it takes to fill the rest when it does.
    static final float BEFORE_BITE = 0.97f, BITE_MS = 70f;

    private float shown;
    private long frameAt, readAt, movedAt;
    private float leftMs;

    /// A new fish.
    public void start(long now) {
        shown = 0f;
        frameAt = readAt = movedAt = now;
        leftMs = 0f;
    }

    /// The fish seen `left` milliseconds from the bobber.
    public void seen(float left, long now) {
        leftMs = Math.max(0f, left);
        readAt = now;
        movedAt = Math.max(movedAt, now);
    }

    /// The fish is still swimming (a splash where it should be by now), though its trail wasn't followed.
    public void moving(long at) {
        movedAt = Math.max(movedAt, at);
    }

    public boolean stopped(long now) {
        // (a slow frame isn't the fish stopping: its splashes are read once a frame)
        return now - movedAt > STOPPED_MS + Math.min(400L, Math.max(0L, now - frameAt));
    }

    /// How full it is this frame (0-1). `waits`: no splash means the fish has stopped.
    public float frame(long now, boolean bitten, boolean waits) {
        float dt = Math.max(0f, Math.min(250f, now - frameAt));
        boolean still = waits && stopped(now);
        frameAt = now;
        if (bitten) return shown = Math.min(1f, shown + dt / BITE_MS);
        // (stopped: the time it has left stands still with it)
        float left = Math.max(0f, leftMs - ((still ? movedAt : now) - readAt));
        float pace = (1f - shown) / (still ? CRAWL_MS : Math.max(left, 60f));
        shown = Math.max(shown, Math.min(BEFORE_BITE, shown + pace * dt));
        return shown;
    }

    /// When the fish gets to the bobber, if it swims on as it last did.
    public long due() {
        return readAt + (long) leftMs;
    }

    public float shown() {
        return shown;
    }
}
