package dannypx.foe.helper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Which baits and lures pull which fish, from the FishOnMC wiki's Tacklebox page (each bait's "Likelihood" and the
 * fish families it targets, opened out into species from the wiki's family pages), in
 * assets/fishonmcextras/data/bait_targets.txt: {@code name|rarity|likelihood|waters|species;species;...}.
 * Waters are "Freshwater", "Saltwater" or a location's id ("murray"); none means wherever its fish live.
 */
public final class BaitTargets {
    private BaitTargets() {}

    public record Target(String name, String rarity, int likelihood, Set<String> waters, Set<String> species) {}

    /// A bait for one fish at one place: how many of the fish there it pulls (this one among them).
    public record Pick(Target bait, int sharedWith) {
        /// About how much of the bait's pull goes to this fish: its likelihood split over the fish it targets there.
        double score() { return bait.likelihood() / (double) Math.max(1, sharedWith); }
    }

    private static List<Target> all = null;

    /// The wiki's name for a few fish the server spells its own way.
    private static final Map<String, String> ALIAS = Map.of(
            "kirikuchichar", "kirikuchicarp",
            "japanesewhitecruciancarp", "whitecruciancarp");

    /// Letters and digits only: the server and the wiki space and hyphenate some names differently ("Saddled Sea Bream",
    /// "Saddled Seabream").
    public static String key(String name) {
        return name == null ? "" : KEYS.get(name);
    }

    private static final Remembered<String> KEYS = new Remembered<>(name -> {
        String k = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return ALIAS.getOrDefault(k, k);
    });

    public static List<Target> all() {
        if (all != null) return all;
        List<Target> out = new ArrayList<>();
        try (InputStream in = BaitTargets.class.getResourceAsStream("/assets/fishonmcextras/data/bait_targets.txt")) {
            if (in != null) out = parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList());
        } catch (Exception ignored) {
        }
        all = out;
        return all;
    }

    /// Package-private for tests.
    static List<Target> parse(List<String> lines) {
        List<Target> out = new ArrayList<>();
        for (String line : lines) {
            String[] p = line.split("\\|", -1);
            if (p.length != 5 || p[0].isBlank()) continue;
            int lik;
            try { lik = Integer.parseInt(p[2].trim()); } catch (NumberFormatException e) { continue; }
            Set<String> waters = new HashSet<>();
            for (String w : p[3].split(",")) if (!w.isBlank()) waters.add(w.trim().toLowerCase(Locale.ROOT));
            Set<String> species = new HashSet<>();
            for (String s : p[4].split(";")) if (!s.isBlank()) species.add(key(s));
            if (!species.isEmpty()) out.add(new Target(p[0].trim(), p[1].trim(), lik, waters, species));
        }
        return out;
    }

    /// Whether a bait works at a place (by its id): its water is there, or it's that place's own bait.
    public static boolean worksAt(Target t, String placeId) {
        if (t.waters().isEmpty()) return true;
        if (t.waters().contains(placeId.toLowerCase(Locale.ROOT))) return true;
        Set<RodWater.Water> here = RodWater.at(FoeLocations.fromId(placeId));
        return (t.waters().contains("freshwater") && here.contains(RodWater.Water.FRESH))
                || (t.waters().contains("saltwater") && here.contains(RodWater.Water.SALT));
    }

    private static final Map<String, List<Pick>> cache = new HashMap<>();

    /// The baits that target `fish` at `placeId`, best first; `fishHere` is every fish that lives there (by name).
    /// Best: the most of its likelihood left for this fish once shared with the other fish it targets there; then the
    /// higher likelihood; then the cheaper rarity.
    public static List<Pick> forFish(String fish, String placeId, Collection<String> fishHere) {
        String k = placeId + "|" + key(fish);
        List<Pick> hit = cache.get(k);
        if (hit != null) return hit;
        List<Pick> out = pick(all(), fish, placeId, fishHere);
        cache.put(k, out);
        return out;
    }

    /// Package-private for tests.
    static List<Pick> pick(List<Target> baits, String fish, String placeId, Collection<String> fishHere) {
        String f = key(fish);
        Set<String> here = new HashSet<>();
        for (String s : fishHere) here.add(key(s));
        List<Pick> out = new ArrayList<>();
        for (Target t : baits) {
            if (!t.species().contains(f) || !worksAt(t, placeId)) continue;
            int n = 0;
            for (String s : t.species()) if (here.contains(s)) n++;
            out.add(new Pick(t, Math.max(1, n)));
        }
        out.sort((a, b) -> {
            int c = Double.compare(b.score(), a.score());
            if (c != 0) return c;
            c = Integer.compare(b.bait().likelihood(), a.bait().likelihood());
            if (c != 0) return c;
            return Integer.compare(rank(a.bait().rarity()), rank(b.bait().rarity()));
        });
        return out;
    }

    private static int rank(String rarity) {
        return switch (rarity.toLowerCase(Locale.ROOT)) {
            case "common" -> 0;
            case "rare" -> 1;
            case "epic" -> 2;
            case "legendary" -> 3;
            case "mythical" -> 4;
            default -> 5;
        };
    }
}
