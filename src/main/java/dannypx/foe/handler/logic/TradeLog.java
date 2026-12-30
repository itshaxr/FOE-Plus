package dannypx.foe.handler.logic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import dannypx.foe.handler.renderer.TradeValueBox;
import dannypx.foe.item.ValidateItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Trade History: while a trade menu ("Trade with Jukobell") is open, what each side has put in is kept, item by item,
 * with what it's worth on your prices right then (the same as the trade's value tags: fish at their sell value, bait
 * and items at your Bait & Item Prices, pets at your Pet Prices, a range). When the server says
 * "TRADE » The trade was finished." it's saved; a cancelled trade isn't. Kept in
 * config/fishonmcextras/trade_history.json, the newest {@value #KEEP} (with no time limit).
 */
public final class TradeLog {
    private TradeLog() {}

    static final int KEEP = 2000;
    /// A trade's last look this long before "finished" is still that trade's.
    static final long FRESH_MS = 60_000L;

    /// One line of a side: what it is, how many, what it was worth (low, high; both 0 and `priced` false when
    /// there's no price for it), its colour, a few words under it ("Legendary · 82%") and its picture.
    public static final class Entry {
        public String kind;       // fish, bait, item, pet, money, other
        public String name;
        public long count;
        public long low, high;
        public boolean priced;
        public int color;
        public String sub;
        /// Its picture: an id in the file's shared pictures (the same picture is kept once for every trade).
        public String iconId;
        /// (A picture kept on the line itself: not written any more.)
        public JsonElement icon;
        /// The picture to draw (made from `icon` the first time, or kept from the menu).
        public transient ItemStack stack;
    }

    public static final class Trade {
        public String partner;
        public long at;
        public String place;
        public List<Entry> gave = new ArrayList<>();
        public List<Entry> got = new ArrayList<>();

        /// The four totals, worked out once (a saved trade doesn't change).
        private transient long[] sums;

        private long[] sums() {
            if (sums == null) sums = new long[]{sum(gave, false), sum(gave, true), sum(got, false), sum(got, true)};
            return sums;
        }

        public long gaveLow() { return sums()[0]; }
        public long gaveHigh() { return sums()[1]; }
        public long gotLow() { return sums()[2]; }
        public long gotHigh() { return sums()[3]; }

        /// What you came out with, at the middle of any pet ranges.
        public long net() {
            return (gotLow() + gotHigh()) / 2 - (gaveLow() + gaveHigh()) / 2;
        }

        /// -1 behind, 0 about even, 1 ahead (even: within $500 or 2% of the bigger side, or the ranges decide).
        public int verdict() {
            long lo = gotLow() - gaveHigh(), hi = gotHigh() - gaveLow();
            long big = Math.max((gotLow() + gotHigh()) / 2, (gaveLow() + gaveHigh()) / 2);
            long even = Math.max(500L, big / 50);
            if (lo > even) return 1;
            if (hi < -even) return -1;
            return 0;
        }

        private static long sum(List<Entry> side, boolean high) {
            long t = 0;
            for (Entry e : side) if (e.priced) t += high ? e.high : e.low;
            return t;
        }
    }

    static final class Saved {
        int version = 1;
        List<Trade> trades = new ArrayList<>();
        /// Every picture the trades use, once each, by id.
        Map<String, JsonElement> icons = new java.util.HashMap<>();
    }

    private static final Gson GSON = new GsonBuilder().create();
    private static Saved saved;

    private static Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir()
                .resolve(dannypx.foe.FishOnMCExtras.MOD_ID).resolve("trade_history.json");
    }

    /// Read the file now, off the game's thread (on joining), so opening Trade History later doesn't wait for it.
    public static void preload() {
        net.minecraft.util.Util.ioPool().execute(TradeLog::saved);
    }

    private static synchronized Saved saved() {
        if (saved != null) return saved;
        Saved loaded = new Saved();
        try {
            Path f = file();
            if (Files.exists(f)) {
                Saved s = GSON.fromJson(Files.readString(f), Saved.class);
                if (s != null && s.trades != null) loaded = s;
            }
        } catch (Throwable ignored) {
            // an empty history then
        }
        if (loaded.icons == null) loaded.icons = new java.util.HashMap<>();
        loaded.trades.removeIf(t -> t == null || t.partner == null);
        for (Trade t : loaded.trades) {
            t.partner = withoutCountdown(t.partner);
            if (t.gave == null) t.gave = new ArrayList<>();
            if (t.got == null) t.got = new ArrayList<>();
            t.gave.removeIf(e -> e == null);
            t.got.removeIf(e -> e == null);
        }
        saved = loaded;
        return saved;
    }

    /// A line's picture, read from the file's shared pictures the first time.
    public static ItemStack picture(Entry e) {
        if (e.stack == null) {
            JsonElement json = e.iconId != null ? saved().icons.get(e.iconId) : e.icon;
            e.stack = dannypx.foe.helper.ItemIcons.decode(json);
        }
        return e.stack;
    }

    /// Keeps a line's picture with the others (once for the same picture) and notes its id on the line.
    private static void keepPicture(Entry e) {
        JsonElement json = dannypx.foe.helper.ItemIcons.encode(e.stack);
        if (json == null) return;
        String text = json.toString();
        String id = Integer.toHexString(text.hashCode()) + "-" + text.length();
        saved().icons.putIfAbsent(id, json);
        e.iconId = id;
        e.icon = null;
    }

    private static void save() {
        Saved all = saved();
        // pictures no trade uses any more (after a delete) go
        java.util.Set<String> used = new java.util.HashSet<>();
        for (Trade t : all.trades) {
            for (Entry e : t.gave) if (e.iconId != null) used.add(e.iconId);
            for (Entry e : t.got) if (e.iconId != null) used.add(e.iconId);
        }
        all.icons.keySet().retainAll(used);
        // a copy to write, so the game can go on (the trades themselves don't change once saved)
        Saved copy = new Saved();
        copy.version = all.version;
        copy.trades = new ArrayList<>(all.trades);
        copy.icons = new java.util.HashMap<>(all.icons);
        Path f = file();
        net.minecraft.util.Util.ioPool().execute(() -> {
            try {
                String json = GSON.toJson(copy);
                Files.createDirectories(f.getParent());
                dannypx.foe.helper.WholeFile.write(f, json);
            } catch (Throwable ignored) {
                // kept for this game
            }
        });
    }

    /// Every saved trade, newest first.
    public static List<Trade> trades() {
        return saved().trades;
    }

    public static void delete(Trade t) {
        if (saved().trades.remove(t)) save();
    }

    //region The trade being made
    /// The open trade's last look, its partner, and when it was taken.
    private static Trade pending;
    private static long pendingAt;
    /// What the menu held last time it was looked at, to look again only when something changes.
    private static long lastSignature;

    /// "Aidanqt - 3s" → "Aidanqt": the trade's countdown is in its title while it finishes. (It used to be kept with the
    /// name, and made the last look, both sides just emptied, seem like someone else's trade: that one wasn't saved.)
    static String withoutCountdown(String partner) {
        return partner == null ? null : partner.replaceFirst("\\s+-\\s+\\d+\\s*s?$", "");
    }

    public static void tick(Minecraft mc) {
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
        String partner = withoutCountdown(TradeValueBox.partner(screen.getTitle().getString()));
        if (partner == null) return;
        long sig = signature(screen);
        // the same partner and nothing changed: still the same look, just newer
        if (pending != null && sig == lastSignature && partner.equals(pending.partner)) {
            pendingAt = System.currentTimeMillis();
            return;
        }
        lastSignature = sig;
        Trade now = read(screen, partner);
        // both sides suddenly empty (the server handing the items over as it finishes): keep the last full look
        boolean emptied = now.gave.isEmpty() && now.got.isEmpty();
        if (!emptied || pending == null || !partner.equals(pending.partner)) pending = now;
        pendingAt = System.currentTimeMillis();
    }

    /// The trade's slots in short: each item, how many and its name.
    private static long signature(AbstractContainerScreen<?> screen) {
        long h = 17;
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            ItemStack st = slot.getItem();
            h = h * 31 + slot.getContainerSlot();
            if (st.isEmpty()) continue;
            h = h * 31 + net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(st.getItem());
            h = h * 31 + st.getCount();
            h = h * 31 + st.getHoverName().getString().hashCode();
        }
        return h;
    }

    /// Every chat line (before anything hides one): a finished trade is saved, a cancelled one forgotten.
    public static void onGameMessage(String raw) {
        String text = RewardShards.clean(raw);
        if (text.isEmpty() || text.startsWith("!")) return;
        String t = text.toLowerCase(Locale.ROOT);
        if (!t.startsWith("trade")) return;
        if (t.matches("trade\\s*»\\s*the trade was finished\\.?")) {
            Trade done = pending;
            pending = null;
            if (done == null || System.currentTimeMillis() - pendingAt > FRESH_MS) return;
            if (done.gave.isEmpty() && done.got.isEmpty()) return;
            done.at = System.currentTimeMillis();
            done.place = place();
            for (Entry e : done.gave) keepPicture(e);
            for (Entry e : done.got) keepPicture(e);
            saved().trades.addFirst(done);
            while (saved().trades.size() > KEEP) saved().trades.removeLast();
            save();
            LoggerHandler.info("Trade History: saved the trade with " + done.partner + " (" + done.gave.size() + " given, " + done.got.size() + " got)");
        } else if (t.matches("trade\\s*»\\s*the trade was cancell?ed\\.?")) {
            pending = null;
        }
    }

    public static void onLeave() {
        pending = null;
    }

    private static String place() {
        try {
            String raw = dannypx.foe.handler.fetch.BossEventHandler.instance().getLocation().getString();
            var loc = dannypx.foe.helper.FoeLocations.fromName(RewardShards.clean(raw));
            return loc == null ? null : dannypx.foe.helper.FoeLocations.displayName(loc);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /// Both sides of the trade menu: your four columns on the left, theirs on the right (the middle column is the
    /// trade's own buttons).
    static Trade read(AbstractContainerScreen<?> screen, String partner) {
        Trade t = new Trade();
        t.partner = partner;
        Map<String, Entry> gave = new LinkedHashMap<>(), got = new LinkedHashMap<>();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container instanceof Inventory) continue;
            int col = slot.getContainerSlot() % 9;
            if (col == 4) continue;
            ItemStack st = slot.getItem();
            if (st.isEmpty()) continue;
            Entry e = entry(st);
            if (e == null) continue;
            add(col < 4 ? gave : got, e);
        }
        t.gave.addAll(gave.values());
        t.got.addAll(got.values());
        return t;
    }

    /// Same things go on one line (two stacks of the same bait, the same fish); each pet stays on its own.
    private static void add(Map<String, Entry> side, Entry e) {
        String key = e.kind.equals("pet") ? "pet#" + side.size() : e.kind + ":" + e.name + ":" + e.sub;
        Entry had = side.get(key);
        if (had == null) {
            side.put(key, e);
            return;
        }
        had.count += e.count;
        had.low += e.low;
        had.high += e.high;
        had.priced = had.priced && e.priced;
    }

    /// One stack as a line, or null for the trade's own buttons and panes.
    static Entry entry(ItemStack st) {
        Entry e = new Entry();
        e.name = name(st);
        e.stack = dannypx.foe.helper.ItemIcons.pictureOf(st);
        e.color = nameColor(st);
        var fish = ValidateItem.isFish(st);
        if (fish.value1()) {
            e.kind = "fish";
            e.count = Math.max(1, st.getCount());
            long v = Math.round(fish.value2().getSellValue() * e.count);
            e.low = e.high = v;
            e.priced = true;
            String r = fish.value2().getRarity();
            int rc = dannypx.foe.helper.FoeLocations.rarityColor(r);
            if (rc >= 0) e.color = rc;
            e.sub = r.isEmpty() ? "Fish" : SessionSummary.rarityName(r) + " fish";
            return e;
        }
        long bait = dannypx.foe.handler.logic.BaitboxHandler.stackValue(st);
        if (bait >= 0) {
            e.kind = "bait";
            e.count = Math.max(1, dannypx.foe.handler.logic.BaitboxHandler.countOf(st));
            e.low = e.high = bait;
            e.priced = true;
            int r = dannypx.foe.handler.logic.BaitboxHandler.rarityOf(st);
            e.sub = r >= 0 && r < SessionSummary.RARITIES.length ? SessionSummary.rarityName(SessionSummary.RARITIES[r]) + " bait" : "Bait";
            if (r >= 0 && r < SessionSummary.RARITIES.length) e.color = SessionSummary.rarityColor(SessionSummary.RARITIES[r]);
            return e;
        }
        long item = dannypx.foe.handler.store.ItemPrices.stackValue(st);
        if (item >= 0) {
            e.kind = "item";
            e.count = Math.max(1, dannypx.foe.handler.logic.BaitboxHandler.countOf(st));
            e.low = e.high = item;
            e.priced = true;
            e.sub = "Item";
            return e;
        }
        var pet = ValidateItem.isPet(st);
        if (pet.value1() && pet.value2() != null) {
            e.kind = "pet";
            e.count = 1;
            String rarity = dannypx.foe.helper.Safe.get("trade pet rarity",
                    () -> dannypx.foe.screens.element.hud.PetPanelElement.rarityOf(pet.value2()), "");
            int rc = dannypx.foe.helper.FoeLocations.rarityColor(rarity);
            if (rc >= 0) e.color = rc;
            String pct = dannypx.foe.helper.Safe.get("trade pet rating", () -> Math.round(pet.value2().getTotalPercent() * 100.0) + "%", "");
            e.sub = (rarity == null || rarity.isEmpty() ? "Pet" : SessionSummary.rarityName(rarity)) + (pct.isEmpty() ? "" : " · " + pct);
            long[] p = TradeValueBox.petPrice(pet.value2());
            if (p != null) {
                e.low = p[0];
                e.high = p[1];
                e.priced = true;
            }
            return e;
        }
        // the trade's money button: "Money: 100" ("Money: 1.5K")
        long offered = TradeValueBox.moneyOf(st.getHoverName().getString());
        if (offered >= 0) {
            if (offered == 0) return null;
            return money(offered);
        }
        // money offered some other way: its amount in its name or text (anything else that isn't the server's
        // own item is one of the menu's buttons or panes)
        boolean server = ValidateItem.isType(st).value1();
        if (!server) {
            long d = TradeValueBox.dollars(st.getHoverName().getString());
            var lore = st.get(DataComponents.LORE);
            if (d < 0 && lore != null) for (Component l : lore.lines()) { d = TradeValueBox.dollars(l.getString()); if (d >= 0) break; }
            return d > 0 ? money(d) : null;
        }
        e.kind = "other";
        e.count = Math.max(1, st.getCount());
        e.priced = false;
        e.sub = "Not priced yet";
        return e;
    }

    private static Entry money(long amount) {
        Entry e = new Entry();
        e.kind = "money";
        e.name = "Money";
        e.count = 1;
        e.low = e.high = amount;
        e.priced = true;
        e.color = 0x55FF55;
        e.sub = "Money offered";
        e.stack = new ItemStack(net.minecraft.world.item.Items.GOLD_NUGGET);
        return e;
    }

    /// The stack's name without the server's icon glyphs.
    private static String name(ItemStack st) {
        String n = RewardShards.clean(st.getHoverName().getString());
        return n.isEmpty() ? st.getItem().getName(st).getString() : n;
    }

    /// The colour the name is written in (its first coloured part), white when none.
    private static int nameColor(ItemStack st) {
        int[] c = {-1};
        st.getHoverName().visit((style, text) -> {
            if (c[0] < 0 && !text.isBlank() && style.getColor() != null) c[0] = style.getColor().getValue();
            return java.util.Optional.empty();
        }, net.minecraft.network.chat.Style.EMPTY);
        return c[0] < 0 ? 0xFFFFFF : c[0] & 0xFFFFFF;
    }
    //endregion

    /// "$45K", "$180–220K".
    public static String range(long low, long high) {
        return high > low ? SessionSummary.money(low) + "–" + SessionSummary.money(high).substring(1) : SessionSummary.money(low);
    }
}
