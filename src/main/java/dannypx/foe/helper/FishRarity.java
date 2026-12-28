package dannypx.foe.helper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Each fish's rarity at each location (the same fish can be Legendary at one and Mythical at another), from the wiki's
 * location pages, in assets/fishonmcextras/data/fish_rarity.txt: {@code location|rarity|species id;species id;...}.
 */
public final class FishRarity {
    private FishRarity() {}

    private static final Map<String, String> BADGES = Map.of(
            "common", "\uF033", "rare", "\uF034", "epic", "\uF035", "legendary", "\uF036", "mythical", "\uF037");
    private static Map<String, String> all = null;

    /// "common" to "mythical", or null where it isn't known.
    public static String of(String placeId, String speciesId) {
        if (all == null) {
            Map<String, String> out = new HashMap<>();
            try (InputStream in = FishRarity.class.getResourceAsStream("/assets/fishonmcextras/data/fish_rarity.txt")) {
                if (in != null) out = parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList());
            } catch (Exception ignored) {
            }
            all = out;
        }
        return all.get(placeId + "|" + speciesId);
    }

    /// The server's badge for it (a glyph of its font), or null.
    public static String badge(String placeId, String speciesId) {
        String r = of(placeId, speciesId);
        return r == null ? null : BADGES.get(r);
    }

    /// A rarity's own badge ("epic"), or null.
    public static String badgeOf(String rarity) {
        return rarity == null ? null : BADGES.get(rarity.toLowerCase(java.util.Locale.ROOT));
    }

    /// Package-private for tests.
    static Map<String, String> parse(List<String> lines) {
        Map<String, String> out = new HashMap<>();
        for (String line : lines) {
            String[] p = line.trim().split("\\|", -1);
            if (p.length != 3 || !BADGES.containsKey(p[1])) continue;
            for (String id : p[2].split(";")) if (!id.isBlank()) out.put(p[0] + "|" + id.trim(), p[1]);
        }
        return out;
    }
}
