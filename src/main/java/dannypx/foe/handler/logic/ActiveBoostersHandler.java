package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.fetch.TabOverlayHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the server's /active answer, one line per global booster:
 * <pre>
 * Global Money Booster » 2x activated by makophobia_ with 51m 24s remaining. Use /tipall ...
 * </pre>
 * and sets each booster's time left from it, so boosters popped before you logged in show
 * too, and one /active no longer lists is cleared. FOE+ runs /active quietly 5 s after you join
 * and every 15 minutes (never while a menu is open) and hides that answer; when you run it
 * yourself it shows as usual (and still updates the timers).
 */
public final class ActiveBoostersHandler {
    private static ActiveBoostersHandler INSTANCE;

    public static ActiveBoostersHandler instance() {
        if (INSTANCE == null) INSTANCE = new ActiveBoostersHandler();
        return INSTANCE;
    }

    private static final long FIRST_CHECK_MS = 2_000L;
    private static final long REFRESH_MS = 15L * 60L * 1000L;
    private static final long HIDE_WINDOW_MS = 3_000L;
    /// A quiet /active that got no answer (or was told to wait) is asked again this soon.
    static final long RETRY_MS = 30_000L;

    static final Pattern LINE = Pattern.compile(
            "^\\s*Global (luck|scale|xp|money|event) booster\\s*[»>]\\s*([\\d.]+)\\s*x\\s+activated by\\s+\\S+\\s+with\\s+(.+?)\\s+remaining\\b",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern NEWS = Pattern.compile("^\\s*BOOSTER\\s*[»>]", Pattern.CASE_INSENSITIVE);

    private long joinedAt = 0L, lastCheckAt = 0L, hideUntil = 0L;
    /// An extra check soon (after a booster's chat line, or when a booster timer runs out); 0 = none.
    private long checkAt = 0L;
    private final java.util.Map<String, Boolean> wasOn = new java.util.HashMap<>();
    /// Our quiet check is waiting for its answer: which boosters it listed so far.
    private boolean answering = false, sawAnswer = false;
    private final Set<String> listed = new HashSet<>();

    private ActiveBoostersHandler() {}

    /// From chat: true when the line is part of our own quiet /active answer (hidden).
    public boolean onGameMessage(Component message) {
        String whole = ChatFormatting.stripFormatting(message.getString());
        if (whole == null) return false;
        boolean ours = System.currentTimeMillis() < hideUntil;
        // a late answer's blank padding (a few seconds past the window): hidden, not an empty chat line
        if (whole.isBlank() && System.currentTimeMillis() < hideUntil + EventTimesHandler.BLANK_GRACE_MS) return true;
        // The answer may come as one message with line breaks: every line is read.
        // hidden only when every line with words in it is ours: an announcement that starts with a blank line ("\nBLOOMING
        // OASIS » ...") isn't hidden for its blank line
        boolean hide = false, keep = false;
        for (String line : whole.split("\n")) {
            boolean mine = onLine(line, ours);
            if (line.isBlank()) continue;
            if (mine) hide = true; else keep = true;
        }
        return hide && !keep;
    }

    /// One line; true when it's part of our own quiet answer (hidden). Package-private for tests.
    boolean onLine(String text, boolean ours) {
        Booster b = parse(text);
        if (b != null) {
            StoreTimerHandler.instance().syncBooster(b.kind(), b.multiplier(), b.msLeft());
            if (ours) {
                sawAnswer = true;
                listed.add(b.kind());
            }
            return ours;
        }
        // "BOOSTER » X has activated a Global Event Booster » 2x for 60m!" (or "... has expired!"): the server's news, never
        // part of /active's answer. One popped just after we asked isn't in that answer: it was hidden from chat as a part
        // of it, and then taken off the HUD for not being listed
        if (NEWS.matcher(text).find()) {
            StoreTimerHandler.Booster popped = StoreTimerHandler.parseBooster(text);
            if (popped != null && answering) listed.add(popped.kind());
            return false;
        }
        // The rest of our own answer: blank lines, or the line saying there's nothing on.
        if (ours && answering) {
            String lower = text.toLowerCase(Locale.ROOT);
            if (text.isBlank()) return true;
            // a reward ("+ 1x Money Booster") or any other news coming in the same moment is never part of /active
            if (EventTimesHandler.news(text)) return false;
            if (lower.contains("booster") || lower.contains("no active") || lower.contains("nothing active")) {
                sawAnswer = true;
                return true;
            }
        }
        return false;
    }

    /// One booster from /active. Package-private for tests.
    record Booster(String kind, double multiplier, long msLeft) {}

    static Booster parse(String text) {
        Matcher m = LINE.matcher(text);
        if (!m.find()) return null;
        long ms = EventTimesHandler.parseDuration(m.group(3));
        if (ms < 0) return null;
        double multiplier;
        try {
            multiplier = Double.parseDouble(m.group(2));
        } catch (NumberFormatException e) {
            multiplier = 0;
        }
        return new Booster(m.group(1).toLowerCase(Locale.ROOT), multiplier, ms);
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        // Our answer is in: any booster it didn't list isn't on.
        if (answering && now >= hideUntil) {
            if (sawAnswer) {
                for (String kind : StoreTimerHandler.BOOSTER_KINDS) {
                    if (!listed.contains(kind)) StoreTimerHandler.instance().clearBooster(kind);
                }
            } else {
                // no answer from the server: asked again in 30 s, and every 30 s after, until one comes
                LoggerHandler.info("Boosters: no answer to the quiet /active, asking again in 30s");
                checkSoon(RETRY_MS);
            }
            answering = false;
        }
        if (mc.player == null || mc.getConnection() == null || !TabOverlayHandler.instance().isInInstance()) {
            joinedAt = 0L;
            return;
        }
        if (joinedAt == 0L) joinedAt = now;
        // A booster timer just ran out: another may be queued behind it, so ask the server.
        for (String kind : StoreTimerHandler.BOOSTER_KINDS) {
            boolean on = StoreTimerHandler.instance().boosterRemainingMs(kind) > 0;
            if (Boolean.TRUE.equals(wasOn.get(kind)) && !on) checkSoon(ENDED_CHECK_DELAY_MS);
            wasOn.put(kind, on);
        }
        if (!Configs.hudConfig.eventsAutoRefresh.get()) return;
        boolean due = lastCheckAt == 0L ? now - joinedAt >= FIRST_CHECK_MS
                : (checkAt != 0L && now >= checkAt) || now - lastCheckAt >= REFRESH_MS;
        if (!due || !SilentMenuHandler.instance().isQuietForBackgroundCommand()) return;
        lastCheckAt = now;
        checkAt = 0L;
        hideUntil = now + HIDE_WINDOW_MS;
        answering = true;
        sawAnswer = false;
        listed.clear();
        SilentMenuHandler.instance().noteBackgroundCommand("active");
        mc.getConnection().sendCommand("active");
    }

    /// The server said to wait: check again after that.
    public void retryIn(long ms) {
        answering = false;
        checkSoon(Math.max(ms, 1_000L));
        LoggerHandler.info("Boosters: the server said to wait, asking /active again in " + (Math.max(ms, 1_000L) / 1000) + "s");
    }

    /// Check /active again in {@code ms} (the earliest asked for wins).
    public void checkSoon(long ms) {
        long at = System.currentTimeMillis() + ms;
        if (checkAt == 0L || at < checkAt) checkAt = at;
    }

    static final long BOOSTER_LINE_CHECK_DELAY_MS = 5_000L;
    private static final long ENDED_CHECK_DELAY_MS = 2_000L;
}
