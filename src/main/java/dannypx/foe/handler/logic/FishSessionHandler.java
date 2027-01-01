package dannypx.foe.handler.logic;

import dannypx.foe.handler.store.StatsDataHandler;
import net.minecraft.client.Minecraft;

/**
 * FOE-style fish timer for the All-Time Stats panel's "fish time" and "fish/hour" lines.
 * Time only counts while you have a line out, as the server's own "Time Fishing" does: it stops the moment your bobber is
 * in, so time between casts, walking about, in menus or AFK in town doesn't count or drag fish/hour down. Saved with your stats (written every 30 seconds), so
 * it carries across restarts; it can be seeded from a previous FOE install.
 */
public class FishSessionHandler {
    private static FishSessionHandler INSTANCE = new FishSessionHandler();

    private static final long FLUSH_MS = 30_000L;

    private long lastTickMs = 0L;
    private long lastFlushMs = 0L;
    private int lastFishTotal = -1;
    /// Not yet written to the stats file.
    private long pendingMs = 0L;
    private int pendingFish = 0;

    public static FishSessionHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new FishSessionHandler();
        }
        return INSTANCE;
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        int fishTotal = StatsDataHandler.instance().getStatsData().fishTotal;

        if (lastFishTotal < 0) lastFishTotal = fishTotal;
        // Big jumps are a stats load or import, not catches.
        if (fishTotal > lastFishTotal && fishTotal - lastFishTotal <= 20) {
            pendingFish += fishTotal - lastFishTotal;
        }
        lastFishTotal = fishTotal; // an import or reset can move it backwards; just follow it

        if (lastTickMs != 0L && lineOut(mc)) pendingMs += Math.min(now - lastTickMs, 1000L);
        lastTickMs = now;

        if (now - lastFlushMs > FLUSH_MS && (pendingMs > 0 || pendingFish > 0)) {
            StatsDataHandler.instance().addFishTime(pendingMs, pendingFish);
            pendingMs = 0L;
            pendingFish = 0;
            lastFlushMs = now;
        }
    }

    /// Whether you really have a line out: a hook that's still in this world, near you. After a teleport (to spawn,
    /// say) the client can keep its old hook on you until you relog, so a bare "has a hook" kept the fish time
    /// counting at spawn.
    public static boolean lineOut(Minecraft mc) {
        if (mc.player == null || mc.level == null) return false;
        var hook = mc.player.fishing;
        if (hook == null || hook.isRemoved() || hook.level() != mc.level) return false;
        if (mc.level.getEntity(hook.getId()) != hook) return false;
        return hook.distanceToSqr(mc.player) < 64.0 * 64.0;
    }

    public long getActiveTimeMs() {
        return StatsDataHandler.instance().getStatsData().fishTimeMs + pendingMs;
    }

    /// Fish Time on All-Time Stats: the server's "Time Fishing" (your profile in /menu, at each login and every
    /// time it's read after) plus the time FOE+ has counted you fishing since; FOE+'s own timer until the
    /// server's number has been read once.
    public long getFishTimeMs() {
        var stats = StatsDataHandler.instance().getStatsData();
        return fishTime(stats.serverFishTimeMs, stats.serverFishTimeBase, getActiveTimeMs());
    }

    /// Package-private for tests.
    static long fishTime(long serverMs, long base, long active) {
        if (serverMs <= 0L) return active;
        return serverMs + Math.max(0L, active - base);
    }

    /// How long you've fished since the server's number was last read.
    public long sinceSyncMs() {
        return Math.max(0L, getActiveTimeMs() - StatsDataHandler.instance().getStatsData().serverFishTimeBase);
    }

    /// The server's number as it was last read this session (-1: not yet).
    private long lastServerMs = -1L;

    /// Package-private for tests: the same number as last time, though you've fished a good while since, is one the server
    /// hasn't brought up to date yet. It isn't counted back to.
    static boolean stale(long serverMs, long lastServerMs, long fishedSince) {
        return serverMs == lastServerMs && fishedSince > 60_000L;
    }

    /// The server's "Time Fishing" was just read: count on from there, whether FOE+ was ahead of it or behind.
    public void syncServerFishTime(long serverMs) {
        var stats = StatsDataHandler.instance().getStatsData();
        long had = getFishTimeMs();
        if (stale(serverMs, lastServerMs, sinceSyncMs())) return;
        lastServerMs = serverMs;
        if (stats.serverFishTimeMs > 0L && Math.abs(had - serverMs) >= 1_000L)
            LoggerHandler.info("Fish Time: FOE+ had " + had / 1000L + "s, the server says " + serverMs / 1000L + "s (" + (serverMs - had) / 1000L + "s)");
        stats.serverFishTimeMs = serverMs;
        stats.serverFishTimeBase = getActiveTimeMs();
        StatsDataHandler.instance().markChanged();
    }

    /// Fish value ($) or XP per hour of fish time, like Fish/Hour.
    public double perHour(double amount) {
        double hours = getActiveTimeMs() / 3_600_000.0;
        return hours <= 0 ? 0 : amount / hours;
    }

    public int getTimedFish() {
        return StatsDataHandler.instance().getStatsData().fishTimeFish + pendingFish;
    }

    public double getFishPerHour() {
        double hours = getActiveTimeMs() / 3_600_000.0;
        return hours <= 0 ? 0 : getTimedFish() / hours;
    }

    /// Clears the fish timer behind fish/hour, like FOE's timer reset. Fish Time follows the
    /// server's "Time Fishing", so it carries on from where it was.
    public void reset() {
        var stats = StatsDataHandler.instance().getStatsData();
        if (stats.serverFishTimeMs > 0L) {
            stats.serverFishTimeMs = getFishTimeMs();
            stats.serverFishTimeBase = 0L;
        }
        stats.fishTimeMs = 0L;
        stats.fishTimeFish = 0;
        stats.fishTimeValue = 0;
        stats.fishTimeXp = 0;
        pendingMs = 0L;
        pendingFish = 0;
        SessionStatsHandler.instance().timerReset();
        StatsDataHandler.instance().markChanged();
    }
}
