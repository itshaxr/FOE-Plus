package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.fetch.BossEventHandler;
import dannypx.foe.handler.fetch.TabOverlayHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The community event (always running on FishOnMC) for the top bar. /communityevent answers with
 * "Community Catches: 88.91K/100k" and "Your Catches Contribution: 352"; FOE+ runs it quietly
 * now and then (never while a menu is open, see SilentMenuHandler) and hides its own answer.
 * Between checks your contribution goes up with every catch (for a catches event), and the
 * total follows the boss bar's "Community Goal" when the server shows it.
 */
public class CommunityEventHandler {
    private static CommunityEventHandler INSTANCE = new CommunityEventHandler();

    public static CommunityEventHandler instance() {
        if (INSTANCE == null) INSTANCE = new CommunityEventHandler();
        return INSTANCE;
    }

    static final Pattern TOTAL = Pattern.compile("^\\s*Community ([A-Za-z ]+?):\\s*([0-9.,]+\\s*[KkMmBb]?)\\s*/\\s*([0-9.,]+\\s*[KkMmBb]?)\\s*$");
    static final Pattern YOURS = Pattern.compile("^\\s*Your ([A-Za-z ]+?) Contribution:\\s*([0-9.,]+\\s*[KkMmBb]?)\\s*$");

    /// How often to check while an event is on.
    private static final long REFRESH_MS = 10L * 60L * 1000L;
    /// First check after joining.
    /// First after logging in (before the other background reads), so the box fills straight away.
    private static final long FIRST_CHECK_MS = 1_000L;
    /// Lines arriving this soon after our own /communityevent are its answer and are hidden.
    private static final long HIDE_WINDOW_MS = 5_000L;
    /// How often to check when the Community panel is on and the boss bar isn't showing the count.
    private static final long PANEL_REFRESH_MS = 2L * 60L * 1000L;

    private String kind = "";        // "Catches"
    private String total = "";       // "88.91K"
    private String goal = "";        // "100K"
    private long contribution = -1;  // 352, or -1 when unknown
    private long lastReadAt = 0L;
    /// When the community total was last read from /communityevent (or /events).
    private long totalReadAt = 0L;

    public long totalReadAt() { return totalReadAt; }
    private long joinedAt = 0L;
    private long lastCheckAt = 0L;
    private long hideUntil = 0L;
    /// The last community total we saw (boss bar or /communityevent), to spot the goal being hit.
    private long lastTotal = -1L;
    /// After the goal resets, check /communityevent this soon for your exact new contribution.
    private static final long AFTER_RESET_CHECK_MS = 5_000L;
    /// How long the boss bar has to keep showing a drop in the total before it counts as the goal resetting with no
    /// /communityevent answer to say so (one comes seconds after the drop, unless those checks are off).
    static final long RESET_ALONE_MS = 3L * 60_000L;
    /// When the current drop was first seen (0: none).
    private long resetSeenAt = 0L;

    //region Reading
    /// From chat: true when the line should be hidden (it's the answer to our own check).
    public boolean onGameMessage(String raw) {
        String text = ChatFormatting.stripFormatting(raw);
        if (text == null) return false;
        int goals = text.indexOf(GOALS_MARK);
        if (goals >= 0) text = text.substring(0, goals);
        long now = System.currentTimeMillis();
        // Each answer is someone's: the server answers in the order the commands went, so the oldest one still
        // waiting gets the next answer. Ours is hidden; yours (typed) always shows, and only once.
        waiting.removeIf(w -> now - w[1] > ANSWER_MS);
        boolean isTotal = TOTAL.matcher(text).matches(), isYours = YOURS.matcher(text).matches();
        if ((isTotal || (isYours && answering == 0)) && !waiting.isEmpty()) {
            answering = waiting.getFirst()[0] == OURS ? OURS : YOURS_TYPED;
        } else if (isTotal || (isYours && answering == 0)) {
            answering = YOURS_TYPED;                 // nobody's waiting: a line the server sent by itself, shown
        }
        boolean ours = answering == OURS;
        if (isYours) {                               // the last line of an answer
            if (!waiting.isEmpty()) waiting.removeFirst();
            lastAnswerWasOurs = ours;
            lastAnswerAt = now;
            answering = 0;
        }
        // the blank padding around our own answer
        if (text.isBlank() && (ours || (lastAnswerWasOurs && now - lastAnswerAt < EventTimesHandler.BLANK_GRACE_MS)
                || (!waiting.isEmpty() && waiting.getFirst()[0] == OURS))) return true;
        Matcher m = TOTAL.matcher(text);
        if (m.matches()) {
            String newKind = m.group(1).trim();
            if (!kind.isEmpty() && !newKind.equalsIgnoreCase(kind)) { lastTotal = -1L; latest = -1L; mineSince = 0; } // a different event
            kind = newKind;
            total = normalize(m.group(2));
            goal = normalize(m.group(3));
            lastReadAt = System.currentTimeMillis();
            totalReadAt = lastReadAt;
            noteTotal(parse(total), lastReadAt, true);
            fromLastSession = false;
            saveLast();
            return ours;
        }
        m = YOURS.matcher(text);
        if (m.matches()) {
            long value = parse(m.group(2));
            // (a jump is noted: whether FOE+'s count was off, or the server's number changed)
            if (value >= 0 && contribution >= 0 && Math.abs(value - contribution) > Math.max(5L, value / 50L))
                LoggerHandler.info("Community: your contribution was " + contribution + ", the server says " + value + " (total " + total + ")");
            if (value >= 0) contribution = value;
            lastReadAt = System.currentTimeMillis();
            saveLast();
            return ours;
        }
        // Any other line about the community event in our own answer (or an answer with only that line in it).
        if (text.toLowerCase(Locale.ROOT).contains("community")) {
            if (ours) return true;
            if (answering == 0 && !waiting.isEmpty()) {
                boolean theirs = waiting.removeFirst()[0] == OURS;
                lastAnswerWasOurs = theirs;
                lastAnswerAt = now;
                return theirs;
            }
        }
        return false;
    }

    /// The /communityevent commands still waiting for their answer, oldest first: {who, when}.
    private final java.util.ArrayDeque<long[]> waiting = new java.util.ArrayDeque<>();
    private static final long OURS = 1, YOURS_TYPED = 2;
    /// An answer this late is never coming.
    private static final long ANSWER_MS = 8_000L;
    /// Whose answer is coming in now (0: none).
    private long answering = 0;
    private boolean lastAnswerWasOurs = false;
    private long lastAnswerAt = 0L;

    /// You typed a command: your own /communityevent's answer always shows.
    private boolean sending = false;

    public void onCommandSent(String command) {
        if (sending || command == null) return;
        String c = command.trim().toLowerCase(Locale.ROOT);
        if (c.equals("communityevent") || c.startsWith("communityevent ")) waiting.add(new long[]{YOURS_TYPED, System.currentTimeMillis()});
    }

    /// Your contribution towards a catches goal and the strongboxes it earns (Saeeni, 24 Oct 2026).
    static final long[][] BOX_GOALS = {{100, 1}, {750, 2}, {1_500, 3}, {2_500, 5}};
    static final String GOALS_MARK = "\n  Goals ";

    /// "Your Catches Contribution: 1.01K" gets the goals on a line under it, a bold green ✔ by each one you've reached.
    public net.minecraft.network.chat.Component withGoals(net.minecraft.network.chat.Component message) {
        String text = ChatFormatting.stripFormatting(message.getString());
        if (text == null || text.contains(GOALS_MARK)) return message;
        Matcher m = YOURS.matcher(text);
        if (!m.matches() || !m.group(1).toLowerCase(Locale.ROOT).contains("catch")) return message;
        long value = parse(m.group(2));
        if (value < 0) return message;
        var tip = net.minecraft.network.chat.Component.literal("Strongboxes for your contribution").withColor(0xFFFFFF);
        var out = message.copy().append(net.minecraft.network.chat.Component.literal(GOALS_MARK).withStyle(ChatFormatting.DARK_GRAY));
        boolean first = true;
        for (long[] g : BOX_GOALS) {
            boolean hit = value >= g[0];
            String n = String.format(Locale.ROOT, "%,d", g[0]);
            if (!first) out.append(net.minecraft.network.chat.Component.literal("  "));
            first = false;
            if (hit) out.append(net.minecraft.network.chat.Component.literal("✔ ").withColor(0x55FF55).withStyle(ChatFormatting.BOLD));
            out.append(net.minecraft.network.chat.Component.literal(n).withColor(hit ? 0x55FF55 : 0xAAAAAA));
            tip.append(net.minecraft.network.chat.Component.literal("\n" + (hit ? "✔ " : "   ") + n + " catches: " + g[1] + (g[1] == 1 ? " strongbox" : " strongboxes"))
                    .withColor(hit ? 0x55FF55 : 0xAAAAAA));
        }
        out.withStyle(st -> st.withHoverEvent(new net.minecraft.network.chat.HoverEvent.ShowText(tip)));
        return out;
    }

    /// A catch counts towards a catches event straight away.
    public void onFishCaught() {
        boolean catches = kind.isEmpty() || kind.toLowerCase(Locale.ROOT).contains("catch");
        if (contribution >= 0 && catches) contribution++;
        if (catches && latest >= 0) mineSince++;
    }
    //endregion

    //region Background check
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.player == null || !TabOverlayHandler.instance().isInInstance()) {
            joinedAt = 0L;
            return;
        }
        if (joinedAt == 0L) {
            joinedAt = now;
            loadLast(now);
        }
        String boss = BossEventHandler.instance().getCommunityGoalCurrent().getString().trim();
        // only while the boss bar is showing it (else it's an old number, and /communityevent is asked more often)
        long bossValue = BossEventHandler.instance().communityFresh() ? parse(boss) : -1;
        if (bossValue >= 0) noteTotal(bossValue, now, false);
        // Checked for the top bar's readout or the Community panel, whichever is on.
        boolean wanted = Configs.hudConfig.topBarShowCommunity.get() || communityInTimers();
        if (!wanted || !Configs.hudConfig.communityAutoRefresh.get()) return;
        long every = communityInTimers() && bossValue < 0 ? PANEL_REFRESH_MS : REFRESH_MS;
        boolean due = lastCheckAt == 0L ? now - joinedAt >= FIRST_CHECK_MS : now - lastCheckAt >= every;
        if (!due || !SilentMenuHandler.instance().isQuietForBackgroundCommand()) return;
        lastCheckAt = now;
        hideUntil = now + HIDE_WINDOW_MS;
        SilentMenuHandler.instance().noteBackgroundCommand("communityevent");
        waiting.add(new long[]{OURS, now});
        sending = true;     // our own isn't yours (the send event fires for it too)
        try {
            mc.getConnection().sendCommand("communityevent");
        } finally {
            sending = false;
        }
    }

    /// A new reading of the community total. It only ever goes up during a goal, so a big drop
    /// means the goal was hit and a new one began: your contribution starts again from 0 (it
    /// counts up with your catches), and /communityevent is checked shortly for the exact number.
    ///
    /// /communityevent's own answer says so for certain. The boss bar doesn't (it can be mid-update, or another bar
    /// read by mistake): it only asks for that answer, and what you've helped with stays until it comes, or until the
    /// bar has kept showing the drop for minutes. Package-private for tests.
    void noteTotal(long value, long now, boolean answer) {
        if (value < 0) return;
        noteLatest(value);
        // what's shown is from last time, and the goal was hit while you were away: it isn't yours to the new one
        if (savedTotal >= 0) {
            if (isReset(savedTotal, value)) contribution = -1;
            savedTotal = -1L;
        }
        if (lastTotal >= 0 && isReset(lastTotal, value)) {
            if (resetSeenAt == 0L) {
                resetSeenAt = now;
                // check /communityevent soon: its answer has your exact contribution either way
                if (lastCheckAt != 0L) lastCheckAt = Math.min(lastCheckAt, now - REFRESH_MS + AFTER_RESET_CHECK_MS);
            }
            if (!answer && now - resetSeenAt < RESET_ALONE_MS) return; // not sure yet: keep the old total to compare with
            LoggerHandler.info("Community: a new goal (" + lastTotal + " to " + value + (answer ? ")" : ", by the boss bar alone)"));
            // (an answer's own line with yours comes right after)
            if (contribution >= 0) contribution = 0;
            if (!answer) total = String.valueOf(value);
            resetSeenAt = 0L;
            lastTotal = value;
            return;
        }
        resetSeenAt = 0L; // back where it was: just a blip
        lastTotal = value;
    }

    /// The newest community total read (the boss bar's while it shows it, or /communityevent's), and your catches
    /// since: between readings the total goes up with your own catches, so it doesn't sit still while your
    /// contribution climbs, and it never goes back to an older /communityevent answer when the boss bar moves on.
    private long latest = -1L;
    private int mineSince = 0;

    private void noteLatest(long value) {
        // the same or higher (a rounded "88.91K" just under an exact 88,914 isn't newer), or a new goal
        if (latest < 0 || value > latest || isReset(latest, value)) {
            latest = value;
            mineSince = 0;
        }
    }

    /// True when the total fell to under half of what it was: the goal reset (to near nothing), not
    /// rounding or a misread.
    static boolean isReset(long before, long after) {
        return after < before / 2 && before - after >= 10L;
    }

    //region Last reading, kept between sessions
    /// The last /communityevent answer is saved, so after logging in the box shows it at once
    /// (until the fresh answer a second later replaces it). Older than this, it isn't used.
    static final long LAST_MAX_AGE_MS = 12L * 60L * 60L * 1000L;
    /// True while what's shown is the saved reading from last time (no fresh answer yet).
    private boolean fromLastSession = false;
    public boolean fromLastSession() { return fromLastSession; }
    /// The total it had then, until this session's first (-1: none).
    private long savedTotal = -1L;

    private static final class Last { String kind, total, goal; long contribution = -1, savedAt; }
    private static final com.google.gson.Gson GSON = new com.google.gson.Gson();
    static java.util.function.Supplier<java.nio.file.Path> LAST_FILE = () -> net.fabricmc.loader.api.FabricLoader.getInstance()
            .getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("community_last.json");

    private void saveLast() {
        try {
            java.nio.file.Path f = LAST_FILE.get();
            if (f == null || total.isEmpty()) return;
            Last l = new Last();
            l.kind = kind; l.total = total; l.goal = goal; l.contribution = contribution; l.savedAt = System.currentTimeMillis();
            java.nio.file.Files.createDirectories(f.getParent());
            dannypx.foe.helper.WholeFile.write(f, GSON.toJson(l));
        } catch (Throwable ignored) {
            // shown from the next answer instead
        }
    }

    /// Package-private for tests.
    void loadLast(long now) {
        if (!total.isEmpty()) return;
        try {
            java.nio.file.Path f = LAST_FILE.get();
            if (f == null || !java.nio.file.Files.exists(f)) return;
            Last l = GSON.fromJson(java.nio.file.Files.readString(f), Last.class);
            if (l == null || l.total == null || l.total.isEmpty() || now - l.savedAt > LAST_MAX_AGE_MS || l.savedAt > now) return;
            kind = l.kind == null ? "" : l.kind;
            total = l.total;
            goal = l.goal == null ? "" : l.goal;
            // yours only when /communityevent is about to be checked: else a number from before a new goal would stay,
            // with your catches going on top of it
            if (Configs.hudConfig.communityAutoRefresh.get()) contribution = l.contribution;
            savedTotal = parse(l.total);
            fromLastSession = true;
            // not lastTotal: a goal hit while you were away mustn't look like one hit just now
        } catch (Throwable ignored) {
            // nothing saved
        }
    }
    //endregion

    /// The server said to wait: check again after that.
    public void retryIn(long ms) {
        // ours got "wait" instead of an answer: it isn't waiting for one any more
        for (var it = waiting.iterator(); it.hasNext(); ) if (it.next()[0] == OURS) { it.remove(); break; }
        lastCheckAt = System.currentTimeMillis() - REFRESH_MS + ms;
    }
    //endregion

    //region For the top bar
    public boolean hasData() {
        return !total.isEmpty() || contribution >= 0 || parse(BossEventHandler.instance().getCommunityGoalCurrent().getString().trim()) >= 0;
    }

    /// The event total: the boss bar's number while it's showing it, else the last /communityevent (or /events)
    /// answer; the boss bar's old number only when there's nothing else. (Before, the boss bar's last number won
    /// whenever there was one: while the bar showed a Fish Frenzy or a contest for a while, the panel stayed on it,
    /// even through a new goal, until the bar came back round or you relogged.)
    public String total() {
        String boss = BossEventHandler.instance().getCommunityGoalCurrent().getString().trim();
        if (parse(boss) >= 0 && (BossEventHandler.instance().communityFresh() || total.isEmpty())) return boss;
        if (latest >= 0 && !fromLastSession) return String.valueOf(latest + mineSince);
        return total.isEmpty() ? boss : total;
    }

    public String goal() {
        String boss = BossEventHandler.instance().getCommunityGoalMax().getString().trim();
        if (parse(boss) > 0 && (BossEventHandler.instance().communityFresh() || goal.isEmpty())) return boss;
        return goal.isEmpty() ? boss : goal;
    }

    public long contribution() {
        return contribution;
    }
    //endregion

    //region Numbers
    /// "100k" -> "100K", "88.91 K" -> "88.91K".
    static String normalize(String value) {
        String v = value.replace(" ", "");
        if (!v.isEmpty() && Character.isLetter(v.charAt(v.length() - 1))) {
            v = v.substring(0, v.length() - 1) + Character.toUpperCase(v.charAt(v.length() - 1));
        }
        return v;
    }

    /// Short form for the top bar: "88.91K" -> "88.9K", "100k" -> "100K", "1204" -> "1.2K",
    /// "352" -> "352". Unreadable values are shown as they are.
    public static String shortNumber(String value) {
        long n = parse(value);
        if (n < 0) return value;
        if (n < 1_000) return String.valueOf(n);
        String[] units = {"K", "M", "B"};
        double v = n;
        int u = -1;
        while (v >= 1_000 && u < units.length - 1) { v /= 1_000; u++; }
        String s = v >= 100 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
        if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
        return s + units[u];
    }

    /// "352" -> 352, "1,204" -> 1204, "1.2K" -> 1200; -1 when unreadable.
    static long parse(String value) {
        String v = value.replace(",", "").replace(" ", "").toUpperCase(Locale.ROOT);
        double mult = 1;
        if (v.endsWith("K")) mult = 1e3;
        else if (v.endsWith("M")) mult = 1e6;
        else if (v.endsWith("B")) mult = 1e9;
        if (mult != 1) v = v.substring(0, v.length() - 1);
        try {
            return Math.round(Double.parseDouble(v) * mult);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
    //endregion

    /// The Timers panel shows the community catches.
    public static boolean communityInTimers() {
        return dannypx.foe.screens.element.hud.HudCombine.visible("CommunityPanelElement");
    }
}
