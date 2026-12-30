package dannypx.foe.handler.renderer;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.logic.LoggerHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;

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
        ALBINO(0xFFFFFF, 0xFFFFFF), MELANISTIC(0x7B3FC4, 0xD7C2FF), TROPHY(0xFFC93C, 0xFFD866), FABLED(0xFC3E35, 0xFF6A5E),
        /// the Christmas event's: candy red, with a white line at the edge
        CANDY_CANE(0xE8202A, 0xFFFFFF);

        /// Its glow, and the fine line at the very edge in the heartbeat (melanistic's in violet: its own black
        /// hardly showed on the screen's edges).
        public final int rgb, rim;

        Variant(int rgb, int rim) { this.rgb = rgb; this.rim = rim; }

        /// The colour picked for it in Variant Pulse (-1: Default).
        public int picked() {
            var c = dannypx.foe.config.Configs.hudConfig;
            String hex = switch (this) {
                case ALBINO -> c.variantAlbinoColor.get();
                case MELANISTIC -> c.variantMelanisticColor.get();
                case TROPHY -> c.variantTrophyColor.get();
                case FABLED -> c.variantFabledColor.get();
                case CANDY_CANE -> "";   // always candy red and white
            };
            return dannypx.foe.screens.element.hud.GameXpBar.parse(hex);
        }

        /// Its glow: the colour picked, or its own.
        public int glow() {
            int p = picked();
            return p >= 0 ? p : rgb;
        }

        /// The fine line at the edge: a lighter shade of the colour picked, or its own.
        public int edge() {
            int p = picked();
            if (p < 0) return rim;
            int r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
            return (r + (255 - r) * 3 / 5) << 16 | (g + (255 - g) * 3 / 5) << 8 | (b + (255 - b) * 3 / 5);
        }
    }

    /// How far (blocks, sideways) a badge may be from your bobber, and how long a pulse is.
    static final double NEAR = 2.5;
    static final long MAX_MS = 90_000, END_FADE_MS = 400;

    private static Variant on;
    private static long since, endedAt;
    private static int hookId = -1;
    /// The badges already looked at, the newest last. (By their own id, and never all forgotten at once: that made an
    /// old one still floating there count as new.)
    private static final Set<java.util.UUID> seen = new java.util.LinkedHashSet<>();
    private static final int SEEN_MAX = 512;

    /// Whether a text is only a badge. A catch summary (yours or someone else's) has the badge among its other lines, and
    /// hangs over the water for ten seconds after the catch: with your next line there it set the pulse off again.
    static boolean alone(String text) {
        if (text.trim().indexOf('\n') >= 0) return false;
        String plain = ChatFormatting.stripFormatting(text);
        if (plain == null) return false;
        boolean glyph = plain.codePoints().anyMatch(c -> c >= 0xE000 && c <= 0xF8FF);
        // a badge's picture with no words by it; or no picture, and just the word (looked at below)
        return !glyph || plain.codePoints().noneMatch(Character::isLetterOrDigit);
    }

    /// Which variant a badge's text shows, or null: the server's badge glyphs, or the word itself.
    static Variant of(String text) {
        if (text == null || !alone(text)) return null;
        if (text.indexOf('') >= 0) return Variant.ALBINO;
        if (text.indexOf('') >= 0) return Variant.MELANISTIC;
        if (text.indexOf('') >= 0) return Variant.TROPHY;
        if (text.indexOf('') >= 0) return Variant.FABLED;
        if (text.indexOf('\uF225') >= 0) return Variant.CANDY_CANE;
        String plain = ChatFormatting.stripFormatting(text);
        if (plain == null) return null;
        plain = plain.trim().toLowerCase(Locale.ROOT);
        // the badge alone, never a sentence (a name tag or chat-like display that mentions a variant)
        if (plain.length() > 14) return null;
        if (plain.equals("albino") || plain.equals("ᴀʟʙɪɴᴏ")) return Variant.ALBINO;
        if (plain.equals("melanistic") || plain.equals("ᴍᴇʟᴀɴɪѕᴛɪᴄ") || plain.equals("ᴍᴇʟᴀɴɪꜱᴛɪᴄ")) return Variant.MELANISTIC;
        if (plain.equals("trophy") || plain.equals("ᴛʀᴏᴘʜʏ")) return Variant.TROPHY;
        if (plain.equals("fabled") || plain.equals("ꜰᴀʙʟᴇᴅ")) return Variant.FABLED;
        if (plain.equals("candy cane") || plain.equals("candycane") || plain.equals("ᴄᴀɴᴅʏ ᴄᴀɴᴇ")) return Variant.CANDY_CANE;
        return null;
    }

    static boolean wanted(Variant v) {
        var c = Configs.hudConfig;
        return switch (v) {
            case ALBINO -> c.variantPulseAlbino.get();
            case MELANISTIC -> c.variantPulseMelanistic.get();
            case TROPHY -> c.variantPulseTrophy.get();
            case FABLED -> c.variantPulseFabled.get();
            case CANDY_CANE -> c.variantPulseCandyCane.get();
        };
    }

    /// A text display's text changed (the server shows a badge with one).
    public static void onTextUpdate(Display.TextDisplay display, Component text) {
        if (text == null) return;
        Variant v = of(text.getString());
        if (v == null) logUnknown(display, text.getString());
        if (v == null || !seen.add(display.getUUID())) return;
        if (seen.size() > SEEN_MAX) seen.remove(seen.iterator().next());
        Minecraft mc = Minecraft.getInstance();
        FishingHook mine = mc.player == null ? null : mc.player.fishing;
        if (mine == null || mc.level == null) return;
        double mineD = flat(display, mine);
        if (mineD > NEAR * NEAR) return;
        // someone else's bobber nearer to the badge than yours: their fish
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof FishingHook other && other != mine && flat(display, other) < mineD) return;
        }
        String kind = v.name().toLowerCase(Locale.ROOT).replace("_", "");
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
        // (a summary or a name tag is no badge)
        if (mine == null || text == null || text.isBlank() || text.trim().indexOf('\n') >= 0 || flat(display, mine) > NEAR * NEAR || now - loggedAt < 2000) return;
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
    public static void render(GuiGraphicsExtractor g) {
        if (on == null) return;
        var c = Configs.hudConfig;
        long now = System.currentTimeMillis();
        if (!c.variantPulseOn.get() || now - since > MAX_MS) { stop(); return; }
        Minecraft mc = Minecraft.getInstance();
        FishingHook mine = mc.player == null ? null : mc.player.fishing;
        if (endedAt == 0 && (mine == null || mine.getId() != hookId)) endedAt = now;
        float peak = strength(on) / 100f;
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

    /// A variant's pulse strength in % (its own setting, or Pulse strength when that's 0).
    public static int strength(Variant v) {
        var c = Configs.hudConfig;
        int own = switch (v) {
            case ALBINO -> c.variantPulseAlbinoStrength.get();
            case MELANISTIC -> c.variantPulseMelanisticStrength.get();
            case TROPHY -> c.variantPulseTrophyStrength.get();
            case FABLED -> c.variantPulseFabledStrength.get();
            case CANDY_CANE -> c.variantPulseCandyCaneStrength.get();
        };
        return own > 0 ? own : c.variantPulseOpacity.get();
    }

    /// The Candy Cane pulse `t` ms in, `strength` strong (for the Big Catch moment), in the Variant Pulse's style.
    static void candy(GuiGraphicsExtractor g, long t, float strength) {
        boolean chase = Configs.hudConfig.variantPulseStyle.get() == dannypx.foe.type.PulseStyle.CHASE;
        long period = chase ? CHASE_MS : BEAT_MS;
        float x = (t % period) / (float) period;
        if (chase) chase(g, x, strength, Variant.CANDY_CANE);
        else heartbeat(g, x, strength, Variant.CANDY_CANE);
    }

    /// A preview of `v`'s pulse in a box (the settings' ⓘ): a little stand-in screen with the pulse drawn on it,
    /// in the style and intensity set, looping.
    public static void preview(GuiGraphicsExtractor g, Variant v, int x, int y, int w, int h) {
        // the stand-in screen: sky over water
        g.fill(x, y, x + w, y + h * 11 / 20, 0xFF6F93C0);
        g.fill(x, y + h * 11 / 20, x + w, y + h, 0xFF2D5C8C);
        g.fill(x, y + h * 11 / 20, x + w, y + h * 11 / 20 + 1, 0xFF8FB4DA);
        var c = Configs.hudConfig;
        float peak = strength(v) / 100f;
        boolean chase = c.variantPulseStyle.get() == dannypx.foe.type.PulseStyle.CHASE;
        long period = chase ? CHASE_MS : BEAT_MS;
        float t = (System.currentTimeMillis() % period) / (float) period;
        int sw = g.guiWidth(), sh = g.guiHeight();
        g.enableScissor(x, y, x + w, y + h);
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w / (float) sw, h / (float) sh);
        if (chase) chase(g, t, peak, v);
        else heartbeat(g, t, peak, v);
        g.pose().popMatrix();
        g.disableScissor();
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

    private static void heartbeat(GuiGraphicsExtractor g, float x, float strength, Variant v) {
        int glowA = Math.round(curve(BEAT_AT, GLOW, x) * strength * 255);
        int a = Math.round(curve(BEAT_AT, RIM, x) * Math.min(1f, strength * 1.6f) * 255);
        int w = g.guiWidth(), h = g.guiHeight();
        if (v == Variant.CANDY_CANE) { candyBeat(g, glowA, a, v.glow()); return; }
        BigCatchMoment.edgeGlow(g, glowA, v.glow());
        int edge = v.edge();
        frame(g, 0, w, h, 2, argb(a, edge));
        frame(g, 2, w, h, 2, argb(a / 3, edge));
    }

    /// Candy Cane's beat: exactly the others' (glow and rim, same beat), but the glow goes red, then white, then red,
    /// then white along each side (Fabled's red and Albino's white, blended softly into each other, red at the
    /// corners). The glow picture is the others' with those colours in it.
    static final net.minecraft.resources.Identifier CANDY_GLOW = net.minecraft.resources.Identifier.fromNamespaceAndPath(
            dannypx.foe.FishOnMCExtras.MOD_ID, "textures/gui/edge_glow_candy.png");
    /// Red-to-white rounds along each side.
    static final int CANDY_ROUNDS = 2;
    static final int CANDY_WHITE = 0xFFFFFF;

    private static void candyBeat(GuiGraphicsExtractor g, int glowA, int rimA, int red) {
        int w = g.guiWidth(), h = g.guiHeight();
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, CANDY_GLOW, 0, 0, 0f, 0f, w, h,
                256, 256, 256, 256, Math.max(0, Math.min(255, glowA)) << 24 | 0xFFFFFF);
        // the rim in the same colours as the glow beside it, in short pieces
        final int piece = 4;
        for (int x = 0; x < w; x += piece) {
            int c = candyAt((x + piece / 2f) / w, red), x1 = Math.min(w, x + piece);
            g.fill(x, 0, x1, 2, argb(rimA, c));
            g.fill(x, 2, x1, 4, argb(rimA / 3, c));
            g.fill(x, h - 2, x1, h, argb(rimA, c));
            g.fill(x, h - 4, x1, h - 2, argb(rimA / 3, c));
        }
        for (int y = 4; y < h - 4; y += piece) {
            int c = candyAt((y + piece / 2f) / h, red), y1 = Math.min(h - 4, y + piece);
            g.fill(0, y, 2, y1, argb(rimA, c));
            g.fill(2, y, 4, y1, argb(rimA / 3, c));
            g.fill(w - 2, y, w, y1, argb(rimA, c));
            g.fill(w - 4, y, w - 2, y1, argb(rimA / 3, c));
        }
    }

    /// The colour `p` (0 to 1) of the way along a side.
    static int candyAt(float p, int red) {
        float white = (float) (0.5 - 0.5 * Math.cos(2 * Math.PI * CANDY_ROUNDS * p));
        return blend(red, CANDY_WHITE, white);
    }

    /// `a` to `b` by `f` (0 to 1).
    static int blend(int a, int b, float f) {
        int r = Math.round(((a >> 16) & 0xFF) * (1 - f) + ((b >> 16) & 0xFF) * f);
        int gr = Math.round(((a >> 8) & 0xFF) * (1 - f) + ((b >> 8) & 0xFF) * f);
        int bl = Math.round((a & 0xFF) * (1 - f) + (b & 0xFF) * f);
        return r << 16 | gr << 8 | bl;
    }

    /// A ring `t` thick, `in` in from the screen's edge.
    private static void frame(GuiGraphicsExtractor g, int in, int w, int h, int t, int color) {
        if ((color >>> 24) == 0) return;
        g.fill(in, in, w - in, in + t, color);
        g.fill(in, h - in - t, w - in, h - in, color);
        g.fill(in, in + t, in + t, h - in - t, color);
        g.fill(w - in - t, in + t, w - in, h - in - t, color);
    }

    /// Two streaks of light, opposite each other, racing round the edge with a fading tail, over a soft glow that
    /// breathes. In the variant's own colour (melanistic's violet).
    private static void chase(GuiGraphicsExtractor g, float x, float strength, Variant v) {
        float breathe = 0.5f + 0.5f * (float) Math.sin(2 * Math.PI * x);
        int glow = v.glow();
        BigCatchMoment.edgeGlow(g, Math.round((0.35f + 0.3f * breathe) * strength * 255), glow);
        if (v == Variant.CANDY_CANE) { candyBand(g, Math.round(Math.min(1f, strength * 1.6f) * (0.7f + 0.3f * breathe) * 255), v); return; }
        int w = g.guiWidth(), h = g.guiHeight();
        int perim = 2 * (w + h);
        float bright = Math.min(1f, strength * 2.2f);
        for (int k = 0; k < 2; k++) {
            float head = (x + k * 0.5f) * perim;
            // a soft halo in two widths, then the bright line
            streak(g, head, perim, w, h, Math.max(50, perim / 5), 18, bright * 0.18f, glow);
            streak(g, head, perim, w, h, Math.max(45, perim / 5), 10, bright * 0.32f, glow);
            streak(g, head, perim, w, h, Math.max(40, perim / 6), 4, bright, glow);
        }
    }

    /// One streak: its head at `head` along the edge (clockwise from the top left), fading out over `tail` behind
    /// it, `thick` in from the edge.
    private static void streak(GuiGraphicsExtractor g, float head, int perim, int w, int h, int tail, int thick, float strength, int rgb) {
        final int step = 2;
        for (int d = -6; d < tail; d += step) {
            float f = d < 0 ? 1 + d / 6f : 1 - d / (float) tail;
            int a = Math.round(f * f * strength * 255);
            if (a <= 0) continue;
            int s = Math.floorMod(Math.round(head - d), perim);
            edgeDot(g, s, w, h, step, thick, argb(a, rgb));
        }
    }

    /// Candy Cane: a candy-striped band round the screen's edge, its stripes (the colour, then white) marching
    /// clockwise.
    static final int CANDY_THICK = 5, CANDY_STRIPE = 8;
    static final long CANDY_MARCH_MS = 2400;

    private static void candyBand(GuiGraphicsExtractor g, int alpha, Variant v) {
        if (alpha <= 0) return;
        int w = g.guiWidth(), h = g.guiHeight(), t = CANDY_THICK;
        int red = argb(alpha, v.glow()), white = argb(alpha, 0xFFFFFF);
        // each corner one solid square, the stripes running between them (they never overlap or split at a corner)
        g.fill(0, 0, t, t, red);
        g.fill(w - t, 0, w, t, red);
        g.fill(w - t, h - t, w, h, red);
        g.fill(0, h - t, t, h, red);
        int top = w - 2 * t, side = h - 2 * t, run = 2 * (top + side);
        if (top <= 0 || side <= 0) return;
        int shift = (int) ((System.currentTimeMillis() % CANDY_MARCH_MS) * (2L * CANDY_STRIPE) / CANDY_MARCH_MS);
        // along the band clockwise from the top left (corners left out): top, right, bottom, left
        for (int s = -2 * CANDY_STRIPE; s < run; s += CANDY_STRIPE) {
            int at = s + shift;
            boolean isWhite = Math.floorMod(Math.floorDiv(at, CANDY_STRIPE), 2) == 1;
            int color = isWhite ? white : red;
            for (int d = 0; d < CANDY_STRIPE; ) {
                int p = Math.floorMod(at + d, run);
                int left = p < top ? top - p : p < top + side ? top + side - p : p < 2 * top + side ? 2 * top + side - p : run - p;
                int len = Math.min(CANDY_STRIPE - d, left);
                if (p < top) g.fill(t + p, 0, t + p + len, t, color);
                else if ((p -= top) < side) g.fill(w - t, t + p, w, t + p + len, color);
                else if ((p -= side) < top) g.fill(w - t - p - len, h - t, w - t - p, h, color);
                else { p -= top; g.fill(0, h - t - p - len, t, h - t - p, color); }
                d += len;
            }
        }
    }

    /// A piece `len` long and `thick` deep at `s` along the edge (clockwise from the top left corner).
    private static void edgeDot(GuiGraphicsExtractor g, int s, int w, int h, int len, int thick, int color) {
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
    }
}
