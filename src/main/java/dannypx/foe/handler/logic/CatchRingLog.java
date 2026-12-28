package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;

import java.util.Locale;

/**
 * The catch ring's accuracy log (Catch Ring → "Accuracy log (for testing)"): each cast, written to the game log, so we
 * can see from real fishing how right the ring is. For every cast: when the ring saw your fish coming, how far out,
 * how long it said the fish had left, when it was nearly full, when BITE! really came, when the server marked your
 * bobber as biting, how many other bobbers were near; a ring with no bite ("false ring") and a bite with no ring
 * ("missed"). Every 10 casts, the totals so far. Nothing shows in game.
 */
public final class CatchRingLog {
    private CatchRingLog() {}

    private static boolean on() {
        try {
            return Configs.hudConfig.catchRingAccuracyLog.get();
        } catch (RuntimeException e) {
            return false;
        }
    }

    // this cast
    private static int castHook = Integer.MIN_VALUE;
    private static long castAt, ringAt, fullAt, biteAt, flagAt;
    private static double ringDist = -1, ringSaidMs = -1;
    private static int others, starts, lost;
    private static boolean ringOn, reeledEarly;
    private static int stops;
    private static long stopMs;
    private static float stopRing;
    private static String place = "";

    // totals (this game)
    private static int casts, bites, ringBefore, missed, falseRings, early, saidN, fullN;
    private static double saidErr, saidAbs, fullLead;

    /// Each tick: a new cast, the end of one, and the server's biting flag on your bobber.
    public static void tick(Minecraft mc) {
        if (!on() || mc.player == null || mc.level == null) {
            castHook = Integer.MIN_VALUE;
            return;
        }
        FishingHook hook = mc.player.fishing;
        if (hook == null) {
            if (castHook != Integer.MIN_VALUE) endCast("reeled in");
            return;
        }
        if (hook.getId() != castHook) {
            if (castHook != Integer.MIN_VALUE) endCast("recast");
            startCast(mc, hook);
        }
        if (flagAt == 0L) {
            try {
                if (Boolean.TRUE.equals(hook.getEntityData().get(dannypx.foe.mixin.accessor.FishingHookAccessor.foe$dataBiting()))) {
                    flagAt = System.currentTimeMillis();
                    log("server's biting flag on your bobber" + afterRing(flagAt) + (biteAt > 0 ? ", " + secs(flagAt - biteAt) + " after BITE!" : ""));
                }
            } catch (RuntimeException ignored) {
                // no flag to read
            }
        }
    }

    private static void startCast(Minecraft mc, FishingHook hook) {
        castHook = hook.getId();
        castAt = System.currentTimeMillis();
        ringAt = fullAt = biteAt = flagAt = 0L;
        ringDist = ringSaidMs = -1;
        starts = lost = stops = 0;
        stopMs = 0L;
        stopRing = 0f;
        ringOn = false;
        others = 0;
        reeledEarly = false;
        FishApproach.resetDiag();
        for (Entity e : mc.level.entitiesForRendering())
            if (e instanceof FishingHook h && h != hook && h.distanceToSqr(hook) < 8 * 8) others++;
        try {
            place = RewardShards.clean(dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString());
        } catch (RuntimeException e) {
            place = "";
        }
        casts++;
    }

    /// The ring came on: a fish is coming (from CatchRing).
    public static void ringStarted() {
        if (!on() || castHook == Integer.MIN_VALUE || biteAt != 0L) return;
        long now = System.currentTimeMillis();
        starts++;
        ringOn = true;
        float left = FishApproach.secondsLeft();
        double[] trail = FishApproach.trailInfo();
        if (ringAt == 0L) {
            ringAt = now;
            ringSaidMs = left >= 0 ? left * 1000.0 : -1;
            ringDist = trail != null ? trail[0] : -1;
        }
        log("ring on" + (starts > 1 ? " again (#" + starts + ")" : "") + ", " + secs(now - castAt) + " after the cast"
                + (trail != null ? String.format(Locale.ROOT, ", fish %.1f blocks out (now %.1f, %.3f blocks/tick, measured %.3f)", trail[0], trail[1], trail[2], trail[3]) : "")
                + (left >= 0 ? ", said " + secs((long) (left * 1000)) + " to the bite" : "")
                + ", " + others + " other bobber" + (others == 1 ? "" : "s") + " within 8 blocks");
    }

    /// The fish stood still for `ms` (its splashes stopped) with the ring `at` full (from CatchRing).
    public static void fishStopped(long ms, float at) {
        if (!on() || castHook == Integer.MIN_VALUE || ms < 250L) return;
        stops++;
        stopMs += ms;
        stopRing = at;
    }

    /// The ring got nearly full (from CatchRing; the first time each cast).
    public static void ringFull() {
        if (!on() || castHook == Integer.MIN_VALUE || fullAt != 0L || biteAt != 0L) return;
        fullAt = System.currentTimeMillis();
    }

    /// The ring went away with no bite (from CatchRing).
    public static void ringLost() {
        if (!on() || castHook == Integer.MIN_VALUE || biteAt != 0L || !ringOn) return;
        ringOn = false;
        Minecraft mc = Minecraft.getInstance();
        boolean reeled = mc.player == null || mc.player.fishing == null || mc.player.fishing.getId() != castHook;
        if (reeled) {
            reeledEarly = true;
            log("you reeled in while the fish was coming, " + secs(System.currentTimeMillis() - ringAt) + " after the ring came on"
                    + (ringSaidMs >= 0 ? " (it said " + secs((long) ringSaidMs) + ")" : ""));
            return;
        }
        lost++;
        log("ring went away on its own with no bite, " + secs(System.currentTimeMillis() - ringAt) + " after it came on");
    }

    /// BITE! came up (from the title).
    public static void bite() {
        if (!on() || castHook == Integer.MIN_VALUE || biteAt != 0L) return;
        biteAt = System.currentTimeMillis();
        StringBuilder sb = new StringBuilder("BITE! ").append(secs(biteAt - castAt)).append(" after the cast");
        if (ringAt == 0L) sb.append(": the ring never came on (missed): ").append(FishApproach.diag());
        else {
            long real = biteAt - ringAt;
            sb.append(", ").append(secs(real)).append(" after the ring came on");
            if (ringSaidMs >= 0) {
                double err = ringSaidMs - real;
                sb.append(" (it said ").append(secs((long) ringSaidMs)).append(": ")
                        .append(Math.abs(err) < 150 ? "spot on" : secs((long) Math.abs(err)) + (err < 0 ? " too soon" : " too late")).append(')');
            }
            if (fullAt != 0L) sb.append(", nearly full ").append(secs(biteAt - fullAt)).append(" before it");
            else sb.append(", not yet nearly full");
            if (stops > 0) sb.append(String.format(Locale.ROOT, ", the fish stopped %dx on the way for %.2fs (the ring waited at %.0f%%)", stops, stopMs / 1000.0, stopRing * 100));
        }
        if (flagAt != 0L) sb.append(", server's biting flag ").append(secs(biteAt - flagAt)).append(" before it");
        log(sb.toString());
    }

    private static void endCast(String how) {
        String result;
        if (biteAt != 0L && ringAt != 0L && ringAt < biteAt) { result = "OK"; ringBefore++; }
        else if (biteAt != 0L) { result = "MISSED (a bite with no ring)"; missed++; }
        else if (ringAt != 0L && (reeledEarly || ringOn)) { result = "reeled in before the bite (the ring was right, the fish hadn't bitten)"; early++; }
        else if (ringAt != 0L) { result = "FALSE RING (a ring that went away, no bite)"; falseRings++; }
        else result = "nothing (no fish, no ring)";
        if (biteAt != 0L) bites++;
        if (biteAt != 0L && ringAt != 0L && ringSaidMs >= 0) {
            double err = ringSaidMs - (biteAt - ringAt);
            saidErr += err;
            saidAbs += Math.abs(err);
            saidN++;
        }
        if (biteAt != 0L && fullAt != 0L) { fullLead += biteAt - fullAt; fullN++; }
        log("cast #" + casts + (place.isEmpty() ? "" : " at " + place) + " " + how + ": " + result
                + (lost > 0 ? ", ring lost " + lost + "x" : "") + ", " + secs(System.currentTimeMillis() - castAt) + " long");
        castHook = Integer.MIN_VALUE;
        if (casts % 10 == 0) totals();
    }

    private static void totals() {
        StringBuilder sb = new StringBuilder("TOTALS: ").append(casts).append(" casts, ").append(bites).append(" bites, ring on before the bite ")
                .append(ringBefore).append(bites > 0 ? " (" + Math.round(100.0 * ringBefore / bites) + "%)" : "")
                .append(", missed ").append(missed).append(", false rings ").append(falseRings).append(", reeled in before the bite ").append(early);
        if (saidN > 0) sb.append(String.format(Locale.ROOT, ", its guess off by %.2fs on average (%.2fs %s)", saidAbs / saidN / 1000.0,
                Math.abs(saidErr / saidN / 1000.0), saidErr >= 0 ? "late" : "early"));
        if (fullN > 0) sb.append(String.format(Locale.ROOT, ", nearly full %.2fs before BITE! on average", fullLead / fullN / 1000.0));
        log(sb.toString());
    }

    private static String afterRing(long at) {
        return ringAt == 0L ? " (no ring)" : ", " + secs(at - ringAt) + " after the ring came on";
    }

    private static String secs(long ms) {
        return String.format(Locale.ROOT, "%.2fs", ms / 1000.0);
    }

    private static void log(String s) {
        LoggerHandler.info("Catch ring log: " + s);
    }
}
