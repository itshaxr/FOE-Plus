package dannypx.foe.handler.logic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.helper.Safe;
import dannypx.foe.helper.WholeFile;
import dannypx.foe.screens.element.hud.EventsPanelElement;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When the last Blooming Oasis, Gold Rush, Fish Frenzy, Fabled event, storms and rainbow were. They start for everyone at once, so everybody's FOE+ tells
 * a small service of FOE+'s own (its code is in reports/ in the repository) when it sees one: which event, how long ago, and
 * a frenzy's place, nothing else. The service counts one once enough players say the same, and everybody asks it now and
 * then. What others say is only ever a time to show: it never starts an event, an alert, a sound or a count here.
 */
public final class LastEvents {
    private LastEvents() {}

    private static final long MIN = 60_000L;

    public enum Kind {
        OASIS("oasis", "Blooming Oasis", 15 * MIN, 15 * MIN + 30_000L, 16 * MIN, 13 * MIN), GOLD("gold", "Gold Rush", 15 * MIN, 15 * MIN + 30_000L, 16 * MIN, 13 * MIN),
        FRENZY("frenzy", "Fish Frenzy", 60 * MIN, 60 * MIN, 60 * MIN, 57 * MIN),
        /// (until it's caught. The server says itself how long ago the last one was, so nobody has to tell anyone)
        FABLED(null, "Fabled Event", 0, 0, 12 * 60 * MIN, 5 * MIN),
        // (11 to 22 minutes in the logs, so its end doesn't say when it began)
        STORM("storm", "Thunderstorm", 11 * MIN, 0, 25 * MIN, 10 * MIN), SUPERCELL("supercell", "Supercell", 11 * MIN, 0, 25 * MIN, 10 * MIN),
        RAINBOW("rainbow", "Rainbow", 5 * MIN, 5 * MIN + 50_000L, 7 * MIN, 4 * MIN);

        /// Its name for the service, or null: not asked and not told.
        public final String id;
        public final String title;
        /// How long it lasts: at least, usually (0: too different to say) and at most; and how close two starts are the same.
        final long least, usual, most, near;

        Kind(String id, String title, long least, long usual, long most, long near) {
            this.id = id;
            this.title = title;
            this.least = least;
            this.usual = usual;
            this.most = most;
            this.near = near;
        }

        boolean hasPlace() {
            return this == FRENZY || this == FABLED;
        }
    }

    /// The ones the Timers HUD shows.
    private static final Kind[] ON_HUD = {Kind.OASIS, Kind.GOLD, Kind.FRENZY};

    /// How sure a start is: seen starting (or its time left told), worked out from its end, or only that it was on by then.
    static final int ON = 0, FROM_END = 1, EXACT = 2;

    /// `missed`: another could have come and gone since with nobody on.
    record Event(long start, int level, String place, boolean missed) {}

    static final Map<Kind, Event> mine = new EnumMap<>(Kind.class), shared = new EnumMap<>(Kind.class), maybe = new EnumMap<>(Kind.class);

    public static String SERVICE = "https://foe-plus-reports.maxicloudmoy.workers.dev/events";
    /// (the service counts who's on by every ten minutes)
    private static final long EVERY_MS = 9 * MIN, FRESH_MS = 25 * MIN;
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    private record Waiting(Kind kind, Event event, long at) {}

    private static final List<Waiting> toSend = new ArrayList<>();
    /// On the server since, when it last was, when the service last answered, when it's asked next.
    static long onSince = 0L, tickedAt = 0L, answeredAt = 0L;
    private static long askAt = 0L;
    private static boolean busy = false;
    private static final List<Runnable> whenAnswered = new ArrayList<>();

    /// On the server without a break since then (0: not on it now).
    private static long here(long now) {
        return now - tickedAt < 2 * MIN && now >= tickedAt ? onSince : 0L;
    }

    //region What this game sees
    /// A start seen: `left` is the time left when the server says it (-1: it doesn't), `starting`: its announcement.
    static void on(Kind kind, boolean starting, long left, String place, long now) {
        if (left > kind.most) return;
        if (left >= 0 && kind == Kind.FRENZY) see(kind, new Event(now - (kind.most - left), EXACT, place, false), now);
        else see(kind, new Event(now, starting ? EXACT : ON, place, false), now);
    }

    static void ended(Kind kind, String place, long now) {
        // (how long it was isn't known: it was on by then, at least)
        if (kind.usual == 0) see(kind, new Event(now - kind.least, ON, place, false), now);
        else see(kind, new Event(now - kind.usual, FROM_END, place, false), now);
    }

    private static final Pattern STORM = Pattern.compile("^\\W*STORM\\s*[»>]\\s*(?:A|The) (Thunderstorm|Supercell) (?:has|is) (formed|ongoing|active|dissipated|passed|ended)\\b.*", Pattern.CASE_INSENSITIVE),
            RAINBOW = Pattern.compile("^\\W*RAINBOW\\s*[»>]\\s*(?:A|The) Rainbow (?:has|is) (appeared|active|faded|ended)\\b.*", Pattern.CASE_INSENSITIVE),
            FABLED_ON = Pattern.compile("^\\W*FABLED\\s*[»>]\\s*A Fabled Event is active at (.+?)\\.?$", Pattern.CASE_INSENSITIVE),
            FABLED_AGO = Pattern.compile("^\\W*FABLED\\s*[»>]\\s*Last Fabled Event was (.+) ago\\.?$", Pattern.CASE_INSENSITIVE);
    /// When the server last said how long ago the last Fabled event was, or that one's on.
    private static long fabledToldAt = 0L;

    /// A line of the server's own: storms, rainbows and Fabled events (the others come with their time left, from EventTimesHandler).
    static void onChat(String text, long now) {
        Matcher m = STORM.matcher(text);
        if (m.matches()) {
            Kind kind = m.group(1).equalsIgnoreCase("Supercell") ? Kind.SUPERCELL : Kind.STORM;
            switch (m.group(2).toLowerCase(Locale.ROOT)) {
                case "formed" -> on(kind, true, -1, "", now);
                case "ongoing", "active" -> on(kind, false, -1, "", now);
                default -> ended(kind, "", now);
            }
            return;
        }
        m = RAINBOW.matcher(text);
        if (m.matches()) {
            switch (m.group(1).toLowerCase(Locale.ROOT)) {
                case "appeared" -> on(Kind.RAINBOW, true, -1, "", now);
                case "active" -> on(Kind.RAINBOW, false, -1, "", now);
                default -> ended(Kind.RAINBOW, "", now);
            }
            return;
        }
        m = FABLED_ON.matcher(text);
        if (m.matches()) {
            fabledToldAt = now;
            // (one that was on already keeps when it was first seen)
            Event was = mine.get(Kind.FABLED);
            boolean seenStarting = was != null && was.level == EXACT && now - was.start < 2 * 60 * MIN;
            if (was == null || was.level == EXACT && !seenStarting || !was.place.equals(m.group(1))) put(Kind.FABLED, new Event(now, ON, m.group(1), false));
            return;
        }
        m = FABLED_AGO.matcher(text);
        if (!m.matches()) return;
        long ago = EventTimesHandler.parseDuration(m.group(1));
        if (ago < 0) return;
        fabledToldAt = now;
        // (the server counts from its start: the one seen on since is that one, so its place is known)
        Event was = mine.get(Kind.FABLED);
        long start = now - ago;
        String place = was == null ? "" : was.level == EXACT ? Math.abs(was.start - start) < 2 * MIN ? was.place : "" : was.start >= start - MIN ? was.place : "";
        if (was == null || was.level != EXACT || Math.abs(was.start - start) >= 2 * MIN) put(Kind.FABLED, new Event(start, EXACT, place, false));
    }

    /// Its announcement ("Visit the Kenai River to ..."), read by AlertHandler.
    static void fabledStarts(String place, long now) {
        fabledToldAt = now;
        put(Kind.FABLED, new Event(now, EXACT, place, false));
    }

    private static void put(Kind kind, Event e) {
        mine.put(kind, new Event(e.start, e.level, FoeLocations.fromName(e.place) != null ? e.place : "", false));
        save();
    }

    private static boolean same(Kind kind, Event a, Event b) {
        if (!a.place.isEmpty() && !b.place.isEmpty() && !a.place.equals(b.place)) return false;
        return Math.abs(a.start - b.start) < (a.level == ON || b.level == ON ? kind.most + MIN : kind.near);
    }

    private static void see(Kind kind, Event e, long now) {
        Event was = mine.get(kind);
        if (was != null && was.start <= now + MIN && (same(kind, was, e) ? was.level >= e.level : was.start > e.start)) return;
        String place = kind.hasPlace() && FoeLocations.fromName(e.place) != null ? e.place : "";
        e = new Event(e.start, e.level, place, false);
        mine.put(kind, e);
        save();
        if (kind.id == null || !ConnectionHandler.instance().isOnServer() || !Configs.hudConfig.eventsShareTimes.get()) return;
        toSend.removeIf(w -> w.kind == kind);
        // (not everybody in the same second)
        toSend.add(new Waiting(kind, e, now + ThreadLocalRandom.current().nextLong(10_000L)));
    }
    //endregion

    //region The service
    public static void tick() {
        long now = System.currentTimeMillis();
        // (only runs on the server: away for a bit, or the computer asleep, means starting over)
        if (here(now) == 0L) {
            onSince = now;
            askAt = 0L;
        }
        tickedAt = now;
        if (askAt == 0L) askAt = now + 3_000L + ThreadLocalRandom.current().nextLong(5_000L);
        if (busy) return;
        for (Iterator<Waiting> i = toSend.iterator(); i.hasNext(); ) {
            Waiting w = i.next();
            if (w.at > now) continue;
            i.remove();
            if (now - w.event.start > w.kind.most + 4 * MIN) continue;
            JsonObject o = new JsonObject();
            o.addProperty("kind", w.kind.id);
            o.addProperty("ago", Math.max(0L, now - w.event.start));
            o.addProperty("level", w.event.level);
            if (!w.event.place.isEmpty()) o.addProperty("place", w.event.place);
            call(o.toString(), () -> {
                // (once more in a while, if there's nothing newer to say)
                if (toSend.stream().noneMatch(x -> x.kind == w.kind)) toSend.add(new Waiting(w.kind, w.event, System.currentTimeMillis() + 2 * MIN));
            });
            return;
        }
        if (now >= askAt) call(null, null);
    }

    /// Asks (or says) now. `body` null: only asks.
    private static void call(String body, Runnable failed) {
        busy = true;
        askAt = System.currentTimeMillis() + EVERY_MS;
        try {
            // (who isn't on the server, or doesn't take part, isn't counted as someone who would have seen an event)
            boolean counts = ConnectionHandler.instance().isOnServer() && Configs.hudConfig.eventsShareTimes.get();
            HttpRequest.Builder to = HttpRequest.newBuilder(URI.create(SERVICE + (counts ? "" : "?look"))).timeout(Duration.ofSeconds(12))
                    .header("User-Agent", "FOE-Plus/" + FishOnMCExtras.VERSION).header("X-FOE", "1");
            if (body == null) to.GET();
            else to.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
            HTTP.sendAsync(to.build(), HttpResponse.BodyHandlers.ofString()).whenComplete((a, error) -> Minecraft.getInstance().execute(() -> {
                busy = false;
                Safe.run("LastEvents.answer", () -> {
                    boolean good = error == null && a.statusCode() == 200 && answer(a.body(), System.currentTimeMillis());
                    // (told no: saying it again won't help)
                    if (!good && failed != null && (error != null || a.statusCode() >= 500 || a.statusCode() == 404)) failed.run();
                });
                List<Runnable> then = List.copyOf(whenAnswered);
                whenAnswered.clear();
                for (Runnable r : then) Safe.run("LastEvents.then", r);
            }));
        } catch (RuntimeException e) {
            busy = false;
            LoggerHandler.error(e);
        }
    }

    /// What the service said: how long ago each was. Package-private for tests.
    static boolean answer(String json, long now) {
        Map<Kind, Event> sure = new EnumMap<>(Kind.class), unsure = new EnumMap<>(Kind.class);
        try {
            JsonObject events = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("events");
            if (events == null) return false;
            for (Kind k : Kind.values()) for (boolean only : new boolean[]{false, true}) {
                if (k.id == null) continue;
                JsonElement at = events.get(k.id + (only ? "?" : ""));
                if (at == null) continue;
                JsonObject o = at.getAsJsonObject();
                double ago = o.get("ago").getAsDouble();
                if (!(ago >= 0 && ago < 400 * 24 * 60 * (double) MIN)) continue;
                int level = Math.max(ON, Math.min(EXACT, o.get("level").getAsInt()));
                // (only a place of the server's: never any other words)
                FoeLocations.Location l = k == Kind.FRENZY && o.has("place") ? FoeLocations.fromName(o.get("place").getAsString()) : null;
                (only ? unsure : sure).put(k, new Event(now - (long) ago, level, l == null ? "" : FoeLocations.displayName(l), o.has("missed") && o.get("missed").getAsBoolean()));
            }
        } catch (RuntimeException broken) {
            return false;
        }
        shared.clear();
        shared.putAll(sure);
        maybe.clear();
        maybe.putAll(unsure);
        answeredAt = now;
        return true;
    }
    //endregion

    //region What's shown
    /// The newest that's known for sure: your own eyes, or enough players'. Null: none yet.
    static Event last(Kind kind, long now) {
        Event m = mine.get(kind), s = shared.get(kind);
        if (m != null && m.start > now + MIN) m = null;   // (the computer's clock was set back)
        Event e = m == null ? s : s == null ? m : same(kind, m, s) ? (m.level >= s.level ? m : s) : m.start > s.start ? m : s;
        if (e == null) return null;
        String place = !e.place.isEmpty() ? e.place : e == m && s != null && same(kind, m, s) ? s.place : "";
        // you've been on ever since: nothing was missed. Otherwise the service knows, if it has answered lately
        boolean fresh = now - answeredAt < FRESH_MS;
        // (the server says it with every /events, and a new one is announced: told once since you came on is enough)
        if (kind == Kind.FABLED) return new Event(e.start, e.level, place, here(now) == 0L || fabledToldAt < onSince - MIN);
        boolean missed = (here(now) == 0L || onSince > e.start + kind.most) && (!fresh || s == null || (same(kind, e, s) ? s.missed : true));
        return new Event(e.start, e.level, place, missed);
    }

    /// "42m", "2h 10m", "3d 4h".
    static String ago(long ms) {
        long m = Math.max(0L, ms) / MIN, h = m / 60;
        if (m < 1) return "1m";
        if (h < 1) return m + "m";
        if (h < 48) return h + "h" + (m % 60 == 0 ? "" : " " + m % 60 + "m");
        return h / 24 + "d" + (h % 24 == 0 ? "" : " " + h % 24 + "h");
    }

    private static MutableComponent white(String text) {
        return Component.literal(text).withStyle(ChatFormatting.WHITE);
    }

    /// "42m ago at Nile River", "on now". When another could have come since, before you were on: "2h 21m to 8h 56m ago" (you've
    /// been on for 2h 21m without one), on the HUD just "over 2h 21m ago", and "in the last 8h 56m" when you've only just come.
    private static MutableComponent words(Kind kind, Event e, long now, boolean chat) {
        long ms = now - e.start;
        MutableComponent out;
        if (!e.missed && ms < kind.most && ongoing(kind, ms)) out = Component.literal("on now").withStyle(ChatFormatting.GREEN);
        else if (e.missed) {
            long on = here(now) == 0L ? 0L : now - onSince;
            out = white(on < MIN || on >= ms ? "in the last " + ago(ms) : chat ? ago(on) + " to " + ago(ms) + " ago" : "over " + ago(on) + " ago");
        } else out = white((e.level == ON ? "about " : "") + ago(ms) + " ago");
        // (another could have been somewhere else)
        if (kind.hasPlace() && !e.place.isEmpty() && !e.missed) out.append(Component.literal(" at ").withStyle(chat ? ChatFormatting.GRAY : ChatFormatting.DARK_GRAY))
                .append(chat ? FoeLocations.styledName(e.place) : EventsPanelElement.place(e.place));
        return out;
    }

    /// Still on, as far as this game knows (one that ended early isn't "on now").
    private static boolean ongoing(Kind kind, long ms) {
        EventTimesHandler h = EventTimesHandler.instance();
        if (here(System.currentTimeMillis()) == 0L) return ms < kind.least;
        return switch (kind) {
            case OASIS -> h.oasisActive();
            case GOLD -> h.goldRushActive();
            case FRENZY -> h.frenzyActive();
            case FABLED -> AlertHandler.instance().isFabledActive();
            case STORM -> weather(WeatherEventHandler.Kind.THUNDERSTORM);
            case SUPERCELL -> weather(WeatherEventHandler.Kind.SUPERCELL);
            case RAINBOW -> AlertHandler.instance().isRainbowUp();
        };
    }

    private static boolean weather(WeatherEventHandler.Kind kind) {
        return WeatherEventHandler.instance().active().stream().anyMatch(a -> a.kind == kind);
    }

    /// The Timers HUD's lines.
    public static List<Component> hud() {
        long now = System.currentTimeMillis();
        List<Component> out = new ArrayList<>();
        for (Kind k : ON_HUD) {
            Event e = last(k, now);
            out.add(line(k, e == null ? Component.literal("not seen yet").withStyle(ChatFormatting.GRAY) : words(k, e, now, false)));
        }
        return out;
    }

    /// The same made up, for Move HUDs and the HUD Editor.
    public static List<Component> example() {
        long now = System.currentTimeMillis();
        return List.of(line(Kind.OASIS, white("42m ago")), line(Kind.GOLD, white("2h 10m ago")),
                line(Kind.FRENZY, white("1h 5m ago").append(Component.literal(" at ").withStyle(ChatFormatting.DARK_GRAY)).append(EventsPanelElement.place("Nile River"))));
    }

    private static Component line(Kind k, Component value) {
        return Component.empty().append(EventsPanelElement.icon(k)).append(" ").append(Component.literal(k.title + " ").withColor(EventsPanelElement.color(k))).append(value);
    }

    /// /foe last: asked now, and written once there's an answer (or none is coming).
    public static int command() {
        long now = System.currentTimeMillis();
        if (now - answeredAt < 20_000L) say();
        else if (whenAnswered.isEmpty()) {
            whenAnswered.add(LastEvents::say);
            if (!busy) call(null, null);
            if (!busy && !whenAnswered.isEmpty()) {   // (it couldn't even be asked)
                whenAnswered.clear();
                say();
            }
        }
        return 1;
    }

    private static void say() {
        long now = System.currentTimeMillis();
        boolean reached = now - answeredAt < FRESH_MS;
        MutableComponent out = FoeChat.prefix().append(Component.literal("How long ago each event last started:").withStyle(ChatFormatting.GRAY));
        boolean missed = false;
        for (Kind k : Kind.values()) {
            Event e = last(k, now), m = maybe.get(k);
            out.append("\n ").append(Component.literal(k.title + ": ").withColor(EventsPanelElement.color(k)))
                    .append(e == null ? Component.literal("not seen yet").withStyle(ChatFormatting.GRAY) : words(k, e, now, true));
            missed |= e != null && e.missed;
            if (reached && m != null && (e == null || m.start > e.start && !same(k, e, m)))
                out.append(Component.literal(" (maybe " + ago(now - m.start) + " ago: not enough players saw it)").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (!reached) out.append(Component.literal("\n Only what you saw yourself: the times everyone shares can't be reached right now.").withStyle(ChatFormatting.GRAY));
        else if (missed) out.append(Component.literal("\n No exact time: nobody with FOE+ was on for part of it, and one could have come then.").withStyle(ChatFormatting.GRAY));
        FoeChat.send(out);
    }
    //endregion

    //region Kept between games
    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve(FishOnMCExtras.MOD_ID).resolve("last_events.json");
    }

    private static String key(Kind k) {
        return k.name().toLowerCase(Locale.ROOT);
    }

    public static void init() {
        Safe.run("LastEvents.init", () -> {
            if (!Files.exists(file())) return;
            try {
                JsonObject all = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
                for (Kind k : Kind.values()) if (all.has(key(k))) {
                    JsonObject o = all.getAsJsonObject(key(k));
                    mine.put(k, new Event(o.get("start").getAsLong(), o.get("level").getAsInt(), o.get("place").getAsString(), false));
                }
            } catch (java.io.IOException | RuntimeException e) {
                LoggerHandler.error(e);
            }
        });
    }

    private static void save() {
        JsonObject all = new JsonObject();
        mine.forEach((k, e) -> {
            JsonObject o = new JsonObject();
            o.addProperty("start", e.start);
            o.addProperty("level", e.level);
            o.addProperty("place", e.place);
            all.add(key(k), o);
        });
        Safe.run("LastEvents.save", () -> {
            try {
                Files.createDirectories(file().getParent());
                WholeFile.write(file(), all.toString());
            } catch (java.io.IOException e) {
                LoggerHandler.error(e);
            }
        });
    }
    //endregion
}
