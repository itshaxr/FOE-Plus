package dannypx.foe.screens;

import dannypx.foe.handler.logic.SessionStatsHandler.PetPull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Session Summary's pet search. Every word has to match:
 * a % ("90%" or "90": that whole %, "90+" / ">=90": at least, "<50": under, "50-60": between),
 * a quality ("amazing", "below average": that quality only), a rarity ("epic", "mythic"),
 * how you got it ("pulled", "contest", "event", "quest", "daily", "reward"),
 * or else part of the pet's name or the place (a small typo is fine: "capybarra").
 */
public final class PetSearch {
    private PetSearch() {}

    static final List<String> QUALITIES = List.of("perfect", "amazing", "excellent", "great", "good", "average",
            "below average", "bad", "sickly");
    static final List<String> RARITIES = List.of("common", "rare", "epic", "legendary", "mythical");
    static final List<String> SOURCES = List.of("pulled", "contest", "event", "quest", "daily", "reward");

    private static final Pattern EXACT = Pattern.compile("^(\\d{1,3}(?:\\.\\d+)?)%?$");
    private static final Pattern AT_LEAST = Pattern.compile("^(?:>=?\\s*(\\d{1,3})%?|(\\d{1,3})%?\\+)$");
    private static final Pattern UNDER = Pattern.compile("^<=?\\s*(\\d{1,3})%?$");
    private static final Pattern RANGE = Pattern.compile("^(\\d{1,3})%?\\s*-\\s*(\\d{1,3})%?$");

    /// The server's small capitals ("ᴀᴍᴀᴢɪɴɢ") as plain lower-case letters ("amazing").
    static String plain(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        for (char c : s.toCharArray()) b.append(Character.toLowerCase(dannypx.foe.helper.TextHelper.normalLetter(c)));
        return b.toString().replaceAll("\\s+", " ").trim();
    }

    /// The query in words, with two-word qualities ("below average") and ranges ("50 - 60") kept as one.
    static List<String> words(String query) {
        String q = query.toLowerCase(Locale.ROOT).trim()
                .replaceAll("below\\s+average", "below_average")
                .replaceAll("(\\d)\\s*%?\\s*-\\s*(\\d)", "$1-$2")
                .replaceAll("([<>]=?)\\s+(\\d)", "$1$2");
        List<String> out = new ArrayList<>();
        for (String w : q.split("[\\s,]+")) if (!w.isEmpty()) out.add(w.replace('_', ' '));
        return out;
    }

    public static Predicate<PetPull> matcher(String query) {
        List<String> words = words(query);
        return p -> {
            for (String w : words) if (!matches(p, w)) return false;
            return true;
        };
    }

    static float pct(PetPull p) {
        float v = p.percent();
        return v > 0f && v <= 1f ? v * 100f : v;
    }

    static boolean matches(PetPull p, String w) {
        float pc = pct(p);
        Matcher m;
        if ((m = RANGE.matcher(w)).matches()) {
            float a = Float.parseFloat(m.group(1)), b = Float.parseFloat(m.group(2));
            return pc > 0f && pc >= Math.min(a, b) && pc < Math.max(a, b) + 1f;
        }
        if ((m = AT_LEAST.matcher(w)).matches()) {
            float a = Float.parseFloat(m.group(1) != null ? m.group(1) : m.group(2));
            return pc > 0f && pc >= a;
        }
        if ((m = UNDER.matcher(w)).matches()) return pc > 0f && pc < Float.parseFloat(m.group(1));
        if ((m = EXACT.matcher(w)).matches()) {
            float a = Float.parseFloat(m.group(1));
            return pc > 0f && (int) Math.floor(pc + 1e-4f) == (int) Math.floor(a);
        }
        String rating = plain(p.rating());
        String rarity = p.rarity() == null ? "" : p.rarity().toLowerCase(Locale.ROOT);
        if (rarity.startsWith("mythic")) rarity = "mythical";
        String source = p.source() == null ? "" : p.source().toLowerCase(Locale.ROOT);
        if (w.equals("mythic")) w = "mythical";
        // a whole word: that quality, rarity or way you got it, and nothing else
        if (QUALITIES.contains(w)) return rating.equals(w);
        if (RARITIES.contains(w)) return rarity.equals(w);
        if (SOURCES.contains(w)) return source.equals(w);
        String name = p.name() == null ? "" : p.name().toLowerCase(Locale.ROOT);
        String place = p.place() == null ? "" : p.place().toLowerCase(Locale.ROOT);
        if (name.contains(w) || place.contains(w)) return true;
        // part of one, as you type ("legen", "amaz", "cont"): what it's the start of
        if (w.length() >= 2) {
            if (!rating.isEmpty() && (rating.startsWith(w) || rating.replace("below ", "").startsWith(w) && !w.startsWith("av"))) return true;
            if (!rarity.isEmpty() && rarity.startsWith(w)) return true;
            if (!source.isEmpty() && source.startsWith(w)) return true;
        }
        // a small typo in a pet's name ("capybarra", "kangaro")
        if (w.length() >= 5) for (String part : name.split(" ")) if (part.length() >= 4 && close(part, w)) return true;
        return false;
    }

    /// What the last word typed is likely the start of: a quality, rarity, way you got it, pet or place you have
    /// (the rest of it, to show greyed after what's typed), or "" when nothing fits.
    public static String suggestion(String typed, List<PetPull> pets) {
        if (typed == null || typed.isEmpty() || typed.endsWith(" ")) return "";
        int sp = Math.max(typed.lastIndexOf(' '), typed.lastIndexOf(','));
        String last = typed.substring(sp + 1).toLowerCase(Locale.ROOT);
        if (last.length() < 2 || Character.isDigit(last.charAt(0)) || "<>".indexOf(last.charAt(0)) >= 0) return "";
        java.util.LinkedHashSet<String> words = new java.util.LinkedHashSet<>();
        words.addAll(RARITIES);
        words.addAll(QUALITIES);
        words.addAll(SOURCES);
        if (pets != null) for (PetPull p : pets) {
            if (p.name() != null) for (String part : p.name().toLowerCase(Locale.ROOT).split(" ")) if (!part.equals("pet")) words.add(part);
            if (p.place() != null) for (String part : p.place().toLowerCase(Locale.ROOT).split(" ")) if (part.length() > 2) words.add(part);
        }
        String best = null;
        for (String w : words) if (w.startsWith(last) && !w.equals(last) && (best == null || w.length() < best.length())) best = w;
        return best == null ? "" : best.substring(last.length());
    }

    /// Within one or two letters (more for longer words).
    static boolean close(String a, String b) {
        int max = Math.max(a.length(), b.length()) >= 8 ? 2 : 1;
        if (Math.abs(a.length() - b.length()) > max) return false;
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev; prev = cur; cur = t;
        }
        return prev[b.length()] <= max;
    }
}
