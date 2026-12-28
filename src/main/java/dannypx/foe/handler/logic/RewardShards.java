package dannypx.foe.handler.logic;

import net.minecraft.ChatFormatting;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shards that come as a reward, not fished up: the server lists them line by line under its heading.
 * <ul>
 * <li>"QUEST Complete [#3]", then " + 2x Savanna Shard"</li>
 * <li>"MED SEA MINI EVENT » MISSION COMPLETE" / "DAILY MISSIONS » MISSION COMPLETE", then " + 7x Mediterranean Shard"</li>
 * <li>"FISHING CONTEST PLACEMENT", "Rewards:", then " 3x Continental Shard"</li>
 * <li>"You opened a Standard Strongbox and received:", then "+ 5x Monsoon Shard"</li>
 * </ul>
 * They're counted apart from the shards you fish up (Count reward shards adds them to the Shards totals), and a shard
 * of theirs turning up in your inventory just after isn't taken for a fished one.
 */
public final class RewardShards {
    private RewardShards() {}

    /// A heading the reward lines come under.
    static final Pattern HEADING = Pattern.compile("^(quest complete\\b|.*\\bmission complete\\b|fishing contest placement\\b|you opened an? .*\\breceived:?)",
            Pattern.CASE_INSENSITIVE);
    /// One reward line with shards: " + 2x Savanna Shard", " 3x Continental Shard", "+ 5x Monsoon Shard".
    static final Pattern LINE = Pattern.compile("^\\+?\\s*(\\d{1,4})\\s*x\\s+([A-Za-z' -]+?\\s+Shard)$", Pattern.CASE_INSENSITIVE);
    /// The reward lines come straight after their heading (the same moment): this long after it, a line is no reward.
    static final long AFTER_MS = 2_000L;

    private static long headingAt = -1L;
    /// What the last heading was: a quest's, or a mini event mission's.
    private static boolean headingQuest, headingMission, headingBox;
    /// When the last "Rewards:" line came (-1: none yet).
    private static long rewardsAt = -1L;
    static final Pattern REWARDS = Pattern.compile("^rewards:?$", Pattern.CASE_INSENSITIVE);
    /// Reward shards lately (lower-case name, count, when), so their item isn't counted as fished.
    private static final java.util.ArrayDeque<Object[]> recent = new java.util.ArrayDeque<>();
    static final long ITEM_MS = 5_000L;

    /// Every game message.
    public static void onGameMessage(String raw) {
        String text = clean(raw);
        if (text.isEmpty()) return;
        long now = System.currentTimeMillis();
        boolean after = now - headingAt <= AFTER_MS;
        int n = shardsIn(text, after);
        if (n == -1) {
            headingAt = now;
            String l = text.toLowerCase(Locale.ROOT);
            headingQuest = l.startsWith("quest complete");
            headingMission = l.contains("mission complete");
            headingBox = l.startsWith("you opened");
            return;
        }
        // money, for the Session Summary: fish sold, and a reward's money line (under a quest, mission or contest
        // heading, or under the "Rewards:" of a collection or power tier going up)
        if (REWARDS.matcher(text).matches()) { rewardsAt = now; return; }
        double sold = soldIn(text);
        if (sold > 0) SessionStatsHandler.instance().onSold(sold);
        else if (after || now - rewardsAt <= AFTER_MS) SessionStatsHandler.instance().onReward(rewardMoneyIn(text));
        if (n > 0) {
            Matcher m = LINE.matcher(text);
            String name = m.matches() ? m.group(2).toLowerCase(Locale.ROOT) : "";
            recent.addLast(new Object[]{name, n, now});
            while (recent.size() > 32) recent.pollFirst();
            dannypx.foe.handler.store.StatsDataHandler.instance().addRewardShards(n);
            // the mini event weekend counts the shards you get at its place from quests, missions (the mini event's and
            // your dailies) and contests (not strongboxes)
            if (!headingBox || !after) {
                int kind = headingQuest ? 0 : headingMission ? 1 : 2;
                dannypx.foe.helper.Safe.run("mini weekend reward shards", () -> MiniWeekend.onRewardShards(kind, name, n));
                dannypx.foe.helper.Safe.run("christmas event reward shards", () -> ChristmasEvent.onRewardShards(kind, name, n));
            }
        }
    }

    /// "SELL » You just earned $2.97K from selling your fish!"
    static final Pattern SOLD = Pattern.compile("^sell\\s*»\\s*you just earned\\s*\\$\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kmbt])?\\s+from selling\\b.*",
            Pattern.CASE_INSENSITIVE);
    /// A reward's money line: " + $4.88K" (a quest), "  $100K" (a contest placement).
    static final Pattern MONEY_LINE = Pattern.compile("^\\+?\\s*\\$\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)\\s*([kmbt])?$", Pattern.CASE_INSENSITIVE);

    /// Package-private for tests: the money a "SELL » You just earned..." line says, else 0.
    public static double soldIn(String text) {
        if (text.startsWith("!")) return 0;
        Matcher m = SOLD.matcher(text);
        return m.matches() ? amount(m.group(1), m.group(2)) : 0;
    }

    /// Package-private for tests: the money on a reward line (" + $4.88K"), else 0.
    static double rewardMoneyIn(String text) {
        if (text.startsWith("!")) return 0;
        Matcher m = MONEY_LINE.matcher(text);
        return m.matches() ? amount(m.group(1), m.group(2)) : 0;
    }

    /// "4.88", "K" → 4880.
    static double amount(String number, String unit) {
        try {
            double v = Double.parseDouble(number.replace(",", ""));
            String u = unit == null ? "" : unit.toLowerCase(Locale.ROOT);
            return v * switch (u) { case "k" -> 1e3; case "m" -> 1e6; case "b" -> 1e9; case "t" -> 1e12; default -> 1; };
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /// Package-private for tests: -1 for a heading, the shards on a reward line (while `afterHeading`), else 0.
    static int shardsIn(String text, boolean afterHeading) {
        if (text.startsWith("!")) return 0;                 // a player's chat
        if (HEADING.matcher(text).find()) return -1;
        if (!afterHeading) return 0;
        Matcher m = LINE.matcher(text);
        if (!m.matches()) return 0;
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /// `count` of a shard just turned up in your inventory: how many of them are a reward's (and taken off the list)
    /// rather than fished. By the item's name ("Arid Shard"): its type is the same for every shard, and going by that
    /// none ever matched, so a reward that came in with a catch was counted as fished too.
    public static int rewardPart(String itemName, int count) {
        String name = CatchingHandler.letters(clean(itemName));
        if (name.isEmpty() || count <= 0) return 0;
        long now = System.currentTimeMillis();
        recent.removeIf(r -> now - (long) r[2] > ITEM_MS);
        int left = count;
        for (var it = recent.iterator(); it.hasNext() && left > 0; ) {
            Object[] r = it.next();
            if (!name.equals(CatchingHandler.letters((String) r[0]))) continue;
            int took = Math.min(left, (int) r[1]);
            left -= took;
            // (the rest of it can be in another slot)
            if (took == (int) r[1]) it.remove();
            else r[1] = (int) r[1] - took;
        }
        return count - left;
    }

    static String clean(String raw) {
        String text = ChatFormatting.stripFormatting(raw == null ? "" : raw);
        if (text == null) return "";
        return text.replace("\\n", "\n").replaceAll("[\\uE000-\\uF8FF]", " ").strip();
    }
}
