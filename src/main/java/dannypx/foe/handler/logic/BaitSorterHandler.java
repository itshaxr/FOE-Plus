package dannypx.foe.handler.logic;

import dannypx.foe.config.Configs;
import dannypx.foe.helper.KeyBindHelper;
import dannypx.foe.helper.SortPlanner;
import dannypx.foe.type.baitsorter.BaitSortOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Bait sorter by landofif (dofi), Minecraft: merryfish. Written for FOECollab
 * (io.github.foecollab.handler.BaitSorterHandler, Kimberlyow/FOECollab pull requests #10 and #11, AGPL-3.0),
 * ported here and rewritten for Mojang mappings and Fzzy Config.
 * <p>
 * Press the sort key (default B) while an inventory, chest or vault is open: identical baits and
 * lures (same name, and for lures also same color and size) are merged, then sorted by rarity or
 * amount (the order picked in the settings or last used on the vault's sort buttons).
 * Clicks are queued and sent a few per tick. Only player inventory slots 0-35 are touched.
 * <p>
 * The server can miss a click, answer late or not merge two baits. So what was in the chest when a sort began is noted,
 * and the sort isn't over until all of that is back in it and nothing is on the cursor (see check).
 */
public class BaitSorterHandler {
    private static BaitSorterHandler INSTANCE = new BaitSorterHandler();

    /** The fewest ticks to wait after a stage so the server's answers have arrived before the next scan (see settled). */
    private static final int TICKS_BETWEEN_STAGES = 6;

    private final ArrayDeque<List<SortPlanner.Click>> queue = new ArrayDeque<>();
    /** Stages run in order; each scans the screen fresh because the server decides where shift clicked bait lands. */
    private final ArrayDeque<Supplier<List<List<SortPlanner.Click>>>> stages = new ArrayDeque<>();
    private int containerId = -1;
    /** Click groups we may still send; grows by clickSpeed / 2 every tick. */
    private double credit = 0;
    private boolean wasKeyDown = false;

    public static BaitSorterHandler instance() {
        if (INSTANCE == null) {
            INSTANCE = new BaitSorterHandler();
        }
        return INSTANCE;
    }

    private boolean busy() {
        return running;
    }

    /// Whether this is a click of its own on a place it may use, locked or not.
    boolean mayUse(int place) {
        return clicking && !keep.contains(place);
    }

    /// Whether a sort is going on (no slot is locked or unlocked under it).
    public boolean sorting() {
        return running;
    }

    private static boolean isSortableScreen(Minecraft mc) {
        return mc.gui.screen() instanceof AbstractContainerScreen<?>
                && !(mc.gui.screen() instanceof CreativeModeInventoryScreen);
    }

    /** Called every client tick. Keybinds don't fire while a screen is open, so the key is polled here. */
    public void tick(Minecraft mc) {
        boolean keyDown = isSortableScreen(mc)
                // Typing in a search box must not start a sort.
                && !(mc.gui.screen().getFocused() instanceof EditBox)
                && KeyBindHelper.isPressed(Configs.keyBindConfig.sortBaitsKeybind);
        if (keyDown && !wasKeyDown) {
            start(mc);
        }
        wasKeyDown = keyDown;

        process(mc);
    }

    public void start(Minecraft mc) {
        if (busy() || !isSortableScreen(mc)) {
            return;
        }
        AbstractContainerMenu menu = ((AbstractContainerScreen<?>) mc.gui.screen()).getMenu();
        begin(menu);
        boolean container = menu instanceof ChestMenu;
        boolean vault = mc.gui.screen().getTitle().getString()
                .startsWith(dannypx.foe.handler.fetch.GenericContainerScreenHandler.PERSONAL_VAULT_SCREEN_CONTAINER);
        // the tackle box is sorted as a vault page is, around the buttons on its last row, and keeps its own layout
        boolean tackleBox = VaultLayoutHandler.inTackleBox();
        // The order you last picked here or with the vault's Amount / Rarity buttons.
        BaitSortOrder order = tackleBox ? VaultLayoutHandler.tackleBoxOrder() : Configs.keyBindConfig.baitSortOrder.get();

        boolean savedLayout = order == BaitSortOrder.SAVED_LAYOUT;

        // Inventory baits first, so there is one bait per name to carry into the chest.
        stages.add(() -> SortPlanner.plan(scan(true), true, false, order));
        if (container) {
            // Twins that are only in the chest: one of each comes into the inventory first, so
            // the cross merge below can combine them all.
            stages.add(() -> SortPlanner.planPullTwins(scan(false), scan(true), emptyInventorySlots()));
            // Merge inventory baits with all their stashed twins and shift them back in.
            stages.add(() -> SortPlanner.planCrossMerge(scan(false), scan(true)));
        }
        // With a saved vault layout the inventory is only merged, not rearranged.
        stages.add(() -> SortPlanner.plan(scan(true), true, !savedLayout, order));
        if ((vault || tackleBox) && savedLayout) {
            // Every item back where you saved it (nothing moves on a page with no saved layout).
            stages.add(tidy = VaultLayoutHandler.planner());
        } else if (vault || tackleBox) {
            // The whole vault page, exactly as its Amount / Rarity buttons sort it, so B keeps the
            // order you chose instead of re-sorting the baits by rarity among your other items.
            stages.add(tidy = VaultSortHandler.planner(order));
        } else if (container && !savedLayout) {
            // Baits cannot stack in a chest, so only rearrange there.
            stages.add(tidy = () -> SortPlanner.plan(scan(false), false, true, order));
        }
    }

    /**
     * Runs another sort through the same paced click queue (used by the vault's sort buttons).
     * The plan is made when it runs, from the screen as it is then. Ignored while a sort is running.
     */
    public boolean queueSort(Minecraft mc, Supplier<List<List<SortPlanner.Click>>> plan) {
        if (busy() || !isSortableScreen(mc)) return false;
        begin(((AbstractContainerScreen<?>) mc.gui.screen()).getMenu());
        stages.add(tidy = plan);
        return true;
    }

    public boolean isSorting() {
        return busy();
    }

    /** Empty slots in the main inventory and hotbar (0-35). */
    private static int emptyInventorySlots() {
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) return 0;
        int n = 0;
        for (Slot slot : screen.getMenu().slots)
            if (slot.container instanceof Inventory && slot.getContainerSlot() < 36 && slot.getItem().isEmpty()) n++;
        return n;
    }

    /** Baits and lures in the open screen: player inventory + hotbar when {@code playerSide}, otherwise the chest/vault slots. */
    private List<SortPlanner.Entry> scan(boolean playerSide) {
        List<SortPlanner.Entry> found = new ArrayList<>();
        if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen)) {
            return found;
        }
        // the tackle box's last row is the server's own buttons (Return, Close, the lock): never part of a sort
        int buttonsFrom = VaultLayoutHandler.inTackleBox() ? ((ChestMenu) screen.getMenu()).getRowCount() * 9 - 9 : Integer.MAX_VALUE;
        for (Slot slot : screen.getMenu().slots) {
            boolean mine = slot.container instanceof Inventory;
            if (!mine && slot.index >= buttonsFrom) continue;
            // Player side is container index 0-35 only: never armor or offhand. Chest side is everything else.
            if (mine != playerSide || (mine && (slot.getContainerSlot() >= 36 || keep.contains(slot.getContainerSlot())))) {
                continue;
            }
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                continue;
            }
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null) {
                continue;
            }
            CompoundTag tag = data.copyTag();
            int amount = tag.getIntOr(dannypx.foe.item.TagObject.COUNTER, stack.getCount());
            String name = tag.getStringOr("name", "");
            if (name.isEmpty()) name = SortPlanner.plainColor(stack.getHoverName().getString());
            java.util.List<String> lore = new ArrayList<>();
            var loreData = stack.get(DataComponents.LORE);
            if (loreData != null) for (var line : loreData.lines()) lore.add(line.getString());
            found.add(new SortPlanner.Entry(slot.index,
                    tag.getStringOr("type", ""),
                    name,
                    tag.getStringOr("rarity", ""),
                    tag.getStringOr("color", ""),
                    tag.getStringOr("size", ""),
                    amount,
                    SortPlanner.look(lore, amount),
                    SortPlanner.LURE.equals(tag.getStringOr("type", "")) ? sameData(tag) : ""));
        }
        logLureMisses(found);
        return found;
    }

    /// What makes a lure the lure it is, from its own data: name, rarity, colour, size, intricacy and water, each as
    /// read (codes and small capitals made plain). Not how many uses it has left, nor its rolls. Two lures alike in
    /// these are the same lure; if the server ever won't merge two, the sorter puts the picked-up one back.
    static String sameData(CompoundTag tag) {
        return SortPlanner.lureKey(k -> tag.getStringOr(k, ""));
    }

    /// Lures that share a name but won't merge, in the log with what tells them apart (their colour, size and
    /// tooltip as the server wrote them), so a lure that never combines can be looked into. Once per set of lures.
    private static final java.util.Set<String> LOGGED = new java.util.HashSet<>();

    private static void logLureMisses(List<SortPlanner.Entry> found) {
        try {
            java.util.Map<String, List<SortPlanner.Entry>> byName = new java.util.LinkedHashMap<>();
            for (SortPlanner.Entry e : found)
                if (SortPlanner.LURE.equals(e.type())) byName.computeIfAbsent(SortPlanner.plainColor(e.name()), k -> new ArrayList<>()).add(e);
            for (var g : byName.entrySet()) {
                java.util.Set<String> keys = new java.util.HashSet<>();
                for (SortPlanner.Entry e : g.getValue()) keys.add(String.valueOf(e.mergeKey()));
                if (g.getValue().size() < 2 || keys.size() < 2) continue;
                StringBuilder b = new StringBuilder("[FOE+ bait sorter] lures named \"" + g.getKey() + "\" won't merge:");
                for (SortPlanner.Entry e : g.getValue())
                    b.append("\n  slot ").append(e.slot()).append(" name=").append(e.name()).append(" color=").append(e.color())
                            .append(" size=").append(e.size()).append(" rarity=").append(e.rarity()).append(" key=").append(e.mergeKey())
                            .append(" look=").append(e.look().replace("\n", " / ")).append(" data=").append(e.data());
                if (LOGGED.add(b.toString()) && LOGGED.size() < 200) LoggerHandler.info(b.toString());
            }
        } catch (RuntimeException ignored) {
            // only a note in the log
        }
    }

    //region A sort, until everything is where it belongs
    private boolean running = false;
    /// The sort's last stage, which puts the chest in order: run again at the end, in case a click was missed.
    private Supplier<List<List<SortPlanner.Click>>> tidy = null;
    /// How often it's had to put something right, or in order again, since the sort began.
    private int fixes = 0, tidied = 0;
    /// Waiting for the server's answers to what was sent: ticks since the last click, since the menu last changed.
    private boolean waiting = false;
    private int sinceClick = 0, quiet = 0, looks = 0;
    /// Ticks it still watches for a late answer after the sort is done.
    private int watching = 0;
    /// The slot the last group picked up from (-1: none), to put back a lure the server wouldn't merge.
    private int lastPick = -1;
    /// What you did while it was sorting (closed the chest, turned the page), for when everything's back in it.
    private Runnable then = null;
    private int thenIn = 0;
    /// Its own clicks, not yours.
    private boolean clicking = false;

    /// What was where as the sort began: how much of each item you had and in which slots, and what was in the chest.
    private final java.util.Map<String, Integer> yours = new java.util.HashMap<>();
    private final java.util.Map<Integer, String> yoursAt = new java.util.HashMap<>();
    private final java.util.Set<String> theirs = new java.util.HashSet<>();

    /// Your locked slots with something in them as the sort began: it stays out of those (SlotLocks). One that was empty
    /// it can use, as the server may put a bait there on its way.
    private final java.util.Set<Integer> keep = new java.util.HashSet<>();

    private record Held(int slot, String key, int amount) {}

    private void begin(AbstractContainerMenu menu) {
        reset();
        running = true;
        containerId = menu.containerId;
        for (Slot slot : menu.slots) if (SlotLocks.locked(slot) && !slot.getItem().isEmpty()) keep.add(slot.getContainerSlot());
        // a chest that looks empty: what's in it may still be on its way
        empty = menu instanceof ChestMenu && held(menu, false).isEmpty() ? 20 : 0;
        if (empty == 0) note(menu);
    }

    /// Ticks it still waits for an empty-looking chest's items.
    private int empty = 0;

    private void note(AbstractContainerMenu menu) {
        for (Held h : held(menu, true)) {
            yours.merge(h.key, h.amount, Integer::sum);
            yoursAt.put(h.slot, h.key);
        }
        for (Held h : held(menu, false)) theirs.add(h.key);
    }

    private void reset() {
        queue.clear();
        stages.clear();
        running = waiting = false;
        tidy = null;
        then = null;
        fixes = tidied = sinceClick = quiet = looks = watching = thenIn = empty = 0;
        credit = 0;
        lastPick = -1;
        keep.clear();
        yours.clear();
        yoursAt.clear();
        theirs.clear();
    }

    /// Whether a slot is one of the chest's for items (not the page arrows or the tackle box's buttons).
    private static boolean itemSlot(AbstractContainerMenu menu, Slot slot) {
        if (!(menu instanceof ChestMenu chest) || slot.container instanceof Inventory) return false;
        return slot.index < chest.getRowCount() * 9 - (VaultLayoutHandler.page() != null ? 9 : 0);
    }

    private boolean yourSlot(Slot slot) {
        return slot.container instanceof Inventory && slot.getContainerSlot() < 36 && !keep.contains(slot.getContainerSlot());
    }

    private List<Held> held(AbstractContainerMenu menu, boolean playerSide) {
        List<Held> out = new ArrayList<>();
        for (Slot slot : menu.slots)
            if ((playerSide ? yourSlot(slot) : itemSlot(menu, slot)) && !slot.getItem().isEmpty())
                out.add(new Held(slot.index, VaultLayoutHandler.key(slot.getItem()), amount(slot.getItem())));
        return out;
    }

    /// How much an item is: a bait's stock or a lure's uses (merging adds them up), anything else how many there are.
    private static int amount(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return stack.getCount();
        CompoundTag tag = data.copyTag();
        String type = tag.getStringOr("type", "");
        return SortPlanner.BAIT.equals(type) || SortPlanner.LURE.equals(type)
                ? tag.getIntOr(dannypx.foe.item.TagObject.COUNTER, stack.getCount()) : stack.getCount();
    }

    /// Your slots holding something that came out of the chest and isn't back in it: there's more of it on you than
    /// when the sort began. Those that didn't hold it then come first.
    private List<Integer> strays(AbstractContainerMenu menu) {
        List<Integer> out = new ArrayList<>();
        if (theirs.isEmpty()) return out;
        List<Held> mine = held(menu, true);
        java.util.Map<String, Integer> over = new java.util.HashMap<>();
        for (Held h : mine) if (theirs.contains(h.key)) over.merge(h.key, h.amount, Integer::sum);
        over.replaceAll((k, n) -> n - yours.getOrDefault(k, 0));
        mine.sort(java.util.Comparator.comparing((Held h) -> h.key.equals(yoursAt.get(h.slot)))
                .thenComparing(h -> h.amount > over.getOrDefault(h.key, 0)));
        for (Held h : mine) {
            int n = over.getOrDefault(h.key, 0);
            if (n <= 0) continue;
            over.put(h.key, n - h.amount);
            out.add(h.slot);
        }
        return out;
    }

    /// The chest's empty item slots.
    private static List<Integer> room(AbstractContainerMenu menu) {
        List<Integer> out = new ArrayList<>();
        for (Slot slot : menu.slots) if (itemSlot(menu, slot) && slot.getItem().isEmpty()) out.add(slot.index);
        return out;
    }

    /// Puts down whatever is on the cursor: where the last group picked it up if that's empty, else in the chest if it
    /// came from there, else in an empty slot of yours.
    private boolean putDown(Minecraft mc, AbstractContainerMenu menu) {
        ItemStack carried = menu.getCarried();
        if (carried.isEmpty()) return false;
        String key = VaultLayoutHandler.key(carried);
        int mine = amount(carried);
        for (Held h : held(menu, true)) if (h.key.equals(key)) mine += h.amount;
        boolean chests = theirs.contains(key) && mine > yours.getOrDefault(key, 0);
        int to = -1;
        if (lastPick >= 0 && lastPick < menu.slots.size() && menu.slots.get(lastPick).getItem().isEmpty()
                && (!chests || itemSlot(menu, menu.slots.get(lastPick)))) to = lastPick;
        if (to < 0 && chests) {
            List<Integer> room = room(menu);
            if (!room.isEmpty()) to = room.getFirst();
        }
        if (to < 0) for (Slot slot : menu.slots) if (yourSlot(slot) && slot.getItem().isEmpty()) { to = slot.index; break; }
        if (to < 0) return false;
        send(mc, SortPlanner.Click.pick(to));
        return true;
    }

    private void send(Minecraft mc, SortPlanner.Click click) {
        clicking = true;
        try {
            mc.gameMode.handleContainerInput(containerId, click.slot(), 0,
                    click.shift() ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP, mc.player);
        } finally {
            clicking = false;
        }
        sinceClick = quiet = 0;
    }

    /// Whether the server has answered what was sent: as long as your ping takes, and the menu has stopped changing.
    private boolean settled() {
        int need = Math.max(TICKS_BETWEEN_STAGES, Math.min(40, ServerTpsHandler.ping() / 40 + 4));
        return sinceClick >= need && (quiet >= 4 || sinceClick >= need + 30);
    }

    /// Notes when something in the menu changes.
    private void look(AbstractContainerMenu menu) {
        int now = System.identityHashCode(menu.getCarried());
        for (Slot slot : menu.slots) now = now * 31 + System.identityHashCode(slot.getItem());
        quiet = now == looks ? quiet + 1 : 0;
        looks = now;
        sinceClick++;
    }

    private void process(Minecraft mc) {
        if (!running && watching <= 0) return;
        // Stop between groups (never inside one) if the screen went away.
        if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || screen.getMenu().containerId != containerId
                || mc.player == null || mc.gameMode == null) {
            reset();
            return;
        }
        AbstractContainerMenu menu = screen.getMenu();
        look(menu);
        if (!running) {
            // the sort's done, but a slow server may still say otherwise
            if (--watching <= 0) {
                reset();
                return;
            }
            if (menu.getCarried().isEmpty() && strays(menu).isEmpty()) return;
            running = true;
            waiting = true;
        }
        if (then != null && --thenIn <= 0) {
            leave();
            return;
        }
        if (empty > 0) {
            if (--empty > 0 && held(menu, false).isEmpty()) return;
            empty = 0;
            note(menu);
        }
        if (waiting) {
            if (!settled()) return;
            waiting = false;
            // what's on the cursor now is really there: a merge the server didn't take, or a click it missed
            if (fixes < MOST_FIXES && putDown(mc, menu)) {
                fixes++;
                waiting = true;
                return;
            }
        } else if (!queue.isEmpty()) {
            // a merge the server didn't take (two lures it doesn't count as one) leaves the picked-up one on the cursor:
            // put it back where it came from (that slot is empty now) before going on
            putDown(mc, menu);
        }
        double speed = Configs.keyBindConfig.baitSortClickSpeed.get() / 2.0;
        credit = Math.min(credit + speed, Math.max(1, speed));
        while (credit >= 1) {
            if (queue.isEmpty() && !next(mc, menu)) return;
            List<SortPlanner.Click> group = queue.poll();
            lastPick = group.isEmpty() || group.getFirst().shift() ? -1 : group.getFirst().slot();
            for (SortPlanner.Click click : group) send(mc, click);
            credit--;
            if (queue.isEmpty()) {
                waiting = true;
                credit = 0;
                return;
            }
            // (a merge: the next one waits for what's on the cursor to be put down)
            if (!menu.getCarried().isEmpty()) return;
        }
    }

    private static final int MOST_FIXES = 12, MOST_TIDIES = 8;

    /// The next stage's clicks, or what's needed to put things right; false when there's nothing left to do.
    private boolean next(Minecraft mc, AbstractContainerMenu menu) {
        while (then == null && !stages.isEmpty()) {
            queue.addAll(stages.poll().get());
            if (!queue.isEmpty()) return true;
        }
        // everything that was in the chest goes back in it
        if (fixes < MOST_FIXES) {
            List<Integer> strays = strays(menu), room = room(menu);
            for (int i = 0; i < strays.size() && i < room.size(); i++) queue.add(List.of(SortPlanner.Click.pick(strays.get(i)), SortPlanner.Click.pick(room.get(i))));
            if (!queue.isEmpty()) {
                fixes++;
                LoggerHandler.info("Sorter: " + queue.size() + " left out of the chest, putting back");
                return true;
            }
        }
        if (then != null) {
            leave();
            return false;
        }
        if (tidy != null && tidied < MOST_TIDIES) {
            queue.addAll(tidy.get());
            if (!queue.isEmpty()) {
                tidied++;
                return true;
            }
        }
        running = false;
        watching = fixes < MOST_FIXES ? 60 : 0;
        return false;
    }

    /// Does what you did while it was sorting, now everything's back.
    private void leave() {
        Runnable go = then;
        reset();
        if (go != null) go.run();
    }

    /// You closed the chest, or clicked in it. While a sort is going on, closing it and its page arrows wait (a second at
    /// most) until what's out is back in; your other clicks would mix up the sort, so they're left out. True: not now.
    public boolean waits(int menuId, boolean later, Runnable what) {
        if (clicking || menuId != containerId) return false;
        if (!running) {
            // (yours now)
            if (!later || watching <= 0) watching = 0;
            return false;
        }
        if (!later) return true;
        if (then != null) {
            // asked twice: at once
            reset();
            return false;
        }
        then = what;
        thenIn = 40;
        queue.clear();
        stages.clear();
        waiting = true;
        return true;
    }

    /// Whether a slot is the server's own button on the page (an arrow, Return, Close).
    public static boolean button(AbstractContainerMenu menu, int slot) {
        return slot >= 0 && slot < menu.slots.size() && !itemSlot(menu, menu.slots.get(slot))
                && !(menu.slots.get(slot).container instanceof Inventory);
    }
    //endregion
}
