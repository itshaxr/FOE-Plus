package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.fetch.TabOverlayHandler;
import dannypx.foe.helper.FoeLocations;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the server's /events answer:
 * <pre>
 * EVENT TIMES (1/1)
 * Tackle Shop Restock → 3h 11m 20s
 * Cosmetic Store → 20h 11m 20s
 * FISH FRENZY » A Fish Frenzy is active at Cape Cod (23m 44s)
 * </pre>
 * which re-syncs the Tackle Shop and Cosmetic Store timers and tells the Events panel about a
 * Fish Frenzy (they last an hour from the start). FOE+ runs /events quietly now and then (never
 * while a menu is open) and hides that answer; when you run it yourself it shows as usual.
 * A Fish Frenzy announced in chat starts the hour straight away.
 */
public class EventTimesHandler {
    private static EventTimesHandler INSTANCE = new EventTimesHandler();

    public static EventTimesHandler instance() {
        if (INSTANCE == null) INSTANCE = new EventTimesHandler();
        return INSTANCE;
    }

    static final long FRENZY_MS = 60L * 60L * 1000L;
    private static final long REFRESH_MS = 15L * 60L * 1000L;
    private static final long FIRST_CHECK_MS = 2_500L;
    private static final long HIDE_WINDOW_MS = 3_000L;
    /// Blank lines are hidden this much longer after a quiet check (a late answer's padding).
    static final long BLANK_GRACE_MS = 5_000L;

    static final Pattern HEADER = Pattern.compile("^\\s*EVENT TIMES\\s*\\(\\d+/\\d+\\)\\s*$", Pattern.CASE_INSENSITIVE);
    static final Pattern TACKLE = Pattern.compile("^\\s*Tackle Shop Restock\\s*[→>»-]+\\s*(.+?)\\s*$", Pattern.CASE_INSENSITIVE);
    static final Pattern COSMETIC = Pattern.compile("^\\s*Cosmetic Store\\s*[→>»-]+\\s*(.+?)\\s*$", Pattern.CASE_INSENSITIVE);
    /// "FISH FRENZY » A Fish Frenzy is active at Cape Cod (23m 44s)", or a start announcement
    /// naming the place ("... at Hawaii!").
    static final Pattern FRENZY = Pattern.compile("^\\s*FISH FRENZY\\s*[»>]\\s*(.*?)\\bat (?:the )?([A-Z][A-Za-z' ]*?[A-Za-z])\\s*(?:\\(([^)]*)\\))?\\s*[.!]?\\s*$");
    /// "BLOOMING OASIS » ..." with a time left in brackets, when the server gives one.
    static final Pattern OASIS = Pattern.compile("^\\s*BLOOMING OASIS\\s*[»>].*?(?:\\(([^)]*)\\))?\\s*[.!]?\\s*$", Pattern.CASE_INSENSITIVE);
    /// Blooming Oasis lasts 900-960 s (wiki); until we know better, 15 minutes from when it shows.
    static final long OASIS_MS = 15L * 60L * 1000L;
    /// "GOLD RUSH » A Gold Rush has begun! (Base Shard Chance → 1 in 50 25)", or with a time in
    /// brackets in /events.
    static final Pattern GOLD_RUSH = Pattern.compile("^\\s*GOLD RUSH\\s*[»>]\\s*(.*?)\\s*$", Pattern.CASE_INSENSITIVE);
    /// Gold Rush lasts 900-960 s too (wiki): ⚠ on the boss bar, base shard chance 1/50 → 1/25.
    static final long GOLD_RUSH_MS = 15L * 60L * 1000L;
    private static final Pattern BRACKETS = Pattern.compile("\\(([^)]*)\\)");
    /// An event's end line: "... has ended", "The Oasis has retracted.", "... has disappeared".
    private static final Pattern ENDED = Pattern.compile("\\b(ended|over|finished|expired|retracted|disappeared|vanished)\\b", Pattern.CASE_INSENSITIVE);
    static final Pattern EVENT_LINE = Pattern.compile("^\\s*[A-Z][A-Z ]+\\s*»");
    /// Any "FABLED » ..." line: /events lists an active Fabled event as
    /// "FABLED » A Fabled Event is active at Danube River".
    static final Pattern FABLED_LINE = Pattern.compile("^\\s*FABLED\\s*[»>]", Pattern.CASE_INSENSITIVE);
    /// The whole /events answer arrives at once; anything this long after its header is something else.
    static final long ANSWER_MS = 2_000L;
    static final Pattern FRENZY_ANY = Pattern.compile("^\\s*(?:FISH\\s+)?FRENZY\\s*[»>]\\s*(.*?)\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern FRENZY_ON = Pattern.compile("\\b(start|started|starting|begun|began|begins|active|now)\\b", Pattern.CASE_INSENSITIVE);
    static final Pattern FRENZY_OVER = Pattern.compile("^\\s*FISH FRENZY\\s*[»>].*\\b(ended|over|finished)\\b.*$", Pattern.CASE_INSENSITIVE);

    /// An event shown by a symbol on the boss bar that lasts a set time (Blooming Oasis ♣,
    /// Gold Rush ⚠): started by chat, /events or the symbol showing up, ended by the time running
    /// out (when the server gave it) or the symbol going away.
    static final class Timed {
        final String symbol;
        final long guessMs;
        long endsAt = 0L;
        boolean exact = false;
        boolean onBossBar = false;

        Timed(String symbol, long guessMs) {
            this.symbol = symbol;
            this.guessMs = guessMs;
        }

        /// From chat: {@code ms} left (exact), or -1 for "it's on" (our guess unless already known).
        /// When chat last said it's on ("has begun", /events "is active").
        long chatSaidAt = 0L;

        void started(long ms, long now) {
            chatSaidAt = now;
            if (ms >= 0) { endsAt = now + ms; exact = true; }
            else if (endsAt <= now) { endsAt = now + guessMs; exact = false; }
        }

        void ended() {
            endsAt = 0L;
            chatSaidAt = 0L;
            exact = false;
        }

        /// Where the symbol was last seen on the bar.
        String barPlace = "";

        void weather(String weather, long now) { weather(weather, "", now); }

        /// `place`: where you are. The symbol going away only means it's over where it was seen: going to the
        /// hub (whose bar has no event symbols) or another place never ends it ("" = not known, as before).
        void weather(String weather, String place, long now) {
            boolean on = weather != null && weather.contains(symbol);
            String here = place == null ? "" : place;
            if (on && !onBossBar && endsAt <= now) { endsAt = now + guessMs; exact = false; }
            if (on) barPlace = here;
            // the sign going away ends it, unless chat said it's on within its usual length: the bar can drop the sign
            // when the weather changes (a Thunderstorm ending took a Gold Rush's ⚠ with it, and the rush was summed up
            // a minute after it began); chat's "has ended" still ends it at once
            boolean chatSaysOn = chatSaidAt > 0 && now - chatSaidAt < guessMs && endsAt > now;
            if (!on && onBossBar && !chatSaysOn && (here.isEmpty() || barPlace.isEmpty() || here.equalsIgnoreCase(barPlace))) endsAt = 0L;
            onBossBar = on;
        }

        boolean active(long now) {
            return onBossBar || endsAt > now;
        }

        long remaining(long now) {
            return Math.max(0L, endsAt - now);
        }
    }

    private final Timed oasis = new Timed("\u2663", OASIS_MS);
    private final Timed goldRush = new Timed("\u26A0", GOLD_RUSH_MS);
    private String frenzyLocation = "";
    private long frenzyEndsAt = 0L;
    private long joinedAt = 0L, lastCheckAt = 0L, hideUntil = 0L;
    private boolean inOurAnswer = false;
    /// The /events answer being read (ours or one you typed): when its header came (0 = none),
    /// whether it was the whole list ("(1/1)") and whether it listed a Fabled event.
    private long answerAt = 0L;
    private boolean answerWhole = false, answerListsFabled = false, answerListsOasis = false, answerListsGoldRush = false, answerListsStorm = false;

    /// From chat: true when the line is part of our own quiet /events answer (hidden).
    public boolean onGameMessage(net.minecraft.network.chat.Component message) {
        String text = ChatFormatting.stripFormatting(message.getString());
        if (text == null) return false;
        long now = System.currentTimeMillis();
        noteAnswer(text, now);
        LastEvents.onChat(text, now);
        boolean ours = now < hideUntil;
        // The server pads its answer with blank lines (before the header too): they're hidden, or an empty chat line
        // shows every 15 minutes; a few seconds past the window too, for when the server answers late.
        if (text.isBlank() && now < hideUntil + BLANK_GRACE_MS) return true;
        if (HEADER.matcher(text).matches()) {
            inOurAnswer = ours;
            return ours;
        }
        Matcher m = TACKLE.matcher(text);
        if (m.matches()) {
            long ms = parseDuration(m.group(1));
            if (ms >= 0) StoreTimerHandler.instance().syncTackleShop(ms);
            return ours;
        }
        m = COSMETIC.matcher(text);
        if (m.matches()) {
            long ms = parseDuration(m.group(1));
            if (ms >= 0) StoreTimerHandler.instance().syncCosmeticStore(ms);
            return ours;
        }
        // The server writes "FISH FRENZY »" in /events but just "FRENZY »" when one starts or ends
        // ("FRENZY » The Fish Frenzy has ended at Murray River"), so both are read.
        m = FRENZY_ANY.matcher(text);
        if (m.matches()) {
            onFrenzyLine(m.group(1), now);
            return ours && inOurAnswer && !announcement(text);
        }
        m = OASIS.matcher(text);
        if (m.matches()) {
            if (ENDED.matcher(text).find()) {
                oasis.ended();
                LastEvents.ended(LastEvents.Kind.OASIS, "", now);
            } else {
                long left = m.group(1) == null ? -1 : parseDuration(m.group(1));
                oasis.started(left, now);
                LastEvents.on(LastEvents.Kind.OASIS, announcement(text), left, "", now);
            }
            return ours && inOurAnswer && !announcement(text);
        }
        m = GOLD_RUSH.matcher(text);
        if (m.matches()) {
            onGoldRush(m.group(1), now);
            if (ENDED.matcher(text).find()) LastEvents.ended(LastEvents.Kind.GOLD, "", now);
            else LastEvents.on(LastEvents.Kind.GOLD, announcement(text), -1, "", now);
            return ours && inOurAnswer && !announcement(text);
        }
        // Inside our own answer: blank lines, and other event lines ("FABLED » ..."), which are
        // handed to the alerts first since a hidden line never reaches them.
        if (ours && inOurAnswer) {
            if (text.isBlank()) return true;
            // the server's own news that happens to come in the same moment (a mini event's MISSION COMPLETE, a
            // contest) is never part of /events: it always shows
            if (EVENT_LINE.matcher(text).find() && !news(text) && !announcement(text)) {
                AlertHandler.instance().onReceiveMessage(message);
                return true;
            }
        }
        return false;
    }

    /// An event starting or ending ("A Blooming Oasis has appeared!", "The Oasis has retracted.", "A Gold Rush has
    /// begun!"): the server's news, never a line of /events' answer, so it always shows. Package-private for tests.
    static boolean announcement(String text) {
        String l = text.toLowerCase(Locale.ROOT);
        return l.contains("has appeared") || l.contains("retracted") || l.contains("has begun") || l.contains("has started")
                || l.contains("has ended") || l.contains("has faded") || l.contains("is over");
    }

    /// The server's own news, never a line of /events' or /active's answer: a mini event's or the daily missions'
    /// mission update, a pet drop, a rare catch, a reward line ("+ 1x ..."). Package-private for tests.
    static boolean news(String text) {
        String u = text.toUpperCase(Locale.ROOT);
        return u.contains("MINI EVENT") || u.contains("MISSION") || u.contains("PET DROP") || u.contains("RARE CATCH")
                || text.strip().startsWith("+");
    }

    /// The text after "FRENZY »" or "FISH FRENZY »": a frenzy ending, or one on (just started, or listed by /events with
    /// the time left in brackets). The place is found by its name anywhere in the line. Package-private for tests.
    void onFrenzyLine(String body, long now) {
        FoeLocations.Location place = null;
        String lower = body.toLowerCase(Locale.ROOT);
        for (FoeLocations.Location l : FoeLocations.Location.values()) {
            String name = FoeLocations.displayName(l);
            if (name != null && lower.contains(name.toLowerCase(Locale.ROOT))) { place = l; break; }
        }
        String name = place == null ? "" : FoeLocations.displayName(place);
        if (ENDED.matcher(body).find()) {
            // only the frenzy we know of (or any, when the line names no place)
            if (place == null || name.equalsIgnoreCase(frenzyLocation) || frenzyLocation.isEmpty()) {
                LastEvents.ended(LastEvents.Kind.FRENZY, place == null ? frenzyLocation : name, now);
                frenzyEndsAt = 0L;
                frenzyLocation = "";
                // the server said it's over: its stats line now, not after the wait for an event blinking off
                try { EventStats.endedNow(EventStats.Kind.FRENZY); } catch (Throwable ignored) {}
            }
            return;
        }
        if (place == null && !FRENZY_ON.matcher(body).find()) return;
        Matcher time = BRACKETS.matcher(body);
        String left = null;
        while (time.find()) if (parseDuration(time.group(1)) > 0) left = time.group(1);
        String at = place == null ? (frenzyLocation.isEmpty() ? "Unknown" : frenzyLocation) : name;
        onFrenzy(at, left, now);
        // ("is active at ..." with no time says nothing about when it began)
        LastEvents.on(LastEvents.Kind.FRENZY, announcement(body), left == null ? -1 : parseDuration(left), at, now);
    }

    /// A frenzy at {@code location}: with "23m 44s" left as /events says, or the full hour when
    /// it's just been announced. Package-private for tests.
    void onFrenzy(String location, String left, long now) {
        long ms = left == null ? -1 : parseDuration(left);
        boolean same = location.equalsIgnoreCase(frenzyLocation) && frenzyEndsAt > now;
        if (!same) try { EventStats.startedNow(EventStats.Kind.FRENZY); } catch (Throwable ignored) {}
        frenzyLocation = location;
        if (ms >= 0) frenzyEndsAt = now + ms;
        else if (!same) frenzyEndsAt = now + FRENZY_MS;
    }

    /// The text after "GOLD RUSH »": ended, or begun / active (a time in brackets when /events
    /// gives one; "(Base Shard Chance → 1 in 50 25)" isn't a time). Package-private for tests.
    void onGoldRush(String body, long now) {
        if (ENDED.matcher(body).find()) {
            goldRush.ended();
            try { EventStats.endedNow(EventStats.Kind.GOLD_RUSH); } catch (Throwable ignored) {}
            return;
        }
        long ms = -1;
        Matcher b = BRACKETS.matcher(body);
        while (b.find()) {
            long t = parseDuration(b.group(1));
            if (t >= 0) ms = t;
        }
        goldRush.started(ms, now);
        try { EventStats.startedNow(EventStats.Kind.GOLD_RUSH); } catch (Throwable ignored) {}
    }

    /// The boss bar shows ♣ during a Blooming Oasis and ⚠ during a Gold Rush. Package-private for tests.
    void onWeather(String weather, long now) { onWeather(weather, "", now); }

    void onWeather(String weather, String place, long now) {
        oasis.weather(weather, place, now);
        goldRush.weather(weather, place, now);
    }

    /// A Blooming Oasis is on: its ♣ is on the boss bar, or the server said so and its time
    /// isn't up yet.
    public boolean oasisActive() {
        return oasis.active(System.currentTimeMillis());
    }

    /// Time left; {@link #oasisExact()} says whether it came from the server or is the 15 minute guess.
    public long oasisRemainingMs() {
        return oasis.remaining(System.currentTimeMillis());
    }

    public boolean oasisExact() {
        return oasis.exact;
    }

    /// A Gold Rush is on (⚠ on the boss bar, or announced and its time isn't up yet).
    public boolean goldRushActive() {
        return goldRush.active(System.currentTimeMillis());
    }

    public long goldRushRemainingMs() {
        return goldRush.remaining(System.currentTimeMillis());
    }

    public boolean goldRushExact() {
        return goldRush.exact;
    }

    /// FOE+'s own quiet /events answer is coming in now (its lines are hidden).
    public boolean answering() {
        return System.currentTimeMillis() < hideUntil;
    }

    public boolean frenzyActive() {
        return frenzyEndsAt > System.currentTimeMillis();
    }

    public String frenzyLocation() {
        return frenzyLocation;
    }

    public long frenzyRemainingMs() {
        return Math.max(0L, frenzyEndsAt - System.currentTimeMillis());
    }

    private static final Pattern DURATION_PART = Pattern.compile(
            "(\\d+)\\s*(days?|d|hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\\b");

    /// "3h 11m 20s" → ms; "23m 44s", "45s", "1d 2h", "30 minutes", "1 hour 30 minutes" too.
    /// -1 when there's no number. Public for the booster timer.
    public static long parseDuration(String text) {
        Matcher m = DURATION_PART.matcher(text.toLowerCase(Locale.ROOT));
        long ms = 0;
        boolean any = false;
        while (m.find()) {
            any = true;
            long n = Long.parseLong(m.group(1));
            char unit = m.group(2).charAt(0);
            ms += switch (unit) {
                case 'd' -> n * 86_400_000L;
                case 'h' -> n * 3_600_000L;
                case 'm' -> n * 60_000L;
                default -> n * 1_000L;
            };
        }
        return any ? ms : -1;
    }

    private static final Pattern STORM_LINE = Pattern.compile("^[^A-Za-z0-9]*STORM\\s*[»>]");

    /// Package-private for tests: follows an /events answer, whoever ran it.
    void noteAnswer(String text, long now) {
        if (HEADER.matcher(text).matches()) {
            answerAt = now;
            answerWhole = text.replaceAll("\\s", "").contains("(1/1)");
            answerListsFabled = false;
            answerListsOasis = false;
            answerListsGoldRush = false;
            answerListsStorm = false;
        } else if (answerAt > 0L && now - answerAt <= ANSWER_MS) {
            if (FABLED_LINE.matcher(text).find()) answerListsFabled = true;
            if (OASIS.matcher(text).matches()) answerListsOasis = true;
            if (GOLD_RUSH.matcher(text).matches()) answerListsGoldRush = true;
            if (STORM_LINE.matcher(text).find()) answerListsStorm = true;
        }
    }

    /// Package-private for tests: once an /events answer is over, true when it was the whole list
    /// and had no Fabled event in it (so any Fabled event FOE+ still shows is over). Each answer
    /// is only looked at once.
    boolean answerHadNoFabled(long now) {
        if (answerAt == 0L || now - answerAt <= ANSWER_MS) return false;
        boolean none = answerWhole && !answerListsFabled;
        // a Blooming Oasis or Gold Rush the whole list no longer has is over too (one seen when you joined, with
        // no time given, was only a guess and could run on past its end)
        if (answerWhole && !answerListsOasis && !oasis.onBossBar) oasis.ended();
        if (answerWhole && !answerListsGoldRush && !goldRush.onBossBar) goldRush.ended();
        // (and a storm: the server's bar can't be relied on for it)
        if (answerWhole) WeatherEventHandler.instance().answered(answerListsStorm, answerAt, now);
        answerAt = 0L;
        return none;
    }

    /// Quiet /events now and then (only when nothing is open and you haven't just typed).
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        // A Fabled event caught while you were away never says so in chat: /events not listing it is how we know
        // it's over (and an Oasis or Gold Rush it no longer lists). Looked at wherever you are, spawn too: an /events
        // you typed at spawn used to change nothing.
        if (mc.player != null && mc.getConnection() != null) {
            long answeredAt = answerAt;
            if (answerHadNoFabled(now)) AlertHandler.instance().clearFabled(answeredAt);
        }
        if (mc.player == null || mc.getConnection() == null || !TabOverlayHandler.instance().isInInstance()) {
            joinedAt = 0L;
            if (mc.player == null || mc.getConnection() == null) answerAt = 0L;
            return;
        }
        if (joinedAt == 0L) joinedAt = now;
        try {
            String place = WeatherEventHandler.here();
            // mid-teleport (the bar not read yet): nothing is decided
            if (!place.isEmpty()) onWeather(dannypx.foe.handler.fetch.BossEventHandler.instance().weatherIcons(), place, now);
        } catch (RuntimeException e) {
            // no boss bar yet
        }
        if (!Configs.hudConfig.eventsAutoRefresh.get()) return;
        // while an oasis or gold rush is only guessed at (no time from the server), checked more often, so it goes
        // when it ends
        long every = guessing(now) ? GUESS_CHECK_MS : REFRESH_MS;
        long unsure = WeatherEventHandler.instance().unsureFor(now), since = now - lastCheckAt;
        boolean due = lastCheckAt == 0L ? now - joinedAt >= FIRST_CHECK_MS : since >= every
                // the bar and chat don't agree about a storm: asked when that begins, then now and then
                || unsure >= UNSURE_MS && since >= (unsure < since ? UNSURE_AGAIN_MS : UNSURE_EVERY_MS);
        if (!due || !SilentMenuHandler.instance().isQuietForBackgroundCommand()) return;
        lastCheckAt = now;
        hideUntil = now + HIDE_WINDOW_MS;
        SilentMenuHandler.instance().noteBackgroundCommand("events");
        mc.getConnection().sendCommand("events");
    }

    static final long GUESS_CHECK_MS = 3L * 60_000L;
    /// How long they have to disagree before /events is asked; how soon after the last answer; how often while they still do.
    static final long UNSURE_MS = 5_000L, UNSURE_AGAIN_MS = 60_000L, UNSURE_EVERY_MS = 5L * 60_000L;

    private boolean guessing(long now) {
        return (oasis.active(now) && !oasis.exact && !oasis.onBossBar) || (goldRush.active(now) && !goldRush.exact && !goldRush.onBossBar);
    }

    /// The server said to wait: check again after that.
    public void retryIn(long ms) {
        lastCheckAt = System.currentTimeMillis() - REFRESH_MS + ms;
    }
}
