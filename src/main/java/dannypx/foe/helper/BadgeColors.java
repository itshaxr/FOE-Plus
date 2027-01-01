package dannypx.foe.helper;

import dannypx.foe.handler.logic.GlyphDump;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * The colour of each rarity's badge, read from the server's own badge as it is in your game now: a name in its rarity's
 * colour always matches the badge, also after the server changes one.
 */
public final class BadgeColors {
    private BadgeColors() {}

    /// The server's badges, in its pack's default font. (Common isn't here: its badge is grey, its names are white.)
    private static final Map<String, Integer> BADGES = Map.of("rare", 0xF034, "epic", 0xF035, "legendary", 0xF036, "mythical", 0xF037);
    private static final long AGAIN_MS = 5_000L;
    private static volatile Map<String, Integer> now = Map.of();
    private static long lookedAt = 0L;

    /// The badge's colour (0xRRGGBB), or -1: not known (the server's pack isn't on, or it's not one of these).
    public static int of(String rarity) {
        Minecraft mc = Minecraft.getInstance();
        // (fonts are only looked into where they're used)
        if (mc != null && mc.isSameThread() && System.currentTimeMillis() - lookedAt > AGAIN_MS) {
            lookedAt = System.currentTimeMillis();
            look();
        }
        return now.getOrDefault(rarity, -1);
    }

    private static void look() {
        Map<String, Integer> found = new HashMap<>();
        for (var b : BADGES.entrySet()) {
            int c = main(GlyphDump.pixels(Identifier.withDefaultNamespace("default"), b.getValue()));
            if (c >= 0) found.put(b.getKey(), c);
        }
        if (!found.equals(now)) now = Map.copyOf(found);
    }

    /// Package-private for tests: the colour most of a badge is ({width, height, ARGB...}), leaving out its white letters
    /// and what's see-through or nearly black; -1 when there's none.
    static int main(int[] pixels) {
        if (pixels == null) return -1;
        Map<Integer, Integer> count = new HashMap<>();
        for (int i = 2; i < pixels.length; i++) {
            int p = pixels[i], r = p >> 16 & 0xFF, g = p >> 8 & 0xFF, b = p & 0xFF;
            if (p >>> 24 < 200 || Math.min(r, Math.min(g, b)) > 215 || Math.max(r, Math.max(g, b)) < 60) continue;
            count.merge(p & 0xFFFFFF, 1, Integer::sum);
        }
        int best = -1, most = 0;
        for (var e : count.entrySet()) if (e.getValue() > most || e.getValue() == most && e.getKey() > best) {
            best = e.getKey();
            most = e.getValue();
        }
        return best;
    }
}
