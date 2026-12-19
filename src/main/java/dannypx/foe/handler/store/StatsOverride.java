package dannypx.foe.handler.store;

import dannypx.foe.handler.store.StatsDataHandler.Stat;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.item.FishTagObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Counts from the server (/collections, /stats) against the All-Time stats. A number you typed in yourself (Edit
 * All-Time Stats) is trusted: when the server says something else, you're shown both and asked which to keep. Every
 * other number just takes the server's.
 */
public final class StatsOverride {
    private StatsOverride() {}

    /// One number the server would change: `category` null is the fish total.
    public record Change(String category, String field, int was, int now) {
        String key() {
            return category == null ? TOTAL : "fish:" + category + ":" + field;
        }

        String label() {
            if (category == null) return "Caught";
            String f = field.isEmpty() ? field : Character.toUpperCase(field.charAt(0)) + field.substring(1);
            return f.replace('_', ' ');
        }
    }

    static final String TOTAL = "fish:total";

    /// The ones you set by hand that the server disagrees with, waiting for your answer.
    private static List<Change> waiting = List.of();
    private static String waitingFrom = "";

    /// Marks a number as typed in by hand (Edit All-Time Stats).
    static void setByHand(StatsDataHandler.StatsDataModel data, String key) {
        if (data.setByHand == null) data.setByHand = new HashMap<>();
        data.setByHand.put(key, System.currentTimeMillis());
        if (data.keptOverServer != null) data.keptOverServer.remove(key);
    }

    static String fishKey(String category, String field) {
        return "fish:" + category + ":" + field;
    }

    /// What would change if the server's numbers were put in, changing nothing: "Rare 35,293 → 35,295" (FOE+'s,
    /// then the server's), Caught first.
    public static List<String> differences(int total, Map<String, Map<String, Integer>> counts) {
        var data = StatsDataHandler.instance().getStatsData();
        List<String> out = new ArrayList<>();
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.US);
        if (total >= 0 && data.fishTotal != total) out.add("Caught " + nf.format(data.fishTotal) + " → " + nf.format(total));
        for (var cat : counts.entrySet()) {
            for (var f : cat.getValue().entrySet()) {
                Map<String, Stat<Integer, Integer>> m = data.fishData == null ? null : data.fishData.get(cat.getKey());
                Stat<Integer, Integer> old = m == null ? null : m.get(f.getKey());
                int was = old == null || old.amount() == null ? 0 : old.amount();
                if (was != f.getValue()) out.add(new Change(cat.getKey(), f.getKey(), was, f.getValue()).label() + " " + nf.format(was) + " → " + nf.format(f.getValue()));
            }
        }
        return out;
    }

    /// What the server says, from `from` ("/collections"): the total (or -1 if it didn't say) and counts by
    /// category → field. Applies the ones you didn't type in; asks about the ones you did. Returns what changed
    /// straight away (for the chat line), as "Name was → now".
    public static List<String> offer(String from, int total, Map<String, Map<String, Integer>> counts) {
        StatsDataHandler stats = StatsDataHandler.instance();
        var data = stats.getStatsData();
        List<Change> all = new ArrayList<>();
        if (total >= 0 && data.fishTotal != total) all.add(new Change(null, "", data.fishTotal, total));
        for (var cat : counts.entrySet()) {
            for (var f : cat.getValue().entrySet()) {
                Map<String, Stat<Integer, Integer>> m = data.fishData == null ? null : data.fishData.get(cat.getKey());
                Stat<Integer, Integer> old = m == null ? null : m.get(f.getKey());
                int was = old == null || old.amount() == null ? 0 : old.amount();
                if (was != f.getValue()) all.add(new Change(cat.getKey(), f.getKey(), was, f.getValue()));
            }
        }
        List<Change> now = new ArrayList<>(), ask = new ArrayList<>();
        for (Change c : all) {
            boolean byHand = data.setByHand != null && data.setByHand.containsKey(c.key());
            Integer kept = data.keptOverServer == null ? null : data.keptOverServer.get(c.key());
            if (!byHand) now.add(c);
            else if (kept == null || kept != c.now()) ask.add(c);   // you kept yours over this very number: not asked again
        }
        apply(now);
        List<String> out = new ArrayList<>();
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.US);
        for (Change c : now) out.add(c.label() + " " + nf.format(c.was()) + " → " + nf.format(c.now()));
        if (!ask.isEmpty()) {
            waiting = ask;
            waitingFrom = from;
            askAbout(ask, from);
        }
        return out;
    }

    /// Puts the server's numbers in, keeping every dry streak.
    private static void apply(List<Change> changes) {
        if (changes.isEmpty()) return;
        StatsDataHandler stats = StatsDataHandler.instance();
        var data = stats.getStatsData();
        for (Change c : changes) if (c.category() == null) stats.setFishTotalKeepingStreaks(c.now());
        if (data.fishData == null) data.fishData = new HashMap<>();
        boolean variants = false;
        for (Change c : changes) {
            if (c.category() == null) continue;
            Map<String, Stat<Integer, Integer>> cat = data.fishData.computeIfAbsent(c.category(), k -> new HashMap<>());
            Stat<Integer, Integer> old = cat.get(c.field());
            cat.put(c.field(), new Stat<>(c.now(), old == null || old.caughtOn() == null ? data.fishTotal : old.caughtOn()));
            if (c.category().equals(FishTagObject.VARIANT)) variants = true;
        }
        boolean totalChanged = changes.stream().anyMatch(c -> c.category() == null);
        if (variants || totalChanged) {
            // normal fish: all the rest (unless you set that one yourself)
            Map<String, Stat<Integer, Integer>> v = data.fishData.computeIfAbsent(FishTagObject.VARIANT, k -> new HashMap<>());
            if (data.setByHand == null || !data.setByHand.containsKey(fishKey(FishTagObject.VARIANT, "normal"))) {
                int special = 0;
                for (var e : v.entrySet())
                    if (!e.getKey().equals("normal") && e.getValue() != null && e.getValue().amount() != null) special += e.getValue().amount();
                Stat<Integer, Integer> normal = v.get("normal");
                v.put("normal", new Stat<>(Math.max(0, data.fishTotal - special), normal == null || normal.caughtOn() == null ? data.fishTotal : normal.caughtOn()));
            }
        }
        stats.markChanged();
    }

    private static void askAbout(List<Change> ask, String from) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.US);
        MutableComponent msg = FoeChat.line("STATS", FoeChat.GOLD)
                .append(Component.literal("You typed in " + (ask.size() == 1 ? "this number" : "these numbers") + " yourself, but " + from + " says otherwise:")
                        .withStyle(ChatFormatting.YELLOW));
        for (Change c : ask) {
            int diff = c.now() - c.was();
            msg.append(Component.literal("\n  " + c.label() + ": ").withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("yours " + nf.format(c.was())).withStyle(ChatFormatting.AQUA))
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.literal("server " + nf.format(c.now())).withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(" (" + (diff > 0 ? "+" : "") + nf.format(diff) + ")").withStyle(ChatFormatting.GRAY));
        }
        msg.append(Component.literal("\n  "))
                .append(button("[Use the server's]", ChatFormatting.GREEN, "/foe stats override use",
                        "Put in " + from + "'s numbers (your dry streaks are kept)"))
                .append(Component.literal("  "))
                .append(button("[Keep mine]", ChatFormatting.AQUA, "/foe stats override keep",
                        "Keep what you typed in (you won't be asked again unless the server's number changes)"));
        mc.player.displayClientMessage(msg, false);
    }

    private static Component button(String text, ChatFormatting colour, String command, String hover) {
        return Component.literal(text).withStyle(st -> st.withColor(colour).withBold(true)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    /// Your answer: `use` puts the server's numbers in (and they're the server's from then on), else yours are kept.
    public static void answer(boolean use) {
        List<Change> list = waiting;
        waiting = List.of();
        if (list.isEmpty()) {
            FoeChat.info("Nothing waiting to be answered", FoeChat.YELLOW);
            return;
        }
        var data = StatsDataHandler.instance().getStatsData();
        if (use) {
            dannypx.foe.handler.io.StatsSnapshots.take(dannypx.foe.handler.io.StatsSnapshots.BEFORE_COLLECTIONS);
            if (data.setByHand != null) for (Change c : list) data.setByHand.remove(c.key());
            apply(list);
            FoeChat.info("Put in " + waitingFrom + "'s numbers", FoeChat.GREEN);
        } else {
            if (data.keptOverServer == null) data.keptOverServer = new HashMap<>();
            for (Change c : list) data.keptOverServer.put(c.key(), c.now());
            StatsDataHandler.instance().markChanged();
            FoeChat.info("Kept your numbers", FoeChat.AQUA);
        }
    }
}
