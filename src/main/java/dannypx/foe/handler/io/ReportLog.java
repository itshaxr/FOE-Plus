package dannypx.foe.handler.io;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * The game's log, for a bug report: its start and its end, without what's nobody else's business. Private messages, staff
 * and crew chat, the name you have on your computer, internet addresses, e-mail addresses and keys are taken out of it.
 * What's left is what the player sees before it's sent, and just that is sent.
 */
public final class ReportLog {
    private ReportLog() {}

    /// The log as it goes out, line by line, and what was taken out of it (words for the page).
    public record Ready(List<String> lines, String taken) {
        public String text() { return String.join("\n", lines); }
    }

    /// How much of it goes (characters): its start says what the game runs on, its end what just happened.
    private static final int START = 90_000, END = 330_000, CRASH = 60_000, BEFORE = 110_000;
    private static final long WEEK = 7L * 24L * 3_600_000L;

    //region What's taken out
    /// After the line's own time and the [CHAT] in front: a private message, staff chat, crew chat.
    private static final Pattern CHAT = Pattern.compile("^(.*?\\[CHAT\\]\\s*(?:\\[\\d{1,2}:\\d{2}(?::\\d{2})?\\s?(?:[AP]M)?\\]\\s*)?)(.*)$"),
            PRIVATE = Pattern.compile("^[^\\p{L}\\p{N}\\[]*(?:From|To)\\s.{1,48}?\u00bb.*|^.{1,40}\\swhispers(?: to you)?:.*|^You whisper to .*"),
            STAFF = Pattern.compile("^[^\\p{L}\\p{N}\\[]*\\[?STAFF(?: CHAT)?\\]?\\s.*", Pattern.CASE_INSENSITIVE),
            CREW = Pattern.compile("^[^\\p{L}\\p{N}\\[]*\\[?CREW CHAT\\]?\\s.*", Pattern.CASE_INSENSITIVE),
            TYPED = Pattern.compile("(?i).*(?:command|sen[dt]|sending|typed)\\b.{0,30}/?\\b(?:msg|tell|w|whisper|dm|pm|r|reply|sc|staffchat|cc|crewchat)\\s.+");
    private static final Pattern HEAD = Pattern.compile("^(?:\\[[^\\]]{1,60}\\]\\s*){1,2}"),
            FOLDER = Pattern.compile("(?i)([\\\\/]+(?:Users|home)[\\\\/]+)(?!Public[\\\\/]|\\(taken out\\))[^\\\\/\\s\"'<>|:*?]+"),
            MAIL = Pattern.compile("[\\w.+-]{1,64}@[\\w-]{1,63}(?:\\.[\\w-]{1,24})*\\.[a-zA-Z]{2,12}(?![\\w/.+-]*\\d)"),
            IP4 = Pattern.compile("(?<![\\w.])(?:(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)\\.){3}(?:25[0-5]|2[0-4]\\d|1?\\d?\\d)(?![\\w.]\\d|\\d)"),
            IP6 = Pattern.compile("(?i)(?<![\\w:.])(?:[0-9a-f]{1,4}:){4,7}[0-9a-f]{1,4}(?![\\w:])|(?<![\\w:.])(?:[0-9a-f]{1,4}:){2,6}(?::[0-9a-f]{1,4}){1,5}(?![\\w:])"),
            HOOK = Pattern.compile("(?i)https?://\\S*discord\\S*/api/webhooks/\\S+"),
            JWT = Pattern.compile("eyJ[\\w-]{8,}(?:\\.[\\w-]+){1,3}"),
            KEY = Pattern.compile("(?i)((?:--)?(?:access[_ -]?token|client[_ -]?token|session ?id(?: is)?|client[_ -]?secret|api[_ -]?key|password|passwd|bearer)\\b[\"']?\\s*[:=,\\s]\\s*[\"']?)(?!is\\b|\\(taken out\\))[^\\s\"',]{6,}");
    /// What a line about versions has in it: four numbers with dots there aren't an address.
    private static final Pattern VERSION = Pattern.compile("(?i)version|driver|build|fabric|loader|mod\\b|\\bv\\d|opengl|vulkan|jvm|java");
    private static final String OUT = "(taken out)";
    /// Names so many computers have that taking the word out everywhere would only spoil the log.
    private static final List<String> PLAIN = List.of("user", "users", "admin", "administrator", "owner", "home", "minecraft", "player", "default", "guest", "root", "windows", "desktop", "gamer", "game", "fish", "main", "test", "info", "server", "client");

    /// Takes it all out. `user` and `home`: the name and folder on this computer; `player`: the name in the game (it stays).
    public static Ready clean(List<String> lines, String user, String home, String player) {
        List<String> out = new ArrayList<>(lines.size());
        int privates = 0, staff = 0, crew = 0, names = 0, addresses = 0, keys = 0;
        boolean wasOut = false;
        String folder = home == null || home.length() < 4 ? null : home.replace('\\', '/');
        Pattern inFolder = folder == null ? null : Pattern.compile("(?i)" + String.join("[\\\\/]+", Stream.of(folder.split("/+")).map(Pattern::quote).toList()) + "(?![\\w])");
        Pattern word = user == null || user.length() < 4 || user.equalsIgnoreCase(player) || PLAIN.contains(user.toLowerCase(Locale.ROOT)) ? null
                : Pattern.compile("(?<![\\p{L}\\p{N}_])" + Pattern.quote(user) + "(?![\\p{L}\\p{N}_])");
        for (String raw : lines) {
            String s = raw.indexOf('\r') < 0 ? raw : raw.replace("\r", "");
            Matcher chat = CHAT.matcher(s);
            String gone = null;
            if (chat.matches()) {
                String said = chat.group(2);
                if (PRIVATE.matcher(said).matches()) { gone = "private"; privates++; }
                else if (STAFF.matcher(said).matches()) { gone = "staff"; staff++; }
                else if (CREW.matcher(said).matches()) { gone = "crew"; crew++; }
            } else if (wasOut && !s.startsWith("[")) continue;     // (the rest of a message of more lines)
            else if (TYPED.matcher(s).matches()) { gone = "private"; privates++; }
            if (gone != null) {
                Matcher head = HEAD.matcher(s);
                out.add((head.find() ? head.group().strip() + " " : "") + "(" + gone + " message taken out)");
                wasOut = true;
                continue;
            }
            wasOut = false;
            int[] n = {0};
            if (inFolder != null) s = swap(inFolder, s, n, m -> m.group().substring(0, Math.max(m.group().lastIndexOf('/'), m.group().lastIndexOf('\\')) + 1) + OUT);
            s = swap(FOLDER, s, n, m -> m.group(1) + OUT);
            if (word != null) s = swap(word, s, n, m -> OUT);
            names += n[0];
            n[0] = 0;
            s = swap(HOOK, s, n, m -> OUT);
            s = swap(JWT, s, n, m -> OUT);
            s = swap(KEY, s, n, m -> m.group(1) + OUT);
            keys += n[0];
            n[0] = 0;
            s = swap(MAIL, s, n, m -> OUT);
            if (!VERSION.matcher(s).find()) s = swap(IP4, s, n, m -> m.group().startsWith("127.") || m.group().equals("0.0.0.0") ? null : OUT);
            s = swap(IP6, s, n, m -> OUT);
            addresses += n[0];
            out.add(s);
        }
        List<String> said = new ArrayList<>();
        if (privates > 0) said.add(privates + " private");
        if (staff > 0) said.add(staff + " staff");
        if (crew > 0) said.add(crew + " crew");
        List<String> all = new ArrayList<>();
        if (!said.isEmpty()) all.add(String.join(", ", said) + (privates + staff + crew == 1 ? " message" : " messages"));
        if (names > 0) all.add("your PC username (" + names + "x)");
        if (addresses > 0) all.add(addresses + (addresses == 1 ? " address" : " addresses"));
        if (keys > 0) all.add(keys + (keys == 1 ? " key" : " keys"));
        return new Ready(out, all.isEmpty() ? "Nothing private was found in it" : "Taken out: " + String.join(", ", all));
    }

    private interface Swap { String to(Matcher m); }

    private static String swap(Pattern p, String s, int[] n, Swap to) {
        Matcher m = p.matcher(s);
        if (!m.find()) return s;
        StringBuilder b = new StringBuilder();
        do {
            String t = to.to(m);
            if (t != null) n[0]++;
            m.appendReplacement(b, Matcher.quoteReplacement(t == null ? m.group() : t));
        } while (m.find());
        return m.appendTail(b).toString();
    }
    //endregion

    //region Reading it
    /// This game's log, cleaned; for a crash also the crash report and the end of the log it happened in. Not on the game's
    /// own thread: it reads files.
    public static Ready read(boolean crash) throws IOException {
        Path game = FabricLoader.getInstance().getGameDir(), logs = game.resolve("logs");
        List<String> all = new ArrayList<>();
        if (crash) {
            Path report = newest(game.resolve("crash-reports"), CRASHES);
            if (report != null) {
                all.add("===== " + report.getFileName() + " =====");
                all.addAll(part(report, CRASH, 0));
            }
            Path before = newest(logs, PACKED);
            if (before != null) {
                all.add("===== the log before this one (" + before.getFileName() + "), its end =====");
                all.addAll(endOfPacked(before, BEFORE));
            }
            all.add("===== this game's log =====");
        }
        Path now = logs.resolve("latest.log");
        if (Files.exists(now)) all.addAll(part(now, START, END));
        else all.add("(there is no log)");
        return clean(all, System.getProperty("user.name"), System.getProperty("user.home"), Minecraft.getInstance().getUser().getName());
    }

    /// Whether the game crashed this last week, by its crash reports.
    public static boolean crashed() {
        return newest(FabricLoader.getInstance().getGameDir().resolve("crash-reports"), CRASHES) != null;
    }

    private static final Pattern CRASHES = Pattern.compile("crash-.*\\.txt"), PACKED = Pattern.compile("\\d{4}-\\d{2}-\\d{2}-\\d+\\.log\\.gz");

    /// The newest of this last week with such a name.
    private static Path newest(Path folder, Pattern name) {
        if (!Files.isDirectory(folder)) return null;
        try (Stream<Path> in = Files.list(folder)) {
            Path best = null;
            long at = System.currentTimeMillis() - WEEK;
            for (Path p : (Iterable<Path>) in::iterator) {
                if (!name.matcher(p.getFileName().toString()).matches()) continue;
                long t = Files.getLastModifiedTime(p).toMillis();
                if (t > at) { at = t; best = p; }
            }
            return best;
        } catch (IOException e) {
            return null;
        }
    }

    /// A file's first `start` and last `end` bytes, in whole lines.
    public static List<String> part(Path file, int start, int end) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(file.toFile(), "r")) {
            long size = f.length();
            if (size <= start + end) return lines(bytes(f, 0, (int) size));
            List<String> out = new ArrayList<>();
            if (start > 0) {
                out = new ArrayList<>(lines(bytes(f, 0, start)));
                if (!out.isEmpty()) out.removeLast();
            }
            out.add("(" + (size - start - end) / 1024 + " KB left out here)");
            if (end > 0) {
                List<String> last = lines(bytes(f, size - end, end));
                out.addAll(last.subList(Math.min(1, last.size()), last.size()));
            }
            return out;
        }
    }

    private static byte[] bytes(RandomAccessFile f, long at, int n) throws IOException {
        byte[] b = new byte[n];
        f.seek(at);
        int got = 0;
        while (got < n) {
            int r = f.read(b, got, n - got);
            if (r < 0) return java.util.Arrays.copyOf(b, got);
            got += r;
        }
        return b;
    }

    private static List<String> lines(byte[] b) {
        return new String(b, StandardCharsets.UTF_8).lines().toList();
    }

    private static List<String> endOfPacked(Path file, int most) {
        ArrayDeque<String> out = new ArrayDeque<>();
        int size = 0;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(file)), StandardCharsets.UTF_8))) {
            for (String s; (s = r.readLine()) != null; ) {
                out.add(s);
                size += s.length() + 1;
                while (size > most && out.size() > 1) size -= out.removeFirst().length() + 1;
            }
        } catch (IOException e) {
            out.add("(the rest of it couldn't be read)");
        }
        return new ArrayList<>(out);
    }

    /// Your mods, one a line, without the parts that come inside another.
    public static String mods() {
        List<String> out = new ArrayList<>();
        for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
            if (m.getContainingMod().isPresent()) continue;
            var d = m.getMetadata();
            out.add(d.getName() + " " + d.getVersion().getFriendlyString() + " (" + d.getId() + ")");
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return String.join("\n", out);
    }
    //endregion
}
