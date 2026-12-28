package dannypx.foe.handler.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.item.FishTagObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.UUID;

/**
 * How many of each variant (Albino, Melanistic, Trophy, Frozen, Spooky, Candy Cane) you've caught of each species, at
 * each location: counted from your catches, saved per player in {@code data/<your id>/variants.json}.
 *
 * Which species live at each location comes from FOE+'s wiki ({@code variant_species.json}); a catch is put at the
 * location the boss bar shows you at, else the first location its species lives at.
 *
 * Albino, Melanistic and Trophy also come from the server's compendium (/comp, read by CompSyncHandler): its species
 * list for each location, which species are ticked there, and each species' total over every location.
 */
public final class VariantTracker {
    private static final VariantTracker INSTANCE = new VariantTracker();

    public static VariantTracker instance() {
        return INSTANCE;
    }

    private VariantTracker() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /// One species: its name ("Arctic Grayling") and id ("arcticgrayling", as on the fish and its texture).
    public record Species(String name, String id) {}

    /// variant → location id → species id → count.
    private Map<String, Map<String, Map<String, Integer>>> counts = new LinkedHashMap<>();
    private UUID loadedFor = null;

    //region Species at each location
    private static Map<String, List<Species>> species = null;

    /// Location id ("kenai") → its species, from the wiki.
    public static synchronized Map<String, List<Species>> species() {
        if (species != null) return species;
        Map<String, List<Species>> out = new LinkedHashMap<>();
        try (InputStream in = VariantTracker.class.getResourceAsStream("/assets/" + FishOnMCExtras.MOD_ID + "/variant_species.json")) {
            if (in != null) {
                Map<String, List<List<String>>> raw = GSON.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
                        new TypeToken<Map<String, List<List<String>>>>() {}.getType());
                for (var e : raw.entrySet()) {
                    List<Species> l = new ArrayList<>();
                    for (List<String> s : e.getValue()) if (s.size() >= 2) l.add(new Species(s.get(0), s.get(1)));
                    out.put(e.getKey(), l);
                }
            }
        } catch (Exception e) {
            LoggerHandler.info("Variant tracker: couldn't read the species list: " + e);
        }
        species = out;
        return out;
    }
    //endregion

    //region Saving
    private Path file(UUID id) {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("data")
                .resolve(id.toString()).resolve("variants.json");
    }

    private synchronized void ensureLoaded() {
        Minecraft mc = Minecraft.getInstance();
        UUID id = mc.player == null ? null : mc.player.getUUID();
        if (id == null || id.equals(loadedFor)) return;
        loadedFor = id;
        counts = new LinkedHashMap<>();
        comp = new Comp();
        comp.version = SCAN_VERSION;
        Path cf = compFile(id);
        if (Files.exists(cf)) {
            try (Reader r = Files.newBufferedReader(cf, StandardCharsets.UTF_8)) {
                Comp c = GSON.fromJson(r, Comp.class);
                if (c != null) comp = c.fixed();
            } catch (Exception e) {
                LoggerHandler.info("Variant tracker: couldn't read " + cf + ": " + e);
            }
        }
        Path f = file(id);
        if (!Files.exists(f)) return;
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            Map<String, Map<String, Map<String, Integer>>> m = GSON.fromJson(r,
                    new TypeToken<Map<String, Map<String, Map<String, Integer>>>>() {}.getType());
            if (m != null) counts = m;
        } catch (Exception e) {
            LoggerHandler.info("Variant tracker: couldn't read " + f + ": " + e);
        }
    }

    private Path compFile(UUID id) {
        return file(id).resolveSibling("variants-comp.json");
    }

    private synchronized void saveComp() {
        if (loadedFor == null) return;
        Path f = compFile(loadedFor);
        try {
            Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, GSON.toJson(comp));
        } catch (Exception e) {
            LoggerHandler.info("Variant tracker: couldn't save " + f + ": " + e);
        }
    }

    private synchronized void save() {
        if (loadedFor == null) return;
        Path f = file(loadedFor);
        try {
            Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, GSON.toJson(counts));
        } catch (Exception e) {
            LoggerHandler.info("Variant tracker: couldn't save " + f + ": " + e);
        }
    }
    //endregion

    //region Counting
    /// "Candy Cane", "candy_cane" → "candycane".
    public static String key(String variant) {
        return variant == null ? "" : variant.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
    }

    /// A catch: counted when it's one of the tracked variants, or gigantic; and held against your personal best.
    public void onCatch(FishTagObject fish) {
        if (fish == null) return;
        String variant = key(fish.getVariant());
        if (TRACKED.contains(variant)) count(fish, variant);
        if (GIGANTIC.equals(key(fish.getFishSize()))) count(fish, GIGANTIC);
        dannypx.foe.helper.Safe.run("personal best", () -> best(fish));
    }

    /// The size /comp has a filter for, like a variant's.
    public static final String GIGANTIC = "gigantic";

    private void count(FishTagObject fish, String variant) {
        String id = fish.getFish() == null ? "" : fish.getFish().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (id.isEmpty()) return;
        String location = locationNow();
        if (location == null) location = firstLocationOf(id);
        if (location == null) location = "unknown";
        ensureLoaded();
        // new: a variant of a species you didn't have at this location yet (only where FOE+ knows what you have:
        // /comp read there, or a variant /comp doesn't show, counted from your catches)
        boolean known = !location.equals("unknown") && (!FROM_COMP.contains(variant) || fromComp(variant, location));
        // (and only while /comp's read here is up to date, see stale())
        if (FROM_COMP.contains(variant)) known = known && isScanned(location);
        boolean isNew = known && !caught(variant, location, id);
        synchronized (this) {
            counts.computeIfAbsent(variant, k -> new LinkedHashMap<>())
                    .computeIfAbsent(location, k -> new LinkedHashMap<>())
                    .merge(id, 1, Integer::sum);
            // between reads of /comp your catches keep its numbers current: the species is ticked here and its total goes up
            if (read(variant, location)) {
                comp.caught.computeIfAbsent(variant, k -> new LinkedHashMap<>()).computeIfAbsent(location, k -> new java.util.LinkedHashSet<>()).add(id);
                comp.totals.computeIfAbsent(variant, k -> new LinkedHashMap<>()).merge(id, 1, Integer::sum);
            }
        }
        save();
        if (FROM_COMP.contains(variant)) saveComp();
        LoggerHandler.info("Variant tracker: " + variant + " " + id + " at " + location + (isNew ? " (new)" : ""));
        if (isNew) {
            List<Species> all = speciesAt(location);
            int have = 0;
            boolean listed = false;
            for (Species sp : all) {
                if (sp.id().equals(id)) listed = true;
                if (caught(variant, location, sp.id())) have++;
            }
            if (listed) {
                final String loc = location;
                final int got = have, of = all.size();
                dannypx.foe.helper.Safe.run("new variant message", () -> dannypx.foe.handler.logic.NewVariantMessage.onNew(variant, fish, loc, got, of));
            }
        }
    }

    public static final List<String> TRACKED = List.of("albino", "melanistic", "trophy", "fabled", "frozen", "spooky", "candycane");

    //region Personal bests
    /// A catch against your best of its species: a line when it's heavier or longer, by how much. Only where /comp has been
    /// read (and is up to date): a best FOE+ doesn't know about would make a wrong line. The first of a species is
    /// just noted.
    private void best(FishTagObject fish) {
        String id = fish.getFish() == null ? "" : fish.getFish().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        float lb = hundredths(fish.getWeight()), in = hundredths(fish.getLength());
        if (id.isEmpty() || lb <= 0f && in <= 0f) return;
        String location = locationNow();
        ensureLoaded();
        float[] had;
        synchronized (this) {
            had = comp.best.get(id);
            if (had != null && had.length != 2) had = null;
            if (had != null && lb <= had[0] && in <= had[1]) return;
            comp.best.put(id, had == null ? new float[]{lb, in} : new float[]{Math.max(lb, had[0]), Math.max(in, had[1])});
        }
        saveComp();
        if (had == null || location == null || !isScanned(location)) return;
        float[] was = had;
        dannypx.foe.helper.Safe.run("personal best line", () -> dannypx.foe.handler.logic.NewVariantMessage.onBest(fish, was[0], was[1], lb, in));
    }

    /// As the server shows a weight or length: two decimals.
    static float hundredths(float v) {
        return Float.isFinite(v) ? Math.round(v * 100.0) / 100f : 0f;
    }

    private boolean seenChecked = false;
    private long seenAt = 0L;

    /// Joined: how many fish the server says you've caught is looked at again.
    public void onJoin() {
        seenChecked = false;
    }

    /// Now and then: the server's count of your catches (the sidebar's). More than when FOE+ last saw it means you
    /// fished without FOE+ (another computer, FOE+ off): your bests and gigantics from then aren't known here, so /comp
    /// is read again, and until it has been nothing is called new.
    public void tick(String shown) {
        long now = System.currentTimeMillis();
        if (now - seenAt < 5_000L) return;
        seenAt = now;
        long[] n = catches(shown);
        if (n == null) return;
        ensureLoaded();
        if (loadedFor == null) return;
        boolean save = false;
        synchronized (this) {
            if (!seenChecked) {
                seenChecked = true;
                if (comp.seen > 0L && comp.readAt != 0L && n[0] - comp.seen > Math.max(10L, n[1] * 2)) {
                    LoggerHandler.info("Variant tracker: " + (n[0] - comp.seen) + " fish caught without FOE+: /comp is read again");
                    comp.scanned.clear();
                    comp.readAt = 0L;
                    save = true;
                }
            }
            if (n[0] != comp.seen) {
                save |= n[0] - comp.seen >= Math.max(5L, n[1]) || n[0] < comp.seen;
                if (save) comp.seen = n[0];
            }
        }
        if (save) saveComp();
    }

    /// "1,234", "125.4K": {how many, the step it's shown in}; null when it isn't a number.
    static long[] catches(String shown) {
        if (shown == null) return null;
        var m = java.util.regex.Pattern.compile("^\\s*([\\d,]+)(?:\\.(\\d+))?\\s*([KkMm]?)\\s*$").matcher(shown);
        if (!m.find()) return null;
        try {
            long unit = m.group(3).isEmpty() ? 1L : m.group(3).equalsIgnoreCase("k") ? 1_000L : 1_000_000L;
            int decimals = m.group(2) == null ? 0 : m.group(2).length();
            double v = Double.parseDouble(m.group(1).replace(",", "") + (decimals == 0 ? "" : "." + m.group(2)));
            return new long[]{Math.round(v * unit), Math.max(1L, Math.round(unit / Math.pow(10, decimals)))};
        } catch (NumberFormatException e) {
            return null;
        }
    }
    //endregion

    private static String locationNow() {
        try {
            String shown = dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString();
            FoeLocations.Location l = shown == null || shown.isBlank() ? null : FoeLocations.fromName(shown);
            return l == null ? null : l.id;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /// Where a fish was caught when the location couldn't be read: the one place it lives, else nowhere (a fish living
    /// at two places is never guessed, so a Florida Bass from Cypress Lake can't show as caught at the Everglades).
    private static String firstLocationOf(String id) {
        String only = null;
        for (var e : species().entrySet())
            for (Species s : e.getValue())
                if (s.id().equals(id)) {
                    if (only != null && !only.equals(e.getKey())) return null;
                    only = e.getKey();
                }
        return only;
    }

    //region The server's compendium (/comp)
    /// What /comp shows (it has no Frozen, Spooky or Candy Cane): variants, and the Gigantic size.
    public static final List<String> FROM_COMP = List.of("albino", "melanistic", "trophy", "fabled", GIGANTIC);
    /// What a full scan reads: 2 = with Fabled, 4 = with Gigantic and your personal bests. A scan saved before that is
    /// read again once.
    static final int SCAN_VERSION = 4;

    /// What /comp said, saved in {@code variants-comp.json}: each location's species (the server's list), which
    /// species are ticked there per variant, and each species' total per variant over every location.
    private static final class Comp {
        Map<String, List<List<String>>> species = new LinkedHashMap<>();
        Map<String, Map<String, java.util.Set<String>>> caught = new LinkedHashMap<>();
        Map<String, Map<String, Integer>> totals = new LinkedHashMap<>();
        /// Your best of each species (its id): {weight in lb, length in inches}.
        Map<String, float[]> best = new LinkedHashMap<>();
        /// The server's count of your catches when FOE+ last looked.
        long seen = 0L;
        long readAt = 0L;
        int version = 0;
        /// Locations read in full (every variant filter): a scan that was stopped carries on after these.
        Set<String> scanned = new LinkedHashSet<>();

        Comp fixed() {
            if (scanned == null) scanned = new LinkedHashSet<>();
            if (version < SCAN_VERSION) {
                scanned.clear();
                readAt = 0L;
                version = SCAN_VERSION;
            }
            if (species == null) species = new LinkedHashMap<>();
            if (caught == null) caught = new LinkedHashMap<>();
            if (totals == null) totals = new LinkedHashMap<>();
            if (best == null) best = new LinkedHashMap<>();
            return this;
        }
    }

    private Comp comp = new Comp();

    /// The species at `location`: the server's list once /comp has been read there, else FOE+'s wiki list.
    public List<Species> speciesAt(String location) {
        ensureLoaded();
        synchronized (this) {
            List<List<String>> l = comp.species.get(location);
            if (l == null) return species().getOrDefault(location, List.of());
            List<Species> out = new ArrayList<>();
            for (List<String> s : l) if (s.size() >= 2) out.add(new Species(s.get(0), s.get(1)));
            return out;
        }
    }

    /// Whether the numbers for `variant` at `location` come from /comp.
    public boolean fromComp(String variant, String location) {
        ensureLoaded();
        synchronized (this) {
            return read(variant, location);
        }
    }

    /// Whether /comp has been read for `variant` at `location`. (Gigantic came later than the variants: a location read
    /// before that has its species, but nothing on its gigantics.)
    private boolean read(String variant, String location) {
        return FROM_COMP.contains(variant) && comp.species.containsKey(location)
                && (!variant.equals(GIGANTIC) || comp.caught.getOrDefault(GIGANTIC, Map.of()).containsKey(location));
    }

    /// When /comp was last read in full (0 = never).
    public long compReadAt() {
        ensureLoaded();
        synchronized (this) {
            return comp.readAt;
        }
    }

    /// Whether you have `variant` of species `id` at `location`: /comp's tick once read, else your counted catches.
    public boolean caught(String variant, String location, String id) {
        ensureLoaded();
        synchronized (this) {
            if (read(variant, location))
                return comp.caught.getOrDefault(variant, Map.of()).getOrDefault(location, java.util.Set.of()).contains(id);
        }
        return count(variant, location, id) > 0;
    }

    /// The number shown for a species: /comp's total over every location once read, else your counted catches here.
    public int shown(String variant, String location, String id) {
        ensureLoaded();
        synchronized (this) {
            if (read(variant, location))
                return comp.totals.getOrDefault(variant, Map.of()).getOrDefault(id, 0);
        }
        return count(variant, location, id);
    }

    /// A species' id from the name /comp shows: the name in lower case letters and digits only ("Florida Bass" →
    /// "floridabass"), as the fish you catch carry it. (FOE+'s wiki list gives some species another's id, e.g. Florida
    /// Bass as Largemouth Bass, which made them one species.)
    public static String idFor(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /// Species the server's pack has no picture of under their own id, and the picture they're shown with.
    private static final Map<String, String> PICTURE = Map.ofEntries(
            Map.entry("atlanticspottedflounder", "spottedflounder"), Map.entry("blondeskate", "blonderay"),
            Map.entry("bluespottedseabream", "bluespottedbream"), Map.entry("cisco", "lakeherring"),
            Map.entry("eyespotbowfin", "bowfin"), Map.entry("floridabass", "largemouthbass"),
            Map.entry("huchen", "hutchen"), Map.entry("mahimahi", "atlanticmahimahi"), Map.entry("meagre", "brownmeagre"),
            Map.entry("ruddybowfin", "bowfin"), Map.entry("russellssnapper", "russelssnapper"),
            Map.entry("sharpsnoutseabream", "sheepheadseabream"), Map.entry("spotfinflyingfish", "flyingfish"),
            Map.entry("whitespottedfilefish", "barredfilefish"));

    /// The picture name for a species id when the pack has none under the id itself (else the id).
    public static String pictureAlias(String id) {
        return PICTURE.getOrDefault(id, id);
    }

    /// One location read from /comp: its species in the server's order, the ticked ones per variant, and each
    /// species' totals per variant. Replaces what was there.
    public void applyComp(String location, List<Species> list, Map<String, java.util.Set<String>> ticked, Map<String, Map<String, Integer>> totals,
                          Map<String, float[]> bests) {
        ensureLoaded();
        synchronized (this) {
            comp.best.putAll(bests);
            List<List<String>> l = new ArrayList<>();
            for (Species s : list) l.add(List.of(s.name(), s.id()));
            comp.species.put(location, l);
            for (var e : ticked.entrySet())
                comp.caught.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>()).put(location, new java.util.LinkedHashSet<>(e.getValue()));
            for (var e : totals.entrySet())
                comp.totals.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>()).putAll(e.getValue());
        }
        saveComp();
    }

    public boolean isScanned(String location) {
        ensureLoaded();
        synchronized (this) {
            return comp.scanned.contains(location);
        }
    }

    public int scannedCount() {
        ensureLoaded();
        synchronized (this) {
            return comp.scanned.size();
        }
    }

    public void markScanned(String location) {
        ensureLoaded();
        synchronized (this) {
            comp.scanned.add(location);
        }
        saveComp();
    }

    /// Read every location again (the Rescan /comp button).
    public void resetScan() {
        ensureLoaded();
        synchronized (this) {
            comp.scanned.clear();
        }
        saveComp();
    }

    /// A /comp page you opened yourself: the species shown are ticked or not under its filter, their totals noted.
    /// The location's species list is only taken when the page shows them all (`of`); before that, the page's
    /// species are only added once the location has a list.
    public void fromPage(String location, String filter, List<Species> shown, java.util.Set<String> ticked,
                         Map<String, Map<String, Integer>> totals, Map<String, float[]> bests, int of) {
        ensureLoaded();
        boolean changed = false;
        synchronized (this) {
            for (var b : bests.entrySet()) if (!java.util.Arrays.equals(b.getValue(), comp.best.put(b.getKey(), b.getValue()))) changed = true;
            List<List<String>> list = comp.species.get(location);
            if (list == null && of > 0 && shown.size() == of) {
                list = new ArrayList<>();
                comp.species.put(location, list);
                changed = true;
            }
            if (list != null) {
                for (Species sp : shown) {
                    boolean there = false;
                    for (List<String> e : list) if (e.size() >= 2 && e.get(1).equals(sp.id())) there = true;
                    if (!there) { list.add(List.of(sp.name(), sp.id())); changed = true; }
                }
                if (FROM_COMP.contains(filter)) {
                    Set<String> at = comp.caught.computeIfAbsent(filter, k -> new LinkedHashMap<>()).computeIfAbsent(location, k -> new LinkedHashSet<>());
                    for (Species sp : shown) changed |= ticked.contains(sp.id()) ? at.add(sp.id()) : at.remove(sp.id());
                }
            }
            for (var e : totals.entrySet()) {
                if (!FROM_COMP.contains(e.getKey())) continue;
                Map<String, Integer> to = comp.totals.computeIfAbsent(e.getKey(), k -> new LinkedHashMap<>());
                for (var t : e.getValue().entrySet()) {
                    Integer old = to.put(t.getKey(), t.getValue());
                    if (!t.getValue().equals(old)) changed = true;
                }
            }
        }
        if (changed) saveComp();
    }

    /// Your own correction from the tracker's Edit: one more (or one fewer) of `variant` of species `id` at
    /// `location`. Where /comp gives the numbers that's its total over every location (ticked here while above 0);
    /// else your counted catches here. Never below 0. (A Rescan of /comp puts the server's numbers back.)
    public void adjust(String variant, String location, String id, int delta) {
        ensureLoaded();
        boolean fromComp;
        synchronized (this) {
            fromComp = read(variant, location);
            if (fromComp) {
                Map<String, Integer> t = comp.totals.computeIfAbsent(variant, k -> new LinkedHashMap<>());
                Set<String> here = comp.caught.computeIfAbsent(variant, k -> new LinkedHashMap<>()).computeIfAbsent(location, k -> new LinkedHashSet<>());
                int was = t.getOrDefault(id, 0);
                if (variant.equals(GIGANTIC)) {
                    // (/comp doesn't say how many: just whether you have one)
                    if (delta > 0) here.add(id);
                    else here.remove(id);
                } else if (delta > 0 && !here.contains(id)) {
                    // the first + on an unticked species ticks it here (counting it if the total had none)
                    here.add(id);
                    if (was == 0) t.put(id, 1);
                } else {
                    int now = Math.max(0, was + delta);
                    t.put(id, now);
                    if (now == 0) here.remove(id);
                }
            } else {
                Map<String, Integer> at = counts.computeIfAbsent(variant, k -> new LinkedHashMap<>()).computeIfAbsent(location, k -> new LinkedHashMap<>());
                int now = Math.max(0, at.getOrDefault(id, 0) + delta);
                if (now == 0) at.remove(id); else at.put(id, now);
            }
        }
        LoggerHandler.info("Variant tracker: you set " + variant + " " + id + " at " + location + " " + (delta > 0 ? "+1" : "-1"));
        if (fromComp) saveComp(); else save();
    }

    /// Every location of /comp has been read.
    public void compDone(long at) {
        ensureLoaded();
        synchronized (this) {
            comp.readAt = at;
        }
        saveComp();
    }
    //endregion

    /// How many of `variant` you've caught of species `id` at `location`.
    public int count(String variant, String location, String id) {
        ensureLoaded();
        synchronized (this) {
            return counts.getOrDefault(variant, Map.of()).getOrDefault(location, Map.of()).getOrDefault(id, 0);
        }
    }

    /// Whether you've caught `variant` of species `id` anywhere.
    public boolean caughtAnywhere(String variant, String id) {
        ensureLoaded();
        synchronized (this) {
            if (FROM_COMP.contains(variant) && !comp.species.isEmpty()) {
                for (var at : comp.caught.getOrDefault(variant, Map.of()).values()) if (at.contains(id)) return true;
                if (comp.totals.getOrDefault(variant, Map.of()).getOrDefault(id, 0) > 0) return true;
            }
            for (Map<String, Integer> at : counts.getOrDefault(variant, Map.of()).values())
                if (at.getOrDefault(id, 0) > 0) return true;
            return false;
        }
    }
    //endregion
}
