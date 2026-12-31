package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Rain showers, thunderstorms and supercells, for the Events panel.
 *
 * <p>Chat is what counts ("STORM » A thunderstorm has formed!", "RAIN » A rain shower has begun!", "STORM » The
 * Thunderstorm has dissipated!"), and /events, which lists a storm for as long as it's on. The location bar's icon (⚡ for
 * a storm, ☂ for rain) is only a hint: the server leaves it there after a storm is over, and shows the sun in the middle
 * of one. So one chat told us about stays until chat or /events says it's over, whatever the bar shows; the bar's icon
 * alone (you joined in the middle of one) is a guess, and whenever the two don't agree /events is asked quietly
 * ({@link #unsureFor}). The weather is the same at every location, so there's only ever one storm (or one rain shower),
 * wherever you are.
 *
 * <p>How long each kind lasts is learned from ones seen from start to end, and saved; with that
 * the panel counts down ("4:12 left"), until then it counts up ("up 3:12").
 */
public final class WeatherEventHandler {
    public enum Kind {
        // how long each lasts: rain from the wiki (wiki.fishonmc.net, Fishing Events). Storms go on for longer than it says
        // (5 to 11 minutes): 7 thunderstorms seen from start to end took 12:38 to 22:04, a supercell 15:24
        RAIN("Rain Shower", "☂", 0x63B6EC, "+50 Bite Speed", "☂", "RAIN »", "rain shower has begun", 450, 600),
        THUNDERSTORM("Thunderstorm", "⚡", 0xFFFF55, "+100 Bite Speed", "⚡", "STORM »", "thunderstorm has formed", 300, 1_330),
        SUPERCELL("Supercell", "⚡", 0xFCE211, "+150 Bite Speed", "⚡", "STORM »", "supercell has formed", 250, 1_330);

        public final String displayName, icon, description;
        public final int color;
        /// The icon on the location bar while it's on; the chat line's prefix and how a start reads.
        final String barIcon, chatPrefix, startWords;
        /// The shortest and longest it lasts, in ms.
        public final long minMs, maxMs;

        Kind(String displayName, String icon, int color, String description, String barIcon, String chatPrefix, String startWords,
             int minSeconds, int maxSeconds) {
            this.minMs = minSeconds * 1000L;
            this.maxMs = maxSeconds * 1000L;
            this.displayName = displayName;
            this.icon = icon;
            this.color = color;
            this.description = description;
            this.barIcon = barIcon;
            this.chatPrefix = chatPrefix;
            this.startWords = startWords;
        }
    }

    /// One going on: since when, and whether that's its real start (from chat).
    public static final class Active {
        public final Kind kind;
        public final long startedAt;
        public final boolean exactStart;
        long goneAt = 0L;
        /// Named by chat (not only guessed from the bar's icon).
        boolean fromChat = false;
        /// Where its icon was last seen on the bar ("" = not seen yet).
        String barPlace = "";

        Active(Kind kind, long startedAt, boolean exactStart) {
            this.kind = kind;
            this.startedAt = startedAt;
            this.exactStart = exactStart;
        }
    }

    /// Gone from the bar this long means it's over (a teleport's blink is shorter).
    static final long GONE_MS = 5_000L;
    /// This long past the longest one lasts, it's over.
    static final long LATE_MS = 60_000L;
    /// Lengths outside this are a misread, not learned.
    static final long MIN_LEARN_MS = 30_000L, MAX_LEARN_MS = 3 * 60 * 60_000L;

    private static final WeatherEventHandler INSTANCE = new WeatherEventHandler();
    public static WeatherEventHandler instance() { return INSTANCE; }

    /// Where you are now, as the location bar names it ("" before it's read).
    public static String here() {
        try {
            return dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString().replaceAll("[\\uE000-\\uF8FF]", "").trim();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private final List<Active> active = new ArrayList<>();
    final Map<Kind, Long> learned = new EnumMap<>(Kind.class);
    private boolean loaded = false;
    /// Where learned lengths are kept; swappable for tests (null: not saved).
    static java.util.function.Supplier<Path> FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
            .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("weather_events.json");
    static Consumer<String> LOG = s -> {};
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    //region Reading
    /// Everything going on, newest first.
    public synchronized List<Active> active() {
        load();
        List<Active> out = new ArrayList<>(active);
        out.sort((a, b) -> Long.compare(b.startedAt, a.startedAt));
        return out;
    }

    /// Time left at most (it lasts no longer than the longest), when its start was seen; otherwise -1.
    public synchronized long msLeft(Active a, long now) {
        if (!a.exactStart) return -1L;
        return Math.max(0L, a.startedAt + a.kind.maxMs - now);
    }
    //endregion

    /// A storm, or rain, is over (chat, /events or a rainbow said so), but its icon hasn't left the server's bar yet: the
    /// server leaves it there, all through a rainbow at least. Until it's gone, or a new one starts, it means nothing.
    private boolean stormOver = false, rainOver = false;
    /// Since when the bar and what chat said haven't agreed about a storm (0: they do).
    private long unsureSince = 0L;

    private boolean told(boolean storm) {
        for (Active a : active) if (a.fromChat && (a.kind != Kind.RAIN) == storm) return true;
        return false;
    }

    /// The storm or rain that's on but that these icons don't show; null when they do (or there's no weather on them at
    /// all: the hub).
    public synchronized Kind missing(String icons) {
        if (icons == null || icons.isBlank()) return null;
        for (Active a : active) if (a.fromChat && a.kind != Kind.RAIN) return icons.contains(a.kind.barIcon) ? null : a.kind;
        boolean any = icons.contains(Kind.RAIN.barIcon) || icons.contains(Kind.THUNDERSTORM.barIcon) && !stormOver;
        return !any && told(false) ? Kind.RAIN : null;
    }

    /// Those icons without the one of a storm or rain that's over, and without the sun (or the rain) when it's really
    /// storming: what's left to show beside `missing`.
    public synchronized String withoutOver(String icons) {
        if (icons == null) return null;
        String out = icons;
        if (stormOver) out = out.replace(Kind.THUNDERSTORM.barIcon, "");
        if (rainOver) out = out.replace(Kind.RAIN.barIcon, "");
        Kind missing = missing(icons);
        if (missing != null) {
            out = out.replace("\u2600", "");
            if (missing != Kind.RAIN && !told(false)) out = out.replace(Kind.RAIN.barIcon, "");
        }
        return out.equals(icons) ? icons : out.trim();
    }

    /// The icons as they should be.
    public synchronized String icons(String bar) {
        Kind missing = missing(bar);
        return missing == null ? withoutOver(bar) : withoutOver(bar) + missing.barIcon;
    }

    /// How long the bar and chat haven't agreed about a storm, in ms (0: they do): /events knows.
    public synchronized long unsureFor(long now) {
        return unsureSince == 0L ? 0L : Math.max(1L, now - unsureSince);
    }

    /// A whole /events answer that came at `at`: it lists a storm as long as one is on, so without one in it any storm
    /// from before that is over.
    public synchronized void answered(boolean listsStorm, long at, long now) {
        if (listsStorm) return;
        load();
        for (Active a : new ArrayList<>(active)) if (a.kind != Kind.RAIN && a.startedAt < at) end(a, now, false, false);
        if (active.stream().allMatch(a -> a.kind == Kind.RAIN)) stormOver = true;
    }

    //region Chat
    /// "STORM » A Thunderstorm has formed! (+100 Bite Speed)", "STORM » A Supercell has formed!", "STORM » A Thunderstorm
    /// is ongoing (+100 Bite Speed)" (when you join), "STORM » The Supercell has dissipated!", "RAIN » A Rain Shower has
    /// begun!". Rain, thunderstorms and supercells are each their own event with their own timer.
    public synchronized void onChat(String text, long now) {
        if (text == null) return;
        String t = text.strip().replaceAll("^[^A-Za-z0-9]+", "");
        String upper = t.toUpperCase(java.util.Locale.ROOT);
        boolean storm = upper.startsWith("STORM »") || upper.startsWith("STORM >"),
                rain = upper.startsWith("RAIN »") || upper.startsWith("RAIN >");
        if (!storm && !rain) return;
        String lower = t.toLowerCase(java.util.Locale.ROOT);
        Kind named = lower.contains("supercell") ? Kind.SUPERCELL : lower.contains("thunderstorm") ? Kind.THUNDERSTORM
                : lower.contains("rain") && !storm ? Kind.RAIN : null;
        boolean ended = ENDED.matcher(lower).find();
        if (!ended) {
            boolean ongoing = lower.contains("ongoing") || lower.contains("is active");
            if (ongoing || STARTED.matcher(lower).find()) {
                Kind kind = named != null ? named : storm ? Kind.THUNDERSTORM : Kind.RAIN;
                // a new rain shower or storm starting (not one you joined in the middle of): its sound, if picked
                if (start(kind, now, !ongoing) && !ongoing)
                    dannypx.foe.handler.store.NotifySounds.play("weather_" + kind.name().toLowerCase(java.util.Locale.ROOT));
            }
            return;
        }
        // over: the kind it names, or (a line naming none) every one from that source
        for (Active a : new ArrayList<>(active)) {
            boolean match = named != null ? a.kind == named : rain ? a.kind == Kind.RAIN : a.kind != Kind.RAIN;
            // a storm that was only guessed from the bar's icon (it can't tell a thunderstorm from a supercell) ends
            // with any storm's end line: "The Supercell has dissipated!" left a guessed Thunderstorm up
            if (!match && storm && !a.fromChat && a.kind != Kind.RAIN) match = true;
            if (match) end(a, now, true);
        }
        boolean storming = active.stream().anyMatch(a -> a.kind != Kind.RAIN), raining = active.stream().anyMatch(a -> a.kind == Kind.RAIN);
        // (a storm can show the rain's icon too)
        if (storm && !storming) { stormOver = true; if (!raining) rainOver = true; }
        if (rain && !raining) { rainOver = true; if (!storming) stormOver = true; }
    }

    static final java.util.regex.Pattern STARTED = java.util.regex.Pattern.compile("\\b(formed|begun|began|started|arrived|rolled in|appeared)\\b");
    static final java.util.regex.Pattern ENDED = java.util.regex.Pattern.compile("\\b(dissipated|passed|ended|faded|stopped|cleared|over|died down)\\b");

    /// One of each kind at a time; an "is ongoing" line (you joined in the middle) never moves a start already seen.
    /// Returns whether it's a new one (not one already seen).
    private boolean start(Kind kind, long now, boolean exact) {
        load();
        if (kind == Kind.RAIN) rainOver = false;
        else stormOver = false;
        Active same = null;
        for (Active a : active) if (a.kind == kind) same = a;
        if (same != null && (!exact || same.exactStart && now - same.startedAt < 5_000L)) {
            // (only the bar's guess until now)
            same.goneAt = 0L;
            same.fromChat = true;
            return false;
        }
        active.removeIf(a -> a.kind == kind);
        // the bar's guess (it can't tell a thunderstorm from a supercell) gives way to what chat names
        long since = now;
        if (kind != Kind.RAIN) {
            if (!exact) for (Active a : active) if (a.kind != Kind.RAIN && !a.fromChat) since = Math.min(since, a.startedAt);
            active.removeIf(a -> a.kind != Kind.RAIN && !a.fromChat);
        }
        Active a = new Active(kind, since, exact);
        a.fromChat = true;
        active.add(a);
        return true;
    }
    //endregion

    /// A rainbow came: it comes after rain, a thunderstorm or a supercell (a 1 in 3 chance, since 6 Dec 2026), so
    /// that's over now.
    public synchronized void rainbowCame(long now) {
        load();
        for (Active a : new ArrayList<>(active)) end(a, now, true);
        stormOver = rainOver = true;
    }

    //region Every tick
    /// `icons`: the weather icons on the location bar; `place`: where you are ("" while it's not
    /// read yet, mid-teleport: nothing is decided then).
    public synchronized void tick(String icons, String place, long now) {
        load();
        if (place == null || place.isEmpty()) return;
        String bar = icons == null ? "" : icons;
        boolean shows = !bar.isBlank(), stormOnBar = bar.contains(Kind.THUNDERSTORM.barIcon), rainOnBar = bar.contains(Kind.RAIN.barIcon);
        // (gone from a bar that does show the weather)
        if (shows && !stormOnBar) stormOver = false;
        if (shows && !rainOnBar) rainOver = false;
        // under a rainbow the rain or storm is over, whatever the bar still shows (unless chat says a new one came)
        boolean rainbow = AlertHandler.instance().isRainbowUp();
        if (rainbow) {
            if (stormOnBar && !told(true)) stormOver = true;
            if (rainOnBar && !told(false)) rainOver = true;
            for (Active a : new ArrayList<>(active)) if (!a.fromChat) end(a, now, false);
        }
        // the bar and chat don't agree about a storm (its icon stays when it's over, and it can show the sun in the
        // middle of one): /events is asked
        if (shows && stormOnBar != told(true)) { if (unsureSince == 0L) unsureSince = now; }
        else if (shows) unsureSince = 0L;

        boolean stormIcon = stormOnBar && !stormOver, rainIcon = rainOnBar && !rainOver;
        // seen on the bar without its start (joined in the middle), and nothing from chat: counted from now. Chat
        // names the kind; the bar's icon is only a guess (a storm can show the rain's icon too), so it never adds
        // rain next to a storm chat told us about.
        boolean stormKnown = active.stream().anyMatch(a -> a.kind != Kind.RAIN);
        if (stormIcon && !stormKnown && !rainbow) active.add(new Active(Kind.THUNDERSTORM, now, false));
        if (rainIcon && !stormIcon && !stormKnown && !rainbow && active.stream().noneMatch(a -> a.kind == Kind.RAIN))
            active.add(new Active(Kind.RAIN, now, false));
        for (Active a : new ArrayList<>(active)) {
            // (one named by chat is on until chat or /events says it's over)
            if (!a.fromChat) {
                if (a.kind == Kind.RAIN ? rainIcon : stormIcon) {
                    a.goneAt = 0L;
                    a.barPlace = place;
                } else if (!shows || !a.barPlace.isEmpty() && !a.barPlace.equalsIgnoreCase(place)) {
                    // a bar with no weather on it (the hub), or another place than where it was seen: not a sign it's
                    // over
                    a.goneAt = 0L;
                } else if (a.goneAt == 0L) a.goneAt = now;
                else if (now - a.goneAt >= GONE_MS) { end(a, a.goneAt, true); continue; }
            }
            // its end never came (you were away): never on past the longest one lasts
            if (now - a.startedAt > a.kind.maxMs + LATE_MS) {
                end(a, now, false, false);
                if (a.kind == Kind.RAIN) rainOver = true;
                else stormOver = true;
            }
        }
    }

    private void end(Active a, long endedAt, boolean sawItEnd) {
        end(a, endedAt, sawItEnd, true);
    }

    private void end(Active a, long endedAt, boolean sawItEnd, boolean sound) {
        if (!active.contains(a)) return;
        active.remove(a);
        // its end sound, if picked (not when it only ran past its longest time: that's a guess)
        if (sound) dannypx.foe.handler.store.NotifySounds.play("weather_" + a.kind.name().toLowerCase(java.util.Locale.ROOT) + "_end");
        if (!sawItEnd || !a.exactStart) return;
        long lasted = endedAt - a.startedAt;
        if (lasted < MIN_LEARN_MS || lasted > MAX_LEARN_MS) return;
        Long old = learned.get(a.kind);
        // the longest seen: one cut short (you teleported in late) never shortens it
        if (old == null || lasted > old) {
            learned.put(a.kind, lasted);
            save();
            LOG.accept("[Weather] " + a.kind + " lasted " + lasted / 1000 + "s");
        }
    }
    //endregion

    //region Saving
    private static final class Saved { Map<String, Long> lastedMs = new java.util.HashMap<>(); }

    private void load() {
        if (loaded) return;
        loaded = true;
        Path file;
        try { file = FILE.get(); } catch (Throwable t) { return; }
        if (file == null || !Files.exists(file)) return;
        try {
            Saved s = GSON.fromJson(Files.readString(file), Saved.class);
            if (s == null || s.lastedMs == null) return;
            for (Kind k : Kind.values()) {
                Long v = s.lastedMs.get(k.name());
                if (v != null && v >= MIN_LEARN_MS && v <= MAX_LEARN_MS) learned.put(k, v);
            }
        } catch (Exception e) {
            LOG.accept("[Weather] couldn't read " + file + ": " + e);
        }
    }

    private void save() {
        Path file;
        try { file = FILE.get(); } catch (Throwable t) { return; }
        if (file == null) return;
        try {
            Saved s = new Saved();
            learned.forEach((k, v) -> s.lastedMs.put(k.name(), v));
            Files.createDirectories(file.getParent());
            dannypx.foe.helper.WholeFile.write(file, GSON.toJson(s));
        } catch (Exception e) {
            LOG.accept("[Weather] couldn't save " + file + ": " + e);
        }
    }

    /// For tests: forget everything.
    synchronized void reset() {
        active.clear();
        learned.clear();
        stormOver = rainOver = false;
        unsureSince = 0L;
        loaded = true;
    }
    //endregion
}
