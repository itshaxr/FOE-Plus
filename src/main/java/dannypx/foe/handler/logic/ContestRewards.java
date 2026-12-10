package dannypx.foe.handler.logic;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What fishing contests paid you this session, for the Session Summary. Your place comes in the "FISHING CONTEST
 * RANKINGS (ENDED)" block ("You → #1 (1.28lb) (out of 3)"), then what you got under "FISHING CONTEST PLACEMENT":
 * <pre>
 * FISHING CONTEST PLACEMENT
 * Rewards:
 *  $100K
 *  10Klxp
 *  6x Subtropical Shard
 *  Wolf Pet
 * </pre>
 */
public final class ContestRewards {
    private ContestRewards() {}

    static final Pattern PLACEMENT = Pattern.compile("^fishing contest placement\\b", Pattern.CASE_INSENSITIVE);
    static final Pattern YOU = Pattern.compile("^you\\s*(?:→|->)\\s*#(\\d+).*?\\(out of (\\d+)\\)", Pattern.CASE_INSENSITIVE);
    static final Pattern XP = Pattern.compile("^\\+?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kmb])?\\s*lxp$", Pattern.CASE_INSENSITIVE);
    static final Pattern ITEM = Pattern.compile("^\\+?\\s*(?:(\\d{1,5})\\s*x\\s+)?([A-Za-z][A-Za-z' -]{1,40})$");
    static final long AFTER_MS = 2_500L;

    private static long placementAt = -1L;
    /// The contest's type and place, from its rankings ("Type: Heaviest Basses", "Location: Toledo Bend Reservoir").
    private static String lastType = "", lastLocation = "";
    static final Pattern TYPE = Pattern.compile("^type:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    static final Pattern WHERE = Pattern.compile("^location:\\s*(.+)$", Pattern.CASE_INSENSITIVE);
    /// This contest in the all-time history, filled in as its reward lines come.
    private static dannypx.foe.handler.store.History.Contest record;
    private static int lastRank = 0, lastOutOf = 0;
    private static long lastRankAt = 0L;

    /// This session's contests: how many paid you, your best place, and what they paid.
    public static int placed = 0, bestRank = 0;
    public static double money = 0, xp = 0;
    public static int shards = 0;
    public static final Map<String, Integer> items = new LinkedHashMap<>();

    public static void reset() {
        placed = bestRank = shards = 0;
        money = xp = 0;
        items.clear();
        placementAt = -1L;
    }

    /// Every game message.
    public static void onGameMessage(String raw) {
        String text = RewardShards.clean(raw);
        // a player's chat (public "! [302] name » ...", staff, crew or party: every chat line has a "»") is never yours
        if (text.isEmpty() || text.startsWith("!") || text.contains("»")) return;
        long now = System.currentTimeMillis();
        Matcher tm = TYPE.matcher(text);
        if (tm.matches()) { lastType = tm.group(1).trim(); return; }
        Matcher wm = WHERE.matcher(text);
        if (wm.matches()) { lastLocation = wm.group(1).trim(); return; }
        Matcher you = YOU.matcher(text);
        if (you.find()) {
            lastRank = Integer.parseInt(you.group(1));
            lastOutOf = Integer.parseInt(you.group(2));
            lastRankAt = now;
            return;
        }
        if (PLACEMENT.matcher(text).find()) {
            placementAt = now;
            placed++;
            boolean recent = now - lastRankAt < 120_000L && lastRank > 0;
            if (recent && (bestRank == 0 || lastRank < bestRank)) bestRank = lastRank;
            record = dannypx.foe.handler.store.History.newContest();
            record.type = lastType;
            record.location = lastLocation;
            record.rank = recent ? lastRank : 0;
            record.outOf = recent ? lastOutOf : 0;
            return;
        }
        if (placementAt < 0 || now - placementAt > AFTER_MS) return;
        if (RewardShards.REWARDS.matcher(text).matches()) return;
        double m = RewardShards.rewardMoneyIn(text);
        if (m > 0) { money += m; if (record != null) { record.money += m; dannypx.foe.handler.store.History.contestChanged(); } return; }
        Matcher x = XP.matcher(text);
        if (x.matches()) {
            double v = RewardShards.amount(x.group(1), x.group(2));
            xp += v;
            if (record != null) { record.xp += v; dannypx.foe.handler.store.History.contestChanged(); }
            return;
        }
        Matcher it = ITEM.matcher(text);
        if (it.matches()) {
            int n = it.group(1) == null ? 1 : Integer.parseInt(it.group(1));
            String name = it.group(2).trim();
            if (name.toLowerCase(Locale.ROOT).endsWith(" shard")) { shards += n; if (record != null) record.shards += n; }
            else { items.merge(name, n, Integer::sum); if (record != null) record.items.merge(name, n, Integer::sum); }
            if (record != null) dannypx.foe.handler.store.History.contestChanged();
        }
    }
}
