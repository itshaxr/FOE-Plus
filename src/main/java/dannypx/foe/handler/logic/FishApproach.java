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
                && (near < 0.6 || (toMineNow - near > CROWD_MARGIN && !tracker.sure(myHook, tick))) ? myHook : Integer.MIN_VALUE;
        int owner = distances.isEmpty() ? -1 : tracker.offer(distances, tick, notMine);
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
        return t == null ? -1f : (float) secondsLeft(t.last, t.speed());
    }

    /// Package-private for tests: seconds to swim `distance` blocks at `speed` blocks a tick (a tenth when unknown).
    static double secondsLeft(double distance, double speed) {
        double v = speed > 0 ? Math.max(0.02, Math.min(0.4, speed)) : 0.1;
        return distance / v / 20.0;
    }
}
