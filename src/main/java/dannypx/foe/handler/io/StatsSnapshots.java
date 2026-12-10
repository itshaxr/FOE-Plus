package dannypx.foe.handler.io;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.handler.store.StatsDataHandler;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Copies of your FOE+ stats, kept so they can be brought back: one every half hour while you play (only while the
 * numbers have grown, so a wiped or broken file never pushes out a good copy), and one just before anything writes
 * over them (an import, a restore). Kept in config/fishonmcextras/data/&lt;uuid&gt;/stats-snapshots: the last 12, one a
 * day for two weeks, and the last 5 taken before a change. FOE+'s older stats.backup-*.json files are listed too.
 */
public final class StatsSnapshots {
    private StatsSnapshots() {}

    public static final String AUTO = "auto", BEFORE_DRY_IMPORT = "before-dry-streak-import",
            BEFORE_STATS_IMPORT = "before-stats-import", BEFORE_COLLECTIONS = "before-collections", BEFORE_RESTORE = "before-restore", BEFORE_UNDO = "before-undo";
    static final long EVERY_MS = 30L * 60_000L, FIRST_AFTER_MS = 2L * 60_000L;
    static final int KEEP_RECENT = 12, KEEP_DAYS = 14, KEEP_BEFORE = 5;
    private static final Pattern NAME = Pattern.compile("stats-(\\d+)-([a-z-]+)\\.json");
    private static final Pattern OLD_BACKUP = Pattern.compile("stats\\.backup-(\\d+)\\.json");

    /// One copy: where it is, when it was taken, why, and its fish and pet totals (-1 when unreadable).
    public record Snapshot(Path file, long at, String why, int fish, int pets) {
        public boolean beforeImport() {
            return why.equals(BEFORE_DRY_IMPORT) || why.equals(BEFORE_STATS_IMPORT) || why.equals(BEFORE_COLLECTIONS);
        }

        public String label() {
            return switch (why) {
                case AUTO -> "Saved while playing";
                case BEFORE_DRY_IMPORT -> "Before a dry streak import";
                case BEFORE_STATS_IMPORT -> "Before a FOE-R stats import";
                case BEFORE_COLLECTIONS -> "Before an update from /collections";
                case BEFORE_RESTORE -> "Before a restore";
                case BEFORE_UNDO -> "Before an undo";
                case "backup" -> "Older backup";
                case "undone" -> "An import you undid";
                default -> why;
            };
        }
    }

    private static long joinedAt = 0L, lastAutoAt = 0L;
    private static UUID lastUuid = null;

    static Path folder(UUID uuid) {
        Path dir = DataFileHandler.instance().userDir(uuid);
        return dir == null ? null : dir.resolve("stats-snapshots");
    }

    private static UUID uuid() {
        return StatsDataHandler.instance().getStatsData().uuid;
    }

    //region Taking them
    /// The half-hourly copies are read and written here, off the game's thread, so playing never waits on the disk.
    private static final java.util.concurrent.ExecutorService WRITER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "FOE+ stats snapshots");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    /// Every tick: a copy every half hour (the first a couple of minutes in, once the stats are surely loaded). On the
    /// game's thread it's only a clock check, and once in half an hour the stats turned into text (as the normal save
    /// does); the rest happens in the background.
    public static void tick() {
        UUID uuid = uuid();
        if (uuid == null || !DataFileHandler.instance().isDataLoaded()) return;
        long now = System.currentTimeMillis();
        if (!uuid.equals(lastUuid)) { lastUuid = uuid; joinedAt = now; lastAutoAt = 0L; }
        if (now - joinedAt < FIRST_AFTER_MS || lastAutoAt != 0L && now - lastAutoAt < EVERY_MS) return;
        lastAutoAt = now;
        int fish = StatsDataHandler.instance().getStatsData().fishTotal;
        if (fish <= 0) return;
        Path dir = folder(uuid);
        if (dir == null) return;
        String json = DataFileHandler.instance().json(DataModels.DataModelType.STATS_DATA);
        WRITER.execute(() -> {
            try {
                // the numbers went down since the last copy (a wiped or broken file?): no copy, so the good ones stay
                List<Snapshot> all = read(dir, false);
                if (!all.isEmpty()) {
                    Snapshot newest = withTotals(all.get(0).file(), all.get(0).at(), all.get(0).why());
                    if (newest.fish() >= 0 && fish < newest.fish()) return;
                }
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("stats-" + now + "-" + AUTO + ".json"), json);
                prune(dir);
            } catch (Exception e) {
                LoggerHandler.error(e);
            }
        });
    }

    /// A copy of the stats as they are now, `why` it was taken. Returns false when it couldn't be written.
    public static boolean take(String why) {
        UUID uuid = uuid();
        Path dir = folder(uuid);
        if (dir == null) return false;
        try {
            Files.createDirectories(dir);
            String json = DataFileHandler.instance().json(DataModels.DataModelType.STATS_DATA);
            Files.writeString(dir.resolve("stats-" + System.currentTimeMillis() + "-" + why + ".json"), json);
            prune(dir);
            return true;
        } catch (IOException e) {
            LoggerHandler.error(e);
            return false;
        }
    }

    /// Keeps the last 12, the newest of each of the last 14 days, and the last 5 taken before a change.
    static void prune(Path dir) {
        List<Snapshot> all = new ArrayList<>();
        for (Snapshot s : read(dir, false)) all.add(s);
        Set<Path> keep = new HashSet<>();
        for (int i = 0; i < Math.min(KEEP_RECENT, all.size()); i++) keep.add(all.get(i).file());
        Set<LocalDate> days = new HashSet<>();
        int before = 0;
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        for (Snapshot s : all) {
            LocalDate day = Instant.ofEpochMilli(s.at()).atZone(ZoneId.systemDefault()).toLocalDate();
            if (!day.isBefore(today.minusDays(KEEP_DAYS)) && days.add(day)) keep.add(s.file());
            if (!s.why().equals(AUTO) && before < KEEP_BEFORE) { before++; keep.add(s.file()); }
        }
        for (Snapshot s : all) {
            if (keep.contains(s.file())) continue;
            try { Files.deleteIfExists(s.file()); } catch (IOException e) { LoggerHandler.error(e); }
        }
    }
    //endregion

    //region Reading them
    /// Every copy for you, newest first (FOE+'s older stats.backup-*.json files too).
    public static List<Snapshot> list() {
        UUID uuid = uuid();
        Path dir = folder(uuid);
        List<Snapshot> out = new ArrayList<>(dir == null ? List.of() : read(dir, true));
        Path own = DataFileHandler.instance().userDir(uuid);
        if (own != null && Files.isDirectory(own)) {
            try (Stream<Path> files = Files.list(own)) {
                files.forEach(f -> {
                    Matcher m = OLD_BACKUP.matcher(f.getFileName().toString());
                    if (m.matches()) out.add(withTotals(f, Long.parseLong(m.group(1)), "backup"));
                });
            } catch (IOException e) {
                LoggerHandler.error(e);
            }
        }
        out.sort((a, b) -> Long.compare(b.at(), a.at()));
        return out;
    }

    /// The copy taken just before the last import, or null when there's none.
    public static Snapshot lastImport() {
        for (Snapshot s : list()) if (s.beforeImport()) return s;
        return null;
    }

    private static List<Snapshot> read(Path dir, boolean totals) {
        List<Snapshot> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> files = Files.list(dir)) {
            files.forEach(f -> {
                Matcher m = NAME.matcher(f.getFileName().toString());
                if (!m.matches()) return;
                long at = Long.parseLong(m.group(1));
                out.add(totals ? withTotals(f, at, m.group(2)) : new Snapshot(f, at, m.group(2), -1, -1));
            });
        } catch (IOException e) {
            LoggerHandler.error(e);
        }
        out.sort((a, b) -> Long.compare(b.at(), a.at()));
        return out;
    }

    private static Snapshot withTotals(Path f, long at, String why) {
        int fish = -1, pets = -1;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
            if (o.has("fishTotal")) fish = o.get("fishTotal").getAsInt();
            if (o.has("petTotal")) pets = o.get("petTotal").getAsInt();
        } catch (Exception e) {
            // unreadable: listed without its totals
        }
        return new Snapshot(f, at, why, fish, pets);
    }
    //endregion

    //region Bringing one back
    /// Puts this copy's stats in place of yours (yours are copied first, `why`). True when it worked.
    public static boolean restore(Snapshot s, String why) {
        try {
            String json = Files.readString(s.file());
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (!o.has("fishTotal")) return false;
            take(why);
            UUID uuid = uuid();
            if (uuid != null) o.addProperty("uuid", uuid.toString());
            DataFileHandler.instance().load(DataModels.DataModelType.STATS_DATA, o.toString());
            StatsDataHandler.instance().markChanged();
            // the restored numbers are the new start: a copy of them now, and the half-hourly copies go on from them
            take(AUTO);
            lastAutoAt = System.currentTimeMillis();
            return true;
        } catch (Exception e) {
            LoggerHandler.error(e);
            return false;
        }
    }

    /// Undoes the last import: the stats as they were just before it. True when it worked.
    public static boolean undoLastImport() {
        Snapshot s = lastImport();
        if (s == null) return false;
        if (!restore(s, BEFORE_UNDO)) return false;
        // once undone, it's no longer "the last import" (a second undo would put the import back)
        try {
            Path done = s.file().resolveSibling(s.file().getFileName().toString().replace("-" + s.why() + ".json", "-undone.json"));
            Files.move(s.file(), done);
        } catch (IOException e) {
            LoggerHandler.error(e);
        }
        return true;
    }
    //endregion
}
