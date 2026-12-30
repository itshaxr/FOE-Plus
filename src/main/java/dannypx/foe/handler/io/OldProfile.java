package dannypx.foe.handler.io;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dannypx.foe.FishOnMCExtras;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;

/**
 * A new Minecraft profile (26.3, say) starts with everything FOE+ had in the one you played before: stats, HUDs, layout,
 * colors, sounds, settings, keybinds, prices, friends. It's all in FOE+'s own config folder, so that folder is copied, as
 * the game starts and before any of it is read ({@link dannypx.foe.config.Configs}). The other profile is only ever read.
 * The title screen says so once (WelcomeBackScreen), and O → Settings → Other Profiles changes over to another, or to
 * nothing, at the next start; what was here is kept beside it. What was done is noted in config/foeplus_profile.json.
 */
public final class OldProfile {
    private static final String FRESH = "fresh";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    /// Not worth taking along, or only true where it is.
    private static final Pattern LEFT = Pattern.compile("(item_dump|tooltip_dump|minigame_dump).*|minigame_glyphs|memory|last_minecraft\\.txt");
    /// The line the loader starts its log with.
    private static final Pattern LOADING = Pattern.compile("Loading Minecraft (\\d[\\w.\\-]*)");
    /// A Minecraft version in a profile's name.
    private static final Pattern IN_NAME = Pattern.compile("(?<![\\d.])(1\\.\\d{1,2}(?:\\.\\d{1,2})?|2\\d\\.\\d{1,2}(?:\\.\\d{1,2})?)(?![\\d])");
    private static Note note;

    private OldProfile() {
    }

    private static Path config() {
        return FabricLoader.getInstance().getConfigDir();
    }

    private static Path own() {
        return config().resolve(FishOnMCExtras.MOD_ID);
    }

    private static Path noteFile() {
        return config().resolve("foeplus_profile.json");
    }

    /// As the game starts, before any of FOE+'s files is read.
    public static void before() {
        try {
            note = read();
            if (note.next != null) {
                changeOver();
            } else if (isNew(own())) {
                bringOver();
            }

            Files.createDirectories(own());
            Files.writeString(own().resolve("last_minecraft.txt"), String.valueOf(FishOnMCExtras.getMinecraftVersion()));
        } catch (Exception | LinkageError e) {
            FishOnMCExtras.LOGGER.error("[FOE+] Other profiles: {}", e.toString());
            if (note == null) {
                note = new Note();
            }
        }
    }

    /// FOE+ has never run there.
    static boolean isNew(Path folder) {
        return !Files.exists(folder.resolve("main_config.json"))
            && !Files.exists(folder.resolve("hud_config.json"))
            && !Files.isDirectory(folder.resolve("data"));
    }

    /// Everything from the profile you played last.
    private static void bringOver() throws IOException {
        long t = System.currentTimeMillis();
        List<Profile> all = find();
        Optional<Profile> best = best(all);
        FishOnMCExtras.LOGGER.info("[FOE+] New profile: found {} with FOE+ in {} ms{}", all.size(), System.currentTimeMillis() - t, best.map(p -> ", using " + p.game()).orElse(""));
        if (best.isEmpty()) return;
        copy(best.get().folder(), own());
        keepLayout();
        remember(best.get(), false);
        save();
    }

    /// What was picked under Other Profiles the last time. If it can't be done, everything goes back as it was.
    private static void changeOver() throws IOException {
        String next = note.next;
        note.next = null;
        save();
        Path was = null;
        if (Files.isDirectory(own())) {
            was = beside();
            Files.move(own(), was);
        }

        try {
            if (next.equals(FRESH)) {
                note = new Note();
                note.fresh = true;
            } else {
                Profile p = profile(Path.of(next));
                if (p == null) {
                    throw new IOException("no FOE+ in " + next);
                }

                copy(p.folder(), own());
                keepLayout();
                remember(p, true);
            }

            save();
            FishOnMCExtras.LOGGER.info("[FOE+] Changed over to {}; what was here is in {}", next, was);
        } catch (IOException | RuntimeException e) {
            if (was != null) {
                delete(own());
                Files.move(was, own());
            }

            throw e;
        }
    }

    /// The HUDs that came along stay where they are: the tidy layout a first join sets out is for people without one.
    private static void keepLayout() throws IOException {
        Path done = own().resolve("first_layout_done");
        if (!Files.exists(done)) {
            Files.writeString(done, "These HUDs came from another profile, so they stay where they are.\n");
        }
    }

    /// Where what a profile had goes when something else takes its place.
    private static Path beside() {
        return config().resolve("foeplus_before_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")));
    }

    private static void remember(Profile p, boolean seen) {
        note = new Note();
        note.from = p.game().toString();
        note.name = p.name();
        note.minecraft = p.minecraft();
        note.fish = p.fish();
        note.pets = p.pets();
        note.gigantic = p.gigantic();
        note.played = p.played();
        note.seen = seen;
    }

    /// All of it goes beside the folder first and takes its place in one go, so nothing is ever half there.
    static void copy(Path from, Path to) throws IOException {
        Path coming = to.resolveSibling("foeplus_coming");

        try {
            copy(from, to, coming);
        } finally {
            delete(coming);
        }
    }

    private static void copy(final Path from, Path to, final Path coming) throws IOException {
        delete(coming);
        Files.createDirectories(coming);
        Files.walkFileTree(from, new SimpleFileVisitor<Path>() {
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes a) throws IOException {
                if (!dir.equals(from) && dir.getParent().equals(from) && LEFT.matcher(dir.getFileName().toString()).matches()) {
                    return FileVisitResult.SKIP_SUBTREE;
                } else {
                    Files.createDirectories(coming.resolve(from.relativize(dir).toString()));
                    return FileVisitResult.CONTINUE;
                }
            }

            public FileVisitResult visitFile(Path file, BasicFileAttributes a) throws IOException {
                if (file.getParent().equals(from) && LEFT.matcher(file.getFileName().toString()).matches()) {
                    return FileVisitResult.CONTINUE;
                } else if (!Files.exists(file)) {
                    // (a link to nothing)
                    return FileVisitResult.CONTINUE;
                } else {
                    Path at = coming.resolve(from.relativize(file).toString());

                    try {
                        one(file, at);
                    } catch (IOException e) {
                        return visitFileFailed(file, e);
                    }

                    return FileVisitResult.CONTINUE;
                }
            }

            /// Settings and stats come whole or not at all; one sound or picture that can't be read doesn't stop the rest.
            public FileVisitResult visitFileFailed(Path file, IOException e) throws IOException {
                if (file.getFileName().toString().endsWith(".json")) {
                    throw e;
                } else {
                    FishOnMCExtras.LOGGER.warn("[FOE+] Other profiles: left out {}: {}", file, e.toString());
                    return FileVisitResult.CONTINUE;
                }
            }
        });

        try (Stream<Path> in = Files.isDirectory(to) ? Files.list(to) : Stream.empty()) {
            if (in.findAny().isPresent()) {
                Files.move(to, beside());
            }
        }

        delete(to);
        Files.move(coming, to);
    }

    /// Again after a moment if it's busy: the old game may be saving it right now.
    private static void one(Path file, Path at) throws IOException {
        for (int i = 0; ; i++) {
            try {
                Files.copy(file, at, StandardCopyOption.REPLACE_EXISTING);
                if (!at.toFile().canWrite()) {
                    at.toFile().setWritable(true);
                }

                return;
            } catch (IOException e) {
                if (i == 3) {
                    throw e;
                }

                try {
                    Thread.sleep(150L);
                } catch (InterruptedException stop) {
                    throw e;
                }
            }
        }
    }

    private static void delete(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> all = Files.walk(dir)) {
            for (Path p : all.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }

    /// Every other profile with FOE+ in it, in any launcher, the last played first.
    public static List<Profile> find() {
        Path here = FabricLoader.getInstance().getGameDir().toAbsolutePath().normalize();
        String home = System.getProperty("user.home");
        String appData = System.getenv("APPDATA");
        String local = System.getenv("LOCALAPPDATA");
        Set<Path> games = new HashSet<>();
        List<Profile> out = new ArrayList<>();
        Consumer<Path> look = game -> {
            try {
                Path real = game.toRealPath();
                if (!games.add(real) || Files.isSameFile(real, here)) {
                    return;
                }

                Path theirs = game.resolve("config").resolve(FishOnMCExtras.MOD_ID);
                if (Files.isDirectory(own()) && Files.isDirectory(theirs) && Files.isSameFile(theirs, own())) {
                    return;
                }

                Profile p = profile(game);
                if (p != null) {
                    out.add(p);
                }
            } catch (IOException | RuntimeException e) {
            }
        };

        for (Path game : FoerStatsImporter.candidateGameDirs(here, home, appData)) {
            if (Files.isDirectory(game.resolve("config"))) {
                look.accept(game);
            }
        }

        for (Path base : FoerStatsImporter.launcherBases(home, appData, local, here)) {
            FoerStatsImporter.gameFolders(base, 6, new int[1], look);
        }

        out.sort(Comparator.comparingLong(Profile::played).reversed());
        return out;
    }

    /// The last played, of the ones with about as many fish as the most: a profile made to try something isn't the one.
    static Optional<Profile> best(List<Profile> all) {
        int most = all.stream().mapToInt(Profile::fish).max().orElse(-1);
        return all.stream().filter(p -> most <= 0 || p.fish() >= most * 0.9).max(Comparator.comparingLong(Profile::played));
    }

    /// What's in that game folder, or null when FOE+ isn't.
    public static Profile profile(Path game) {
        Path folder = game.resolve("config").resolve(FishOnMCExtras.MOD_ID);
        if (!Files.isDirectory(folder) || isNew(folder)) return null;
        int fish = -1;
        int pets = 0;
        int gigantic = 0;
        long played = Math.max(changed(game.resolve("logs").resolve("latest.log")), changed(folder.resolve("main_config.json")));
        String me = uuid();
        Path stats = me == null ? null : folder.resolve("data").resolve(me).resolve("stats.json");
        if (stats != null && Files.isRegularFile(stats)) {
            played = Math.max(played, changed(stats));

            try {
                JsonObject j = JsonParser.parseString(Files.readString(stats)).getAsJsonObject();
                fish = j.has("fishTotal") ? j.get("fishTotal").getAsInt() : 0;
                pets = j.has("petTotal") ? j.get("petTotal").getAsInt() : 0;
                gigantic = j.getAsJsonObject("fishData").getAsJsonObject("size").getAsJsonObject("gigantic").get("amount").getAsInt();
            } catch (Exception e) {
                // (stats that can't be read: as if it had none)
            }
        }

        String name = name(game);
        return new Profile(game, name, minecraft(game, folder, name), fish, pets, gigantic, played);
    }

    /// What the launcher calls it.
    static String name(Path game) {
        String n = String.valueOf(game.getFileName());
        if (!n.equals(".minecraft") && !n.equals("minecraft")) {
            return n;
        } else {
            // (Prism and the like: instances/<name>/.minecraft)
            Path up = game.getParent();
            boolean instance = up != null && up.getParent() != null && String.valueOf(up.getParent().getFileName()).toLowerCase(Locale.ROOT).endsWith("instances");
            return instance ? String.valueOf(up.getFileName()) : "Minecraft Launcher";
        }
    }

    /// Its Minecraft version: FOE+'s own note, its log, or its name; or null.
    static String minecraft(Path game, Path folder, String name) {
        try {
            Path mine = folder.resolve("last_minecraft.txt");
            if (Files.isRegularFile(mine)) {
                String v = Files.readString(mine).trim();
                if (v.matches("\\d[\\w.\\-]*")) {
                    return v;
                }
            }

            Path log = game.resolve("logs").resolve("latest.log");
            if (Files.isRegularFile(log)) {
                try (BufferedReader in = Files.newBufferedReader(log, StandardCharsets.ISO_8859_1)) {
                    String l;
                    for (int i = 0; i < 40 && (l = in.readLine()) != null; i++) {
                        Matcher m = LOADING.matcher(l);
                        if (m.find()) {
                            return m.group(1);
                        }
                    }
                }
            }
        } catch (IOException e) {
        }

        Matcher m = IN_NAME.matcher(name);
        return m.find() ? m.group(1) : null;
    }

    private static long changed(Path file) {
        try {
            return Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toMillis() : 0L;
        } catch (IOException e) {
            return 0L;
        }
    }

    /// Your account: there's no player yet, so it's read from how the launcher started the game.
    private static String uuid() {
        String[] args = FabricLoader.getInstance().getLaunchArguments(false);

        for (int i = 0; i + 1 < args.length; i++) {
            if (args[i].equals("--uuid")) {
                String u = args[i + 1].replace("-", "");
                if (u.matches("[0-9a-fA-F]{32}")) {
                    return u.toLowerCase(Locale.ROOT).replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5");
                }
            }
        }

        return null;
    }

    /// What was brought over and hasn't been told yet, or null.
    public static Profile news() {
        return note == null || note.seen || note.from == null ? null : new Profile(Path.of(note.from), note.name, note.minecraft, note.fish, note.pets, note.gigantic, note.played);
    }

    public static void seen() {
        note.seen = true;
        save();
    }

    /// You chose to start with nothing: old stats aren't to be found and brought in either.
    public static boolean fresh() {
        return note != null && note.fresh;
    }

    /// At the next start, change over to that game folder's (null: to nothing).
    public static void next(Path game) {
        note.next = game == null ? FRESH : game.toString();
        note.seen = true;
        save();
    }

    public static void cancelNext() {
        note.next = null;
        save();
    }

    /// Whether it changes over to something as the game next starts.
    public static boolean waiting() {
        return note != null && note.next != null;
    }

    /// Whether this is what it changes over to next.
    public static boolean isNext(Path game) {
        return note != null && note.next != null && note.next.equals(game == null ? FRESH : game.toString());
    }

    private static Note read() {
        try {
            if (Files.isRegularFile(noteFile())) {
                Note n = GSON.fromJson(Files.readString(noteFile()), Note.class);
                if (n != null) {
                    return n;
                }
            }
        } catch (Exception e) {
        }

        return new Note();
    }

    private static void save() {
        try {
            Files.writeString(noteFile(), GSON.toJson(note));
        } catch (IOException e) {
            FishOnMCExtras.LOGGER.error("[FOE+] Other profiles: {}", e.toString());
        }
    }

    /// What was done here, and what's to be done.
    private static final class Note {
        String from;
        String name;
        String minecraft;
        int fish = -1;
        int pets;
        int gigantic;
        long played;
        boolean seen = true;
        boolean fresh = false;
        String next;
    }

    /// A profile with FOE+ in it. Fish is -1 when it has no stats of yours.
    public record Profile(Path game, String name, String minecraft, int fish, int pets, int gigantic, long played) {
        public Path folder() {
            return game.resolve("config").resolve(FishOnMCExtras.MOD_ID);
        }
    }
}
