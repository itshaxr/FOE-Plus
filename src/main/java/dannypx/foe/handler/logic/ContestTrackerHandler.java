package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.handler.fetch.BossEventHandler;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.item.FishTagObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keeps track of the current fishing contest, read from the server's /contest chat output.
 * Ported from FOECollab's ContestHandler (AGPL-3.0). The chat-suppression features were left out;
 * this only collects data for the Contest panel.
 * <p>
 * Contests run every half hour: the first 30 minutes of each hour are the contest, the second
 * 30 minutes show results until the next one starts.
 */
public class ContestTrackerHandler {
    private static ContestTrackerHandler INSTANCE = new ContestTrackerHandler();

    private static final long HALF_HOUR = 30L * 60L * 1000L;

    public long timeLeft = 0L;
    public boolean isContest = false;
    public boolean isReset = true;
    public String type = "";
    /// The type in the chat's own colours ("Heaviest" grey, "Rays" in the fish's colour), or null.
    public Component typeStyled = null;
    public String location = "";
    public int levelLow = 0;
    public int levelHigh = 0;
    public long lastUpdated = 0L;
    public String firstName = "";
    public String firstStat = "";
    public String secondName = "";
    public String secondStat = "";
    public String thirdName = "";
    public String thirdStat = "";
    public String rank = "Unranked";
    public String rankStat = "";
    public int totalParticipants = 0;

    //region Auto refresh (ported from FOECollab's ContestHandler / FishCatchHandler)
    private static final long AUTO_REFRESH_MS = 60_000L;
    private static final long MIN_REFRESH_GAP_MS = 3_000L;
    private static final long HIDE_WINDOW_MS = 4_000L;

    /// The first automatic refresh waits this long after a contest starts, so it never lands on
    /// top of the server's own "contest started" announcement.
    private static final long START_GRACE_MS = 15_000L;

    private long lastRefresh = 0L;
    /// While > now, the /contest output we asked for is hidden from chat.
    private long hideUntil = 0L;
    private boolean hidingOutput = false;
    /// After the hidden output ends, the one closing bar right after it is hidden until this time.
    private long hideTailUntil = 0L;
    /// A bar that arrived while waiting for our /contest output. Held back until we know whether
    /// it opens that output (then it's dropped) or belongs to some other message (then it's put
    /// back in chat, so other messages keep their own spacing).
    private Component heldSeparator = null;
    /// Area you were in last tick, to refresh the rankings when you move.
    private String lastArea = "";
    private boolean announcePersonalBest = false;
    /// Your biggest qualifying fish this contest (lb or in, depending on the contest type).
    private float personalBest = 0f;
    //endregion

    public static ContestTrackerHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new ContestTrackerHandler();
        }
        return INSTANCE;
    }

    public void tick() {
        this.flushHeldSeparator(false);
        if (refreshDueAt != 0L && System.currentTimeMillis() >= refreshDueAt) {
            long sinceLast = System.currentTimeMillis() - lastRefresh;
            if (sinceLast >= MIN_REFRESH_GAP_MS) {
                refreshDueAt = 0L;
                refresh(false);
            }
        }
        this.refreshOnAreaChange();
        this.autoRefresh();
        long hourMs = Math.floorMod(serverNow(), 2 * HALF_HOUR);
        this.timeLeft = HALF_HOUR - (hourMs % HALF_HOUR);

        if (hourMs < HALF_HOUR) {
            this.isContest = true;
            this.isReset = false;
        } else {
            this.isContest = false;
            // Clear the old results a while after the contest ended.
            if (this.lastUpdated != 0L && System.currentTimeMillis() - this.lastUpdated > 15000L
                    && hourMs > HALF_HOUR + 15000L) {
                this.reset();
            }
        }
    }

    /// Every minute during a contest, quietly run /contest so the panel stays current.
    private void autoRefresh() {
        if (!isContest || !Configs.hudConfig.contestAutoRefresh.get()) return;
        long sinceStart = Math.floorMod(serverNow(), 2 * HALF_HOUR);
        if (sinceStart < START_GRACE_MS) return;
        if (System.currentTimeMillis() - lastRefresh >= AUTO_REFRESH_MS) refresh(false);
    }

    /// Moving to another area refreshes the rankings (quietly), so the panel is current wherever
    /// you go. The rankings themselves stay on the panel the whole time.
    private void refreshOnAreaChange() {
        String area = BossEventHandler.instance().getLocation().getString().trim();
        if (area.equals(lastArea)) return;
        boolean firstReading = lastArea.isEmpty();
        lastArea = area;
        if (firstReading || area.isEmpty() || !isContest || !Configs.hudConfig.contestAutoRefresh.get()) return;
        if (Math.floorMod(serverNow(), 2 * HALF_HOUR) < START_GRACE_MS) return;
        refresh(false);
    }

    private void refresh(boolean personalBestRefresh) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.getConnection() == null || now - lastRefresh < MIN_REFRESH_GAP_MS) return;
        // Never while a menu (inventory, chest, Auction House...) is open or right after you typed
        // something: wait and try again once you're back in the game.
        if (!SilentMenuHandler.instance().isQuietForBackgroundCommand()) {
            pendingPersonalBest |= personalBestRefresh;
            if (refreshDueAt == 0L) refreshDueAt = now + 1_000L;
            return;
        }
        lastRefresh = now;
        hideUntil = now + HIDE_WINDOW_MS;
        hidingOutput = false;
        announcePersonalBest = personalBestRefresh || pendingPersonalBest;
        pendingPersonalBest = false;
        SilentMenuHandler.instance().noteBackgroundCommand("contest");
        mc.getConnection().sendCommand("contest");
    }

    /// The server said to wait: try the refresh again after that (keeping a personal best to announce).
    public void retryRefreshIn(long ms) {
        pendingPersonalBest |= announcePersonalBest;
        lastRefresh = 0L;
        refreshDueAt = System.currentTimeMillis() + ms;
    }

    /// A personal-best refresh that had to wait still announces the new best when it runs.
    private boolean pendingPersonalBest = false;

    /// Called on every catch: refreshes the contest when this fish beats your best for it.
    public void onFishCaught(FishTagObject fish) {
        if (!isContest || type.isEmpty() || !Configs.hudConfig.contestRefreshOnBest.get()) return;

        // Must be caught where the contest is.
        FoeLocations.Location contestLocation = FoeLocations.fromName(location);
        FoeLocations.Location here = FoeLocations.fromName(BossEventHandler.instance().getLocation().getString());
        if (contestLocation == null || contestLocation != here) return;

        // Must be the contest's fish, e.g. "Heaviest Perches" and a fish whose group is "perch".
        String lowerType = type.toLowerCase(Locale.ROOT);
        String target = lowerType.replaceFirst("^(heaviest|longest|biggest|largest)\\s+", "").replaceAll("[^a-z]", "");
        String group = fish.getString("group").toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        if (target.isEmpty() || group.isEmpty() || !(target.contains(group) || group.contains(singular(target)))) return;

        float value = lowerType.startsWith("longest") ? fish.getLength() : fish.getWeight();
        float best = Math.max(personalBest, parseNumber(rankStat));
        if (value > best) {
            personalBest = value;
            refresh(true);
        }
    }

    private static String singular(String word) {
        if (word.endsWith("ches") || word.endsWith("shes") || word.endsWith("sses")) return word.substring(0, word.length() - 2);
        if (word.endsWith("s") && word.length() > 3) return word.substring(0, word.length() - 1);
        return word;
    }

    private static float parseNumber(String text) {
        String digits = text.replaceAll("[^0-9.]", "");
        if (digits.isEmpty()) return 0f;
        try {
            return Float.parseFloat(digits);
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    /**
     * Chat filter for every game message (ALLOW_GAME). Hides the /contest output the mod asked
     * for itself (from the rankings header to your "You →" line, plus the bars right around it)
     * and reads it, and keeps fishing contest messages visually apart from the rest of chat.
     * Returns true when the message should be shown.
     */
    public boolean filterGameMessage(Component message) {
        String text = message.getString();
        long now = clock.getAsLong();
        noteServerTime(text, now);

        if (this.hideAutoRefreshMessage(message, text, now)) return false;

        boolean separator = isSeparator(text);
        // Lines arriving right after a contest line belong to the same block (the server sends a
        // block in one go), even when they don't look like contest lines themselves.
        boolean contestLine = isContestLine(text) || (inContestBlock && now - lastContestLineAt <= BLOCK_GAP_MS);
        // A blank line before a contest message and after the contest block, unless chat
        // already has one there (the server's own bars count).
        if (contestLine && !inContestBlock && !lastShownWasSeparator) addSpacer();
        else if (!contestLine && !separator && inContestBlock && !lastShownWasSeparator) addSpacer();
        if (contestLine) lastContestLineAt = now;
        if (!separator) inContestBlock = contestLine;
        lastShownWasSeparator = separator;
        return true;
    }

    //region The server's own clock for contests
    /// How far the server's contest clock is from this computer's (ms; positive: the server is behind). Contests run
    /// on the hour and half hour by the server's clock; a computer clock that's off puts the timer off by as much, so
    /// FOE+ goes by what the server says, best first:
    /// 1. the server's countdown lines, sent on the second: "FISHING CONTEST RANKINGS (1m)", "(30s)", "(15s)",
    ///    "(ENDED)";
    /// 2. the time left in /contest ("RANKINGS (28m24s)", FOE+'s quiet check every minute), to the second: each
    ///    one narrows the window the end can be in, so a few of them pin it to a fraction of a second;
    /// 3. "FISHING CONTEST START", which the server can send a second or two late.
    /// Each is corrected for the trip from the server (half your ping). With nothing heard yet (or after a restart,
    /// what was learned last time, for a day), the computer's own clock.
    private long serverOffset = 0L;
    /// How good the offset is: 0 nothing (the computer's clock), 1 START, 2 /contest's time left, 3 a countdown line.
    private int offsetQuality = 0;
    private long offsetAt = 0L;
    /// The window the offset is in, from /contest's times left (each to the second).
    private long windowLo = Long.MIN_VALUE, windowHi = Long.MAX_VALUE;
    /// The most a computer clock is taken to be off; anything more is a misread.
    static final long MAX_OFFSET_MS = 5L * 60L * 1000L;
    /// A countdown line's offset is trusted this long before a lesser one may replace it.
    static final long TRUST_MS = 2L * 60L * 60L * 1000L;
    static final Pattern RANKINGS_LEFT = Pattern.compile("FISHING CONTEST RANKINGS \\((?:(\\d+)m)?\\s*(?:(\\d+)s)?\\)");
    private boolean offsetLoaded = false;

    /// Now by the server's contest clock (the computer's own when nothing better is known).
    long serverNow() {
        loadOffset();
        return System.currentTimeMillis() - serverOffset;
    }

    /// Package-private for tests: the offset (ms) given that the contest ends `left` ms after `now`, or started at
    /// `now` (`start`); null when it doesn't line up with a half hour within {@link #MAX_OFFSET_MS}.
    static Long offsetFor(long now, long left, boolean start) {
        long at = start ? now : now + left;                          // the moment the server starts or ends a contest
        long mark = Math.round(at / (double) HALF_HOUR) * HALF_HOUR;  // the half hour it belongs to
        long off = at - mark;
        return Math.abs(off) <= MAX_OFFSET_MS ? off : null;
    }

    /// Half the round trip to the server: how long its line took to get here.
    private static long oneWayMs() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.getConnection() == null) return 0L;
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            int ping = info == null ? 0 : info.getLatency();
            return ping > 0 && ping < 2000 ? ping / 2 : 0L;
        } catch (Throwable t) {
            return 0L;
        }
    }

    /// A chat line: when it says how long the contest has left (or that it started or ended), the server's clock is
    /// noted from it.
    void noteServerTime(String raw, long received) {
        String text = ChatFormatting.stripFormatting(raw == null ? "" : raw);
        if (text == null) return;
        text = text.replaceAll("[\\uE000-\\uF8FF]", " ").replaceAll("\\s+", " ").trim();
        if (!text.startsWith("FISHING CONTEST")) return;                 // never a player's chat
        loadOffset();
        long now = received - oneWayMs();                                // when the server sent it
        if (text.startsWith("FISHING CONTEST START")) {
            if (offsetQuality <= 1 || now - offsetAt > TRUST_MS) use(offsetFor(now, 0L, true), 1, now);
            return;
        }
        if (text.startsWith("FISHING CONTEST RANKINGS (ENDED)")) { use(offsetFor(now, 0L, false), 3, now); return; }
        Matcher m = RANKINGS_LEFT.matcher(text);
        if (!m.find() || m.group(1) == null && m.group(2) == null) return;
        long left = (m.group(1) == null ? 0L : Long.parseLong(m.group(1)) * 60_000L)
                + (m.group(2) == null ? 0L : Long.parseLong(m.group(2)) * 1000L);
        // the countdown lines come on the second
        if (left == 60_000L || left == 30_000L || left == 15_000L) { use(offsetFor(now, left, false), 3, now); return; }
        // /contest's time left: to the second (a bare "28m" could be anywhere in its minute: not used)
        if (m.group(2) == null) return;
        if (offsetQuality == 3 && now - offsetAt < TRUST_MS) return;   // a countdown line is better
        Long lo = offsetFor(now, left - 1000L, false), hi = offsetFor(now, left + 1000L, false);
        if (lo == null || hi == null) return;
        // the end is within a second either side of what it says: narrow the window with each one
        if (offsetQuality != 2 || now - offsetAt > TRUST_MS || lo > windowHi || hi < windowLo) {
            windowLo = lo;
            windowHi = hi;
        } else {
            windowLo = Math.max(windowLo, lo);
            windowHi = Math.min(windowHi, hi);
        }
        use((windowLo + windowHi) / 2, 2, now);
    }

    private void use(Long off, int quality, long now) {
        if (off == null) return;
        if (quality == 3) { windowLo = Long.MIN_VALUE; windowHi = Long.MAX_VALUE; }
        if (Math.abs(off - serverOffset) > 500L || quality != offsetQuality)
            LoggerHandler.info("Contest timer: the server's clock is " + Math.abs(off) / 1000.0 + "s "
                    + (off >= 0 ? "behind" : "ahead of") + " this computer's ("
                    + (quality == 3 ? "countdown line" : quality == 2 ? "/contest" : "contest start") + ")");
        serverOffset = off;
        offsetQuality = quality;
        offsetAt = now;
        saveOffset();
    }

    private static java.nio.file.Path offsetFile() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("contest_clock.json");
    }

    /// What was learned last time, if it's from the last day (a computer clock drifts slowly).
    private void loadOffset() {
        if (offsetLoaded) return;
        offsetLoaded = true;
        try {
            var f = offsetFile();
            if (!java.nio.file.Files.exists(f)) return;
            var o = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f)).getAsJsonObject();
            long at = o.get("at").getAsLong(), off = o.get("offset").getAsLong();
            if (System.currentTimeMillis() - at > 24L * 60L * 60L * 1000L || Math.abs(off) > MAX_OFFSET_MS) return;
            serverOffset = off;
            offsetQuality = 0;              // anything heard this session is better
            offsetAt = at;
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }

    private long savedAt = 0L;

    private void saveOffset() {
        long now = System.currentTimeMillis();
        if (now - savedAt < 60_000L) return;
        savedAt = now;
        try {
            var o = new com.google.gson.JsonObject();
            o.addProperty("offset", serverOffset);
            o.addProperty("at", now);
            var f = offsetFile();
            java.nio.file.Files.createDirectories(f.getParent());
            java.nio.file.Files.writeString(f, o.toString());
        } catch (Exception e) {
            LoggerHandler.error(e);
        }
    }
    //endregion

    /// A block's lines arrive together (same tick); anything later is a new message.
    private static final long BLOCK_GAP_MS = 150L;
    java.util.function.LongSupplier clock = System::currentTimeMillis;
    private long lastContestLineAt = 0L;
    /// Where extra chat lines go (the chat window; swapped out in tests).
    java.util.function.Consumer<Component> chatSink = line -> {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.gui != null) mc.gui.getChat().addMessage(line);
    };

    /// A player chat message was shown: it ends any contest block.
    public void onChatMessageShown() {
        if (inContestBlock && !lastShownWasSeparator) addSpacer();
        inContestBlock = false;
        lastShownWasSeparator = false;
    }

    private boolean inContestBlock = false;
    private boolean lastShownWasSeparator = true;

    private void addSpacer() {
        chatSink.accept(Component.empty());
        lastShownWasSeparator = true;
    }

    /// Package-private for tests: a line that can't be part of a /contest answer: the server telling everyone about
    /// a catch or pull ("TROPHY! Name caught a Northern Pike").
    /// A line /contest's answer is made of: its heading, blank lines and bars, Type / Location / Level, and the
    /// rankings ("name → 7.57lb", "You → #2 (18.93lb) (out of 4)"). Anything else landing in the middle of it (an
    /// event starting, a player's chat, the server's news) is never part of it, so it shows. Package-private for tests.
    static boolean answerLine(String text) {
        String t = text.strip();
        if (isSeparator(text) || t.contains("FISHING CONTEST RANKINGS")) return true;
        if (t.startsWith("Type: ") || t.startsWith("Location: ") || t.startsWith("Level: ")) return true;
        return t.contains("→") && !t.contains("»") && !t.startsWith("!") && !t.startsWith("[");
    }

    static boolean notOurs(String text) {
        return text.strip().matches("(?i).*\\b(caught|pulled) an?\\b.*");
    }

    /// Server lines that belong to a fishing contest: announcements ("FISHING CONTEST", "CONTEST »")
    /// and the lines of a /contest you ran yourself.
    static boolean isContestLine(String text) {
        String t = text.strip();
        return t.contains("CONTEST") || t.startsWith("Type: ") || t.startsWith("Location: ") || t.startsWith("Level: ")
                || t.startsWith("You → ") || t.startsWith("\uF060") || t.startsWith("\uF061") || t.startsWith("\uF062")
                || t.startsWith("[Contest]");
    }

    /// True when the message is part of the mod's own /contest output and must be hidden.
    private boolean hideAutoRefreshMessage(Component message, String text, long now) {
        // The closing bar right under the hidden output ("You →" line). Only the very next line.
        if (hideTailUntil != 0L) {
            boolean closingBar = now <= hideTailUntil && isSeparator(text);
            hideTailUntil = 0L;
            if (closingBar) return true;
        }

        if (now > hideUntil) {
            hidingOutput = false;
            flushHeldSeparator(true);
            return false;
        }

        // The server's answer to our quiet /contest when none is on: that's the whole reply, hide it.
        if (!hidingOutput && isNoContestReply(text)) {
            hideUntil = 0L;
            announcePersonalBest = false;
            flushHeldSeparator(true); // a bar held back before it wasn't ours: give it back
            return true;
        }
        if (text.contains("FISHING CONTEST RANKINGS")) {
            hidingOutput = true;
            heldSeparator = null; // it was the bar opening our output
        }
        if (!hidingOutput) {
            if (isSeparator(text)) {
                // Might be the bar opening our output; hold it until the next line says.
                flushHeldSeparator(true);
                heldSeparator = message;
                return true;
            }
            // Something else arrived first: give back the bar we held, in order.
            flushHeldSeparator(true);
            return false;
        }

        // the server telling everyone about a catch or a pull, landing in the middle of our answer: never part of
        // it, so it shows
        if (notOurs(text) || !answerLine(text)) return false;
        this.onReceiveMessage(message);
        if (text.startsWith("You → ")) {
            hidingOutput = false;
            hideUntil = 0L;
            hideTailUntil = now + 1500L;
            if (announcePersonalBest) dannypx.foe.handler.store.NotifySounds.play("contest_best");
            if (announcePersonalBest && Minecraft.getInstance().player != null) {
                // [FOE+] CONTEST New personal best · Rank #4 · 8.0 lb
                dannypx.foe.helper.FoeChat.send(dannypx.foe.helper.FoeChat.line("CONTEST", dannypx.foe.helper.FoeChat.GOLD)
                        .append(dannypx.foe.helper.FoeChat.white("New personal best"))
                        .append(dannypx.foe.helper.FoeChat.sep())
                        .append(dannypx.foe.helper.FoeChat.text("Rank "))
                        .append(dannypx.foe.helper.FoeChat.highlight(rank))
                        .append(rankStat.isEmpty() ? Component.empty() : Component.empty()
                                .append(dannypx.foe.helper.FoeChat.sep())
                                .append(dannypx.foe.helper.FoeChat.white(rankStat))));
            }
            announcePersonalBest = false;
        }
        return true;
    }

    /// Puts a held-back bar into chat. With {@code force} false it only does so once the wait for
    /// our /contest output is over (called every tick, so a lone bar is never lost).
    private void flushHeldSeparator(boolean force) {
        if (heldSeparator == null) return;
        if (!force && System.currentTimeMillis() <= hideUntil) return;
        Component bar = heldSeparator;
        heldSeparator = null;
        chatSink.accept(bar);
        lastShownWasSeparator = true;
    }

    /// "No contests active!" (and its wordings): what /contest says when no contest is on.
    static boolean isNoContestReply(String text) {
        String t = text.strip().toLowerCase(java.util.Locale.ROOT);
        return t.matches("^no (fishing )?contests? (is |are )?(currently )?(active|running|on)( right now)?[.!]*$");
    }

    /// A blank or bar-only chat line: the server draws its separators as struck-through spaces
    /// (or dashes/box lines), so the plain text is empty or only those characters.
    private static boolean isSeparator(String text) {
        return text.isBlank() || text.strip().chars().allMatch(c -> c == '-' || c == '=' || c == '_'
                || c == '─' || c == '━' || c == '▬' || c == '▭' || Character.isWhitespace(c));
    }

    /// "CONTESTS » 26.85lb → 27.45lb (+0.6lb)": the server telling you your contest catch improved.
    private static final java.util.regex.Pattern IMPROVED = java.util.regex.Pattern.compile("^CONTESTS?\\s*».*?→\\s*([0-9][0-9.,]*\\s*[A-Za-z\"]*)");
    /// A refresh we owe after an improvement that came too soon after the last one.
    private long refreshDueAt = 0L;

    public void onReceiveMessage(Component message) {
        String text = message.getString();

        // Your contest catch improved: show the new number right away, then quietly re-read the
        // rankings (your rank may have changed too).
        java.util.regex.Matcher improved = IMPROVED.matcher(text.strip());
        if (improved.find()) {
            String value = improved.group(1).trim();
            this.rankStat = value;
            this.personalBest = Math.max(this.personalBest, parseNumber(value));
            if (this.isContest) {
                // you're on the board: the participation mission counts now, and so does this contest (for contest
                // pets' streak)
                DailyQuestHandler.instance().onContestEntry();
                dannypx.foe.handler.store.StatsDataHandler.instance().addContestEntered(Math.floorDiv(serverNow(), 2 * HALF_HOUR));
                // re-read the rankings as soon as the server allows (with the new-best line once it's in)
                this.pendingPersonalBest = true;
                long now = System.currentTimeMillis();
                if (now < this.hideUntil) this.announcePersonalBest = true;      // a re-read is on its way already
                else this.refreshDueAt = Math.max(now, this.lastRefresh + MIN_REFRESH_GAP_MS);
            }
            return;
        }

        if (text.contains("FISHING CONTEST RANKINGS")) {
            this.lastUpdated = System.currentTimeMillis();
            this.isReset = false;
            // A new list is starting: forget the old places, or a list with fewer entries (the server leaves
            // out empty places) keeps the 2nd/3rd place from an earlier read.
            this.firstName = ""; this.firstStat = "";
            this.secondName = ""; this.secondStat = "";
            this.thirdName = ""; this.thirdStat = "";
            return;
        }

        if (text.startsWith("You → ")) {
            int arrow = text.indexOf(" → ") + 3;
            int paren = text.indexOf("(", arrow);
            this.rank = (paren > arrow ? text.substring(arrow, paren) : text.substring(arrow)).trim();
            this.rankStat = "";
            if (!this.rank.contains("Unranked") && paren > 0) {
                int close = text.indexOf(")", paren);
                if (close > paren) this.rankStat = text.substring(paren + 1, close);
            }
            int outOf = text.indexOf("(out of ");
            if (outOf >= 0) {
                int start = outOf + "(out of ".length();
                int end = text.indexOf(")", start);
                if (end > start) {
                    try {
                        this.totalParticipants = Integer.parseInt(text.substring(start, end).trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            return;
        }

        if (text.startsWith("Type: ")) {
            this.type = text.substring(text.indexOf(": ") + 2).trim();
            try {
                int from = text.indexOf(this.type, text.indexOf(": ") + 2);
                this.typeStyled = from < 0 ? null : dannypx.foe.helper.TextHelper.substring(message, from, from + this.type.length());
            } catch (RuntimeException e) {
                this.typeStyled = null;
            }
        } else if (text.startsWith("Location: ")) {
            this.location = text.substring(text.indexOf(": ") + 2).trim();
        } else if (text.startsWith("Level: ")) {
            String levels = text.substring(text.indexOf(": ") + 2);
            String[] parts = levels.split("-");
            if (parts.length == 2) {
                try {
                    this.levelLow = Integer.parseInt(parts[0].trim());
                    this.levelHigh = Integer.parseInt(parts[1].trim());
                } catch (NumberFormatException ignored) {
                }
            }
        } else if (text.startsWith("")) {
            String[] place = parsePlace(text, "");
            if (place != null) { this.firstName = place[0]; this.firstStat = place[1]; }
        } else if (text.startsWith("")) {
            String[] place = parsePlace(text, "");
            if (place != null) { this.secondName = place[0]; this.secondStat = place[1]; }
        } else if (text.startsWith("")) {
            String[] place = parsePlace(text, "");
            if (place != null) { this.thirdName = place[0]; this.thirdStat = place[1]; }
        }
    }

    /// "<glyph> Name → stat" to {name, stat}, or null when the line doesn't match.
    private static String[] parsePlace(String text, String glyph) {
        int nameStart = text.indexOf(glyph) + glyph.length();
        int arrow = text.indexOf(" →");
        int statStart = text.indexOf("→ ");
        if (arrow <= nameStart || statStart < 0) return null;
        return new String[]{text.substring(nameStart, arrow).trim(), text.substring(statStart + 2).trim()};
    }

    public boolean hasData() {
        return !this.type.isEmpty();
    }

    private void reset() {
        this.type = "";
        this.typeStyled = null;
        this.location = "";
        this.levelLow = 0;
        this.levelHigh = 0;
        this.lastUpdated = 0L;
        this.firstName = "";
        this.firstStat = "";
        this.secondName = "";
        this.secondStat = "";
        this.thirdName = "";
        this.thirdStat = "";
        this.rank = "Unranked";
        this.rankStat = "";
        this.totalParticipants = 0;
        this.personalBest = 0f;
        this.isReset = true;
    }
}
