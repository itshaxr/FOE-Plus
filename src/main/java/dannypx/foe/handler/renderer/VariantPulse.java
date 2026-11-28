package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Variant pulse: when an albino, melanistic, trophy or fabled fish bites your line, the server shows its badge over
 * your bobber for a moment (a text display). From then until the fish is caught or the line comes in, the screen's
 * edges pulse in the variant's colour. A badge counts only when it's at your own bobber, nearer to it than to anyone
 * else's, so a variant on the line next to yours never sets it off. Settings: HUD → Variant Pulse.
 */
public final class VariantPulse {
    private VariantPulse() {}

    public enum Variant {
        ALBINO(0xFFFFFF, 0xFFFFFF), MELANISTIC(0x000000, 0x9A86C8), TROPHY(0xFFC93C, 0xFFD866), FABLED(0xFC3E35, 0xFF6A5E);

        /// Its glow, and the fine line at the very edge in the heartbeat (melanistic's pale violet: black would
        /// vanish there).
        public final int rgb, rim;

        Variant(int rgb, int rim) { this.rgb = rgb; this.rim = rim; }
    }

    /// How far (blocks, sideways) a badge may be from your bobber, and how long a pulse is.
    static final double NEAR = 2.5;
    static final long MAX_MS = 90_000, END_FADE_MS = 400;

    private static Variant on;
    private static long since, endedAt;
    private static int hookId = -1;
    private static final Set<Integer> seen = new HashSet<>();

    /// Which variant a badge's text shows, or null: the server's badge glyphs, or the word itself.
    static Variant of(String text) {
        if (text == null) return null;
        if (text.indexOf('') >= 0) return Variant.ALBINO;
        if (text.indexOf('') >= 0) return Variant.MELANISTIC;
        if (text.indexOf('') >= 0) return Variant.TROPHY;
        if (text.indexOf('') >= 0) return Variant.FABLED;
        String plain = ChatFormatting.stripFormatting(text);
        if (plain == null) return null;
        plain = plain.trim().toLowerCase(Locale.ROOT);
        // the badge alone, never a sentence (a name tag or chat-like display that mentions a variant)
        if (plain.length() > 14) return null;
        if (plain.equals("albino") || plain.equals("ᴀʟʙɪɴᴏ")) return Variant.ALBINO;
        if (plain.equals("melanistic") || plain.equals("ᴍᴇʟᴀɴɪѕᴛɪᴄ") || plain.equals("ᴍᴇʟᴀɴɪꜱᴛɪᴄ")) return Variant.MELANISTIC;
        if (plain.equals("trophy") || plain.equals("ᴛʀᴏᴘʜʏ")) return Variant.TROPHY;
        if (plain.equals("fabled") || plain.equals("ꜰᴀʙʟᴇᴅ")) return Variant.FABLED;
        return null;
    }

    static boolean wanted(Variant v) {
        var c = Configs.hudConfig;
        return switch (v) {
            case ALBINO -> c.variantPulseAlbino.get();
            case MELANISTIC -> c.variantPulseMelanistic.get();
            case TROPHY -> c.variantPulseTrophy.get();
            case FABLED -> c.variantPulseFabled.get();
        };
    }

    /// A text display's text changed (the server shows a badge with one).
    public static void onTextUpdate(Display.TextDisplay display, Component text) {
        if (text == null) return;
        Variant v = of(text.getString());
        if (v == null) logUnknown(display, text.getString());
        if (v == null || !seen.add(display.getId())) return;
        Minecraft mc = Minecraft.getInstance();
        FishingHook mine = mc.player == null ? null : mc.player.fishing;
        if (mine == null || mc.level == null) return;
        double mineD = flat(display, mine);
        if (mineD > NEAR * NEAR) return;
        // someone else's bobber nearer to the badge than yours: their fish
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof FishingHook other && other != mine && flat(display, other) < mineD) return;
        }
        String kind = v.name().toLowerCase(Locale.ROOT);
        LoggerHandler.info("Variant pulse: " + kind + " on your line");
        // its sound (Sounds → Catches: Albino, Melanistic, Trophy, Fabled catch), once for this fish
        if (soundedHook != mine.getId()) {
            soundedHook = mine.getId();
            soundedKind = kind.equals("fabled") ? "fabled" : kind;
            soundedAt = System.currentTimeMillis();
            dannypx.foe.helper.Safe.run("variant sound", () -> dannypx.foe.handler.store.NotifySounds.playVariant(soundedKind));
        }
        if (!Configs.hudConfig.variantPulseOn.get() || !wanted(v)) return;
        on = v;
        since = System.currentTimeMillis();
        endedAt = 0;
        hookId = mine.getId();
    }

    private static int soundedHook = -1;
    private static String soundedKind = "";
    private static long soundedAt = 0L;

    /// Whether this variant's sound already played while the fish was on your line (so the catch doesn't play it
    /// again).
    public static boolean soundedOnLine(String variant) {
        return variant != null && variant.equalsIgnoreCase(soundedKind) && System.currentTimeMillis() - soundedAt < 120_000L;
    }

    private static long loggedAt;

    /// A display at your bobber whose text isn't a known badge: written to the log (at most every 2 s), so a badge the
    /// server draws another way can be added.
    private static void logUnknown(Display.TextDisplay display, String text) {
        Minecraft mc = Minecraft.getInstance();
        FishingHook mine = mc.player == null ? null : mc.player.fishing;
        long now = System.currentTimeMillis();
        if (mine == null || text == null || text.isBlank() || flat(display, mine) > NEAR * NEAR || now - loggedAt < 2000) return;
        loggedAt = now;
        StringBuilder cps = new StringBuilder();
        text.codePoints().limit(24).forEach(cp -> cps.append(String.format(Locale.ROOT, "U+%04X ", cp)));
        LoggerHandler.info("Variant pulse: text at your bobber not known: " + cps.toString().trim());
    }

    private static double flat(Entity a, Entity b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    /// The pulse while it lasts: ends (fading) once your line comes in or the fish is caught.
    public static void render(GuiGraphics g) {
        if (on == null) return;
        var c = Configs.hudConfig;
        long now = System.currentTimeMillis();
        if (!c.variantPulseOn.get() || now - since > MAX_MS) { stop(); return; }
        Minecraft mc = Minecraft.getInstance();
        FishingHook mine = mc.player == null ? null : mc.player.fishing;
        if (endedAt == 0 && (mine == null || mine.getId() != hookId)) endedAt = now;
        float peak = c.variantPulseOpacity.get() / 100f;
        boolean chase = c.variantPulseStyle.get() == dannypx.foe.type.PulseStyle.CHASE;
        long period = chase ? CHASE_MS : BEAT_MS;
        long t = now - since;
        float fade = 1f;
        if (!c.variantPulseKeep.get()) {
            // once round (or one beat), then gone
            if (t >= period) { stop(); return; }
            float x = t / (float) period;
            fade = x < 0.85f ? 1f : (1 - x) / 0.15f;
        } else if (endedAt != 0) {
            fade = 1 - (now - endedAt) / (float) END_FADE_MS;
            if (fade <= 0) { stop(); return; }
        }
        float x = (t % period) / (float) period;
        if (chase) chase(g, x, peak * fade, on);
        else heartbeat(g, x, peak * fade, on);
    }

    /// One heartbeat: a quick double beat, then a rest.
    static final long BEAT_MS = 1250;
    /// Once round the edge.
    static final long CHASE_MS = 1800;

    // the heartbeat's glow and fine edge line over one beat (x 0-1): lub, dub, rest
    private static final float[] BEAT_AT = {0f, 0.09f, 0.18f, 0.27f, 0.55f, 1f};
    private static final float[] GLOW = {0.30f, 1f, 0.50f, 0.95f, 0.30f, 0.30f};
    private static final float[] RIM = {0.15f, 0.90f, 0.35f, 0.80f, 0.15f, 0.15f};

    /// Package-private for tests: a beat curve's value at x (0-1), eased between its points.
    static float curve(float[] at, float[] v, float x) {
        for (int i = 1; i < at.length; i++) {
            if (x <= at[i]) {
                float f = (x - at[i - 1]) / (at[i] - at[i - 1]);
                f = f * f * (3 - 2 * f);
                return v[i - 1] + (v[i] - v[i - 1]) * f;
            }
        }
        return v[v.length - 1];
    }

    private static void heartbeat(GuiGraphics g, float x, float strength, Variant v) {
        BigCatchMoment.edgeGlow(g, Math.round(curve(BEAT_AT, GLOW, x) * strength * 255), v.rgb);
        int a = Math.round(curve(BEAT_AT, RIM, x) * Math.min(1f, strength * 1.6f) * 255);
        int w = g.guiWidth(), h = g.guiHeight();
        frame(g, 0, w, h, 2, argb(a, v.rim));
        frame(g, 2, w, h, 2, argb(a / 3, v.rim));
    }

    /// A ring `t` thick, `in` in from the screen's edge.
    private static void frame(GuiGraphics g, int in, int w, int h, int t, int color) {
        if ((color >>> 24) == 0) return;
        g.fill(in, in, w - in, in + t, color);
        g.fill(in, h - in - t, w - in, h - in, color);
        g.fill(in, in + t, in + t, h - in - t, color);
        g.fill(w - in - t, in + t, w - in, h - in - t, color);
    }

    /// Two streaks of light, opposite each other, racing round the edge with a fading tail, over a soft glow that
    /// breathes. In the variant's own colour (melanistic's black).
    private static void chase(GuiGraphics g, float x, float strength, Variant v) {
        float breathe = 0.5f + 0.5f * (float) Math.sin(2 * Math.PI * x);
        BigCatchMoment.edgeGlow(g, Math.round((0.35f + 0.3f * breathe) * strength * 255), v.rgb);
        int w = g.guiWidth(), h = g.guiHeight();
        int perim = 2 * (w + h);
        float bright = Math.min(1f, strength * 2.2f);
        for (int k = 0; k < 2; k++) {
            float head = (x + k * 0.5f) * perim;
            // a soft halo in two widths, then the bright line
            streak(g, head, perim, w, h, Math.max(50, perim / 5), 18, bright * 0.18f, v.rgb);
            streak(g, head, perim, w, h, Math.max(45, perim / 5), 10, bright * 0.32f, v.rgb);
            streak(g, head, perim, w, h, Math.max(40, perim / 6), 4, bright, v.rgb);
        }
    }

    /// One streak: its head at `head` along the edge (clockwise from the top left), fading out over `tail` behind
    /// it, `thick` in from the edge.
    private static void streak(GuiGraphics g, float head, int perim, int w, int h, int tail, int thick, float strength, int rgb) {
        final int step = 2;
        for (int d = -6; d < tail; d += step) {
            float f = d < 0 ? 1 + d / 6f : 1 - d / (float) tail;
            int a = Math.round(f * f * strength * 255);
            if (a <= 0) continue;
            int s = Math.floorMod(Math.round(head - d), perim);
            edgeDot(g, s, w, h, step, thick, argb(a, rgb));
        }
    }

    /// A piece `len` long and `thick` deep at `s` along the edge (clockwise from the top left corner).
    private static void edgeDot(GuiGraphics g, int s, int w, int h, int len, int thick, int color) {
        if (s < w) { g.fill(s, 0, s + len, thick, color); return; }
        s -= w;
        if (s < h) { g.fill(w - thick, s, w, s + len, color); return; }
        s -= h;
        if (s < w) { g.fill(w - s - len, h - thick, w - s, h, color); return; }
        s -= w;
        g.fill(0, h - s - len, thick, h - s, color);
    }

    private static int argb(int a, int rgb) {
        return Math.max(0, Math.min(255, a)) << 24 | (rgb & 0xFFFFFF);
    }

    /// The fish was caught.
    public static void onCatch() {
        if (on != null && endedAt == 0) endedAt = System.currentTimeMillis();
    }

    private static void stop() {
        on = null;
        endedAt = 0;
        hookId = -1;
        if (seen.size() > 256) seen.clear();
    }
}
