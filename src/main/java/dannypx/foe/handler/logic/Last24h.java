package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import dannypx.foe.FishOnMCExtras;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The last 24 hours of your fishing, kept in 10-minute slices (config/fishonmcextras/last_24h.json) and dropped as
 * they get older than a day: what your session counts (fish, rarities, variants, shards, quests, money, tips, time at
 * each place, contests, your best catch) goes into the slice it happened in, once a minute, as what's changed since
 * the minute before. The Session Summary's Last 24h adds up the slices of the last day.
 */
public final class Last24h {
    private Last24h() {}

    static final long SLICE_MS = 10L * 60_000L, DAY_MS = 24L * 3_600_000L;

    static final class Slice {
        long at;
        int fish, shards, quests, variants, cryptids, tips, contests, contestShards, contestBestRank;
        long fishMs, tipped;
        double sold, rewards, contestMoney, contestXp;
        int[] rarities = new int[5];
        int[] variantCounts = new int[4];
        Map<String, Long> places = new LinkedHashMap<>();
        String bestName, bestRarity;
        double bestValue;
        JsonElement bestIcon;
    }

    static final class Store {
        /// When it started counting (so the card can say "counting since").
        long since;
        /// Your logs were read for the day before it started (once, the first time).
        boolean fromLogsDone;
        List<Slice> slices = new ArrayList<>();
        /// The last true variant caught.
        SessionSummary.LastVariant lastVariant;
    }

    private static final Gson GSON = new Gson();
    private static Store store;
    /// The session's numbers at the last minute (null: none yet this session).
    private static SessionSummary.Snapshot before;
    private static long lastTick, lastSave;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("last_24h.json");
    }

    private static synchronized Store store() {
        if (store == null) {
            try {
                if (Files.exists(file())) store = GSON.fromJson(Files.readString(file()), Store.class);
            } catch (Exception e) {
                LoggerHandler.info("Last 24h: couldn't read last_24h.json (" + e.getMessage() + ")");
            }
            boolean fresh = store == null || !store.fromLogsDone;
            if (store == null) store = new Store();
            if (store.slices == null) store.slices = new ArrayList<>();
            if (store.since == 0L) store.since = System.currentTimeMillis();
            // the first time: what your logs say about the last day, before this game was started
            if (fresh) {
                Store st = store;
                long sessionStart = SessionStatsHandler.instance().startedAt();
                Thread t = new Thread(() -> {
                    try {
                        fromLogs(st, sessionStart);
                    } catch (Exception e) {
                        LoggerHandler.info("Last 24h: couldn't read your logs (" + e.getMessage() + ")");
                    }
                    // done once: never again (it counts as you play from here on)
                    synchronized (Last24h.class) { st.fromLogsDone = true; }
                    save();
                }, "FOE+ last 24h");
                t.setDaemon(true);
                t.start();
            }
        }
        return store;
    }

    /// What the 10-minute slices between `from` and `to` add up to (only whole slices inside), for an event that began
    /// before FOE+ was counting it.
    public record Totals(int fish, int shards, int variants, int cryptids, int[] rarities, int[] variantCounts, long firstAt, long lastAt,
                         String bestName, String bestRarity, double bestValue, JsonElement bestIcon, SessionSummary.LastVariant lastVariant) {}

    public static synchronized Totals between(long from, long to) {
        int fish = 0, shards = 0, variants = 0, cryptids = 0;
        int[] rar = new int[5], var = new int[4];
        long first = 0L, last = 0L;
        Slice best = null;
        for (Slice s : store().slices) {
            if (s.at < from || s.at + SLICE_MS > to) continue;
            fish += s.fish; shards += s.shards; variants += s.variants; cryptids += s.cryptids;
            if (s.rarities != null) for (int i = 0; i < Math.min(5, s.rarities.length); i++) rar[i] += s.rarities[i];
            if (s.variantCounts != null) for (int i = 0; i < Math.min(4, s.variantCounts.length); i++) var[i] += s.variantCounts[i];
            if (s.fish > 0) {
                if (first == 0L || s.at < first) first = s.at;
                last = Math.max(last, s.at + SLICE_MS);
            }
            if (s.bestName != null && (best == null || s.bestValue > best.bestValue)) best = s;
        }
        SessionSummary.LastVariant lv = store().lastVariant;
        if (lv != null && (lv.at() < from || lv.at() >= to)) lv = null;
        return new Totals(fish, shards, variants, cryptids, rar, var, first, last,
                best == null ? null : best.bestName, best == null ? null : best.bestRarity, best == null ? 0 : best.bestValue,
                best == null ? null : best.bestIcon, lv);
    }

    private static synchronized void save() {
        try {
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(store()));
            lastSave = System.currentTimeMillis();
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    /// When it started counting.
    public static long since() {
        return store().since;
    }

    /// Once a minute: what the session counted since the minute before, into this slice.
    public static void tick() {
        long now = System.currentTimeMillis();
        if (now - lastTick < 60_000L) return;
        lastTick = now;
        if (!ConnectionHandler.instance().isOnServer()) return;
        SessionSummary.Snapshot s = SessionSummary.current();
        SessionSummary.Snapshot b = before;
        // a new session (its counts started over): count from nothing
        if (b == null || s.startedAt != b.startedAt || s.fish < b.fish) b = new SessionSummary.Snapshot();
        before = s;
        synchronized (Last24h.class) {
            Store st = store();
            long sliceAt = now - now % SLICE_MS;
            Slice sl = st.slices.isEmpty() ? null : st.slices.getLast();
            if (sl == null || sl.at != sliceAt) {
                sl = new Slice();
                sl.at = sliceAt;
                st.slices.add(sl);
            }
            addChange(sl, s, b);
            if (s.lastVariant != null && (st.lastVariant == null || s.lastVariant.at() > st.lastVariant.at())) st.lastVariant = s.lastVariant;
            // older than a day: gone
            st.slices.removeIf(x -> x.at + SLICE_MS < now - DAY_MS);
        }
        if (now - lastSave > 5L * 60_000L) save();
    }

    //region Filling in from your logs (the first time)
    static final java.util.regex.Pattern OK_CATCH = java.util.regex.Pattern.compile("\\[FOE\\+] Catch ring log: cast #\\d+ at (.+?) reeled in: OK\\b");
    static final java.util.regex.Pattern SOUND_CATCH = java.util.regex.Pattern.compile("\\[FOE\\+] Catch sound: heard around this catch");
    static final java.util.regex.Pattern TIP = java.util.regex.Pattern.compile("^\\[FOE\\+] AUTO TIP Tipped \\S+ \\$([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kmbt])?\\b.*", java.util.regex.Pattern.CASE_INSENSITIVE);
    static final java.util.regex.Pattern QUEST = java.util.regex.Pattern.compile("^QUEST Complete \\[#\\d+]");

    /// Your logs from the last day (the ones from before this game started: this one counts as it goes), into the
    /// slices: how many fish (a catch line each), where and for how long, money from selling and rewards, quests,
    /// reward shards and tips. What each fish was isn't in a log, so rarities, variants and your best catch start
    /// from now.
    static void fromLogs(Store st, long before) throws Exception {
        fromLogs(st, before, FabricLoader.getInstance().getGameDir().resolve("logs"), System.currentTimeMillis(), true);
    }

    /// (Package-private for tests: `logs`, `now`, and whether to save.)
    static void fromLogs(Store st, long before, Path logs, long now, boolean keep) throws Exception {
        long cut = now - DAY_MS;
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();
        if (!Files.isDirectory(logs)) return;
        java.time.LocalDate first = java.time.Instant.ofEpochMilli(cut).atZone(zone).toLocalDate().minusDays(1);
        List<Path> files = new ArrayList<>();
        try (var list = Files.list(logs)) {
            list.forEach(p -> {
                var m = dannypx.foe.handler.store.LogBackfill.FILE.matcher(p.getFileName().toString());
                if (m.matches() && !java.time.LocalDate.parse(m.group(1)).isBefore(first)) files.add(p);
            });
        }
        files.sort(java.util.Comparator.comparing(p -> {
            var m = dannypx.foe.handler.store.LogBackfill.FILE.matcher(p.getFileName().toString());
            m.matches();
            return m.group(1) + String.format("%05d", Integer.parseInt(m.group(2)));
        }));
        List<Slice> found = new ArrayList<>();
        java.util.Map<Long, Slice> bySlice = new java.util.HashMap<>();
        long earliest = Long.MAX_VALUE;
        for (Path f : files) {
            var fm = dannypx.foe.handler.store.LogBackfill.FILE.matcher(f.getFileName().toString());
            if (!fm.matches()) continue;
            java.time.LocalDate day = java.time.LocalDate.parse(fm.group(1));
            boolean gz = fm.group(3) != null;
            // the catch ring's line (one per fish) when it was kept, else the catch sound's (read line by line, twice,
            // rather than holding a whole log in memory)
            boolean ring = false;
            try (var br = open(f, gz)) {
                String l;
                while ((l = br.readLine()) != null) if (l.contains("reeled in: OK") && OK_CATCH.matcher(l).find()) { ring = true; break; }
            }
            int lastSecs = -1;
            String place = "";
            long lastCatch = 0L, headingAt = -1L;
            try (var br = open(f, gz)) {
            String raw;
            while ((raw = br.readLine()) != null) {
                var m = dannypx.foe.handler.store.LogBackfill.LINE.matcher(raw);
                if (!m.matches()) continue;
                int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2)), se = Integer.parseInt(m.group(3));
                int secs = h * 3600 + mi * 60 + se;
                if (lastSecs >= 0 && secs < lastSecs - 3600) day = day.plusDays(1);
                lastSecs = secs;
                long at = day.atTime(h, mi, se).atZone(zone).toInstant().toEpochMilli();
                String body = m.group(4);
                if (at < cut || at >= before) continue;
                Slice sl = bySlice.computeIfAbsent(at - at % SLICE_MS, k -> {
                    Slice x = new Slice();
                    x.at = k;
                    found.add(x);
                    return x;
                });
                var ok = OK_CATCH.matcher(body);
                boolean caught = ring ? ok.find() : SOUND_CATCH.matcher(body).find();
                if (caught) {
                    if (ring) place = ok.group(1);
                    sl.fish++;
                    earliest = Math.min(earliest, at);
                    // fishing time: the time since your last catch, if it was a few minutes ago at most
                    if (lastCatch > 0 && at - lastCatch < 3L * 60_000L) {
                        long d = at - lastCatch;
                        sl.fishMs += d;
                        if (!place.isEmpty()) sl.places.merge(place, d, Long::sum);
                    }
                    lastCatch = at;
                    continue;
                }
                if (!body.startsWith(dannypx.foe.handler.store.LogBackfill.CHAT)) continue;
                String t = RewardShards.clean(body.substring(dannypx.foe.handler.store.LogBackfill.CHAT.length()));
                var tp = dannypx.foe.handler.store.LogBackfill.TP.matcher(t);
                if (tp.matches()) { place = tp.group(1); continue; }
                var tip = TIP.matcher(t);
                if (tip.matches()) {
                    sl.tipped += (long) RewardShards.amount(tip.group(1), tip.group(2));
                    sl.tips++;
                    continue;
                }
                if (dannypx.foe.handler.store.LogBackfill.playerSaid(t)) continue;
                if (QUEST.matcher(t).find()) sl.quests++;
                double sold = RewardShards.soldIn(t);
                if (sold > 0) { sl.sold += sold; continue; }
                int n = RewardShards.shardsIn(t, at - headingAt <= 2_000L);
                if (n == -1) { headingAt = at; continue; }
                if (n > 0) { sl.shards += n; continue; }
                if (at - headingAt <= 2_000L) sl.rewards += RewardShards.rewardMoneyIn(t);
            }
            }
        }
        found.removeIf(x -> x.fish == 0 && x.sold == 0 && x.rewards == 0 && x.quests == 0 && x.shards == 0 && x.tips == 0);
        // no catches in the logs (they're only written with the catch ring's log on): nothing is filled in, rather
        // than a day of money, shards and quests with no fish beside them; it counts from now
        if (earliest == Long.MAX_VALUE) {
            LoggerHandler.info("Last 24h: no catches in your logs, counting from now");
            return;
        }
        if (found.isEmpty()) return;
        synchronized (Last24h.class) {
            // marked done in the same step as the day is added: a save can never hold one without the other, so
            // the logs are never counted twice (closing the game partway through just reads them again next time)
            st.fromLogsDone = true;
            st.slices.addAll(0, found);
            st.slices.sort(java.util.Comparator.comparingLong(x -> x.at));
            if (earliest < st.since) st.since = Math.max(cut, earliest);
        }
        if (keep) save();
        LoggerHandler.info("Last 24h: filled in from your logs: " + found.stream().mapToInt(x -> x.fish).sum() + " fish");
    }
    //endregion

    private static java.io.BufferedReader open(Path f, boolean gz) throws java.io.IOException {
        java.io.InputStream raw = Files.newInputStream(f);
        java.io.InputStream in = gz ? new java.util.zip.GZIPInputStream(raw) : raw;
        return new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
    }


    /// What the session counted since the minute before (`b`: then, `s`: now), into `x`.
    private static void addChange(Slice x, SessionSummary.Snapshot s, SessionSummary.Snapshot b) {
        x.fish += Math.max(0, s.fish - b.fish);
        x.fishMs += Math.max(0L, s.fishMs - b.fishMs);
        x.shards += Math.max(0, s.shards - b.shards);
        x.quests += Math.max(0, s.quests - b.quests);
        x.variants += Math.max(0, s.variants - b.variants);
        x.cryptids += Math.max(0, s.cryptids - b.cryptids);
        x.sold += Math.max(0, s.sold - b.sold);
        x.rewards += Math.max(0, s.rewards - b.rewards);
        x.tipped += Math.max(0L, s.tipped - b.tipped);
        x.tips += Math.max(0, s.tips - b.tips);
        x.contests += Math.max(0, s.contests - b.contests);
        x.contestShards += Math.max(0, s.contestShards - b.contestShards);
        x.contestMoney += Math.max(0, s.contestMoney - b.contestMoney);
        x.contestXp += Math.max(0, s.contestXp - b.contestXp);
        if (s.contests > b.contests && s.contestBestRank > 0)
            x.contestBestRank = x.contestBestRank == 0 ? s.contestBestRank : Math.min(x.contestBestRank, s.contestBestRank);
        for (int i = 0; i < x.rarities.length && i < s.fishRarities.length; i++) x.rarities[i] += Math.max(0, s.fishRarities[i] - b.fishRarities[i]);
        for (int i = 0; i < x.variantCounts.length && i < s.variantCounts.length; i++) x.variantCounts[i] += Math.max(0, s.variantCounts[i] - b.variantCounts[i]);
        Map<String, Long> was = new LinkedHashMap<>();
        for (var p : b.places) was.put(p.name(), p.ms());
        for (var p : s.places) {
            long d = p.ms() - was.getOrDefault(p.name(), 0L);
            if (d > 0) x.places.merge(p.name(), d, Long::sum);
        }
        // a better catch than the slice's best, caught since the minute before
        if (s.bestName != null && s.bestValue > 0 && (b.bestName == null || s.bestValue > b.bestValue || !s.bestName.equals(b.bestName))
                && s.bestValue > x.bestValue) {
            x.bestName = s.bestName;
            x.bestRarity = s.bestRarity;
            x.bestValue = s.bestValue;
            x.bestIcon = s.bestIcon;
        }
    }

    public static void flush() {
        if (store != null) save();
    }

    /// The last 24 hours' fishing added up, into a card's numbers (pets, events and contests come from the history).
    public static void fill(SessionSummary.Snapshot out) {
        long cut = System.currentTimeMillis() - DAY_MS;
        Map<String, Long> places = new LinkedHashMap<>();
        synchronized (Last24h.class) {
            for (Slice sl : store().slices) {
                if (sl.at + SLICE_MS <= cut) continue;
                out.fish += sl.fish;
                out.fishMs += sl.fishMs;
                out.shards += sl.shards;
                out.quests += sl.quests;
                out.variants += sl.variants;
                out.cryptids += sl.cryptids;
                out.sold += sl.sold;
                out.rewards += sl.rewards;
                out.tipped += sl.tipped;
                out.tips += sl.tips;
                out.contests += sl.contests;
                out.contestShards += sl.contestShards;
                out.contestMoney += sl.contestMoney;
                out.contestXp += sl.contestXp;
                if (sl.contestBestRank > 0) out.contestBestRank = out.contestBestRank == 0 ? sl.contestBestRank : Math.min(out.contestBestRank, sl.contestBestRank);
                for (int i = 0; i < out.fishRarities.length && i < sl.rarities.length; i++) out.fishRarities[i] += sl.rarities[i];
                for (int i = 0; i < out.variantCounts.length && i < sl.variantCounts.length; i++) out.variantCounts[i] += sl.variantCounts[i];
                if (sl.places != null) for (var e : sl.places.entrySet()) places.merge(e.getKey(), e.getValue(), Long::sum);
                if (sl.bestName != null && sl.bestValue > out.bestValue) {
                    out.bestName = sl.bestName;
                    out.bestRarity = sl.bestRarity;
                    out.bestValue = sl.bestValue;
                    out.bestIcon = sl.bestIcon;
                    out.icon = null;
                }
            }
        }
        places.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue()))
                .forEach(e -> out.places.add(new SessionSummary.Place(e.getKey(), e.getValue())));
        // the last variant in the day (this game's, the moment it's caught, or one kept from before)
        SessionSummary.LastVariant kept;
        synchronized (Last24h.class) { kept = store().lastVariant; }
        SessionSummary.LastVariant live = SessionSummary.latestVariant;
        SessionSummary.LastVariant lv = live != null && (kept == null || live.at() > kept.at()) ? live : kept;
        if (lv != null && lv.at() > cut) out.lastVariant = lv;
        out.perHour = out.fishMs > 60_000L ? out.fish * 3_600_000.0 / out.fishMs : 0;
        if (out.icon == null && out.bestIcon != null)
            out.icon = dannypx.foe.helper.Safe.get("24h best icon", () -> dannypx.foe.helper.ItemIcons.decode(out.bestIcon), null);
    }
}
