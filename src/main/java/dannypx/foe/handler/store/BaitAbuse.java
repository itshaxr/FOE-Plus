package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Bait abuse (O → Fishing → Bait Abuse): the best baits at each place for each goal (a rarity, pet leveling), in order,
 * sometimes only with a condition ("1k+ Luck", "Booster") and sometimes tied. It starts from FOE+'s own copy of the
 * community's sheet (data/bait_abuse.txt, read once) and from then on it's yours: every line can be changed, added or
 * taken away in game, and is saved in config/fishonmcextras/bait_abuse.json.
 */
public final class BaitAbuse {
    private BaitAbuse() {}

    /// One bait: where, for what, when, its place in the order, and whether it's tied with the others at that place.
    public static final class Entry {
        public String place = "";
        public String goal = "";
        public String condition = "";
        public int priority = 1;
        public String bait = "";
        public boolean tied = false;

        public Entry() {}

        public Entry(String place, String goal, String condition, int priority, String bait, boolean tied) {
            this.place = place;
            this.goal = goal;
            this.condition = condition;
            this.priority = priority;
            this.bait = bait;
            this.tied = tied;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static List<Entry> entries;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("bait_abuse.json");
    }

    /// Every entry, in the order they're kept (by place as first added, then goal, then priority).
    public static synchronized List<Entry> all() {
        load();
        return entries;
    }

    /// The places, in their order.
    public static synchronized List<String> places() {
        List<String> out = new ArrayList<>();
        for (Entry e : all()) if (out.stream().noneMatch(p -> p.equalsIgnoreCase(e.place))) out.add(e.place);
        return out;
    }

    /// The goals at a place, in their order (Rare, Epic, Legendary, Mythical first, then the rest as added).
    public static synchronized List<String> goals(String place) {
        List<String> out = new ArrayList<>();
        for (Entry e : all()) {
            if (!e.place.equalsIgnoreCase(place)) continue;
            if (out.stream().noneMatch(g -> g.equalsIgnoreCase(e.goal))) out.add(e.goal);
        }
        out.sort(Comparator.comparingInt(BaitAbuse::goalOrder));
        return out;
    }

    static int goalOrder(String goal) {
        String g = goal == null ? "" : goal.toLowerCase(Locale.ROOT);
        if (g.startsWith("common")) return 0;
        if (g.startsWith("rare")) return 1;
        if (g.startsWith("epic")) return 2;
        if (g.startsWith("legend")) return 3;
        if (g.startsWith("myth")) return 4;
        return 5;
    }

    /// The baits for a goal at a place, best first.
    public static synchronized List<Entry> of(String place, String goal) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : all()) if (e.place.equalsIgnoreCase(place) && e.goal.equalsIgnoreCase(goal)) out.add(e);
        out.sort(Comparator.comparingInt(e -> e.priority));
        return out;
    }

    public static synchronized void add(Entry e) {
        load();
        // after the last one of its place, so places keep their order
        int at = -1;
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).place.equalsIgnoreCase(e.place)) at = i;
        if (at < 0) entries.add(e);
        else entries.add(at + 1, e);
        save();
    }

    public static synchronized void remove(Entry e) {
        load();
        entries.remove(e);
        save();
    }

    //region Changing the order: a goal's baits in groups, best first; the ones in a group are tied
    /// A goal's baits as groups, best first (more than one in a group: they're tied).
    public static synchronized List<List<Entry>> groups(String place, String goal) {
        List<List<Entry>> out = new ArrayList<>();
        int last = Integer.MIN_VALUE;
        for (Entry e : of(place, goal)) {
            if (out.isEmpty() || e.priority != last) out.add(new ArrayList<>());
            out.getLast().add(e);
            last = e.priority;
        }
        return out;
    }

    /// Writes a goal's groups back: numbered 1, 2, 3 in that order, and kept.
    private static void arrange(String place, String goal, List<List<Entry>> groups) {
        load();
        groups.removeIf(List::isEmpty);
        List<Entry> flat = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) for (Entry e : groups.get(i)) {
            e.place = place;
            e.goal = goal;
            e.priority = i + 1;
            e.tied = groups.get(i).size() > 1;
            flat.add(e);
        }
        // (where the goal's first one was, else after the place's last)
        int at = -1;
        for (int i = 0; i < entries.size() && at < 0; i++) {
            Entry e = entries.get(i);
            if (e.place.equalsIgnoreCase(place) && e.goal.equalsIgnoreCase(goal)) at = i;
        }
        if (at < 0) for (int i = 0; i < entries.size(); i++) if (entries.get(i).place.equalsIgnoreCase(place)) at = i + 1;
        if (at < 0) at = entries.size();
        int before = 0;
        java.util.Set<Entry> moved = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        moved.addAll(flat);
        for (int i = 0; i < at; i++) if (moved.contains(entries.get(i))) before++;
        entries.removeIf(moved::contains);
        entries.addAll(Math.min(entries.size(), at - before), flat);
        save();
    }

    private static int groupOf(List<List<Entry>> groups, Entry e) {
        for (int i = 0; i < groups.size(); i++) for (Entry o : groups.get(i)) if (o == e) return i;
        return -1;
    }

    /// One place better (-1) or worse (+1): past the whole group next to it, or out of its tie, just above or below it.
    public static synchronized void step(Entry e, int dir) {
        List<List<Entry>> g = groups(e.place, e.goal);
        int at = groupOf(g, e);
        if (at < 0) return;
        if (g.get(at).size() > 1) {
            g.get(at).remove(e);
            g.add(dir < 0 ? at : at + 1, new ArrayList<>(List.of(e)));
        } else {
            int to = at + dir;
            if (to < 0 || to >= g.size()) return;
            g.add(to, g.remove(at));
        }
        arrange(e.place, e.goal, g);
    }

    /// Whether step() would change anything.
    public static synchronized boolean canStep(Entry e, int dir) {
        List<List<Entry>> g = groups(e.place, e.goal);
        int at = groupOf(g, e);
        return at >= 0 && (g.get(at).size() > 1 || at + dir >= 0 && at + dir < g.size());
    }

    public static synchronized boolean isTied(Entry e) {
        List<List<Entry>> g = groups(e.place, e.goal);
        int at = groupOf(g, e);
        return at >= 0 && g.get(at).size() > 1;
    }

    /// Ties it with the one above (the first: with the one below), or takes it out of its tie, just below it.
    public static synchronized void tie(Entry e) {
        List<List<Entry>> g = groups(e.place, e.goal);
        int at = groupOf(g, e);
        if (at < 0) return;
        if (g.get(at).size() > 1) {
            g.get(at).remove(e);
            g.add(at + 1, new ArrayList<>(List.of(e)));
        } else if (at > 0) {
            g.get(at - 1).add(e);
            g.remove(at);
        } else if (g.size() > 1) {
            g.get(1).addFirst(e);
            g.removeFirst();
        } else return;
        arrange(e.place, e.goal, g);
    }

    /// Puts it beside another (in that one's goal): before it (-1), after it (+1), or tied with it (0). Dropped between
    /// two that are tied, it's tied with them.
    public static synchronized void put(Entry e, Entry by, int where) {
        if (e == by) return;
        String place = by.place, goal = by.goal, from = e.goal;
        boolean same = e.place.equalsIgnoreCase(place) && from.equalsIgnoreCase(goal);
        // (already at that goal, under the same name: only one of it there)
        if (!same && of(place, goal).stream().anyMatch(o -> o.bait.equalsIgnoreCase(e.bait))) return;
        String fromPlace = e.place;
        List<List<Entry>> old = groups(fromPlace, from);
        for (List<Entry> l : old) l.removeIf(o -> o == e);
        List<List<Entry>> g = same ? old : groups(place, goal);
        g.removeIf(List::isEmpty);
        int at = groupOf(g, by);
        if (at < 0) return;
        List<Entry> with = g.get(at);
        int i = with.indexOf(by);
        if (where == 0) with.add(i + 1, e);
        else if (where < 0) {
            if (i > 0) with.add(i, e);
            else g.add(at, new ArrayList<>(List.of(e)));
        } else if (i < with.size() - 1) with.add(i + 1, e);
        else g.add(at + 1, new ArrayList<>(List.of(e)));
        if (!same) {
            arrange(place, goal, g);
            arrange(fromPlace, from, old);
        } else arrange(place, goal, g);
    }

    /// A bait at the end of a goal's list (a new goal or place, when there's none by that name yet).
    public static synchronized Entry addLast(String place, String goal, String bait) {
        int next = 1;
        for (Entry e : of(place, goal)) next = Math.max(next, e.priority + 1);
        Entry e = new Entry(place, goal, "", next, bait, false);
        add(e);
        return e;
    }

    /// Takes it away, the ones after it moving up.
    public static synchronized void take(Entry e) {
        List<List<Entry>> g = groups(e.place, e.goal);
        remove(e);
        for (List<Entry> l : g) l.removeIf(o -> o == e);
        arrange(e.place, e.goal, g);
    }

    public static synchronized void renamePlace(String from, String to) {
        for (Entry e : all()) if (e.place.equalsIgnoreCase(from)) e.place = to;
        save();
    }

    public static synchronized void renameGoal(String place, String from, String to) {
        for (Entry e : all()) if (e.place.equalsIgnoreCase(place) && e.goal.equalsIgnoreCase(from)) e.goal = to;
        save();
    }

    /// A place's goal and its baits, or (`goal` null) all of the place.
    public static synchronized void delete(String place, String goal) {
        all().removeIf(e -> e.place.equalsIgnoreCase(place) && (goal == null || e.goal.equalsIgnoreCase(goal)));
        save();
    }
    //endregion

    /// Back to FOE+'s own copy of the sheet.
    public static synchronized void reset() {
        entries = defaults();
        save();
    }

    public static synchronized void save() {
        if (entries == null) return;
        try {
            Files.createDirectories(file().getParent());
            dannypx.foe.helper.WholeFile.write(file(), GSON.toJson(entries));
        } catch (Exception | LinkageError ignored) {
            // kept for this session
        }
    }

    private static void load() {
        if (entries != null) return;
        try {
            Path f = file();
            if (Files.exists(f)) {
                List<Entry> read = GSON.fromJson(Files.readString(f), new TypeToken<List<Entry>>() {}.getType());
                if (read != null) {
                    read.removeIf(e -> e == null || e.place == null || e.goal == null || e.bait == null);
                    for (Entry e : read) if (e.condition == null) e.condition = "";
                    entries = new ArrayList<>(read);
                    addNew();
                    return;
                }
            }
        } catch (Exception | LinkageError ignored) {
            // a broken file: FOE+'s copy
        }
        entries = defaults();
    }

    /// Lines FOE+ added to its copy after people had saved their own: each put into yours once (unless you already
    /// have that bait there), so an update brings it without touching your changes. Taking one away keeps it away.
    static final List<String> ADDED = List.of(
            "Everglades|Epic||1|Medium Cut Squid|");

    private static Path addedFile() {
        return file().resolveSibling("bait_abuse_added.txt");
    }

    private static void addNew() {
        try {
            java.util.Set<String> done = new java.util.HashSet<>();
            if (Files.exists(addedFile())) done.addAll(Files.readAllLines(addedFile(), StandardCharsets.UTF_8));
            boolean changed = false;
            for (String line : ADDED) {
                if (done.contains(line)) continue;
                Entry add = parse(line);
                done.add(line);
                changed = true;
                if (add == null) continue;
                boolean have = entries.stream().anyMatch(e -> e.place.equalsIgnoreCase(add.place) && e.goal.equalsIgnoreCase(add.goal)
                        && e.bait.equalsIgnoreCase(add.bait));
                if (!have) entries.add(add);
            }
            if (changed) {
                Files.write(addedFile(), done, StandardCharsets.UTF_8);
                save();
            }
        } catch (Exception ignored) {
            // next time then
        }
    }

    /// FOE+'s copy of the sheet. Package-private for tests.
    static List<Entry> defaults() {
        List<Entry> out = new ArrayList<>();
        try (InputStream in = BaitAbuse.class.getResourceAsStream("/assets/fishonmcextras/data/bait_abuse.txt")) {
            if (in == null) return out;
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                Entry e = parse(line);
                if (e != null) out.add(e);
            }
        } catch (Exception ignored) {
            // none then
        }
        return out;
    }

    /// One line of the file: place|goal|condition|priority|bait|tied. Package-private for tests.
    static Entry parse(String line) {
        if (line == null || line.isBlank() || line.startsWith("#")) return null;
        String[] p = line.split("\\|", -1);
        if (p.length < 5 || p[0].isBlank() || p[4].isBlank()) return null;
        int priority;
        try {
            priority = Integer.parseInt(p[3].trim());
        } catch (NumberFormatException e) {
            priority = 1;
        }
        return new Entry(p[0].trim(), p[1].trim(), p[2].trim(), priority, p[4].trim(), p.length > 5 && p[5].trim().equalsIgnoreCase("Y"));
    }

    /// Package-private for tests: a map of place → goal → baits, best first.
    static Map<String, Map<String, List<Entry>>> grouped() {
        Map<String, Map<String, List<Entry>>> out = new LinkedHashMap<>();
        for (String place : places()) {
            Map<String, List<Entry>> goals = new LinkedHashMap<>();
            for (String goal : goals(place)) goals.put(goal, of(place, goal));
            out.put(place, goals);
        }
        return out;
    }
}
