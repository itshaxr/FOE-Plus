package dannypx.foe.handler.store;

import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.handler.logic.SessionStatsHandler.PetPull;
import dannypx.foe.handler.logic.SessionSummary;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Your All time history, filled in from before you had it: the first time this version starts, the game's own logs
 * folder is read once in the background, and your pets (the ones FOE+ told you the % of), the contests that paid you
 * and the events FOE+ summed up are added to your history. Then it's marked done and never runs again.
 *
 * <p>Only lines about you are read: FOE+'s own lines (which only ever come from your own catches), and the server's
 * lines that only you get (your "You → #N" contest place, your contest rewards). Anything anyone says (public, staff,
 * crew or party chat: every one has a "»"), and anything about another player, is skipped. Nothing leaves your
 * computer: it's read from your logs and saved in your own history.json.
 */
public final class LogBackfill {
    private LogBackfill() {}

    /// Raise to read everyone's logs again (with better reading); what's already in a history is never added twice.
    static final int VERSION = 1;

    private static Path flag() {
        return FabricLoader.getInstance().getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("history_backfill.txt");
    }

    /// Called when the game starts: reads the logs in the background, once.
    public static void startOnce() {
        try {
            Path f = flag();
            if (Files.exists(f) && Files.readString(f).trim().startsWith("v" + VERSION)) return;
        } catch (Exception ignored) {
        }
        Thread t = new Thread(() -> {
            try {
                Path logs = FabricLoader.getInstance().getGameDir().resolve("logs");
                History.Data found = read(logs, ZoneId.systemDefault());
                int n = History.merge(found);
                dannypx.foe.helper.PlayerLevels.seed(new LinkedHashMap<>(levelsFound));
                levelsFound.clear();
                LoggerHandler.info("History: read your logs and added " + n + " things (" + found.pets.size() + " pets, "
                        + found.contests.size() + " contests, " + found.events.size() + " events found)");
                Files.createDirectories(flag().getParent());
                Files.writeString(flag(), "v" + VERSION + " done " + System.currentTimeMillis() + " added " + n);
            } catch (Throwable e) {
                LoggerHandler.info("History: couldn't read your logs (" + e + ")");
            }
        }, "FOE+ history from logs");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    //region Reading
    public static final Pattern FILE = Pattern.compile("^(\\d{4}-\\d{2}-\\d{2})-(\\d+)\\.log(\\.gz)?$");
    public static final Pattern LINE = Pattern.compile("^\\[(\\d\\d):(\\d\\d):(\\d\\d)] \\[[^\\]]*]: (.*)$");
    public static final String CHAT = "[System] [CHAT] ";
    static final Pattern FOE_PET = Pattern.compile("^\\[FOE\\+] (PET PULLED|QUEST PET|EVENT PET|CONTEST PET|DAILY PET|REWARD PET)!\\s*([\\uF033-\\uF037])?\\s*(.+?) \\(([\\d.]+)%");
    static final Pattern YOU = Pattern.compile("^You\\s*(?:→|->)\\s*#(\\d+)\\b.*\\(out of (\\d+)\\)");
    public static final Pattern TP = Pattern.compile("^TP » You teleported to (.+?)\\s*$");
    static final Pattern RING = Pattern.compile("\\[FOE\\+] Catch ring log: cast #\\d+ at (.+?) reeled in");
    static final Pattern MONEY = Pattern.compile("^\\+?\\s*\\$\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kmbt])?$", Pattern.CASE_INSENSITIVE);
    static final Pattern XP = Pattern.compile("^\\+?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kmbt])?lxp$", Pattern.CASE_INSENSITIVE);
    static final Pattern ITEM = Pattern.compile("^\\+?\\s*(\\d{1,5})x (.+?)\\s*$");
    static final Pattern EVENT = Pattern.compile("^\\[FOE\\+] (FISH FRENZY|GOLD RUSH|MINI EVENT)(?: (.+?))?(?: ·)? (?:(\\d+)h )?(\\d+)m fishing it");
    static final Pattern COUNTS = Pattern.compile("^\\s*Fish ([\\d,]+) \\(\\d+/h\\) · Variants (\\d+) · Pets (\\d+)(?: · Shards (\\d+))?");
    static final Pattern RARITY_COUNTS = Pattern.compile("(Common|Rare|Epic|Legendary|Mythical|Gigantic) (\\d+)");
    static final String[] RARITIES = {"common", "rare", "epic", "legendary", "mythical"};
    static final Pattern SERVER_HEAD = Pattern.compile("^[A-Z][A-Z0-9 '\\-]*$");
    /// Server headings that aren't all capitals (anything else not in capitals is a player's).
    static final Pattern SERVER_MIXED = Pattern.compile("^(?:|Global (?:Luck|Scale|XP|Money|Event) Booster|Balance of [A-Za-z0-9_]{3,16}|PURCHASE!)$");

    /// Whether a chat line is something a player said (public "! [302] name » hi", staff, crew, party, a message):
    /// the server's own lines have only its capitalised heading before the "»" ("DAILY MISSIONS » ...").
    public static boolean playerSaid(String plain) {
        if (plain == null) return false;
        String t = plain.trim();
        if (t.startsWith("!") || t.startsWith("✉")) return true;
        return Reader.said(t);
    }

    /// FishOnMC's quality for a pet's % (as the wiki gives it), in the server's own words and colours.
    static String[] quality(float pct) {
        if (pct >= 99.95f) return new String[]{"ᴘᴇʀꜰᴇᴄᴛ", "AA00AA"};
        if (pct >= 90f) return new String[]{"ᴀᴍᴀᴢɪɴɢ", "FF55FF"};
        if (pct >= 80f) return new String[]{"ᴇxᴄᴇʟʟᴇɴᴛ", "55FFFF"};
        if (pct >= 60f) return new String[]{"ɢʀᴇᴀᴛ", "00AA00"};
        if (pct >= 50f) return new String[]{"ɢᴏᴏᴅ", "55FF55"};
        if (pct >= 40f) return new String[]{"ᴀᴠᴇʀᴀɢᴇ", "FFAA00"};
        if (pct >= 30f) return new String[]{"ʙᴇʟᴏᴡ ᴀᴠᴇʀᴀɢᴇ", "FFFF55"};
        if (pct >= 21f) return new String[]{"ʙᴀᴅ", "FF5555"};
        return new String[]{"sɪᴄᴋʟʏ", "733F3A"};
    }

    static double amount(String n, String unit) {
        double v = Double.parseDouble(n.replace(",", ""));
        if (unit == null) return v;
        return switch (unit.toLowerCase(Locale.ROOT)) {
            case "k" -> v * 1e3;
            case "m" -> v * 1e6;
            case "b" -> v * 1e9;
            case "t" -> v * 1e12;
            default -> v;
        };
    }

    /// Other players' levels, as their chat showed them (for the Contest panel's bracket list), read with the rest.
    static final Map<String, Integer> levelsFound = new LinkedHashMap<>();

    /// Every log in the folder, oldest first (latest.log is this session, already being kept as it happens).
    static History.Data read(Path logs, ZoneId zone) throws Exception {
        List<Path> files = new ArrayList<>();
        if (Files.isDirectory(logs)) try (var s = Files.list(logs)) {
            s.filter(p -> FILE.matcher(p.getFileName().toString()).matches()).forEach(files::add);
        }
        files.sort((a, b) -> {
            Matcher x = FILE.matcher(a.getFileName().toString()), y = FILE.matcher(b.getFileName().toString());
            x.matches(); y.matches();
            int c = x.group(1).compareTo(y.group(1));
            return c != 0 ? c : Integer.compare(Integer.parseInt(x.group(2)), Integer.parseInt(y.group(2)));
        });
        Reader r = new Reader(zone);
        for (Path f : files) {
            Matcher m = FILE.matcher(f.getFileName().toString());
            if (!m.matches()) continue;
            try (InputStream raw = Files.newInputStream(f);
                 InputStream in = m.group(3) != null ? new GZIPInputStream(raw) : raw;
                 BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                r.file(LocalDate.parse(m.group(1)), br);
            } catch (Exception e) {
                LoggerHandler.info("History: skipped log " + f.getFileName() + " (" + e.getMessage() + ")");
            }
        }
        return r.out;
    }

    /// Reads logs one after another into what it found.
    static final class Reader {
        final ZoneId zone;
        final History.Data out = new History.Data();
        Reader(ZoneId zone) { this.zone = zone; }

        // per file
        private LocalDate day;
        private int lastSecs;
        private String place;
        private final Deque<Object[]> recent = new ArrayDeque<>();   // {secs, text}
        private String type, location;
        private int youRank, youOutOf, youSecs;
        private History.Contest contest;
        private int rewardsUntil;
        private Map<String, Object> event;   // the event being filled: fish, rarities, ...

        void file(LocalDate date, BufferedReader br) throws Exception {
            day = date; lastSecs = -1; place = ""; recent.clear(); type = location = ""; youRank = 0; youSecs = -999;
            contest = null; rewardsUntil = -1; finishEvent();
            String raw;
            while ((raw = br.readLine()) != null) line(raw);
            finishEvent();
        }

        void line(String raw) {
            Matcher m = LINE.matcher(raw);
            if (!m.matches()) return;
            int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2)), se = Integer.parseInt(m.group(3));
            int secs = h * 3600 + mi * 60 + se;
            if (lastSecs >= 0 && secs < lastSecs - 3600) day = day.plusDays(1);   // past midnight
            lastSecs = secs;
            long at = day.atTime(h, mi, se).atZone(zone).toInstant().toEpochMilli();
            String body = m.group(4);
            Matcher ring = RING.matcher(body);
            if (ring.find()) place = ring.group(1);
            if (!body.startsWith(CHAT)) return;
            String t = body.substring(CHAT.length());
            // anything anyone says is never yours
            boolean said = said(t);
            Matcher tp = TP.matcher(t.trim());
            if (tp.matches()) { place = tp.group(1); return; }
            if (said) {
                if (t.startsWith("!")) {
                    var lv = dannypx.foe.helper.PlayerLevels.levelIn(t);
                    if (lv != null) levelsFound.put(lv.getKey(), lv.getValue());
                }
                return;
            }
            recent.addLast(new Object[]{secs, t});
            while (recent.size() > 14) recent.pollFirst();

            if (event != null) {
                if (secs - (int) event.get("secs") > 2 || secs < (int) event.get("secs")) finishEvent();
                else {
                    Matcher c = COUNTS.matcher(t);
                    if (c.find()) {
                        event.put("fish", Integer.parseInt(c.group(1).replace(",", "")));
                        event.put("variants", Integer.parseInt(c.group(2)));
                        event.put("pets", Integer.parseInt(c.group(3)));
                        event.put("shards", c.group(4) == null ? 0 : Integer.parseInt(c.group(4)));
                        return;
                    }
                    if (t.startsWith("  ")) {
                        Matcher rc = RARITY_COUNTS.matcher(t);
                        boolean any = false;
                        while (rc.find()) {
                            any = true;
                            if (rc.group(1).equals("Gigantic")) event.put("gigantic", Integer.parseInt(rc.group(2)));
                            else ((int[]) event.get("rarities"))[java.util.Arrays.asList("Common", "Rare", "Epic", "Legendary", "Mythical").indexOf(rc.group(1))] = Integer.parseInt(rc.group(2));
                        }
                        if (any) return;
                    }
                }
            }

            // your pets, as FOE+ told you them (with their %)
            Matcher fp = FOE_PET.matcher(t);
            if (fp.find()) {
                pet(fp, secs, at);
                return;
            }
            String s = t.trim();
            // contests: your own place, then what it paid
            if (s.startsWith("Type:")) { type = s.substring(5).trim(); return; }
            if (s.startsWith("Location:")) { location = s.substring(9).trim(); return; }
            Matcher you = YOU.matcher(s);
            if (you.find()) { youRank = Integer.parseInt(you.group(1)); youOutOf = Integer.parseInt(you.group(2)); youSecs = secs; return; }
            if (s.equalsIgnoreCase("FISHING CONTEST PLACEMENT")) {
                if (youRank > 0 && secs - youSecs >= 0 && secs - youSecs <= 10) {
                    contest = new History.Contest();
                    contest.at = at; contest.type = type; contest.location = location; contest.rank = youRank; contest.outOf = youOutOf;
                    out.contests.add(contest);
                    rewardsUntil = secs + 3;
                }
                youRank = 0;
                return;
            }
            if (contest != null && secs <= rewardsUntil && !s.isEmpty() && !s.equalsIgnoreCase("Rewards:")) {
                Matcher mm = MONEY.matcher(s), xx = XP.matcher(s), it = ITEM.matcher(s);
                if (mm.matches()) contest.money += amount(mm.group(1), mm.group(2));
                else if (xx.matches()) contest.xp += amount(xx.group(1), xx.group(2));
                else if (it.matches()) {
                    int n = Integer.parseInt(it.group(1));
                    String what = it.group(2).trim();
                    if (what.toLowerCase(Locale.ROOT).endsWith(" shard")) contest.shards += n;
                    contest.items.merge(what, n, Integer::sum);
                } else if (s.toLowerCase(Locale.ROOT).endsWith(" pet")) {
                    String nm = s.replaceAll("^[^A-Za-z]+", "").trim();
                    if (!nm.isEmpty()) contest.items.merge(nm, 1, Integer::sum);
                }
                return;
            }
            // events FOE+ summed up
            Matcher e = EVENT.matcher(t);
            if (e.find()) {
                finishEvent();
                event = new LinkedHashMap<>();
                event.put("what", switch (e.group(1)) { case "FISH FRENZY" -> "Fish Frenzy"; case "GOLD RUSH" -> "Gold Rush"; default -> "Mini Event"; });
                String label = e.group(2) == null ? "" : e.group(2).trim();
                if (label.endsWith(" ·")) label = label.substring(0, label.length() - 2).trim();
                event.put("place", label);
                event.put("ms", ((e.group(3) == null ? 0L : Long.parseLong(e.group(3))) * 60 + Long.parseLong(e.group(4))) * 60_000L);
                event.put("at", at);
                event.put("secs", secs);
                event.put("rarities", new int[5]);
            }
        }

        /// A line someone said: public chat ("! [302] name » hi"), staff, crew or party chat ("[STAFF] name » hi").
        /// The server's own lines have only its capitalised heading before the "»" ("DAILY MISSIONS » ...").
        static boolean said(String t) {
            if (t.startsWith("!")) return true;
            int i = t.indexOf('»');
            if (i < 0) return false;
            String head = t.substring(0, i).replace("\\n", "").trim();
            if (SERVER_HEAD.matcher(head).matches()) return false;
            // the server's few headings not in capitals: "Global Luck Booster » 2x activated by Name with 59m 43s
            // remaining", "Balance of Name » $2,021,582.84", "PURCHASE! »", "» All links on our website"
            return !SERVER_MIXED.matcher(head).matches();
        }

        private void pet(Matcher fp, int secs, long at) {
            float pct;
            try { pct = Float.parseFloat(fp.group(4)); } catch (NumberFormatException ex) { return; }
            if (!(pct > 0f) || pct > 100f) return;
            String name = fp.group(3).trim();
            if (!name.endsWith(" Pet")) name += " Pet";
            String source = switch (fp.group(1)) {
                case "QUEST PET" -> "Quest";
                case "EVENT PET" -> "Event";
                case "CONTEST PET" -> "Contest";
                case "DAILY PET" -> "Daily";
                case "REWARD PET" -> "Reward";
                default -> "Pulled";
            };
            // older versions told daily-mission and contest pets as pulled: what came just before says which
            StringBuilder ctx = new StringBuilder();
            for (Object[] r : recent) if (secs - (int) r[0] <= 3) ctx.append(r[1]).append('\n');
            // only when the pet itself was a reward just before ("+ Lynx Pet" under the heading), not a pet mission
            String bare = name.replaceFirst(" Pet$", "");
            boolean rewarded = Pattern.compile("(?m)^\\s*\\+?\\s*[\\uF033-\\uF037\\s]*" + Pattern.quote(bare) + "( Pet)?\\s*$").matcher(ctx).find();
            if (rewarded && (source.equals("Pulled") || source.equals("Quest"))) {
                if (ctx.indexOf("DAILY MISSIONS") >= 0) source = "Daily";
                else if (ctx.indexOf("MINI EVENT") >= 0) source = "Event";
                else if (ctx.indexOf("FISHING CONTEST PLACEMENT") >= 0) source = "Contest";
                else if (ctx.indexOf("QUEST Complete") >= 0) source = "Quest";
            }
            String rarity = fp.group(2) == null ? "" : RARITIES[fp.group(2).charAt(0) - ''];
            for (PetPull p : out.pets) if (p.name().equals(name) && Math.abs(p.at() - at) <= 3_000L) return;   // told twice
            String[] q = quality(pct);
            out.pets.add(new PetPull(name, rarity, q[0], Integer.parseInt(q[1], 16), pct, at, place == null ? "" : place, source));
        }

        private void finishEvent() {
            if (event == null) return;
            Map<String, Object> e = event;
            event = null;
            int fish = (int) e.getOrDefault("fish", 0);
            if (fish <= 0) return;
            SessionSummary.EventDetail d = new SessionSummary.EventDetail(0, null, null, 0, null, null, null, 0, 0f,
                    (int[]) e.get("rarities"), new LinkedHashMap<>(), (int) e.getOrDefault("gigantic", 0), 0, new LinkedHashMap<>(), null, null, 0, null, null, null, 0, 0, null, 0L, 0, 0, null);
            out.events.add(new SessionSummary.EventLine((String) e.get("what"), (String) e.get("place"), fish,
                    (int) e.getOrDefault("shards", 0), (int) e.getOrDefault("pets", 0), (int) e.getOrDefault("variants", 0),
                    (long) e.get("ms"), (long) e.get("at"), false, false, d));
        }
    }
    //endregion
}
