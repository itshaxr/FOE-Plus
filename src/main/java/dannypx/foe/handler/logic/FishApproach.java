package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;

import java.util.HashMap;
import java.util.Map;

/**
 * The fish coming to your bobber, for the catch ring, from the trails the server draws in the water (see
 * {@link TrailTracker}: each trail is matched to the bobber it's swimming to, so other players' fish nearby don't
 * count). With "Hide other players' fish trails" on, only your own fish's trail is drawn.
 */
public final class FishApproach {
    private FishApproach() {}

    private static final TrailTracker tracker = new TrailTracker();
    /// The splashes just hidden (x, z, tick), so the bubbles a hidden trail leaves go too.
    private static final double[][] hidden = new double[8][];
    private static int hiddenAt = 0;

    /// A "fishing" splash at (x, y, z) from the server; true when it should not be drawn (someone else's fish).
    public static boolean onSplash(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return false;
        FishingHook mine = mc.player.fishing;
        long tick = mc.level.getGameTime();
        Map<Integer, Double> distances = new HashMap<>();
        int nearHook = -1;
        double near = Double.MAX_VALUE;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof FishingHook hook) || hook.distanceToSqr(x, y, z) > 24 * 24) continue;
            if (Math.abs(y - hook.getY()) > 1.5) continue;
            double dx = x - hook.getX(), dz = z - hook.getZ();
            double d = Math.sqrt(dx * dx + dz * dz);
            distances.put(hook.getId(), d);
            if (d < near) { near = d; nearHook = hook.getId(); }
        }
        // in a crowd: a splash right at someone else's bobber (their bite, their cast) or much nearer someone else's
        // bobber than yours is theirs, and never starts or carries on a trail to yours (it made the ring think a fish
        // was coming that wasn't)
        int myHook = mine == null ? Integer.MIN_VALUE : mine.getId();
        Double toMineNow = distances.get(myHook);
        // (your bobber stays in the list, so its trails are kept: the splash just can't go to them)
        int notMine = toMineNow != null && nearHook != myHook && nearHook >= 0
                && ((near < 0.6 && toMineNow - near > 0.3) || (toMineNow - near > CROWD_MARGIN && !tracker.sure(myHook, tick))) ? myHook : Integer.MIN_VALUE;
        int owner = distances.isEmpty() ? -1 : tracker.offer(distances, tick, notMine);
        if (toMineNow != null && toMineNow <= TrailTracker.MAX_START + 1) {
            diag[0]++;                                         // splashes near yours
            if (notMine == myHook) diag[1]++;                  // kept off yours: nearer someone else's
            if (owner == myHook) diag[2]++;                    // on a sure trail to yours
            else if (owner >= 0) diag[3]++;                    // on someone else's sure trail
            if (near < 0.6 && nearHook != myHook) diag[4]++;   // right at someone else's bobber
            diag[5] = Math.max(diag[5], tracker.stats(myHook)[0]);
            lastNearMine = toMineNow;
        }
        long now = System.currentTimeMillis();
        if (mine != null && myHook != followHook) {
            follow.clear();
            followHook = myHook;
        }
        double turn = mine == null ? 0 : Math.toDegrees(Math.atan2(x - mine.getX(), z - mine.getZ()));
        if (mine != null && owner == myHook) {
            splashAt = swamAt = now;
            follow.here(toMineNow, turn, now);
        } else if (mine != null && toMineNow != null) {
            int is = follow.offer(toMineNow, turn, now);
            if (is == FishFollow.HERE) splashAt = swamAt = now;
            else if (is == FishFollow.SWIMS || tracker.expected(myHook, toMineNow, tick)) swamAt = now;
        }
        if (mine != null && owner == mine.getId()) dannypx.foe.handler.renderer.WaterRings.onWake(x, y, z);
        // other players' bobbers: their splashes (casts, bites, catches) hidden
        if (Configs.hudConfig.hideOtherBobberParticles.get() && nearHook >= 0 && nearHook != myHook && near < 1.5
                && (toMineNow == null || toMineNow > 1.5)) {
            hidden[hiddenAt] = new double[]{x, z, tick};
            hiddenAt = (hiddenAt + 1) % hidden.length;
            return true;
        }
        if (!Configs.hudConfig.hideOtherFishTrails.get()) return false;
        int myId = mine == null ? Integer.MIN_VALUE : mine.getId();
        boolean hide;
        if (owner >= 0) hide = owner != myId;                       // a trail known to be someone's
        else if (near < 0.6) hide = nearHook != myId;                // the splash at a bobber (a bite)
        else {
            // not known yet whose (its first few ticks): shown only when it could be coming to yours
            Double toMine = distances.get(myId);
            hide = toMine == null || toMine > TrailTracker.MAX_START;
        }
        if (hide) {
            hidden[hiddenAt] = new double[]{x, z, tick};
            hiddenAt = (hiddenAt + 1) % hidden.length;
        }
        return hide;
    }

    /// Your fish itself, told from others' by where its splashes are.
    private static final FishFollow follow = new FishFollow();
    private static int followHook = Integer.MIN_VALUE;

    /// Whether no splash means your fish has stopped. Not when it isn't known where it is, nor when it's swimming under
    /// something that isn't water (a dock, the shore): it doesn't splash there.
    public static boolean wouldSplash() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.level == null || mc.player == null || mc.player.fishing == null || mc.player.fishing.getId() != followHook || !follow.on(now)) return false;
        FishingHook mine = mc.player.fishing;
        double d = follow.distance(now), a = Math.toRadians(follow.direction());
        return mc.level.getBlockState(net.minecraft.core.BlockPos.containing(mine.getX() + Math.sin(a) * d, Math.floor(mine.getY()), mine.getZ() + Math.cos(a) * d))
                .is(net.minecraft.world.level.block.Blocks.WATER);
    }

    private static long crowdTick = Long.MIN_VALUE;
    private static boolean crowd;

    /// Whether anyone else's bobber is near enough yours for their fish's splashes to get mixed up with yours.
    public static boolean crowded() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.player.fishing == null) return false;
        long tick = mc.level.getGameTime();
        if (tick != crowdTick) {
            crowdTick = tick;
            crowd = false;
            FishingHook mine = mc.player.fishing;
            for (Entity e : mc.level.entitiesForRendering())
                if (e instanceof FishingHook hook && hook != mine && hook.distanceToSqr(mine) < 32 * 32) { crowd = true; break; }
        }
        return crowd;
    }

    /// When your fish's trail last came nearer, and when a splash last showed it still swimming (for the catch ring).
    private static long splashAt = 0L, swamAt = 0L;

    public static long splashAt() { return splashAt; }
    public static long swamAt() { return swamAt; }

    /// For the accuracy log, this cast: splashes near your bobber, kept off it (crowd), on your sure trail, on someone
    /// else's, right at someone else's bobber, the most steps a trail to yours got.
    private static final int[] diag = new int[6];
    private static double lastNearMine = -1;

    public static void resetDiag() {
        java.util.Arrays.fill(diag, 0);
        lastNearMine = -1;
        tracker.full.clear();
    }

    /// Why the ring might not have come on this cast, in words.
    public static String diag() {
        Minecraft mc = Minecraft.getInstance();
        int hook = mc.player != null && mc.player.fishing != null ? mc.player.fishing.getId() : Integer.MIN_VALUE;
        int fullN = tracker.full.getOrDefault(hook, 0);
        return String.format(java.util.Locale.ROOT,
                "%d splashes near your bobber this cast, %d kept off it as nearer someone else's, %d on a trail to yours, %d on someone else's trail, %d right at someone else's bobber; the best trail to yours got %d step%s (it needs %d)%s%s%s",
                diag[0], diag[1], diag[2], diag[3], diag[4], diag[5], diag[5] == 1 ? "" : "s", TrailTracker.SURE,
                lastNearMine >= 0 ? String.format(java.util.Locale.ROOT, ", last splash %.1f blocks from yours", lastNearMine) : "",
                fullN > 0 ? ", no room for a new trail " + fullN + "x" : "",
                Configs.hudConfig.catchRingApproach.get() ? "" : " (the blue part is off in settings)");
    }

    /// A bubble at (x, y, z); true when it belongs to a trail just hidden.
    /// How much nearer another bobber than yours a splash must be to be theirs, in a crowd (before your fish is sure).
    static final double CROWD_MARGIN = 2.5;

    /// Any other splash (the game's splash, bubbles) right at someone else's bobber; true when it should not be drawn.
    public static boolean atOtherBobber(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !Configs.hudConfig.hideOtherBobberParticles.get()) return false;
        FishingHook mine = mc.player.fishing;
        if (mine != null && mine.distanceToSqr(x, y, z) < 1.5 * 1.5) return false;
        // the other bobbers, found once a tick (bubbles come many a tick in a crowd)
        long tick = mc.level.getGameTime();
        if (tick != othersTick) {
            othersTick = tick;
            others.clear();
            for (Entity e : mc.level.entitiesForRendering())
                if (e instanceof FishingHook hook && hook != mine) others.add(new double[]{hook.getX(), hook.getY(), hook.getZ()});
        }
        for (double[] h : others) {
            double dx = x - h[0], dy = y - h[1], dz = z - h[2];
            if (dx * dx + dy * dy + dz * dz < 1.5 * 1.5) return true;
        }
        return false;
    }

    private static long othersTick = Long.MIN_VALUE;
    private static final java.util.List<double[]> others = new java.util.ArrayList<>();

    public static boolean onBubble(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return false;
        if (atOtherBobber(x, y, z)) return true;
        if (!Configs.hudConfig.hideOtherFishTrails.get()) return false;
        long tick = mc.level.getGameTime();
        for (double[] h : hidden) {
            if (h == null || tick - (long) h[2] > 1) continue;
            double dx = x - h[0], dz = z - h[1];
            if (dx * dx + dz * dz < 0.3 * 0.3) return true;
        }
        return false;
    }

    private static TrailTracker.Trail current() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.fishing == null || mc.level == null) return null;
        return tracker.coming(mc.player.fishing.getId(), mc.level.getGameTime());
    }

    /// The trail last shown: where it started, where it was, when, and on which bobber, so a fish whose trail is
    /// lost for a moment and found again carries on from where the ring was rather than starting it over.
    private static double shownStart = -1, shownLast = -1;
    private static long shownAt = 0;
    private static int shownHook = -1;

    /// How close the fish is: 0 as the trail starts, 1 at the bobber; -1 when no fish is coming to yours.
    public static float progress() {
        // (as in 1.1.2: from the trail's own splashes only, never guessed ahead, so it never runs ahead of the fish
        // or jumps back)
        TrailTracker.Trail t = current();
        if (t == null) return -1f;
        Minecraft mc = Minecraft.getInstance();
        int hook = mc.player.fishing.getId();
        long now = System.currentTimeMillis();
        double start = t.start;
        // the same fish, found again: within a second and a half, on the same bobber, no farther out than it was
        if (hook == shownHook && now - shownAt < 1_500 && shownStart > start && t.last <= shownLast + 0.3) start = shownStart;
        shownStart = start;
        shownLast = t.last;
        shownAt = now;
        shownHook = hook;
        return closeness(start, t.last);
    }

    /// Package-private for tests: how far along a trail that started `start` blocks out is at `now` blocks.
    static float closeness(double start, double now) {
        if (start <= 0) return -1f;
        return (float) Math.max(0, Math.min(1, 1 - now / start));
    }

    /// Seconds until the bite, or -1: the trail's distance at the speed this fish has really been coming (a tenth of
    /// a block a tick under open sky; slower under a roof or trees, faster in rain). It used to assume a tenth always,
    /// so under cover the ring was full a second or two before the bite.
    public static float secondsLeft() {
        TrailTracker.Trail t = current();
        if (t != null) {
            speed = steadySpeed(t.speed(), t.lastTick - t.startTick);
            // (its trail lost, and the fish itself found nearer since)
            if (!following() || follow.last() > t.last - 0.05) return (float) secondsLeft(t.last, speed);
        }
        return following() ? (float) secondsLeft(follow.last(), speed) : -1f;
    }

    private static double speed = 0.1;

    /// Whether your fish is followed, its trail lost or not.
    public static boolean following() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.fishing != null && mc.player.fishing.getId() == followHook && follow.on(System.currentTimeMillis());
    }

    /// The speed to count on. The fish swims a tenth of a block for each tick of the server's wait; measured over the
    /// few ticks a trail has when the ring comes on, the splashes' packets arriving a tick early or late made it look
    /// like 0.08 or 0.133 (the accuracy log, ~4,800 casts: those rings were 0.45s off on average, the ones measured at
    /// a tenth 0.02s). So a tenth, unless a long trail (a second or more) has really been coming at another speed.
    static double steadySpeed(double measured, long ticks) {
        if (measured <= 0 || ticks < 20) return 0.1;
        if (Math.abs(measured - 0.1) <= 0.02) return 0.1;
        return measured;
    }

    /// The trail coming to your bobber now, for the accuracy log: {where it started, where it is, its speed in blocks a
    /// tick}, or null.
    public static double[] trailInfo() {
        TrailTracker.Trail t = current();
        return t == null ? null : new double[]{t.start, t.last, steadySpeed(t.speed(), t.lastTick - t.startTick), t.speed()};
    }

    /// Package-private for tests: seconds to swim `distance` blocks at `speed` blocks a tick (a tenth when unknown).
    static double secondsLeft(double distance, double speed) {
        double v = speed > 0 ? Math.max(0.02, Math.min(0.4, speed)) : 0.1;
        return distance / v / 20.0;
    }
}
