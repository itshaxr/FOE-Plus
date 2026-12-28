package dannypx.foe.type;

import com.mojang.blaze3d.platform.NativeImage;
import dannypx.foe.FishOnMCExtras;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.awt.image.BufferedImage;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Bobbers in your own colours. Custom: two colours on the plain bobber, from fishing_hook_custom_mask.png (which
 * pixels are body, stripe, or kept). Any other preset (a pink Hippo): its two main colours, found on its texture
 * (the commonest colours, near ones grouped), each painted your colour with its light and shade kept; everything
 * else (eyes, outlines, the hook) stays. Neon colours are toned down, when you pick them and on everyone's screen.
 */
public final class CustomBobber {
    private CustomBobber() {}

    public static final int DEFAULT_BODY = 0xFFFFFF, DEFAULT_STRIPE = 0x2F6FE0;
    /// How bright and saturated a colour may be together (HSV saturation × value) before it's neon: only the
    /// glaring ones are touched. Reds, oranges and yellows look normal very bright, so they may go further;
    /// greens, cyans, blues and pinks glow sooner.
    static float neonLimit(float hue) {
        return hue < 0.17f || hue > 0.95f ? 0.93f : 0.82f;
    }
    /// The hook and dot colour on every texture: never recoloured.
    static final int HOOK = 0x2C2D35;
    /// Presets made of blends (their colours aren't two groups): not recolourable.
    public static final EnumSet<BobberStyle> NOT_RECOLOURABLE = EnumSet.of(BobberStyle.LAVA, BobberStyle.GRADIENT,
            BobberStyle.SUNSET, BobberStyle.RAINBOW, BobberStyle.WAVE);

    private static final Map<String, Identifier> textures = new LinkedHashMap<>();
    private static final Map<String, RenderType> renderTypes = new HashMap<>();
    private static final Map<BobberStyle, BufferedImage> images = new EnumMap<>(BobberStyle.class);
    private static final Map<BobberStyle, int[]> mains = new EnumMap<>(BobberStyle.class);
    /// Per preset, each texture pixel's part: 0 kept, 1 the main colour, 2 the second (-1 clear).
    private static final Map<BobberStyle, byte[]> parts = new EnumMap<>(BobberStyle.class);
    private static BufferedImage mask;

    public static boolean recolourable(BobberStyle style) {
        return style != null && !NOT_RECOLOURABLE.contains(style);
    }

    /// The colour, toned down if it's neon (both its saturation and brightness come down a little, so it keeps its
    /// hue: pure green becomes a grass green).
    public static int tame(int rgb) {
        rgb &= 0xFFFFFF;
        float[] hsb = java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
        float sv = hsb[1] * hsb[2];
        float limit = neonLimit(hsb[0]);
        if (sv <= limit) return rgb;
        // the further past it, the more it comes down (a little past: barely touched; pure neon: clearly duller)
        float target = limit - 0.6f * (sv - limit);
        float k = (float) Math.sqrt(target / sv);
        return java.awt.Color.HSBtoRGB(hsb[0], hsb[1] * k, hsb[2] * k) & 0xFFFFFF;
    }

    //region Your colours
    public static int ownBody() {
        int c = dannypx.foe.screens.element.hud.GameXpBar.parse(dannypx.foe.config.Configs.rendererConfig.bobberCustomBody.get());
        return tame(c < 0 ? DEFAULT_BODY : c);
    }

    public static int ownStripe() {
        int c = dannypx.foe.screens.element.hud.GameXpBar.parse(dannypx.foe.config.Configs.rendererConfig.bobberCustomStripe.get());
        return tame(c < 0 ? DEFAULT_STRIPE : c);
    }

    /// At most this many colours to change on a preset.
    public static final int MAX_PARTS = 4;

    /// Your recolours of presets, "HIPPO:E88FB8:30A8A0:...;FOX:..." (one colour per part, in order).
    private static String recoloursRaw;
    private static Map<String, int[]> recoloursParsed = Map.of();

    /// (read again only when the setting changes: it's asked for every bobber drawn, every frame)
    static synchronized Map<String, int[]> recolours() {
        String raw = dannypx.foe.config.Configs.rendererConfig.bobberRecolours.get();
        if (!raw.equals(recoloursRaw)) {
            recoloursParsed = parseRecolours(raw);
            recoloursRaw = raw;
        }
        Map<String, int[]> copy = new LinkedHashMap<>();
        for (var e : recoloursParsed.entrySet()) copy.put(e.getKey(), e.getValue().clone());
        return copy;
    }

    private static Map<String, int[]> parseRecolours(String raw) {
        Map<String, int[]> out = new LinkedHashMap<>();
        for (String part : raw.split(";")) {
            String[] f = part.trim().split(":");
            if (f.length < 2) continue;
            try {
                int[] c = new int[Math.min(MAX_PARTS, f.length - 1)];
                for (int k = 0; k < c.length; k++) c[k] = tame(Integer.parseInt(f[k + 1], 16));
                out.put(f[0], c);
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    /// Your colours for this bobber, one per part: Custom's, or your recolour of a preset (parts you didn't save a
    /// colour for as they come); null for a preset as it comes.
    public static int[] own(BobberStyle style) {
        if (style == BobberStyle.CUSTOM) return new int[]{ownBody(), ownStripe()};
        if (!recolourable(style)) return null;
        int[] c = recolours().get(style.name());
        if (c == null) return null;
        int[] out = originals(style);
        for (int k = 0; k < Math.min(c.length, out.length); k++) out[k] = c[k];
        return out;
    }

    /// Saves your colours for this bobber (null, or its own colours: back to how it comes).
    public static void setOwn(BobberStyle style, int[] colours) {
        var cfg = dannypx.foe.config.Configs.rendererConfig;
        if (style == BobberStyle.CUSTOM) {
            cfg.bobberCustomBody.accept(String.format(Locale.ROOT, "#%06X", tame(colours[0])));
            cfg.bobberCustomStripe.accept(String.format(Locale.ROOT, "#%06X", tame(colours[1])));
            return;
        }
        Map<String, int[]> all = recolours();
        int[] orig = originals(style);
        boolean same = true;
        int[] save = new int[orig.length];
        for (int k = 0; k < orig.length; k++) {
            save[k] = colours == null || k >= colours.length ? tame(orig[k]) : tame(colours[k]);
            if (save[k] != tame(orig[k])) same = false;
        }
        if (same) all.remove(style.name());
        else all.put(style.name(), save);
        StringBuilder b = new StringBuilder();
        for (var e : all.entrySet()) {
            if (!b.isEmpty()) b.append(';');
            b.append(e.getKey());
            for (int v : e.getValue()) b.append(String.format(Locale.ROOT, ":%06X", v));
        }
        cfg.bobberRecolours.accept(b.toString());
    }

    /// The colours a bobber comes in, one per part (Custom: white and blue): what the editor's Reset goes back to.
    public static int[] originals(BobberStyle style) {
        if (style == BobberStyle.CUSTOM) return new int[]{DEFAULT_BODY, DEFAULT_STRIPE};
        int[] m = mainsOf(style);
        return m == null ? new int[]{style.outer()} : m.clone();
    }

    /// How many colours a bobber has to change: Custom 2; a preset one per colour group on it (its main colour, then
    /// the others with enough pixels: stripes, spots, eyes and their whites...), up to four.
    public static int partCount(BobberStyle style) {
        return originals(style).length;
    }
    //endregion

    //region Share codes
    /// "FOEB1:" and your bobber (its preset, shape and colours) in URL-safe base 64: for friends to copy yours.
    public static String shareCode() {
        var cfg = dannypx.foe.config.Configs.rendererConfig;
        BobberStyle style = cfg.bobberStyle.get();
        int[] c = own(style);
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.write(style.id());
        out.write(cfg.bobberModel.get() != BobberModel.OFF ? cfg.bobberModel.get().shareId() : cfg.bobberShape.get().ordinal());
        out.write(c == null ? 0 : c.length);
        if (c != null) for (int v : c) { out.write(v >> 16 & 0xFF); out.write(v >> 8 & 0xFF); out.write(v & 0xFF); }
        return "FOEB1:" + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    /// Puts a friend's bobber code in (its colours toned down like any); the reason it couldn't, or null when done.
    public static String useShareCode(String code) {
        if (code == null) return "No code to paste";
        code = code.trim();
        if (!code.startsWith("FOEB1:")) return "That isn't a bobber code";
        byte[] b;
        try {
            b = java.util.Base64.getUrlDecoder().decode(code.substring(6));
        } catch (IllegalArgumentException e) {
            return "That code is broken";
        }
        if (b.length < 3) return "That code is broken";
        BobberStyle style = BobberStyle.byId(b[0] & 0xFF);
        if (style == null) return "Update FOE+ to use that bobber";
        int n = b[2] & 0xFF;
        if (b.length < 3 + 3 * n || n > MAX_PARTS) return "That code is broken";
        var cfg = dannypx.foe.config.Configs.rendererConfig;
        BobberShape[] shapes = BobberShape.values();
        int shape = b[1] & 0xFF;
        if (shape < shapes.length) cfg.bobberShape.accept(shapes[shape]);
        cfg.bobberModel.accept(BobberModel.byShareId(shape));
        if (n > 0 && (style == BobberStyle.CUSTOM || recolourable(style))) {
            int[] c = originals(style);
            for (int k = 0; k < Math.min(n, c.length); k++)
                c[k] = tame((b[3 + 3 * k] & 0xFF) << 16 | (b[4 + 3 * k] & 0xFF) << 8 | (b[5 + 3 * k] & 0xFF));
            setOwn(style, c);
        } else if (style != BobberStyle.CUSTOM) {
            setOwn(style, null);           // the preset as it comes
        }
        cfg.bobberStyle.accept(style);
        if (!cfg.showNewFishingHook.get()) cfg.showNewFishingHook.accept(true);
        cfg.save();
        dannypx.foe.nearby_dispatcher.types.ModUserType.announceBobber();
        return null;
    }
    //endregion

    //region Reading the textures
    private static BufferedImage image(BobberStyle style) {
        return images.computeIfAbsent(style, s -> {
            try (var in = Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, s.texturePath()))) {
                return javax.imageio.ImageIO.read(in);
            } catch (Exception e) {
                return null;
            }
        });
    }

    private static BufferedImage mask() {
        if (mask == null) {
            try (var in = Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "textures/entity/fishing_hook_custom_mask.png"))) {
                mask = javax.imageio.ImageIO.read(in);
            } catch (Exception e) {
                return null;
            }
        }
        return mask;
    }

    private static float sat(int c) {
        return java.awt.Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, null)[1];
    }

    private static int dist(int a, int b) {
        return Math.abs((a >> 16 & 0xFF) - (b >> 16 & 0xFF)) + Math.abs((a >> 8 & 0xFF) - (b >> 8 & 0xFF)) + Math.abs((a & 0xFF) - (b & 0xFF));
    }

    private static boolean near(int c, int ref) {
        if (dist(c, ref) < 120 && Math.abs(sat(c) - sat(ref)) < 0.25f) return true;
        // a lighter or darker shade of it (the grey shading on white, say): the same part
        float[] a = java.awt.Color.RGBtoHSB(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, null);
        float[] r = java.awt.Color.RGBtoHSB(ref >> 16 & 0xFF, ref >> 8 & 0xFF, ref & 0xFF, null);
        float dh = Math.abs(a[0] - r[0]);
        dh = Math.min(dh, 1f - dh);
        boolean sameHue = (a[1] < 0.12f && r[1] < 0.12f) || (dh < 0.04f && Math.abs(a[1] - r[1]) < 0.15f);
        float ratio = lum(c) / lum(ref);
        return sameHue && ratio > 0.8f && ratio < 1.25f;
    }

    private static float lum(int c) {
        return Math.max(1f, 0.299f * (c >> 16 & 0xFF) + 0.587f * (c >> 8 & 0xFF) + 0.114f * (c & 0xFF));
    }

    /// A preset's two main colours: the commonest on its top and side faces, near ones grouped (the same both ways
    /// on every computer, so everyone sees the same recolour).
    /// How far apart (red + green + blue) two colours may be to count as one part's shades.
    static final int CHAIN_STEP = 36;
    /// Per preset, which part each of its face colours is in (1-4).
    private static final Map<BobberStyle, Map<Integer, Integer>> colourParts = new EnumMap<>(BobberStyle.class);

    private static int find(int[] parent, int a) {
        while (parent[a] != a) { parent[a] = parent[parent[a]]; a = parent[a]; }
        return a;
    }

    private static void union(int[] parent, int a, int b) {
        int ra = find(parent, a), rb = find(parent, b);
        if (ra != rb) parent[Math.max(ra, rb)] = Math.min(ra, rb);
    }

    /// The part a pixel of a drawn bobber says it is: its alpha is 254 for the first, 253 for the second... (as good as solid);
    /// 0 when it says none.
    private static int marked(int argb) {
        int a = argb >>> 24;
        return a < 255 && a >= 255 - MAX_PARTS ? 255 - a : 0;
    }

    /// The colour of each part of a bobber whose pixels say which they are (a middling one of its shades, a little to the light
    /// side, on its body when it's there at all), or null when they don't say.
    private static int[] markedMains(BufferedImage im) {
        java.util.List<java.util.List<Integer>> body = new java.util.ArrayList<>(), all = new java.util.ArrayList<>();
        for (int k = 0; k < MAX_PARTS; k++) {
            body.add(new java.util.ArrayList<>());
            all.add(new java.util.ArrayList<>());
        }
        int parts = 0;
        for (int y = 0; y < im.getHeight(); y++) for (int x = 0; x < im.getWidth(); x++) {
            int p = im.getRGB(x, y), k = marked(p);
            if (k == 0) continue;
            all.get(k - 1).add(p & 0xFFFFFF);
            if (y >= 12 && y < 24 && x < 48) body.get(k - 1).add(p & 0xFFFFFF);
            parts = Math.max(parts, k);
        }
        if (parts == 0) return null;
        int[] out = new int[parts];
        for (int k = 0; k < parts; k++) {
            java.util.List<Integer> c = body.get(k).size() >= 8 ? body.get(k) : all.get(k);
            c.sort((q, r) -> lum(q) != lum(r) ? Float.compare(lum(q), lum(r)) : q - r);
            out[k] = c.isEmpty() ? 0xFFFFFF : c.get(c.size() * 3 / 5);
        }
        return out;
    }

    private static int[] mainsOf(BobberStyle style) {
        if (mains.containsKey(style)) return mains.get(style);
        BufferedImage im = image(style);
        if (im == null) return null;
        int[] marked = markedMains(im);
        if (marked != null) {
            mains.put(style, marked);
            return marked;
        }
        Map<Integer, Integer> count = new HashMap<>();
        for (int y = 0; y < Math.min(24, im.getHeight()); y++) {
            for (int x = 0; x < Math.min(48, im.getWidth()); x++) {
                int p = im.getRGB(x, y);
                if (p >>> 24 == 0 || (p & 0xFFFFFF) == HOOK) continue;
                count.merge(p & 0xFFFFFF, 1, Integer::sum);
            }
        }
        // Colours one small step apart are chained into one part, so a part's light and shade (a gradient across a
        // checker square, the shading on white) stays one part however far its ends are apart; two colours with no
        // shades between them (red and white) stay two. The parts are the commonest such groups (four at most).
        java.util.List<Integer> cols = new java.util.ArrayList<>(count.keySet());
        cols.sort((a, b) -> !count.get(a).equals(count.get(b)) ? count.get(b) - count.get(a) : a - b);
        int n = cols.size();
        int[] parent = new int[n];
        for (int i2 = 0; i2 < n; i2++) parent[i2] = i2;
        for (int a = 0; a < n; a++)
            for (int b = a + 1; b < n; b++)
                if (dist(cols.get(a), cols.get(b)) < CHAIN_STEP) union(parent, a, b);
        Map<Integer, int[]> byRoot = new LinkedHashMap<>();   // root -> {representative colour, count}
        for (int a = 0; a < n; a++) {
            int r = find(parent, a);
            int[] g = byRoot.computeIfAbsent(r, k -> new int[]{-1, 0});
            if (g[0] < 0) g[0] = cols.get(a);                // the commonest colour in it (cols is commonest first)
            g[1] += count.get(cols.get(a));
        }
        java.util.List<int[]> groups = new java.util.ArrayList<>(byRoot.values());
        groups.sort((a, b) -> b[1] - a[1]);
        int[] m = null;
        Map<Integer, Integer> partOf = new HashMap<>();
        if (!groups.isEmpty()) {
            java.util.List<Integer> keep = new java.util.ArrayList<>();
            for (int i2 = 0; i2 < groups.size() && keep.size() < MAX_PARTS; i2++)
                if (i2 == 0 || groups.get(i2)[1] >= 8) keep.add(groups.get(i2)[0]);
            m = keep.stream().mapToInt(Integer::intValue).toArray();
            for (int a = 0; a < n; a++) {
                int rep = byRoot.get(find(parent, a))[0];
                int k = keep.indexOf(rep);
                if (k >= 0) partOf.put(cols.get(a), k + 1);
            }
        }
        colourParts.put(style, partOf);
        mains.put(style, m);
        return m;
    }

    /// Which part a texture pixel is: 0 kept as it is, 1 body / main colour, 2 stripe / second colour, -1 clear.
    public static int partAt(BobberStyle style, int tx, int ty) {
        if (style == BobberStyle.CUSTOM) {
            BufferedImage m = mask();
            if (m == null || tx < 0 || ty < 0 || tx >= m.getWidth() || ty >= m.getHeight()) return -1;
            int p = m.getRGB(tx, ty);
            if (p >>> 24 == 0) return -1;
            int region = p >> 8 & 0xFF;
            return region == 0 ? 0 : region >= 192 ? 2 : 1;
        }
        byte[] ps = parts.computeIfAbsent(style, s -> {
            BufferedImage im = image(s);
            int[] mm = mainsOf(s);
            if (im == null || mm == null) return new byte[0];
            boolean drawn = markedMains(im) != null;
            byte[] out = new byte[im.getWidth() * im.getHeight()];
            for (int y = 0; y < im.getHeight(); y++) {
                for (int x = 0; x < im.getWidth(); x++) {
                    int p = im.getRGB(x, y);
                    byte v;
                    if (p >>> 24 == 0) v = -1;
                    else if (drawn) v = (byte) marked(p);
                    else if ((p & 0xFFFFFF) == HOOK) v = 0;
                    else {
                        int c = p & 0xFFFFFF;
                        Integer known = colourParts.getOrDefault(s, Map.of()).get(c);
                        v = 0;
                        if (known != null) v = (byte) (int) known;
                        else {           // a colour only off the faces (under the bobber): its nearest part, if close
                            int bestD = 60;
                            for (int k = 0; k < mm.length; k++) if (dist(c, mm[k]) < bestD) { bestD = dist(c, mm[k]); v = (byte) (k + 1); }
                        }
                    }
                    out[y * im.getWidth() + x] = v;
                }
            }
            return out;
        });
        BufferedImage im = image(style);
        if (im == null || ps.length == 0 || tx < 0 || ty < 0 || tx >= im.getWidth() || ty >= im.getHeight()) return -1;
        return ps[ty * im.getWidth() + tx];
    }

    /// A texture pixel's colour (ARGB, 0 when clear) with these two colours (null: as the preset comes).
    public static int colourAt(BobberStyle style, int tx, int ty, int[] colours) {
        int part = partAt(style, tx, ty);
        if (part < 0) return 0;
        BufferedImage src = style == BobberStyle.CUSTOM ? image(BobberStyle.OCEAN) : image(style);
        if (src == null) return 0;
        int p = src.getRGB(tx, ty);
        if (part == 0 || (colours == null && style != BobberStyle.CUSTOM)) return p;
        int[] cs = colours != null ? colours : originals(style);
        if (part - 1 >= cs.length || cs[part - 1] < 0) return p;
        int c = tame(cs[part - 1]);
        float shade;
        if (style == BobberStyle.CUSTOM) shade = (mask().getRGB(tx, ty) >> 16 & 0xFF) / 200f;
        else {
            int[] mm = mainsOf(style);
            shade = lum(p & 0xFFFFFF) / lum(mm[part - 1]);
            if (lum(mm[part - 1]) < 60f) shade = Math.max(0.6f, Math.min(1.4f, shade));   // dark parts: just a little light and shade
        }
        int r = Math.min(255, Math.round((c >> 16 & 0xFF) * shade));
        int g = Math.min(255, Math.round((c >> 8 & 0xFF) * shade));
        int b = Math.min(255, Math.round((c & 0xFF) * shade));
        // every pixel toned down too: a light spot of the texture can't brighten your colour into neon
        return (p & 0xFF000000) | tame(r << 16 | g << 8 | b);
    }
    //endregion

    //region Textures to draw
    private static String key(BobberStyle style, int[] c) {
        StringBuilder k = new StringBuilder(style.name().toLowerCase(Locale.ROOT));
        for (int v : c) k.append('_').append(String.format(Locale.ROOT, "%06x", v < 0 ? 0 : tame(v)));
        return k.toString();
    }

    /// The texture for this bobber in these colours (null: as it comes).
    public static Identifier texture(BobberStyle style, int[] colours) {
        if (colours == null && style == BobberStyle.CUSTOM) colours = originals(style);
        if (colours == null || (style != BobberStyle.CUSTOM && !recolourable(style)))
            return Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, style.texturePath());
        String key = key(style, colours);
        Identifier id = textures.get(key);
        if (id != null) return id;
        BufferedImage src = style == BobberStyle.CUSTOM ? image(BobberStyle.OCEAN) : image(style);
        if (src == null) return Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, BobberStyle.CLASSIC.texturePath());
        try {
            int w = src.getWidth(), h = src.getHeight();
            NativeImage ni = new NativeImage(w, h, true);
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) ni.setPixel(x, y, colourAt(style, x, y, colours));
            id = Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, "custom_bobber/" + key);
            // at most 64 kept (everyone's around you, and yours): the oldest let go, so they never pile up
            if (textures.size() >= 64) {
                String oldest = textures.keySet().iterator().next();
                Identifier gone = textures.remove(oldest);
                renderTypes.remove(gone.toString());
                Minecraft.getInstance().getTextureManager().release(gone);
            }
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "FOE+ custom bobber", ni));
            textures.put(key, id);
            return id;
        } catch (Exception e) {
            dannypx.foe.handler.logic.LoggerHandler.error(e);
            return Identifier.fromNamespaceAndPath(FishOnMCExtras.MOD_ID, style.texturePath());
        }
    }

    public static RenderType renderType(BobberStyle style, int[] colours) {
        if (colours == null && style != BobberStyle.CUSTOM) return style.baseRenderType();
        Identifier tex = texture(style, colours);
        return renderTypes.computeIfAbsent(tex.toString(), k -> RenderTypes.entityTranslucent(tex));
    }
    //endregion
}
