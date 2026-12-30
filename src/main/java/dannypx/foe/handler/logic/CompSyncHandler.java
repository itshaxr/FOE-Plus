package dannypx.foe.handler.logic;

import dannypx.foe.handler.store.VariantTracker;
import dannypx.foe.helper.FoeLocations;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the server's compendium (/comp) for the Variant Tracker without showing it: opens /comp, goes into each
 * location, steps its filter through Albino, Melanistic and Trophy (and through its pages), notes which species are
 * ticked and each species' totals, and goes back for the next location. Read only: it only clicks the locations, the
 * filter, the page arrows and Return.
 *
 * While the server has a menu open you can't cast, so it only runs when you aren't fishing (no bobber out for a
 * while), no server menu is open and you haven't just typed a command; FOE+'s own screens (the Variant Tracker) may
 * be open. The moment you do something (cast, click, open a menu, type) it closes /comp and carries on later from the
 * location it was at, even after you leave or restart (the locations read are saved). It clicks at an uneven, human
 * pace, never faster than a few clicks a second.
 *
 * It runs once: the first time you join on a version of FOE+ that has it (and again only if you press Rescan /comp).
 * After that your catches keep the tracker up to date, and so does any /comp page you open yourself (look()).
 */
public final class CompSyncHandler {
    private static final CompSyncHandler INSTANCE = new CompSyncHandler();

    public static CompSyncHandler instance() {
        return INSTANCE;
    }

    private CompSyncHandler() {}

    /// The filters read on each location page (the variants the tracker takes from /comp).
    private static final List<String> NEED = VariantTracker.FROM_COMP;
    /// Ticks on the main page all start with this title (a location page's title starts the same).
    private static final String TITLE_START = "\uEEE4\uD502";

    private static final long AFTER_JOIN_MS = 45_000L;
    private static final long QUIET_AFTER_FISHING_MS = 15_000L;
    private static final long QUIET_AFTER_TYPING_MS = 8_000L;
    private static final long COMMAND_GAP_MS = 5_500L;
    private static final long ANSWER_MS = 5_000L;
    /// After a page changes, wait this long with no more changes before reading it…
    private static final long SETTLE_MS = 250L;
    /// …and keep this between clicks: a different wait each time, between these two.
    private static final long CLICK_GAP_MIN_MS = 280L, CLICK_GAP_MAX_MS = 650L;
    private long clickGap = 400L;
    private final java.util.Random random = new java.util.Random();
    /// Stopped because you did something: try again after this long.
    private static final long PAUSE_MS = 15_000L;
    private static final int MAX_STEPS = 900;

    private boolean running = false;
    private boolean manual = false;
    private long joinedAt = 0L;
    private long notBefore = 0L;
    private boolean wanted = false;
    private int failedOpens = 0;
    private String pausedWhy = "";
    private boolean giveUp = false;

    /// The silent menu: its id, the server's state id, its slots, when it last changed and when we last clicked.
    private int containerId = -1;
    private int stateId = 0;
    private ItemStack[] slots = new ItemStack[0];
    private long openUntil = 0L;
    private long changedAt = 0L;
    private long clickedAt = 0L;
    private boolean awaitingChange = false;
    private int steps = 0;
    private String lastPageKey = "";
    private int samePage = 0;

    /// What's been read: the locations (name → slot on the main page), those done, and the one being read.
    private final Map<String, Integer> places = new LinkedHashMap<>();
    private final Map<String, Map<String, int[]>> expected = new HashMap<>();
    private final Set<String> done = new LinkedHashSet<>();
    private String target = null;
    /// For the location being read: species in order, per filter the names seen and the ticked ones, totals.
    private final LinkedHashMap<String, String> seenSpecies = new LinkedHashMap<>();
    private final Map<String, Set<String>> seenUnder = new HashMap<>();
    private final Map<String, Set<String>> tickedUnder = new HashMap<>();
    private final Map<String, Map<String, Integer>> totals = new HashMap<>();
    private final Map<String, float[]> bests = new HashMap<>();
    private final Map<String, Integer> filterClicks = new HashMap<>();
    private final Map<String, Integer> pageClicks = new HashMap<>();
    private final Map<String, Integer> rereads = new HashMap<>();
    private int rechecks = 0;
    private String status = "";

    /// When FOE+ last opened /comp, clicked in it or closed it.
    private long ownActionAt = 0L;
    private static final long MUTE_MS = 1_500L;

    /// Whether a sound the server plays now is most likely for a click of FOE+'s in the hidden /comp (see HiddenSounds):
    /// the answer to it is still to come, or it was just now.
    boolean waitingForItsSounds() {
        return running && (onItsWay() || System.currentTimeMillis() - ownActionAt < MUTE_MS);
    }

    long ownActionAt() {
        return ownActionAt;
    }

    /// Another hidden read of FOE+'s (the one /collections read) clicking or opening a menu: its sounds are muted too.
    public void noteOwnAction() {
        ownActionAt = System.currentTimeMillis();
    }

    public boolean running() {
        return running;
    }

    /// What it's doing, for the Variant Tracker ("" when nothing).
    public String status() {
        if (running) return "Reading /comp: " + VariantTracker.instance().scannedCount() + (places.isEmpty() ? "" : " of " + places.size()) + " locations";
        long wait = notBefore - System.currentTimeMillis();
        if (wanted && wait > 1_000L) return "Reading /comp paused (" + pausedWhy + "), carrying on in " + (wait + 999) / 1000 + "s";
        if (wanted) return "Reading /comp as soon as you're not fishing and no menu is open…";
        return status;
    }

    public void onJoin() {
        joinedAt = System.currentTimeMillis();
        VariantTracker.instance().onJoin();
        failedOpens = 0;
        giveUp = false;
        stop(false);
        places.clear();
        done.clear();
        status = "";
    }

    /// The Rescan /comp button: every location is read again.
    public void requestNow() {
        if (running) return;
        VariantTracker.instance().resetScan();
        failedOpens = 0;
        giveUp = false;
        wanted = true;
        manual = true;
        notBefore = 0L;
        status = "";
    }

    /// The server said to wait before /comp: send it again after that.
    public void retryIn(long ms) {
        openUntil = 0L;
        running = false;
        notBefore = System.currentTimeMillis() + Math.max(ms, 1_000L);
        wanted = true;
    }

    /// You typed a command or chat: stop for now.
    public void onUserActivity() {
        if (running) pause("you typed something");
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.player == null || mc.getConnection() == null) {
            if (running) stop(false);
            return;
        }
        dannypx.foe.helper.Safe.run("catches seen", () -> VariantTracker.instance().tick(dannypx.foe.handler.fetch.ScoreboardHandler.instance().getCatches().getString()));
        if (running) {
            // (not while it's still on its way: it would open for you to see once we'd stopped waiting for it)
            if (userBusy(mc) && !onItsWay()) { pause("you're playing"); return; }
            if (containerId == -1) {
                if (now > openUntil) {
                    if (++failedOpens >= 3) {
                        LoggerHandler.info("Comp: /comp didn't open 3 times, not trying again until you rejoin or press Read /comp");
                        status = "/comp didn't open";
                        stop(false);
                        wanted = false;
                        manual = false;
                        giveUp = true;
                    } else pause("/comp didn't open");
                }
                return;
            }
            if (awaitingChange && now - clickedAt > ANSWER_MS) { pause("the page didn't change"); return; }
            if (changedAt > clickedAt && now - changedAt >= SETTLE_MS && now - clickedAt >= clickGap) {
                awaitingChange = false;
                step(mc, now);
            }
            return;
        }
        if (!wanted && !giveUp && autoDue(now)) wanted = true;
        if (!wanted || now < notBefore || !canStart(mc, now)) return;
        start(mc, now);
    }

    /// The first scan hasn't finished yet (never run, or stopped part way).
    private boolean autoDue(long now) {
        if (joinedAt == 0L || now - joinedAt < AFTER_JOIN_MS) return false;
        return VariantTracker.instance().compReadAt() == 0L;
    }

    /// No server menu open, not fishing for a while, nothing typed just now, no other background read on its way.
    private boolean canStart(Minecraft mc, long now) {
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) return false;
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.ChatScreen) return false;
        if (mc.player.fishing != null) return false;
        SilentMenuHandler silent = SilentMenuHandler.instance();
        if (silent.sinceFishing() < QUIET_AFTER_FISHING_MS) return false;
        if (silent.sinceUserActivity() < QUIET_AFTER_TYPING_MS) return false;
        if (silent.sinceBackgroundCommand() < COMMAND_GAP_MS || YourClicks.justNow()) return false;
        return !silent.readBusy();
    }

    /// Asked for, or a page of it clicked, and the server hasn't answered yet.
    public boolean onItsWay() {
        long now = System.currentTimeMillis();
        if (!running) return false;
        return containerId == -1 ? now <= openUntil : awaitingChange && changedAt <= clickedAt && now - clickedAt <= ANSWER_MS;
    }

    /// You're about to open something: the hidden /comp is closed first (closing it after would close yours).
    public void makeRoom() {
        if (running && containerId != -1) pause("you clicked something");
    }

    /// You're doing something the open /comp would get in the way of.
    private static boolean userBusy(Minecraft mc) {
        if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) return true;
        if (mc.gui.screen() == null && (mc.options.keyUse.isDown() || mc.options.keyAttack.isDown())) return true;
        return mc.player != null && mc.player.fishing != null;
    }

    private void start(Minecraft mc, long now) {
        wanted = false;
        running = true;
        steps = 0;
        samePage = 0;
        lastPageKey = "";
        target = null;
        clearLocation();
        containerId = -1;
        openUntil = now + ANSWER_MS;
        clickedAt = now;
        changedAt = 0L;
        awaitingChange = false;
        int had = VariantTracker.instance().scannedCount();
        LoggerHandler.info("Comp: reading /comp" + (had == 0 ? "" : " (carrying on, " + had + " locations read)"));
        ownActionAt = now;
        ownNumber = YourClicks.next();
        SilentMenuHandler.instance().sendOwnCommand("comp");
    }

    //region Packets
    /// A menu opening: true when it's ours (kept from showing).
    public boolean onOpenScreen(int id, String title) {
        boolean comp = title != null && title.startsWith(TITLE_START);
        long now = System.currentTimeMillis();
        if (!running) {
            // one the server took so long over that the read was given up: still ours, so it's closed unseen
            if (!comp || ownActionAt == 0L || now - ownActionAt > LATE_MS || !YourClicks.nothingLost(ownNumber)) return false;
            boolean took = YourClicks.takesYours(ownNumber);
            ownNumber = 0L;   // (what opens now is yours)
            ownActionAt = 0L;
            Minecraft mc = Minecraft.getInstance();
            if (mc.getConnection() != null) mc.getConnection().send(new ServerboundContainerClosePacket(id));
            if (took) YourClicks.openYoursAgain();
            return true;
        }
        if (!comp || YourClicks.typedSince(ownNumber)) {
            // another menu replaced ours on the server: it's yours now, so nothing is closed
            containerId = -1;
            tookYours = false;
            pause("another menu opened");
            return false;
        }
        tookYours |= YourClicks.takesYours(ownNumber);
        containerId = id;
        failedOpens = 0;
        slots = new ItemStack[0];
        changedAt = now;
        return true;
    }

    /// The number of FOE+'s last action in /comp (see YourClicks); how long after it a /comp is still ours.
    private long ownNumber = 0L;
    private static final long LATE_MS = 20_000L;
    /// Ours came while you had a server menu open: that one's gone on the server.
    private boolean tookYours = false;

    public void onContent(int id, int state, List<ItemStack> items) {
        if (!running || id != containerId) return;
        int size = Math.max(0, items.size() - 36);
        slots = new ItemStack[size];
        for (int i = 0; i < size; i++) slots[i] = items.get(i);
        stateId = state;
        changedAt = System.currentTimeMillis();
    }

    public void onSlot(int id, int state, int slot, ItemStack item) {
        if (!running || id != containerId) return;
        stateId = state;
        if (slot >= 0 && slot < slots.length) {
            slots[slot] = item;
            changedAt = System.currentTimeMillis();
        }
    }

    public void onClose(int id) {
        if (running && id == containerId) {
            containerId = -1;
            pause("the server closed /comp");
        }
    }
    //endregion

    //region Reading
    private void step(Minecraft mc, long now) {
        if (++steps > MAX_STEPS) { stop(true); status = "Couldn't finish reading /comp"; LoggerHandler.info("Comp: too many steps, stopped"); return; }
        List<CompPage.Item> items = new ArrayList<>();
        for (int i = 0; i < slots.length; i++) {
            ItemStack s = slots[i];
            if (s == null || s.isEmpty()) continue;
            items.add(item(i, s));
        }
        CompPage page = CompPage.parse(items, slots.length);
        String key = page.kind + "|" + page.location + "|" + page.filter + "|" + page.tiles.size() + "|"
                + (page.tiles.isEmpty() ? "" : page.tiles.get(0).name());
        samePage = key.equals(lastPageKey) && rechecks == 0 ? samePage + 1 : 0;
        lastPageKey = key;
        if (samePage >= 3) { pause("a page didn't change"); return; }

        if (page.kind == CompPage.Kind.MAIN) onMain(page);
        else if (page.kind == CompPage.Kind.LOCATION) onLocation(page);
        else pause("an unknown page");
    }

    private void onMain(CompPage page) {
        // fewer locations than before: the page is still loading (it has shown 16 of 17 mid-load)
        if (page.places.size() < places.size()) { recheck("the main page didn't finish loading"); return; }
        if (page.places.size() > places.size()) places.clear();
        if (places.isEmpty()) {
            for (CompPage.Place p : page.places) {
                places.put(p.name(), p.slot());
                expected.put(p.name(), p.progress());
            }
        }
        target = null;
        for (CompPage.Place p : page.places) {
            FoeLocations.Location loc = FoeLocations.fromName(p.name());
            if (done.contains(p.name()) || (loc != null && VariantTracker.instance().isScanned(loc.id))) continue;
            target = p.name();
            clearLocation();
            click(p.slot());
            return;
        }
        finish();
    }

    private void onLocation(CompPage page) {
        if (target == null || page.location == null || !sameName(page.location, target) || done.contains(target)) {
            leave(page);
            return;
        }
        // the page is still changing over from the last filter: read it again in a moment
        if (!page.settled()) { recheck("a page didn't finish loading"); return; }
        String f = page.filter;
        for (CompPage.Tile t : page.tiles) {
            seenSpecies.putIfAbsent(t.name(), VariantTracker.idFor(t.name()));
            String id = seenSpecies.get(t.name());
            for (var e : t.totals().entrySet()) totals.computeIfAbsent(e.getKey(), k -> new HashMap<>()).put(id, e.getValue());
            if (t.best() != null) bests.put(id, t.best());
            if (f != null) {
                seenUnder.computeIfAbsent(f, k -> new LinkedHashSet<>()).add(t.name());
                // the newest read of each species counts (a page read again corrects the last read)
                if (t.caught()) tickedUnder.computeIfAbsent(f, k -> new LinkedHashSet<>()).add(id);
                else tickedUnder.computeIfAbsent(f, k -> new LinkedHashSet<>()).remove(id);
            }
        }
        // the filter on isn't complete yet: the other pages
        if (f != null && page.of > 0 && seenUnder.getOrDefault(f, Set.of()).size() < page.of) {
            int turns = pageClicks.merge(f, 1, Integer::sum);
            if (turns <= 12) {
                if (page.next >= 0) { click(page.next); return; }
                if (page.prev >= 0) { click(page.prev); return; }
            }
            LoggerHandler.info("Comp: " + target + " " + f + " shows " + seenUnder.getOrDefault(f, Set.of()).size() + " of " + page.of + " species");
        }
        // every species seen under this filter: as many ticked as its heading says, else read it again
        if (f != null && NEED.contains(f) && page.got >= 0 && seenUnder.getOrDefault(f, Set.of()).size() >= page.of) {
            int ticks = tickedUnder.getOrDefault(f, Set.of()).size();
            if (ticks != page.got) {
                int again = rereads.merge(f, 1, Integer::sum);
                if (again <= 3) {
                    LoggerHandler.info("Comp: " + target + " " + f + " read " + ticks + " ticked, heading says " + page.got + ": reading it again");
                    seenUnder.remove(f);
                    pageClicks.remove(f);
                    recheck("reading again");
                    return;
                }
                LoggerHandler.info("Comp: " + target + " " + f + " still " + ticks + " ticked, heading says " + page.got);
            }
        }
        for (String need : NEED) {
            if (seenUnder.containsKey(need)) continue;
            if (filterClicks.merge(target, 1, Integer::sum) > 14) { pause("the filter didn't reach " + need); return; }
            click(page.hopper);
            return;
        }
        commitLocation(page.of);
        leave(page);
    }

    /// Back to the main page: Return, or from a later page Back to the first page first.
    private void leave(CompPage page) {
        if (page.back >= 0) click(page.back);
        else if (page.prev >= 0) click(page.prev);
        else pause("no way back to the main page");
    }

    private void commitLocation(int of) {
        FoeLocations.Location loc = FoeLocations.fromName(target);
        if (loc == null) {
            LoggerHandler.info("Comp: skipped " + target + " (unknown location)");
            done.add(target);
            return;
        }
        List<VariantTracker.Species> list = new ArrayList<>();
        for (var e : seenSpecies.entrySet()) list.add(new VariantTracker.Species(e.getKey(), e.getValue()));
        Map<String, Set<String>> ticked = new HashMap<>();
        for (String v : NEED) ticked.put(v, tickedUnder.getOrDefault(v, Set.of()));
        Map<String, Map<String, Integer>> sums = new HashMap<>();
        for (String v : NEED) sums.put(v, totals.getOrDefault(v, Map.of()));
        VariantTracker.instance().applyComp(loc.id, list, ticked, sums, bests);
        VariantTracker.instance().markScanned(loc.id);
        StringBuilder b = new StringBuilder("Comp: " + target + " " + list.size() + " species");
        Map<String, int[]> exp = expected.getOrDefault(target, Map.of());
        for (String v : NEED) {
            int n = ticked.get(v).size();
            int[] e = exp.get(v);
            b.append(", ").append(v).append(' ').append(n).append('/').append(list.size());
            if (e != null && (e[0] != n || e[1] != list.size())) b.append(" (main page says ").append(e[0]).append('/').append(e[1]).append(")");
        }
        LoggerHandler.info(b.toString());
        done.add(target);
    }

    private void finish() {
        VariantTracker.instance().compDone(System.currentTimeMillis());
        LoggerHandler.info("Comp: read all " + VariantTracker.instance().scannedCount() + " locations");
        status = "Read /comp: all " + VariantTracker.instance().scannedCount() + " locations";
        done.clear();
        places.clear();
        manual = false;
        stop(true);
    }

    private static boolean sameName(String a, String b) {
        FoeLocations.Location la = FoeLocations.fromName(a), lb = FoeLocations.fromName(b);
        if (la != null && lb != null) return la == lb;
        return CompPage.plain(a).equals(CompPage.plain(b));
    }

    private void clearLocation() {
        seenSpecies.clear();
        seenUnder.clear();
        tickedUnder.clear();
        totals.clear();
        bests.clear();
        pageClicks.clear();
        rereads.clear();
        if (target != null) filterClicks.remove(target);
    }
    //endregion

    //region Pages you open yourself
    private long lastLook = 0L;
    private String lastLookKey = "";

    /// A chest menu on screen: when it's a /comp location page, what it shows goes into the tracker (twice a second
    /// at most, and only when the page changed).
    public void look(net.minecraft.client.gui.screens.Screen screen) {
        if (running || !(screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen chest)) return;
        String title = chest.getTitle().getString();
        if (!title.startsWith(TITLE_START)) return;
        long now = System.currentTimeMillis();
        if (now - lastLook < 500L) return;
        lastLook = now;
        var menu = chest.getMenu();
        int size = menu.getRowCount() * 9;
        List<CompPage.Item> items = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (!s.isEmpty()) items.add(item(i, s));
        }
        CompPage page = CompPage.parse(items, size);
        if (page.kind != CompPage.Kind.LOCATION || page.tiles.isEmpty()) return;
        StringBuilder key = new StringBuilder(page.location + "|" + page.filter);
        for (CompPage.Tile t : page.tiles) key.append('|').append(t.name()).append(t.caught()).append(t.totals()).append(java.util.Arrays.toString(t.best()));
        if (key.toString().equals(lastLookKey)) return;
        lastLookKey = key.toString();
        FoeLocations.Location loc = FoeLocations.fromName(page.location);
        if (loc == null) return;
        List<VariantTracker.Species> shown = new ArrayList<>();
        Set<String> ticked = new LinkedHashSet<>();
        Map<String, Map<String, Integer>> sums = new HashMap<>();
        Map<String, float[]> best = new HashMap<>();
        for (CompPage.Tile t : page.tiles) {
            String id = VariantTracker.idFor(t.name());
            shown.add(new VariantTracker.Species(t.name(), id));
            if (t.caught()) ticked.add(id);
            for (var e : t.totals().entrySet()) sums.computeIfAbsent(e.getKey(), k -> new HashMap<>()).put(id, e.getValue());
            if (t.best() != null) best.put(id, t.best());
        }
        VariantTracker.instance().fromPage(loc.id, page.filter, shown, ticked, sums, best, page.of);
    }

    private static CompPage.Item item(int slot, ItemStack s) {
        List<String> lore = new ArrayList<>();
        var l = s.get(DataComponents.LORE);
        if (l != null) l.lines().forEach(c -> lore.add(c.getString()));
        String filter = null;
        var data = s.get(DataComponents.CUSTOM_DATA);
        if (data != null) filter = data.copyTag().getString("filter").orElse(null);
        return new CompPage.Item(slot, BuiltInRegistries.ITEM.getKey(s.getItem()).toString(), s.getHoverName().getString(), lore, filter);
    }
    //endregion

    //region Clicking and closing
    private void click(int slot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null || containerId == -1 || slot < 0) { pause("nothing to click"); return; }
        mc.getConnection().send(new ServerboundContainerClickPacket(containerId, stateId, (short) slot, (byte) 0,
                ContainerInput.PICKUP, new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>(), HashedStack.EMPTY));
        clickedAt = System.currentTimeMillis();
        ownActionAt = clickedAt;
        ownNumber = YourClicks.next();
        rechecks = 0;
        awaitingChange = true;
        clickGap = CLICK_GAP_MIN_MS + (long) (random.nextDouble() * (CLICK_GAP_MAX_MS - CLICK_GAP_MIN_MS));
    }

    /// Reads the same page again in a moment, without clicking.
    private void recheck(String why) {
        if (++rechecks > 10) { pause(why); return; }
        long now = System.currentTimeMillis();
        clickedAt = now - 1;
        changedAt = now;
        awaitingChange = false;
    }

    /// Stopped for now (you did something, or the server didn't answer): carries on later from the next location.
    private void pause(String why) {
        pausedWhy = why;
        LoggerHandler.info("Comp: paused (" + why + "), " + VariantTracker.instance().scannedCount() + " locations read so far");
        stop(true);
        wanted = true;
        notBefore = System.currentTimeMillis() + PAUSE_MS;
    }

    private void stop(boolean close) {
        Minecraft mc = Minecraft.getInstance();
        if (close && containerId != -1 && mc.getConnection() != null) {
            ownActionAt = System.currentTimeMillis();
            ownNumber = YourClicks.next();
            mc.getConnection().send(new ServerboundContainerClosePacket(containerId));
        }
        containerId = -1;
        running = false;
        awaitingChange = false;
        openUntil = 0L;
        target = null;
        if (tookYours) {
            tookYours = false;
            YourClicks.openYoursAgain();
        }
    }
    //endregion
}
