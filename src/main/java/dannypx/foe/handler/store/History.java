package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.handler.logic.SessionStatsHandler;
import dannypx.foe.handler.logic.SessionSummary;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything you've got, kept for good (the Session Summary's "All time"): every pet with how you got it (pulled, a
 * contest, an event, a quest, your dailies), every event you fished in (Fish Frenzies, mini events, Gold Rushes) with
 * what you got in it, and every contest that paid you, with your place and what it paid. So you can look back and see
 * "a 91% Capybara from a daily, on Dec 9". Kept in config/fishonmcextras/history.json.
 */
public final class History {
    private History() {}

    /// A contest that paid you: when, what it was, where, your place (of how many), and what it paid.
    public static final class Contest {
        public long at;
        public String type = "", location = "";
        public int rank, outOf, shards;
        public double money, xp;
        public Map<String, Integer> items = new LinkedHashMap<>();
    }

    static final class Data {
        List<SessionStatsHandler.PetPull> pets = new ArrayList<>();
        List<SessionSummary.EventLine> events = new ArrayList<>();
        List<Contest> contests = new ArrayList<>();
    }

    static final int MAX_PETS = 5000, MAX_EVENTS = 1500, MAX_CONTESTS = 1500;
    private static final Gson GSON = new GsonBuilder().create();
    private static Data data;
    private static boolean dirty;
    private static long changedAt;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("history.json");
    }

    private static Data data() {
        if (data != null) return data;
        Data d = null;
        try {
            if (Files.exists(file())) d = GSON.fromJson(Files.readString(file()), Data.class);
        } catch (Exception e) {
            LoggerHandler.info("History: couldn't read history.json (" + e.getMessage() + "), starting a new one");
            try { Files.copy(file(), file().resolveSibling("history.broken.json"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
        }
        if (d == null) d = new Data();
        if (d.pets == null) d.pets = new ArrayList<>();
        if (d.events == null) d.events = new ArrayList<>();
        if (d.contests == null) d.contests = new ArrayList<>();
        // only pets whose % is known are kept (ones brought in from old logs without one are left out)
        int before = d.pets.size();
        d.pets.removeIf(p -> p == null || !(p.percent() > 0f));
        if (d.pets.size() != before) { dirty = true; changedAt = 0L; }
        d.events.removeIf(e -> e == null);
        d.contests.removeIf(c -> c == null);
        // chat lines once read from old logs as if a contest had paid them
        for (Contest c : d.contests) if (c.items != null && c.items.keySet().removeIf(k -> !prize(k))) { dirty = true; changedAt = 0L; }
        data = d;
        return d;
    }

    /// Something a contest can pay, not another chat line that came right after its rewards ("3x item(s) did not fit and
    /// were sent to /overflow", "PETS » Equipped your ...").
    static boolean prize(String name) {
        return name != null && !name.isBlank() && !name.contains("»") && !name.contains("/") && !name.toLowerCase(java.util.Locale.ROOT).contains("did not fit");
    }

    private static void changed() {
        dirty = true;
        changedAt = System.currentTimeMillis();
    }

    private static long importCheckedAt;

    /// A history-import.json put next to history.json (one built from your own logs) is added to your history once,
    /// skipping anything already in it, then renamed history-import.done.json. It's only ever read from your own
    /// config folder: nothing is ever fetched or shared.
    static synchronized int importIfThere() {
        Path in = file().resolveSibling("history-import.json");
        if (!Files.exists(in)) return -1;
        Data add;
        try {
            add = GSON.fromJson(Files.readString(in), Data.class);
        } catch (Exception e) {
            LoggerHandler.info("History: couldn't read history-import.json (" + e.getMessage() + ")");
            try { Files.move(in, in.resolveSibling("history-import.broken.json"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
            return 0;
        }
        int n = merge(add);
        try { Files.move(in, in.resolveSibling("history-import.done.json"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception e) { LoggerHandler.error(e); }
        LoggerHandler.info("History: added " + n + " things from history-import.json");
        return n;
    }

    /// Adds pets, events and contests to your history, skipping any already in it (the same pet within a few
    /// seconds, the same event within two minutes, the same contest within half a minute), then saves.
    /// Pets with no % known are never added. Returns how many were added.
    static synchronized int merge(Data add) {
        if (add == null) return 0;
        Data d = data();
        int n = 0;
        if (add.pets != null) for (var p : add.pets) {
            if (p == null || p.name() == null || !(p.percent() > 0f)) continue;
            boolean dup = false;
            for (int i = 0; i < d.pets.size(); i++) {
                var q = d.pets.get(i);
                if (!q.name().equals(p.name()) || Math.abs(q.at() - p.at()) > 5_000L) continue;
                dup = true;
                // the same pet, now known to be a reward (an event, daily or contest pet once told as pulled)
                boolean better = (q.source().equals("Pulled") || q.source().equals("Quest"))
                        && (p.source().equals("Event") || p.source().equals("Daily") || p.source().equals("Contest"));
                if (better) { d.pets.set(i, new SessionStatsHandler.PetPull(q.name(), q.rarity(), q.rating(), q.ratingColor(), q.percent(), q.at(), q.place(), p.source(), q.nameColor() != 0 ? q.nameColor() : p.nameColor(), q.maxLuck() || p.maxLuck(), q.maxScale() || p.maxScale())); n++; }
                break;
            }
            if (dup) continue;
            d.pets.add(p); n++;
        }
        if (add.events != null) for (var e : add.events) {
            if (e == null || e.what() == null) continue;
            boolean dup = false;
            for (var q : d.events) if (e.what().equals(q.what()) && Math.abs(q.at() - e.at()) <= 120_000L) { dup = true; break; }
            if (dup) continue;
            d.events.add(e); n++;
        }
        if (add.contests != null) for (var c : add.contests) {
            if (c == null) continue;
            boolean dup = false;
            for (var q : d.contests) if (Math.abs(q.at - c.at) <= 30_000L) { dup = true; break; }
            if (dup) continue;
            if (c.items == null) c.items = new LinkedHashMap<>();
            c.items.keySet().removeIf(k -> !prize(k));
            if (c.type == null) c.type = "";
            if (c.location == null) c.location = "";
            d.contests.add(c); n++;
        }
        d.pets.sort(java.util.Comparator.comparingLong(SessionStatsHandler.PetPull::at));
        d.events.sort(java.util.Comparator.comparingLong(SessionSummary.EventLine::at));
        d.contests.sort(java.util.Comparator.comparingLong(c -> c.at));
        while (d.pets.size() > MAX_PETS) d.pets.removeFirst();
        while (d.events.size() > MAX_EVENTS) d.events.removeFirst();
        while (d.contests.size() > MAX_CONTESTS) d.contests.removeFirst();
        if (n > 0) {
            dirty = true;
            changedAt = 0L;
            save();
        }
        return n;
    }

    /// Written a few seconds after a change (and when the game closes), safely: to a new file, then moved over.
    public static void tick() {
        long now = System.currentTimeMillis();
        if (now - importCheckedAt > 5_000L) {
            importCheckedAt = now;
            try { importIfThere(); } catch (Exception e) { LoggerHandler.error(e); }
        }
        if (!dirty || System.currentTimeMillis() - changedAt < 3_000L) return;
        save();
    }

    public static synchronized void save() {
        if (!dirty || data == null) return;
        dirty = false;
        try {
            Files.createDirectories(file().getParent());
            Path tmp = file().resolveSibling("history.json.tmp");
            Files.writeString(tmp, GSON.toJson(data));
            Files.move(tmp, file(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    /// A pet you have (in your inventory or a menu) is at Max Luck / Max Scale: the saved pets it is (same name,
    /// rating and %) get it too, so pets from before FOE+ kept it show their clover and scale.
    public static synchronized void noteMax(String name, String rating, float percent, boolean maxLuck, boolean maxScale) {
        noteMax(name, rating, percent, maxLuck, maxScale, null);
    }

    /// Which saved pet each pet you have was matched to (this session), and the saved pets already matched: each pet
    /// you have marks one saved pet at most, so two of the same kind, quality and % are never both marked for one.
    private static final java.util.Map<String, String> maxMatched = new java.util.HashMap<>();
    private static final java.util.Set<String> maxTaken = new java.util.HashSet<>();
    private static final java.util.Set<String> maxSeen = new java.util.HashSet<>();

    /// `id`: the pet item's own id (null when it has none).
    public static synchronized void noteMax(String name, String rating, float percent, boolean maxLuck, boolean maxScale, String id) {
        if ((!maxLuck && !maxScale) || name == null) return;
        String who = id != null ? id : name + "|" + rating + "|" + Math.round(percent * 10f);
        // each pet once a session (it's seen every second while a menu is open), again only if it's maxed more since
        if (!maxSeen.add(who + "|" + maxLuck + maxScale)) return;
        if (maxSeen.size() > 4000) { maxSeen.clear(); maxMatched.clear(); maxTaken.clear(); }
        Data d = data();
        String already = maxMatched.get(who);
        if (already != null) {
            // matched before: the same saved pet gets what's new (never another one)
            for (int i = 0; i < d.pets.size(); i++) {
                var q = d.pets.get(i);
                if (q == null || !already.equals(entryKey(q))) continue;
                if ((!maxLuck || q.maxLuck()) && (!maxScale || q.maxScale())) return;
                d.pets.set(i, new SessionStatsHandler.PetPull(q.name(), q.rarity(), q.rating(), q.ratingColor(), q.percent(), q.at(), q.place(), q.source(), q.nameColor(),
                        q.maxLuck() || maxLuck, q.maxScale() || maxScale));
                changed();
                return;
            }
            return;
        }
        // the closest saved pet that isn't another pet's; one already marked first (it's this pet, seen before)
        int best = -1;
        float bestGap = Float.MAX_VALUE;
        boolean bestMarked = false;
        for (int i = 0; i < d.pets.size(); i++) {
            var q = d.pets.get(i);
            if (q == null || !name.equals(q.name())) continue;
            float gap = Math.abs(q.percent() - percent);
            if (gap > 0.6f) continue;
            if (rating != null && !rating.isEmpty() && q.rating() != null && !q.rating().isEmpty() && !rating.equals(q.rating())) continue;
            if (maxTaken.contains(entryKey(q))) continue;
            boolean marked = (!maxLuck || q.maxLuck()) && (!maxScale || q.maxScale());
            float g = Math.round(gap * 20f) / 20f;
            if (best < 0 || g < bestGap || (g == bestGap && marked && !bestMarked)) {
                best = i;
                bestGap = g;
                bestMarked = marked;
            }
        }
        if (best < 0) {
            maxMatched.put(who, "");
            return;
        }
        var q = d.pets.get(best);
        maxMatched.put(who, entryKey(q));
        maxTaken.add(entryKey(q));
        if (bestMarked) return;
        d.pets.set(best, new SessionStatsHandler.PetPull(q.name(), q.rarity(), q.rating(), q.ratingColor(), q.percent(), q.at(), q.place(), q.source(), q.nameColor(),
                q.maxLuck() || maxLuck, q.maxScale() || maxScale));
        changed();
    }

    private static String entryKey(SessionStatsHandler.PetPull q) {
        return q.name() + "|" + q.at() + "|" + q.percent();
    }

    public static synchronized void addPet(SessionStatsHandler.PetPull p) {
        if (p == null || !(p.percent() > 0f)) return;
        List<SessionStatsHandler.PetPull> l = data().pets;
        l.add(p);
        while (l.size() > MAX_PETS) l.removeFirst();
        changed();
    }

    public static synchronized void addEvent(SessionSummary.EventLine e) {
        if (e == null) return;
        List<SessionSummary.EventLine> l = data().events;
        l.add(e);
        while (l.size() > MAX_EVENTS) l.removeFirst();
        changed();
    }

    /// A new contest that paid you (filled in as its reward lines come).
    public static synchronized Contest newContest() {
        Contest c = new Contest();
        c.at = System.currentTimeMillis();
        List<Contest> l = data().contests;
        l.add(c);
        while (l.size() > MAX_CONTESTS) l.removeFirst();
        changed();
        return c;
    }

    public static synchronized void contestChanged() { changed(); }

    /// Every pet kept (skins left out: a skin put on a pet is never one you got).
    public static synchronized List<SessionStatsHandler.PetPull> pets() {
        List<SessionStatsHandler.PetPull> out = new ArrayList<>();
        for (var p : data().pets) if (p != null && !PetNameColours.isSkinName(p.name())) out.add(p);
        return out;
    }
    public static synchronized List<SessionSummary.EventLine> events() { return new ArrayList<>(data().events); }
    public static synchronized List<Contest> contests() { return new ArrayList<>(data().contests); }
}
