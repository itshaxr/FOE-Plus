package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Your pet price table (O → Money → Pet Prices, or U): what a pet sells for by its rating, as a Common's price (a low,
 * and a high when it's a range), times its rarity (×2 Rare, ×4 Epic, ×8 Legendary, ×16 Mythical), plus a bonus for
 * Max Luck and one for Max Scale (a Common's, times the rarity too), but not on a Perfect: that's both, and its price has them. Every number can be changed in game; the starting ones are the community's prices
 * (they move with what people will pay). Saved in config/fishonmcextras/pet_prices.json.
 */
public final class PetPrices {
    private PetPrices() {}

    public static final String[] RARITIES = {"common", "rare", "epic", "legendary", "mythical"};

    /// One rating band: from..to (whole percents), and its Common price, low and high (high 0: just the low).
    public static final class Row {
        public int from, to;
        public long low, high;

        Row(int from, int to, long low, long high) {
            this.from = from;
            this.to = to;
            this.low = low;
            this.high = high;
        }

        public String label() {
            if (from == 0) return "≤" + to + "%";
            return from == to ? from + "%" : from + "-" + to + "%";
        }
    }

    static final class Saved {
        int version = 1;
        List<Row> rows = new ArrayList<>();
        long[] multipliers = {1, 2, 4, 8, 16};
        long maxLuckBonus = 50_000, maxScaleBonus = 50_000;
    }

    static Supplier<Path> FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
            .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("pet_prices.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Saved saved;

    /// The starting table. Below 60% in two bands; every percent from 60% up. 80% to 100% are the community's prices;
    /// 60% to 79% climb smoothly from 5K towards 80%'s 125K. Package-private for tests.
    static Saved defaults() {
        Saved s = new Saved();
        s.rows.add(new Row(0, 20, 100_000, 150_000));
        s.version = 3;
        addLow(s.rows);
        long[] climb = {5_000, 6_000, 7_000, 8_000, 9_500, 11_000, 13_000, 15_000, 18_000, 21_000,
                25_000, 30_000, 35_000, 40_000, 47_500, 55_000, 65_000, 75_000, 87_500, 100_000};
        for (int p = 60; p <= 79; p++) s.rows.add(new Row(p, p, climb[p - 60], 0));
        long[] top = {125_000, 150_000, 175_000, 200_000, 225_000, 250_000, 275_000, 325_000, 375_000, 425_000,
                500_000, 550_000, 600_000, 650_000, 700_000, 750_000, 800_000, 850_000, 950_000, 1_200_000, 5_000_000};
        for (int p = 80; p <= 100; p++) s.rows.add(new Row(p, p, top[p - 80], p == 97 ? 900_000 : p == 100 ? 6_000_000 : 0));
        return s;
    }

    /// 21% to 59%: $2,000 each (a Common's).
    static final long LOW_PRICE = 2_000;

    /// The 21-59% prices before they were all $2,000: doubling every 10% (30% $313, 40% $625, 50% $1,250).
    static long oldLowPrice(int p) {
        return Math.round(312.5 * Math.pow(2, (p - 30) / 10.0));
    }

    private static void addLow(List<Row> rows) {
        for (int p = 21; p <= 59; p++) rows.add(new Row(p, p, LOW_PRICE, 0));
    }

    /// Package-private for tests: brings an older saved table up to date. Version 2: its one 21-59% band, if still
    /// the old default ($100 - $3K), becomes a price for each percent. Version 3: those at their old default become
    /// $2,000. Prices you changed are kept.
    static void upgrade(Saved s) {
        if (s.version < 2) upgradeTo2(s);
        if (s.version < 3) {
            // 21% to 59% became $2,000 each: a price still at its old default moves; one you changed is kept
            for (Row r : s.rows)
                if (r.from == r.to && r.from >= 21 && r.from <= 59 && r.high == 0 && r.low == oldLowPrice(r.from)) r.low = LOW_PRICE;
            s.version = 3;
        }
    }

    private static void upgradeTo2(Saved s) {
        for (int i = 0; i < s.rows.size(); i++) {
            Row r = s.rows.get(i);
            if (r.from == 21 && r.to == 59 && r.low == 100 && r.high == 3_000) {
                s.rows.remove(i);
                List<Row> low = new ArrayList<>();
                addLow(low);
                s.rows.addAll(i, low);
                break;
            }
        }
        s.version = 2;
    }

    private static Saved saved() {
        if (saved != null) return saved;
        saved = defaults();
        try {
            Path f = FILE.get();
            if (f != null && Files.exists(f)) {
                Saved s = GSON.fromJson(Files.readString(f), Saved.class);
                if (s != null && s.rows != null && !s.rows.isEmpty()) {
                    if (s.multipliers == null || s.multipliers.length != RARITIES.length) s.multipliers = defaults().multipliers;
                    int was = s.version;
                    upgrade(s);
                    saved = s;
                    if (was != s.version) save();
                }
            }
        } catch (Throwable ignored) {
            // the defaults then
        }
        return saved;
    }

    public static void save() {
        try {
            Path f = FILE.get();
            Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, GSON.toJson(saved()));
        } catch (Throwable ignored) {
            // kept for this session
        }
    }

    public static List<Row> rows() {
        return saved().rows;
    }

    public static long multiplier(int rarity) {
        return saved().multipliers[rarity];
    }

    public static void setMultiplier(int rarity, long value) {
        saved().multipliers[rarity] = value;
    }

    public static long maxLuckBonus() { return saved().maxLuckBonus; }
    public static long maxScaleBonus() { return saved().maxScaleBonus; }
    public static void setMaxLuckBonus(long v) { saved().maxLuckBonus = v; }
    public static void setMaxScaleBonus(long v) { saved().maxScaleBonus = v; }

    public static void reset() {
        saved = defaults();
        save();
    }

    /// The band a rating (in percent, 82.6) falls in (rounded to a whole percent, as the server shows it), or -1.
    public static int rowFor(double percent) {
        // rounded as the server shows it: an 82.6% pet reads "83%" in its tooltip, and is priced as 83%
        int p = (int) Math.round(percent);
        List<Row> rows = rows();
        for (int i = 0; i < rows.size(); i++) if (p >= rows.get(i).from && p <= rows.get(i).to) return i;
        return -1;
    }

    /// The rarity's column ("legendary" → 3), or -1.
    public static int rarityIndex(String rarity) {
        if (rarity == null) return -1;
        String r = rarity.toLowerCase(Locale.ROOT);
        if (r.startsWith("mythic")) r = "mythical";
        for (int i = 0; i < RARITIES.length; i++) if (RARITIES[i].equals(r)) return i;
        return -1;
    }

    /// {low, high} for a band and rarity, with the Max Luck / Max Scale bonuses (high equals low when it's no range).
    /// The bonuses are a Common's, so they go up with the rarity like the price does (a Rare Max Luck: +100K). A Perfect
    /// pet (100%, which is Max Luck and Max Scale both: a rating is the average of those rolls) has neither added.
    public static long[] price(int row, int rarity, boolean maxLuck, boolean maxScale) {
        Row r = rows().get(row);
        long m = multiplier(rarity);
        if (r.from >= 100 || maxLuck && maxScale) maxLuck = maxScale = false;
        long bonus = ((maxLuck ? maxLuckBonus() : 0) + (maxScale ? maxScaleBonus() : 0)) * m;
        long low = r.low * m + bonus;
        long high = (r.high > 0 ? r.high : r.low) * m + bonus;
        return new long[]{low, high};
    }

    /// 1500 → "1.5K", 1200000 → "1.2M", 950 → "950".
    public static String format(long v) {
        if (v >= 1_000_000_000L) return trim(v / 1_000_000_000.0) + "B";
        if (v >= 1_000_000) return trim(v / 1_000_000.0) + "M";
        if (v >= 1_000) return trim(v / 1_000.0) + "K";
        return String.valueOf(v);
    }

    /// "800K–3.6M", or one number.
    public static String format(long[] lowHigh) {
        return lowHigh[1] > lowHigh[0] ? format(lowHigh[0]) + "–" + format(lowHigh[1]) : format(lowHigh[0]);
    }

    private static String trim(double v) {
        String s = String.format(Locale.ROOT, "%.2f", v);
        // (always two places: "1.50" is "1.5", "2.00" is "2")
        return s.endsWith(".00") ? s.substring(0, s.length() - 3) : s.endsWith("0") ? s.substring(0, s.length() - 1) : s;
    }

    /// "850K" → {850000, 0}; "850K-900K", "850-900K" → {850000, 900000} (either way round); null for something else.
    public static long[] parseRange(String text) {
        if (text == null) return null;
        String[] p = text.replace('–', '-').replace(" ", "").split("-", -1);
        if (p.length > 2) return null;
        long low = parse(p[0]);
        if (p.length == 1 || p[1].isEmpty()) return low < 0 ? null : new long[]{low, 0};
        long high = parse(p[1]);
        if (low < 0 || high < 0) return null;
        // "850-900K": the K is for both
        char a = p[0].charAt(p[0].length() - 1), b = p[1].charAt(p[1].length() - 1);
        if (Character.isDigit(a) && Character.isLetter(b)) {
            long both = parse(p[0] + b);
            if (both >= 0 && both <= high) low = both;
        }
        if (low == high) return new long[]{low, 0};
        return new long[]{Math.min(low, high), Math.max(low, high)};
    }

    /// "1.2m", "450k", "3,000", "5M" → the number; -1 for something that isn't one. Package-private for tests.
    public static long parse(String text) {
        if (text == null) return -1;
        String t = text.trim().toLowerCase(Locale.ROOT).replace(",", "").replace("$", "");
        if (t.isEmpty()) return -1;
        double mult = 1;
        char last = t.charAt(t.length() - 1);
        if (last == 'k') mult = 1_000;
        else if (last == 'm') mult = 1_000_000;
        else if (last == 'b') mult = 1_000_000_000;
        if (mult > 1) t = t.substring(0, t.length() - 1);
        try {
            double v = Double.parseDouble(t);
            return v < 0 ? -1 : Math.round(v * mult);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
