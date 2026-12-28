package dannypx.foe.handler.logic;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One page of the server's compendium (/comp), read from its items. Plain text only (no Minecraft classes), so it can
 * be checked against a menu dump.
 *
 * The main page lists every location with how many species you have in each variant there ("ᴀʟʙɪɴᴏ → (2/14)").
 * A location's page shows its species under one filter (the hopper: Normal, Gigantic, Albino, Melanistic, Trophy,
 * Fabled): a species is ticked when you've caught it in that variant at this location. Each species also lists how
 * many of each variant you have of it in total (every location together), one line per variant badge.
 */
public final class CompPage {
    /// One item of the menu: slot, item id ("minecraft:white_dye"), name, lore lines, and the filter in its data
    /// (only the Filter hopper has one).
    public record Item(int slot, String itemId, String name, List<String> lore, String filter) {}

    public enum Kind { MAIN, LOCATION, OTHER }

    /// A location on the main page: its name, slot, and per variant {species caught, species there}.
    public record Place(String name, int slot, Map<String, int[]> progress) {}

    /// A species on a location page: name ("Bluegill"), whether it's ticked under the page's filter, and how many of
    /// each variant you have of it in total, and your best ({lb, inches}; null when there's none yet).
    public record Tile(int slot, String name, boolean caught, Map<String, Integer> totals, float[] best) {}

    /// "ᴡᴇɪɢʜᴛ ᴘʙ: 1.21lb (0.55kg)", "ʟᴇɴɢᴛʜ ᴘʙ: 11.57in (29.39cm)".
    private static final Pattern WEIGHT_BEST = Pattern.compile("^weight pb: ([\\d,]+(?:\\.\\d+)?) ?lb"), LENGTH_BEST = Pattern.compile("^length pb: ([\\d,]+(?:\\.\\d+)?) ?in");

    private static float number(Pattern p, String line, float had) {
        Matcher m = p.matcher(line);
        return m.find() ? Float.parseFloat(m.group(1).replace(",", "")) : had;
    }

    public Kind kind = Kind.OTHER;
    public final List<Place> places = new ArrayList<>();
    /// Location page: its name ("Cypress Lake"), the filter on ("albino"), its progress {caught, there}.
    public String location = null;
    public String filter = null;
    /// The filter the page's heading names ("ᴀʟʙɪɴᴏ ᴘʀᴏɢʀᴇssɪᴏɴ"): the same as the hopper's once the page has loaded.
    public String headerFilter = null;
    public int got = -1, of = -1;
    public final List<Tile> tiles = new ArrayList<>();
    /// Slots of the buttons (-1 = not there).
    public int hopper = -1, back = -1, next = -1, prev = -1;

    /// The variant badges in the species' lore (the server's own font glyphs), in the order they're listed.
    static final Map<Character, String> BADGES = Map.of('\uF041', "albino", '\uF042', "melanistic", '\uF043', "trophy", '\uF044', "fabled");
    static final List<String> FILTERS = List.of("normal", "gigantic", "albino", "melanistic", "trophy", "fabled");

    private static final String SMALL = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡʏᴢ";
    private static final String PLAIN = "abcdefghijklmnopqrstuvwyz";

    /// Lower case ASCII: the server's small capitals made plain, its spacing glyphs (private use and the Hangul
    /// block its font uses for spacing) dropped.
    static String plain(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            if (c >= '\uE000' && c <= '\uF8FF') continue;
            if (c >= '\uAC00' && c <= '\uD7AF') continue;
            int i = SMALL.indexOf(c);
            out.append(i >= 0 ? PLAIN.charAt(i) : Character.toLowerCase(c));
        }
        return out.toString().replaceAll("\\s+", " ").trim();
    }

    private static final Pattern PROGRESS = Pattern.compile("(normal|gigantic|albino|melanistic|trophy|fabled) \\S+ \\((\\d+)/(\\d+)\\)");
    private static final Pattern HEADER = Pattern.compile("^(normal|gigantic|albino|melanistic|trophy|fabled) progression: \\((\\d+)/(\\d+)\\)");
    private static final Pattern NUMBER = Pattern.compile(":\\s*([\\d,]+)\\s*$");

    /// "✖ Bluegill" → "Bluegill".
    static String speciesName(String name) {
        return name == null ? "" : name.replaceAll("^[\\u2716\\u2714\\u2713\\u2717\\s]+", "").trim();
    }

    public static CompPage parse(List<Item> items, int size) {
        CompPage page = new CompPage();
        for (Item it : items) {
            String name = plain(it.name());
            if (it.filter() != null && it.itemId().endsWith("hopper")) {
                page.hopper = it.slot();
                page.filter = it.filter().toLowerCase(Locale.ROOT);
            }
            if (it.slot() >= size - 9) {
                // a location's first page has Return (to the main page); its later pages have Back (the page before)
                if (name.equals("return")) page.back = it.slot();
                else if (name.contains("next")) page.next = it.slot();
                else if (name.equals("back") || name.contains("previous") || name.contains("prev")) page.prev = it.slot();
            }
            boolean opens = false, isTile = false;
            Map<String, int[]> progress = new LinkedHashMap<>();
            Map<String, Integer> totals = new LinkedHashMap<>();
            float lb = 0f, in = 0f;
            for (String raw : it.lore()) {
                String l = plain(raw);
                if (l.contains("click to view the compendium")) opens = true;
                Matcher pm = PROGRESS.matcher(l);
                if (pm.find()) progress.put(pm.group(1), new int[]{Integer.parseInt(pm.group(2)), Integer.parseInt(pm.group(3))});
                Matcher hm = HEADER.matcher(l);
                if (hm.find() && page.got < 0) {
                    page.got = Integer.parseInt(hm.group(2));
                    page.of = Integer.parseInt(hm.group(3));
                    page.headerFilter = hm.group(1);
                    if (page.filter == null) page.filter = hm.group(1);
                }
                if (l.endsWith(" compendium") && page.location == null && !l.startsWith("click"))
                    page.location = l.substring(0, l.length() - " compendium".length()).trim();
                if (l.startsWith("total:")) isTile = true;
                lb = number(WEIGHT_BEST, l, lb);
                in = number(LENGTH_BEST, l, in);
                for (var b : BADGES.entrySet()) {
                    if (raw.indexOf(b.getKey()) < 0) continue;
                    Matcher nm = NUMBER.matcher(raw);
                    if (nm.find()) totals.put(b.getValue(), Integer.parseInt(nm.group(1).replace(",", "")));
                }
            }
            if (opens) page.places.add(new Place(speciesName(it.name()).trim(), it.slot(), progress));
            if (isTile) page.itemsOf.put(it.slot(), it.itemId());
            if (isTile) {
                boolean caught = !it.itemId().endsWith("gray_dye") && !it.name().trim().startsWith("\u2716");
                page.tiles.add(new Tile(it.slot(), speciesName(it.name()), caught, totals, lb > 0f && in > 0f ? new float[]{lb, in} : null));
            }
        }
        if (!page.places.isEmpty()) page.kind = Kind.MAIN;
        return page.finish();
    }

    private CompPage finish() {
        CompPage page = this;
        if (page.places.isEmpty() && page.hopper >= 0 && page.location != null) page.kind = Kind.LOCATION;
        return page;
    }

    /// Whether the page has switched to the filter on: its heading names the same filter as the hopper.
    public boolean settled() {
        if (kind != Kind.LOCATION) return true;
        return headerFilter == null || filter == null || headerFilter.equals(filter);
    }

    private final Map<Integer, String> itemsOf = new java.util.HashMap<>();
}
