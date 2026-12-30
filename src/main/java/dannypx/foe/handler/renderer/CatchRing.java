package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.GlyphDump;
import dannypx.foe.mixin.accessor.GuiAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The catch ring: while you reel a fish in, a ring round the crosshair fills clockwise in green as the catch
 * progresses, and flashes full when it's caught.
 * <p>
 * The server draws its reel-in bar in the action bar with pictures from its fishing fonts, and picks a different
 * picture code every frame, so the codes say nothing. The pictures do: the catch progress is a thin green strip that
 * fills from the left towards a white end mark. FOE+ looks at the picture of each code (once, then remembers it) and
 * measures the strip.
 */
public final class CatchRing {
    private CatchRing() {}

    /// Per font and code: the strip's progress (0-1), or -1 when the picture isn't the progress strip.
    private static final Map<String, Float> strips = new HashMap<>();
    static { dannypx.foe.handler.logic.MemoryGuard.register("catchRingStrips", strips::size, strips::clear); }
    private static float shown = 0f, last = 0f;
    /// Whether the last action bar looked at held the progress strip itself (not just the fishing font).
    private static boolean lastHadStrip = false;
    private static long heldLogAt = 0L;
    private static long caughtAt = 0L;
    private static boolean wasOn = false;

    /// Package-private for tests: the progress a picture shows ({w, h, ARGB...}), or -1 when it isn't the strip: a
    /// band at most 6 pixels tall holding green pixels, with the (nearly see-through) end mark on the right.
    static float stripProgress(int[] px) {
        if (px == null) return -1;
        int w = px[0], h = px[1];
        int minY = h, maxY = -1, minGreenX = w, endX = -1;
        boolean[] greenCol = new boolean[w];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = px[2 + y * w + x];
            if ((c >>> 24) == 0) continue;            // the end mark is all but see-through (alpha 1)
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
            if (g > r + 40 && g > b + 40) { greenCol[x] = true; minGreenX = Math.min(minGreenX, x); }
            else endX = Math.max(endX, x);
        }
        if (maxY < 0 || maxY - minY > 6 || minGreenX >= w || endX <= minGreenX) return -1;
        int green = 0;
        for (boolean b : greenCol) if (b) green++;
        return Math.min(1f, green / (float) (endX - minGreenX));
    }

    private static Identifier fontOf(Style style) {
        return style.getFont() instanceof FontDescription.Resource r ? r.id() : null;
    }

    /// The catch progress in the action bar (0-1), 0 when the reel-in bar is up with an empty strip, or -1 when
    /// there's no reel-in bar.
    static float progress(Component bar) {
        if (bar == null) return -1;
        float[] found = {-1};
        boolean[] fishingFont = {false};
        bar.visit((style, text) -> {
            Identifier font = fontOf(style);
            if (font == null || !font.getPath().startsWith("fishing")) return Optional.empty();
            fishingFont[0] = true;
            text.codePoints().forEach(cp -> {
                if (found[0] >= 0) return;
                String key = font + ":" + cp;
                Float p = strips.get(key);
                if (p == null) {
                    p = stripProgress(GlyphDump.pixels(font, cp));
                    if (strips.size() > 20_000) strips.clear();
                    strips.put(key, p);
                }
                if (p >= 0) found[0] = p;
            });
            return Optional.empty();
        }, Style.EMPTY);
        lastHadStrip = found[0] >= 0;
        return found[0] >= 0 ? found[0] : fishingFont[0] ? 0f : -1f;
    }

    private static long shownAt = 0L;

    /// Its size (gui pixels): outer radius and thickness.
    static final float RADIUS = 7f, THICKNESS = 2f;

    private static boolean defaultsChecked;

    /// Once (1.1.11): the catch ring on, with only its blue part (the fish coming), for everyone; after that it's
    /// yours to change.
    private static void newDefaults() {
        if (defaultsChecked) return;
        defaultsChecked = true;
        var cfg = Configs.hudConfig;
        if (cfg.catchRingDefaults2.get()) return;
        cfg.catchRingOn.accept(true);
        cfg.catchRingApproach.accept(true);
        cfg.catchRingReel.accept(false);
        cfg.catchRingDefaults2.accept(true);
        cfg.save();
    }

    public static void render(GuiGraphicsExtractor g) {
        newDefaults();
        if (!Configs.hudConfig.catchRingOn.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;
        GuiAccessor gui = (GuiAccessor) mc.gui.hud;
        float p = gui.getOverlayMessageTime() > 0 && mc.player.fishing != null ? progress(gui.getOverlayMessageString()) : -1f;
        // a bar sent in the last second (60 when sent, counting down), not one left over from the last catch
        boolean fresh = gui.getOverlayMessageTime() > 40;
        // the last catch's bar still fading out after you cast again: not this line's
        if (p >= 0 && !fresh && mc.player.fishing.getId() != reelHook) p = -1f;
        // something in the fishing font in the action bar with no strip in it, while a fish is still swimming in:
        // not the reel bar yet (it can't hold back the blue part)
        if (p >= 0 && !lastHadStrip && dannypx.foe.handler.logic.FishApproach.progress() >= 0) p = -1f;
        long now = System.currentTimeMillis();
        boolean reelOn = Configs.hudConfig.catchRingReel.get();
        if (p >= 0) {
            if (!wasOn) { shown = 0f; shownAt = now; }
            wasOn = true;
            last = p;
            // reeling in: the blue part is over (its fish is on the line)
            approachAt = 0;
            if (fresh) {
                reelEndedAt = now;
                reelHook = mc.player.fishing.getId();
            }
            if (!reelOn) return;
            shown += (p - shown) * 0.25f;
            float in = Math.min(1f, (now - shownAt) / 160f);
            float pop = 0.6f + 0.4f * easeOutBack(in);
            // the fish holding it still (the server's bar not moving): the ring pulses, so it reads as a fight,
            // never as frozen
            if (Math.abs(p - reelValue) > 0.004f) { reelValue = p; reelChangedAt = now; }
            else if (now - reelChangedAt > 350L) pop += 0.07f * (float) Math.sin(now / 70.0);
            colours = reel();
            draw(g, shown, in, pop, now, 0f);
            colours = GREEN;
            return;
        }
        if (wasOn) {
            wasOn = false;
            if (last >= 0.75f) caughtAt = now;      // the bar went with the strip nearly full: caught
        }
        long since = now - caughtAt;
        if (reelOn && caughtAt > 0 && since < 650) {
            float t = since / 650f;
            colours = reel();
            draw(g, 1f, 1f - t * t, 1f + 0.12f * (float) Math.sin(Math.min(1f, t * 3f) * Math.PI), now, t);
            colours = GREEN;
            return;
        }
        // a fish on its way: the ring fills in blue as it comes, and pulses as it gets to the bobber
        // (not just after reeling in: the splashes left at the bobber then aren't a fish coming)
        // (only on the bobber that was reeled in: a new cast shows its fish at once)
        boolean settled = now - reelEndedAt > AFTER_REEL_MS || mc.player.fishing == null || mc.player.fishing.getId() != reelHook;
        float coming = Configs.hudConfig.catchRingApproach.get() && settled && mc.player.fishing != null ? dannypx.foe.handler.logic.FishApproach.progress() : -1f;
        if (coming < 0 && !settled && now - heldLogAt > 5000L && mc.player.fishing != null && dannypx.foe.handler.logic.FishApproach.progress() >= 0) {
            heldLogAt = now;
            dannypx.foe.handler.logic.LoggerHandler.info("Catch ring: a fish is coming but the blue part is held back just after reeling in");
        }
        if (coming >= 0) {
            lastComingAt = now;
        }
        // (beside other bobbers a trail can be lost sight of for seconds while its fish swims on: the ring stays till it's due)
        boolean alone = !dannypx.foe.handler.logic.FishApproach.crowded();
        // the trail lost for a moment (or the fish held still by the server), or the fish at the bobber with the reel bar
        // still to come: the ring stays a while
        if (coming >= 0 || approachAt != 0 && mc.player.fishing != null && (now - lastComingAt < (approachShown > 0.8f ? HOLD_BITE_MS : HOLD_GAP_MS)
                || !alone && mc.player.fishing.getId() == ringHook && now < pace.due() + 600L)) {
            if (approachAt == 0 || mc.player.fishing.getId() != ringHook) {
                ringHook = mc.player.fishing.getId();
                approachAt = now;
                pace.start(now);
                lastSplash = 0L;
                stoppedAt = 0L;
                dannypx.foe.handler.logic.CatchRingLog.ringStarted();
            }
            long splash = dannypx.foe.handler.logic.FishApproach.splashAt();
            if ((coming >= 0 || splash > approachAt && dannypx.foe.handler.logic.FishApproach.following()) && splash != lastSplash) {
                pace.seen(dannypx.foe.handler.logic.FishApproach.secondsLeft() * 1000f, lastSplash == 0L ? Math.max(splash, now - 60L) : splash);
                lastSplash = splash;
            }
            pace.moving(dannypx.foe.handler.logic.FishApproach.swamAt());
            // (beside other bobbers too, as long as it's known where your fish should be splashing)
            boolean waits = dannypx.foe.handler.logic.FishApproach.wouldSplash();
            boolean bit = bitten(now);
            // (for the accuracy log: how long the fish was held still)
            if (!bit && waits && pace.stopped(now)) { if (stoppedAt == 0L) stoppedAt = now - RingPace.STOPPED_MS; }
            else if (stoppedAt != 0L) {
                dannypx.foe.handler.logic.CatchRingLog.fishStopped(now - stoppedAt, approachShown);
                stoppedAt = 0L;
            }
            approachShown = pace.frame(now, bit, waits);
            if (approachShown >= 0.9f) dannypx.foe.handler.logic.CatchRingLog.ringFull();
            float in = Math.min(1f, (now - approachAt) / 160f);
            float pop = 0.6f + 0.4f * easeOutBack(in);
            if (approachShown > 0.85f) pop += 0.06f * (float) Math.sin(now / 45.0);
            colours = ringColours(Configs.hudConfig.catchRingComingColor.get(), BLUE);
            draw(g, approachShown, in, pop, now, 0f);
            colours = GREEN;
        } else {
            if (approachAt != 0) dannypx.foe.handler.logic.CatchRingLog.ringLost();
            approachAt = 0;
        }
    }

    private static long approachAt = 0, lastComingAt = 0;
    /// How full the blue part is, the splash it last went by, and since when the fish has been still.
    private static final RingPace pace = new RingPace();
    private static long lastSplash = 0L, stoppedAt = 0L;
    private static int ringHook = Integer.MIN_VALUE;
    /// The reel bar's last value, and when it last moved.
    private static float reelValue = 0f;
    private static long reelChangedAt = 0L;

    /// The moment BITE! came up (the fish has really bitten): the blue part fills the rest of the way.
    private static long bitAt = 0L;
    /// The bobber it bit on: a new cast's fish hasn't bitten.
    private static int bitHook = Integer.MIN_VALUE;

    public static void onBite() {
        bitAt = System.currentTimeMillis();
        var me = Minecraft.getInstance().player;
        bitHook = me != null && me.fishing != null ? me.fishing.getId() : Integer.MIN_VALUE;
        if (stoppedAt != 0L) dannypx.foe.handler.logic.CatchRingLog.fishStopped(bitAt - stoppedAt, approachShown);
        stoppedAt = 0L;
    }

    /// Whether the fish has bitten (within the last few seconds, as the reel bar is still to come).
    private static boolean bitten(long now) {
        var me = Minecraft.getInstance().player;
        return bitAt != 0L && now - bitAt < HOLD_BITE_MS && me != null && me.fishing != null && me.fishing.getId() == bitHook;
    }

    /// When the reel bar was last up, and how long after it no fish counts as coming (the catch's own splashes).
    private static long reelEndedAt = 0;
    private static int reelHook = Integer.MIN_VALUE;
    static final long AFTER_REEL_MS = 2_500;
    /// How long the blue ring stays through a gap in the trail, and at the bite until the reel bar comes up.
    /// How long the ring keeps going when the fish's trail is lost for a moment: in a crowd the trail drops out for
    /// 1.0-1.4s and comes back for the same fish (9 times in 470 casts, every one came back), so 0.9s let it blink off.
    static final long HOLD_GAP_MS = 1_800, HOLD_BITE_MS = 2_500;
    private static float approachShown = 0f;
    /// The fill's light and deep colour, the head's and the ripple's: green reeling in, blue while a fish comes.
    private static final int[] GREEN = {0x7CF07C, 0x3FCB5A, 0xD8FFD8}, BLUE = {0x7CD8FF, 0x3A9FE0, 0xDDF4FF};
    private static int[] colours = GREEN;

    /// The ring's colours from a picked colour ("#FF77CC"): it as the light edge, a deeper shade, and a pale one for
    /// the head; `own` when none is picked.
    static int[] ringColours(String picked, int[] own) {
        int c = dannypx.foe.screens.element.hud.GameXpBar.parse(picked);
        if (c < 0) return own;
        int r = c >> 16 & 255, gr = c >> 8 & 255, b = c & 255;
        int deep = (r * 72 / 100) << 16 | (gr * 72 / 100) << 8 | (b * 72 / 100);
        return new int[]{c, deep, toward(c, 0xFFFFFF, 0.7f)};
    }

    /// The reeling colours (picked, or green), for the reeling ring and the catch.
    private static int[] reel() {
        return ringColours(Configs.hudConfig.catchRingReelColor.get(), GREEN);
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(t - 1, 3) + c1 * (float) Math.pow(t - 1, 2);
    }

    /// The ring left of the crosshair, `fraction` filled clockwise from the top, at `alpha`, `size` times its size.
    /// `caught` (0-1, 0 while reeling): the flash and the ripple spreading out after the catch.
    static void draw(GuiGraphicsExtractor g, float fraction, float alpha, float size, long now, float caught) {
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        if (Configs.hudConfig.catchRingOnCrosshair.get()) {
            // the game draws its 15×15 crosshair from ((w - 15) / 2, (h - 15) / 2): its middle is the middle of pixel
            // (that + 7), so the ring is drawn round that pixel's middle, the same on every side
            drawOn(g, (w - 15) / 2 + 7, (h - 15) / 2 + 7, true, fraction, alpha, size * Configs.hudConfig.catchRingScale.get(), now, caught);
            return;
        }
        draw(g, w * centreX(), h * centreY(), fraction, alpha, size * Configs.hudConfig.catchRingScale.get(), now, caught);
    }

    /// Where its centre is, as a fraction of the screen (from the settings).
    public static float centreX() { return Math.max(0f, Math.min(100f, Configs.hudConfig.catchRingX.get())) / 100f; }
    public static float centreY() { return Math.max(0f, Math.min(100f, Configs.hudConfig.catchRingY.get())) / 100f; }

    /// How far it reaches from its centre at this size (gui pixels), glow and ripple included: for its box in
    /// Move HUD Elements.
    public static int reach(float size) {
        return (int) Math.ceil((RADIUS + 2.5f) * size) + 1;
    }

    /// A preview for Move HUD Elements: filling round and round.
    public static void preview(GuiGraphicsExtractor g, double centreX, double centreY, float size) {
        long now = System.currentTimeMillis();
        float f = (now % 2400L) / 2000f;
        colours = reel();
        draw(g, centreX, centreY, Math.min(1f, f), 1f, size, now, f > 1f ? (f - 1f) / 0.2f * 0.6f : 0f);
        colours = GREEN;
    }

    /// The ring centred on (`centreX`, `centreY`) in gui pixels, drawn pixel by pixel on the GUI's own pixel grid
    /// like the rest of the game's art: a dark outline, the track, and the fill in the server's greens with a light
    /// edge on top, a bright pixel at its head. A catch flashes it white and sends a pixel ring out.
    static void draw(GuiGraphicsExtractor g, double centreX, double centreY, float fraction, float alpha, float size, long now, float caught) {
        drawOn(g, (int) Math.round(centreX), (int) Math.round(centreY), false, fraction, alpha, size, now, caught);
    }

    /// The ring round a pixel corner (cx, cy), or with `onPixel`, round the middle of pixel (cx, cy) (as the
    /// crosshair is), so the gap to it is the same on every side.
    static void drawOn(GuiGraphicsExtractor g, int cx, int cy, boolean onPixel, float fraction, float alpha, float size, long now, float caught) {
        int a = Math.round(255 * Math.max(0f, Math.min(1f, alpha)));
        if (a <= 4) return;
        double half = onPixel ? 0.0 : 0.5;
        double outer = Math.max(4, Math.round(RADIUS * size)), inner = Math.max(2, outer - Math.max(2, Math.round(THICKNESS * size)));
        double end = fraction * Math.PI * 2;
        double headAng = end;
        float flash = caught > 0 ? Math.max(0f, 1f - caught * 3f) : 0f;
        int ripple = caught > 0 ? (int) Math.round(outer + 1 + caught * 6) : -1;
        int reach = (int) Math.max(outer + 2, ripple + 1);
        int lastRow = onPixel ? reach : reach - 1, lastCol = onPixel ? reach + 1 : reach;
        for (int dy = -reach; dy <= lastRow; dy++) {
            int runStart = 0, runColor = 0;
            for (int dx = -reach; dx <= lastCol; dx++) {
                int color = 0;
                if (dx < lastCol) {
                    double fx = dx + half, fy = dy + half, d = Math.sqrt(fx * fx + fy * fy);
                    double ang = Math.atan2(fx, -fy);
                    if (ang < 0) ang += Math.PI * 2;
                    if (d <= outer && d >= inner) {
                        boolean filled = ang <= end;
                        if (filled) {
                            // lighter on the ring's top-left edge, deeper on its bottom-right, like the game's items
                            boolean light = d > outer - 1 && fy < 0 || d < inner + 1 && fy > 0;
                            int base = light ? colours[0] : colours[1];
                            double headGap = Math.abs(ang - headAng);
                            if (fraction > 0.02f && fraction < 0.999f && caught == 0f && headGap * d < 1.2) base = colours[2];
                            color = a << 24 | toward(base, 0xFFFFFF, flash);
                        } else color = (a * 0xC0 / 255) << 24 | 0x2A2A2A;
                    } else if (d > outer && d <= outer + 1 || d < inner && d >= inner - 1) {
                        color = (a * 0xD0 / 255) << 24 | 0x0B0B0B;      // the outline
                    } else if (ripple > 0 && d > ripple - 1 && d <= ripple) {
                        color = ((int) (a * 0.7f * (1 - caught))) << 24 | colours[0];
                    }
                }
                if (color != runColor) {
                    if (runColor != 0) g.fill(cx + runStart, cy + dy, cx + dx, cy + dy + 1, runColor);
                    runStart = dx;
                    runColor = color;
                }
            }
        }
    }

    /// `rgb` moved `t` (0-1) of the way to `to`.
    private static int toward(int rgb, int to, float t) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        r += (int) (((to >> 16 & 255) - r) * t); g += (int) (((to >> 8 & 255) - g) * t); b += (int) (((to & 255) - b) * t);
        return r << 16 | g << 8 | b;
    }
}
