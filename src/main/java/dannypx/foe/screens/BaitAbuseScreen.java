package dannypx.foe.screens;

import dannypx.foe.handler.store.BaitAbuse;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.helper.WikiBaits;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Bait Abuse (O → Tools): the best baits at each place, for each goal, best first. The places down the left (in their
 * colours from the game), the open place's goals on the right, each with its baits ranked. Edit list turns the same
 * page into the editor: move a bait up or down, tie it with the one above, give it a note ("1k+ Luck"), take it away,
 * add a bait (picked from every bait, with its picture), a goal or a place, rename or delete them. It's all yours,
 * saved on your computer, so it can follow the game when something changes.
 */
public class BaitAbuseScreen extends Screen {
    static final int ROW = 19, GOAL_H = 18, WELL = 0xFF0F151D;

    private final Screen parent;
    private int px, py, pw, ph, sx, sw, mx, mw, bodyTop, bodyBottom, listTop, sideTop;
    private String place = "";
    private String search = "";
    private boolean editing = false;
    private int scroll = 0, sideScroll = 0;
    private EditBox find;
    private final List<AbstractWidget> rowWidgets = new ArrayList<>();
    private final List<EditBox> wells = new ArrayList<>();

    /// A small window over the page: adding a bait (a list to pick from), or a name to type (a new goal or place, a
    /// rename). Null: none.
    private Popover pop;

    private record Popover(String title, String place, String goal, boolean picker, String start, java.util.function.Consumer<String> done) {}

    private EditBox popBox;

    public BaitAbuseScreen(Screen parent) {
        super(Component.literal("Bait Abuse"));
        this.parent = parent;
    }

    //region Data
    /// Package-private for tests: whether an entry shows for this search (every word in its bait, place, goal or
    /// condition).
    static boolean matches(BaitAbuse.Entry e, String search) {
        if (search == null || search.isBlank()) return true;
        String all = (e.bait + " " + e.place + " " + e.goal + " " + e.condition).toLowerCase(Locale.ROOT);
        for (String w : search.toLowerCase(Locale.ROOT).trim().split("\\s+")) if (!w.isEmpty() && !all.contains(w)) return false;
        return true;
    }

    private boolean searching() {
        return !search.isBlank();
    }

    /// The places down the left (only those with something that matches, while you search).
    private List<String> places() {
        if (placesCache != null) return placesCache;
        List<String> out = new ArrayList<>();
        for (String p : BaitAbuse.places()) {
            if (!searching()) { out.add(p); continue; }
            for (BaitAbuse.Entry e : BaitAbuse.all()) if (e.place.equalsIgnoreCase(p) && matches(e, search)) { out.add(p); break; }
        }
        return placesCache = out;
    }

    private int count(String p) {
        Integer cached = countCache.get(p);
        if (cached != null) return cached;
        int n = 0;
        for (BaitAbuse.Entry e : BaitAbuse.all()) if (e.place.equalsIgnoreCase(p) && matches(e, search)) n++;
        countCache.put(p, n);
        return n;
    }

    /// One line of the right side: a place's heading (while you search), a goal's heading, a bait, or a goal's
    /// "+ Add bait".
    private record Row(int kind, String place, String goal, BaitAbuse.Entry entry, int rank, int height, boolean joined) {
        Row(int kind, String place, String goal, BaitAbuse.Entry entry, int rank, int height) {
            this(kind, place, goal, entry, rank, height, false);
        }

        static final int PLACE = 0, GOAL = 1, BAIT = 2, ADD = 3, ADD_GOAL = 4;
    }

    /// The rows, the places and their counts, worked out once after each change (not every frame).
    private List<Row> rowsCache;
    private List<String> placesCache;
    private final java.util.Map<String, Integer> countCache = new java.util.HashMap<>();
    private int heightCache = -1;

    private void invalidate() {
        rowsCache = null;
        placesCache = null;
        countCache.clear();
        heightCache = -1;
    }

    private List<Row> layout() {
        if (rowsCache == null) rowsCache = computeLayout();
        return rowsCache;
    }

    private List<Row> computeLayout() {
        List<Row> out = new ArrayList<>();
        List<String> ps = searching() ? places() : List.of(place);
        for (String p : ps) {
            if (p.isEmpty()) continue;
            if (searching()) out.add(new Row(Row.PLACE, p, null, null, 0, 16));
            for (String g : BaitAbuse.goals(p)) {
                List<BaitAbuse.Entry> es = BaitAbuse.of(p, g);
                List<Row> in = new ArrayList<>();
                int rank = 0, lastPriority = Integer.MIN_VALUE;
                for (BaitAbuse.Entry e : es) {
                    boolean joined = e.priority == lastPriority;
                    if (!joined) rank++;
                    lastPriority = e.priority;
                    if (matches(e, search)) in.add(new Row(Row.BAIT, p, g, e, rank, ROW, joined));
                }
                if (in.isEmpty() && !editing) continue;
                out.add(new Row(Row.GOAL, p, g, null, 0, GOAL_H));
                out.addAll(in);
                if (editing) out.add(new Row(Row.ADD, p, g, null, 0, 17));
                out.add(new Row(-1, p, g, null, 0, 6));
            }
            if (editing && !searching()) out.add(new Row(Row.ADD_GOAL, p, null, null, 0, 18));
        }
        return out;
    }

    private int contentHeight() {
        if (heightCache >= 0) return heightCache;
        int h = 0;
        for (Row r : layout()) h += r.height();
        return heightCache = h;
    }

    /// A goal's baits with their places in the order made again: each one numbered after the one above, or the same
    /// number when tied with it (`join[k]`: the k-th is tied with the one above).
    private static void renumber(List<BaitAbuse.Entry> list, List<Boolean> join) {
        int p = 0;
        for (int k = 0; k < list.size(); k++) {
            boolean same = k > 0 && join.get(k);
            if (!same) p++;
            list.get(k).priority = p;
        }
        for (int k = 0; k < list.size(); k++)
            list.get(k).tied = (k > 0 && join.get(k)) || (k + 1 < list.size() && join.get(k + 1));
        BaitAbuse.save();
    }

    private static List<Boolean> joins(List<BaitAbuse.Entry> list) {
        List<Boolean> out = new ArrayList<>();
        for (int k = 0; k < list.size(); k++) out.add(k > 0 && list.get(k).priority == list.get(k - 1).priority);
        return out;
    }

    /// Moves a bait one place up (-1) or down (+1) in its goal; it's no longer tied with anything.
    private void move(BaitAbuse.Entry e, int dir) {
        List<BaitAbuse.Entry> l = new ArrayList<>(BaitAbuse.of(e.place, e.goal));
        List<Boolean> j = joins(l);
        int i = l.indexOf(e), to = i + dir;
        if (i < 0 || to < 0 || to >= l.size()) return;
        l.remove(i);
        j.remove(i);
        l.add(to, e);
        j.add(to, false);
        if (to + 1 < j.size()) j.set(to + 1, false);
        j.set(0, false);
        renumber(l, j);
        buildRows();
    }

    /// Ties a bait with the one above it (as good as each other), or unties it.
    private void tie(BaitAbuse.Entry e) {
        List<BaitAbuse.Entry> l = new ArrayList<>(BaitAbuse.of(e.place, e.goal));
        List<Boolean> j = joins(l);
        int i = l.indexOf(e);
        if (i <= 0) return;
        j.set(i, !j.get(i));
        renumber(l, j);
        buildRows();
    }

    private static void renameGoal(String p, String from, String to) {
        for (BaitAbuse.Entry e : BaitAbuse.all()) if (e.place.equalsIgnoreCase(p) && e.goal.equalsIgnoreCase(from)) e.goal = to;
        BaitAbuse.save();
    }

    private static void renamePlace(String from, String to) {
        for (BaitAbuse.Entry e : BaitAbuse.all()) if (e.place.equalsIgnoreCase(from)) e.place = to;
        BaitAbuse.save();
    }

    private static void delete(String p, String g) {
        for (BaitAbuse.Entry e : new ArrayList<>(BaitAbuse.all()))
            if (e.place.equalsIgnoreCase(p) && (g == null || e.goal.equalsIgnoreCase(g))) BaitAbuse.all().remove(e);
        BaitAbuse.save();
    }

    private static void addBait(String p, String g, String bait) {
        int next = 1;
        for (BaitAbuse.Entry e : BaitAbuse.of(p, g)) next = Math.max(next, e.priority + 1);
        BaitAbuse.add(new BaitAbuse.Entry(p, g, "", next, bait, false));
    }
    //endregion

    //region Layout
    @Override
    protected void init() {
        invalidate();
        pw = Math.min(width - 12, 480);
        ph = Math.min(height - 12, 320);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        bodyTop = py + 42;
        bodyBottom = py + ph - 10;
        sx = px + 10;
        sw = 128;
        mx = sx + sw + 16;
        mw = px + pw - 10 - mx;
        listTop = bodyTop + 16;
        sideTop = bodyTop + 32;
        List<String> all = BaitAbuse.places();
        if (place.isEmpty() || all.stream().noneMatch(p -> p.equalsIgnoreCase(place))) place = all.isEmpty() ? "" : all.getFirst();
        wells.clear();
        rowWidgets.clear();

        // top right: Edit list / Finish editing, Done
        int dw = SoundsScreen.fit("Done");
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw, py + 10, dw, 18, Component.literal("Done"), true, b -> onClose()));
        if (pop != null) { buildPopover(); return; }
        String el = editing ? "Finish editing" : "Edit list";
        int ew = SoundsScreen.fit(el);
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw - 4 - ew, py + 10, ew, 18, Component.literal(el),
                editing ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> { editing = !editing; rebuildWidgets(); })
                .tip(editing ? "Back to the list (it's saved as you go)" : "Move, tie, add or take away baits, goals and places"));

        // the search
        boolean focused = find != null && find.isFocused();
        find = new EditBox(font, sx + 5, bodyTop + 4, sw - 8, 10, Component.literal("Search"));
        find.setBordered(false);
        find.setMaxLength(40);
        find.setHint(Component.literal("Search baits, places...").withColor(SoundsScreen.FAINT & 0xFFFFFF));
        find.setValue(search);
        find.setResponder(t -> {
            if (t.equals(search)) return;
            search = t;
            scroll = 0;
            sideScroll = 0;
            buildRows();
        });
        addRenderableWidget(find);
        if (focused) { setFocused(find); find.setFocused(true); find.moveCursorToEnd(false); }

        if (editing) {
            addRenderableWidget(new SoundsScreen.Flat(sx, bodyBottom - 16, sw, 16, Component.literal("+ Add place"), SoundsScreen.Look.GHOST,
                    b -> ask("New place", null, null, "", name -> {
                        BaitAbuse.add(new BaitAbuse.Entry(name, "Epic", "", 1, "Worms", false));
                        place = name;
                    })));
            if (!searching() && !place.isEmpty()) {
                int rw = SoundsScreen.fit("Delete place"), nw = SoundsScreen.fit("Rename");
                addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - rw, bodyTop - 1, rw, 14, Component.literal("Delete place"), SoundsScreen.Look.DANGER,
                        b -> confirm("Delete " + place + "?", "Every goal and bait at " + place + " goes.", () -> { delete(place, null); place = ""; })));
                addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - rw - 4 - nw, bodyTop - 1, nw, 14, Component.literal("Rename"), false,
                        b -> ask("Rename " + place, null, null, place, name -> { renamePlace(place, name); place = name; })));
            }
            int resetW = SoundsScreen.fit("Reset to FOE+'s list");
            addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw - 4 - ew - 4 - resetW, py + 10, resetW, 18, Component.literal("Reset to FOE+'s list"),
                    SoundsScreen.Look.DANGER, b -> ConfirmReset.restore(this, "the bait abuse list (every change you made to it)", () -> {
                BaitAbuse.reset();
                place = "";
            })).tip("Every change you made goes: back to the list FOE+ came with"));
        }
        buildRows();
    }

    private int sideRows() {
        return Math.max(1, (bodyBottom - (editing ? 20 : 12) - sideTop) / 15);
    }

    /// The editing side's widgets for the rows in view (made again when the list scrolls or changes).
    private void buildRows() {
        invalidate();
        for (AbstractWidget w : rowWidgets) {
            if (getFocused() == w) setFocused(null);
            removeWidget(w);
        }
        rowWidgets.clear();
        wells.clear();
        int max = Math.max(0, contentHeight() - (bodyBottom - listTop));
        scroll = Math.max(0, Math.min(scroll, max));
        sideScroll = Math.max(0, Math.min(sideScroll, Math.max(0, places().size() - sideRows())));
        if (!editing || pop != null) return;
        int y = listTop - scroll;
        int right = mx + mw - 6;
        for (Row r : layout()) {
            int ry = y;
            y += r.height();
            if (ry < listTop || ry + r.height() > bodyBottom) continue;
            switch (r.kind()) {
                case Row.GOAL -> {
                    int dw = SoundsScreen.fit("Delete"), nw = SoundsScreen.fit("Rename");
                    add(new SoundsScreen.Flat(right - dw, ry + 2, dw, 12, Component.literal("Delete"), SoundsScreen.Look.DANGER,
                            b -> confirm("Delete " + r.goal() + "?", "Its baits at " + r.place() + " go too.", () -> delete(r.place(), r.goal()))));
                    add(new SoundsScreen.Flat(right - dw - 3 - nw, ry + 2, nw, 12, Component.literal("Rename"), false,
                            b -> ask("Rename " + r.goal(), null, null, r.goal(), name -> renameGoal(r.place(), r.goal(), name))));
                }
                case Row.BAIT -> {
                    BaitAbuse.Entry e = r.entry();
                    int x = right;
                    add(new SoundsScreen.Flat(x - 14, ry + 2, 14, 14, Component.literal("×"), SoundsScreen.Look.DANGER, b -> {
                        BaitAbuse.remove(e);
                        buildRows();
                    }).tip("Take it away"));
                    x -= 18;
                    add(new SoundsScreen.Flat(x - 12, ry + 2, 12, 14, Component.literal("↓"), false, b -> move(e, 1)).tip("Down one"));
                    x -= 14;
                    add(new SoundsScreen.Flat(x - 12, ry + 2, 12, 14, Component.literal("↑"), false, b -> move(e, -1)).tip("Up one"));
                    x -= 14;
                    add(new SoundsScreen.Flat(x - 12, ry + 2, 12, 14, Component.literal("="), r.joined() ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL,
                            b -> tie(e)).tip("Tie with the one above (as good as each other)"));
                    x -= 18;
                    int nw = 76;
                    EditBox note = new EditBox(font, x - nw + 4, ry + 5, nw - 6, 10, Component.literal("Note"));
                    note.setBordered(false);
                    note.setMaxLength(40);
                    note.setValue(e.condition);
                    note.setTextColor(0xFFFFC857);
                    note.setHint(Component.literal("+ note").withColor(SoundsScreen.FAINT & 0xFFFFFF));
                    note.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal("Only when... (1k+ Luck, Booster). Empty: always")));
                    note.setResponder(t -> { e.condition = t; BaitAbuse.save(); });
                    add(note);
                    wells.add(note);
                }
                case Row.ADD -> add(new SoundsScreen.Flat(mx, ry, SoundsScreen.fit("+ Add bait"), 14, Component.literal("+ Add bait"), SoundsScreen.Look.GHOST,
                        b -> { pop = new Popover("Add a bait to " + r.goal(), r.place(), r.goal(), true, "", null); rebuildWidgets(); }));
                case Row.ADD_GOAL -> add(new SoundsScreen.Flat(mx, ry, SoundsScreen.fit("+ Add goal"), 16, Component.literal("+ Add goal"), SoundsScreen.Look.GHOST,
                        b -> ask("New goal at " + r.place(), null, null, "", name -> addBait(r.place(), name, "Worms"))));
                default -> {}
            }
        }
    }

    private boolean isJoined(BaitAbuse.Entry e) {
        List<BaitAbuse.Entry> l = BaitAbuse.of(e.place, e.goal);
        int i = l.indexOf(e);
        return i > 0 && l.get(i - 1).priority == e.priority;
    }

    private void add(AbstractWidget w) {
        rowWidgets.add(addRenderableWidget(w));
    }

    /// A name to type (a new place or goal, a rename).
    private void ask(String title, String p, String g, String start, java.util.function.Consumer<String> done) {
        pop = new Popover(title, p, g, false, start, done);
        rebuildWidgets();
    }

    private void confirm(String title, String what, Runnable run) {
        minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
            if (yes) run.run();
            minecraft.setScreen(this);
        }, Component.literal(title), Component.literal(what + " It can't be undone."),
                Component.literal("Delete").withStyle(ChatFormatting.RED), Component.literal("Cancel")));
    }

    //region The popover
    private int[] popRect() {
        int w = Math.min(200, mw - 10), h = pop != null && pop.picker() ? Math.min(170, bodyBottom - bodyTop - 10) : 58;
        return new int[]{mx + (mw - w) / 2, bodyTop + 12, w, h};
    }

    private void buildPopover() {
        int[] r = popRect();
        String keep = popBox == null ? pop.start() : popBox.getValue();
        popBox = new EditBox(font, r[0] + 10, r[1] + 22, r[2] - 18, 10, Component.literal(pop.title()));
        popBox.setBordered(false);
        popBox.setMaxLength(60);
        popBox.setValue(keep);
        popBox.setHint(Component.literal(pop.picker() ? "Search baits and lures..." : "Name").withColor(SoundsScreen.FAINT & 0xFFFFFF));
        popBox.setResponder(t -> {});
        addRenderableWidget(popBox);
        setFocused(popBox);
        popBox.setFocused(true);
        int cw = SoundsScreen.fit("Cancel");
        addRenderableWidget(new SoundsScreen.Flat(r[0] + r[2] - 6 - cw, r[1] + r[3] - 20, cw, 14, Component.literal("Cancel"), false, b -> closePop()));
        if (!pop.picker()) {
            int aw = SoundsScreen.fit("Save");
            addRenderableWidget(new SoundsScreen.Flat(r[0] + r[2] - 6 - cw - 4 - aw, r[1] + r[3] - 20, aw, 14, Component.literal("Save"), true, b -> submit()));
        }
    }

    private void submit() {
        String v = popBox.getValue().trim();
        if (v.isEmpty()) return;
        var done = pop.done();
        pop = null;
        popBox = null;
        done.accept(v);
        rebuildWidgets();
    }

    private void closePop() {
        pop = null;
        popBox = null;
        rebuildWidgets();
    }

    /// The baits to pick from: every bait and lure whose name has the typed words, and what you typed as a name of its
    /// own (for one FOE+ doesn't know yet).
    private List<String> picks() {
        String q = popBox == null ? "" : popBox.getValue().trim().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (WikiBaits.Bait b : BaitPricesScreen.everything()) {
            String n = b.name().toLowerCase(Locale.ROOT);
            boolean all = true;
            for (String w : q.split("\\s+")) if (!w.isEmpty() && !n.contains(w)) { all = false; break; }
            if (all) out.add(b.name());
        }
        out.sort(String.CASE_INSENSITIVE_ORDER);
        if (!q.isEmpty() && out.stream().noneMatch(n -> n.equalsIgnoreCase(popBox.getValue().trim()))) out.addFirst("\u0001" + popBox.getValue().trim());
        return out;
    }

    private int pickScroll = 0;

    private int pickRows() {
        int[] r = popRect();
        return Math.max(1, (r[3] - 40 - 24) / 16);
    }
    //endregion
    //endregion

    //region Input
    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (pop != null && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) { closePop(); return true; }
        if (pop != null && !pop.picker() && (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            submit();
            return true;
        }
        if (pop != null && pop.picker() && (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            List<String> ps = picks();
            if (!ps.isEmpty()) pickBait(ps.getFirst());
            return true;
        }
        return super.keyPressed(event);
    }

    private void pickBait(String name) {
        String bait = name.startsWith("\u0001") ? name.substring(1) : name;
        if (bait.isBlank()) return;
        String p = pop.place(), g = pop.goal();
        if (BaitAbuse.of(p, g).stream().noneMatch(e -> e.bait.equalsIgnoreCase(bait))) addBait(p, g, bait);
        pop = null;
        popBox = null;
        rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double x = event.x(), y = event.y();
        if (pop != null) {
            int[] r = popRect();
            if (pop.picker()) {
                List<String> ps = picks();
                int top = r[1] + 40;
                for (int i = 0; i < pickRows() && pickScroll + i < ps.size(); i++) {
                    if (x >= r[0] + 3 && x < r[0] + r[2] - 3 && y >= top + i * 16 && y < top + i * 16 + 16) {
                        click();
                        pickBait(ps.get(pickScroll + i));
                        return true;
                    }
                }
            }
            if (x < r[0] || x >= r[0] + r[2] || y < r[1] || y >= r[1] + r[3]) closePop();
            return true;
        }
        if (getFocused() instanceof EditBox box) { box.setFocused(false); setFocused(null); }
        // the places
        List<String> ps = places();
        for (int i = 0; i < sideRows() && sideScroll + i < ps.size(); i++) {
            int ry = sideTop + i * 15;
            if (x >= sx && x < sx + sw && y >= ry && y < ry + 14) {
                click();
                place = ps.get(sideScroll + i);
                if (searching()) { search = ""; find.setValue(""); }
                scroll = 0;
                rebuildWidgets();
                return true;
            }
        }
        // while searching, a place's heading opens it
        if (searching() && x >= mx && x < mx + mw) {
            int ry = listTop - scroll;
            for (Row r : layout()) {
                if (r.kind() == Row.PLACE && y >= ry && y < ry + r.height()) {
                    click();
                    place = r.place();
                    search = "";
                    find.setValue("");
                    scroll = 0;
                    rebuildWidgets();
                    return true;
                }
                ry += r.height();
            }
        }
        return false;
    }

    private void click() {
        minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (vertical == 0) return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
        int step = vertical > 0 ? -1 : 1;
        if (pop != null) {
            if (pop.picker()) pickScroll = Math.max(0, Math.min(pickScroll + step, Math.max(0, picks().size() - pickRows())));
            return true;
        }
        if (mouseX >= sx && mouseX < sx + sw && mouseY >= sideTop) {
            sideScroll = Math.max(0, Math.min(sideScroll + step, Math.max(0, places().size() - sideRows())));
            return true;
        }
        if (mouseX >= mx && mouseX < mx + mw && mouseY >= listTop) {
            int max = Math.max(0, contentHeight() - (bodyBottom - listTop));
            int next = Math.max(0, Math.min(scroll + step * 24, max));
            if (next != scroll) {
                scroll = next;
                buildRows();
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }
    //endregion

    //region Drawing
    private static int goalColour(String goal) {
        String g = goal.toLowerCase(Locale.ROOT);
        for (String r : new String[]{"common", "rare", "epic", "legendary", "mythical"}) {
            if (g.startsWith(r.substring(0, 4))) {
                int c = FoeLocations.rarityColor(r);
                if (c >= 0) return c;
            }
        }
        return 0x55FFFF;   // pet leveling and the rest
    }

    /// What a goal is for, under its name ("Best for Epic fish").
    private static String goalNote(String goal) {
        String g = goal.toLowerCase(Locale.ROOT);
        for (String r : new String[]{"Common", "Rare", "Epic", "Legendary", "Mythical"})
            if (g.startsWith(r.toLowerCase(Locale.ROOT).substring(0, 4))) return "Best for " + r + " fish";
        if (g.contains("pet")) return "Most pet XP";
        return "";
    }

    /// A bait's picture: by its name, else by the bait that name means ("Shiner/Minnow": Shiner Live Bait's).
    private static ItemStack picture(String bait) {
        ItemStack pic = dannypx.foe.handler.store.BaitPictures.pictureFor(bait);
        if (pic != null && !pic.isEmpty()) return pic;
        WikiBaits.Bait b = WikiBaits.findAny(bait);
        return b == null || b.name().equalsIgnoreCase(bait) ? ItemStack.EMPTY : dannypx.foe.handler.store.BaitPictures.pictureFor(b.name());
    }

    private static int baitColour(String bait) {
        WikiBaits.Bait b = WikiBaits.findAny(bait);
        String rarity = b == null ? "" : b.rarity();
        String seen = dannypx.foe.handler.store.BaitPictures.rarityFor(b == null ? bait : b.name());
        if (seen != null && !seen.isEmpty()) rarity = seen;
        int c = rarity.isEmpty() ? -1 : FoeLocations.rarityColor(rarity.toLowerCase(Locale.ROOT));
        return c >= 0 ? c : 0xE0E0E0;
    }

    /// A place's colour from the game (its first letter's, for the gradients); grey for one FOE+ doesn't know.
    private static int placeColour(String p) {
        int c = FoeLocations.nameColor(FoeLocations.fromName(p));
        return c >= 0 ? c : 0xA0A8B8;
    }

    /// A place's name as the game colours it (one FOE+ doesn't know: grey).
    private static Component placeName(String p) {
        return FoeLocations.fromName(p) == null ? Component.literal(p).withColor(0xC3CCD8) : FoeLocations.styledName(p);
    }

    private static String shortened(net.minecraft.client.gui.Font font, String s, int room) {
        if (font.width(s) <= room) return s;
        return font.plainSubstrByWidth(s, room - font.width("…")) + "…";
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, 0x60000000);
        SoundsScreen.card(g, px, py, pw, ph, SoundsScreen.BG);
        SoundsScreen.outline(g, px, py, pw, ph, SoundsScreen.LINE);
        g.fill(px + 12, py + 10, px + 15, py + 26, 0xFFFFAA00);
        g.drawString(font, Component.literal("Bait Abuse").withStyle(ChatFormatting.BOLD), px + 20, py + 10, SoundsScreen.TXT, false);
        g.drawString(font, "The best baits for each place, best first", px + 20, py + 21, SoundsScreen.DIM, false);
        g.fill(px + 10, py + 34, px + pw - 10, py + 35, SoundsScreen.LINE);

        // the left: search, the places
        boolean modal = pop != null;
        SoundsScreen.card(g, sx, bodyTop, sw, 16, WELL);
        SoundsScreen.outline(g, sx, bodyTop, sw, 16, find != null && find.isFocused() ? SoundsScreen.ACC : SoundsScreen.LINE);
        if (modal) g.drawString(font, shortened(font, search.isEmpty() ? "Search baits, places..." : search, sw - 10), sx + 5, bodyTop + 4, SoundsScreen.FAINT, false);
        List<String> ps = places();
        g.drawString(font, searching() ? "MATCHES" : "PLACES", sx, sideTop - 11, SoundsScreen.FAINT, false);
        String total = String.valueOf(ps.size());
        g.drawString(font, total, sx + sw - font.width(total), sideTop - 11, SoundsScreen.FAINT, false);
        int rows = sideRows();
        for (int i = 0; i < rows && sideScroll + i < ps.size(); i++) {
            String p = ps.get(sideScroll + i);
            int ry = sideTop + i * 15;
            boolean sel = !searching() && p.equalsIgnoreCase(place), hot = !modal && mouseX >= sx && mouseX < sx + sw && mouseY >= ry && mouseY < ry + 14;
            if (sel || hot) SoundsScreen.card(g, sx, ry, sw, 14, sel ? SoundsScreen.CARD2 : 0x60263241);
            if (sel) g.fill(sx, ry, sx + 2, ry + 14, SoundsScreen.ACC);
            SoundsScreen.card(g, sx + 6, ry + 5, 5, 5, 0xFF000000 | placeColour(p));
            String n = String.valueOf(count(p));
            int room = sw - 15 - font.width(n) - 14;
            Component name = FoeLocations.fromName(p) == null || font.width(p) > room
                    ? Component.literal(shortened(font, p, room)).withColor(FoeLocations.fromName(p) == null ? 0xC3CCD8 : placeColour(p))
                    : placeName(p);
            g.drawString(font, name, sx + 15, ry + 3, 0xFFFFFFFF, false);
            int pw2 = font.width(n) + 6;
            SoundsScreen.card(g, sx + sw - pw2 - 3, ry + 2, pw2, 10, sel ? SoundsScreen.FILL : SoundsScreen.LINE);
            g.drawString(font, n, sx + sw - pw2, ry + 3, 0xFFFFFFFF, false);
        }
        if (ps.size() > rows) {
            int trackH = rows * 15, barH = Math.max(8, trackH * rows / ps.size());
            int barY = sideTop + (trackH - barH) * sideScroll / Math.max(1, ps.size() - rows);
            g.fill(sx + sw + 3, sideTop, sx + sw + 5, sideTop + trackH, 0xFF1A222D);
            SoundsScreen.card(g, sx + sw + 3, barY, 2, barH, 0xFF4A5868);
        }
        if (!editing && ps.size() > rows) g.drawString(font, rows + " of " + ps.size() + " shown · scroll", sx, bodyBottom - 8, SoundsScreen.FAINT, false);
        g.fill(mx - 7, bodyTop, mx - 6, bodyBottom, SoundsScreen.LINE);

        // the right: the place's heading
        if (searching()) {
            g.drawString(font, Component.literal("Results").withStyle(ChatFormatting.BOLD), mx, bodyTop + 2, SoundsScreen.TXT, false);
        } else if (!place.isEmpty()) {
            Component head = placeName(place).copy().withStyle(ChatFormatting.BOLD);
            g.drawString(font, head, mx, bodyTop + 2, 0xFFFFFFFF, false);
            int goals = BaitAbuse.goals(place).size(), baits = count(place);
            String info = goals + (goals == 1 ? " goal" : " goals") + "  ·  " + baits + (baits == 1 ? " bait" : " baits");
            if (!editing) g.drawString(font, info, mx + font.width(head) + 8, bodyTop + 2, SoundsScreen.DIM, false);
        }

        // the rows
        g.enableScissor(mx - 1, listTop, mx + mw, bodyBottom);
        int y = listTop - scroll;
        int right = mx + mw - 6;
        for (Row r : layout()) {
            int ry = y;
            y += r.height();
            if (ry + r.height() < listTop || ry > bodyBottom) continue;
            switch (r.kind()) {
                case Row.PLACE -> {
                    boolean hot = !modal && mouseX >= mx && mouseX < right && mouseY >= ry && mouseY < ry + 14;
                    g.drawString(font, placeName(r.place()).copy().withStyle(ChatFormatting.BOLD), mx, ry + 3, 0xFFFFFFFF, false);
                    if (hot) g.drawString(font, "open ›", right - font.width("open ›"), ry + 3, SoundsScreen.ACC, false);
                }
                case Row.GOAL -> {
                    SoundsScreen.card(g, mx, ry, right - mx, 16, SoundsScreen.CARD2);
                    int c = goalColour(r.goal());
                    g.fill(mx, ry + 2, mx + 2, ry + 14, 0xFF000000 | c);
                    Component t = Component.literal(r.goal().toUpperCase(Locale.ROOT)).withColor(c).withStyle(ChatFormatting.BOLD);
                    g.drawString(font, t, mx + 8, ry + 4, 0xFFFFFFFF, false);
                    String note = goalNote(r.goal());
                    if (!note.isEmpty()) g.drawString(font, note, mx + 8 + font.width(t) + 6, ry + 4, SoundsScreen.DIM, false);
                    if (!editing) {
                        int n = 0;
                        for (BaitAbuse.Entry e : BaitAbuse.of(r.place(), r.goal())) if (matches(e, search)) n++;
                        String cnt = n + (n == 1 ? " bait" : " baits");
                        g.drawString(font, cnt, right - 6 - font.width(cnt), ry + 4, SoundsScreen.FAINT, false);
                    }
                }
                case Row.BAIT -> {
                    BaitAbuse.Entry e = r.entry();
                    boolean hot = !modal && mouseX >= mx && mouseX < right && mouseY >= ry && mouseY < ry + ROW - 1;
                    SoundsScreen.card(g, mx, ry, right - mx, ROW - 1, hot ? 0xFF1B2430 : SoundsScreen.CARD);
                    int rank = r.rank();
                    int rc = rank == 1 ? 0xFFD34A : rank == 2 ? 0xC9D1DB : rank == 3 ? 0xD9925A : 0x8592A3;
                    SoundsScreen.card(g, mx + 4, ry + 3, 16, 12, 0xFF000000 | ((rc >> 2) & 0x3F3F3F));
                    SoundsScreen.centered(g, font, (r.joined() ? "=" : "") + rank, mx + 12, ry + 5, 0xFF000000 | rc);
                    if (editing) {
                        // the note's well (its box is drawn over it)
                        int nx = right - 18 - 14 - 14 - 18 - 76;
                        SoundsScreen.card(g, nx, ry + 2, 76, 14, WELL);
                        boolean focus = wells.stream().anyMatch(w -> w.isFocused() && w.getY() == ry + 5);
                        SoundsScreen.outline(g, nx, ry + 2, 76, 14, focus ? SoundsScreen.ACC : SoundsScreen.LINE);
                    } else if (!e.condition.isBlank()) {
                        int w = font.width(e.condition) + 8;
                        SoundsScreen.card(g, right - 5 - w, ry + 3, w, 12, 0xFF2A2516);
                        g.drawString(font, e.condition, right - 1 - w, ry + 5, 0xFFFFC857, false);
                    }
                }
                default -> {}
            }
        }
        g.disableScissor();
        int total2 = contentHeight(), view = bodyBottom - listTop;
        if (total2 > view) {
            int barH = Math.max(10, view * view / total2);
            int barY = listTop + (view - barH) * scroll / Math.max(1, total2 - view);
            g.fill(right + 3, listTop, right + 5, bodyBottom, 0xFF1A222D);
            SoundsScreen.card(g, right + 3, barY, 2, barH, 0xFF4A5868);
        }
        if (layout().isEmpty()) SoundsScreen.centered(g, font, searching() ? "Nothing matches" : "No baits here yet", mx + mw / 2, listTop + 12, SoundsScreen.FAINT);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        // the pictures and names go over the row cards (drawn first, in the background)
        super.render(g, pop != null ? -1 : mouseX, pop != null ? -1 : mouseY, delta);
        g.enableScissor(mx - 1, listTop, mx + mw, bodyBottom);
        int y = listTop - scroll;
        int right = mx + mw - 6;
        for (Row r : layout()) {
            int ry = y;
            y += r.height();
            if (r.kind() != Row.BAIT || ry + r.height() < listTop || ry > bodyBottom) continue;
            BaitAbuse.Entry e = r.entry();
            try {
                ItemStack pic = picture(e.bait);
                if (pic != null && !pic.isEmpty()) g.renderItem(pic, mx + 23, ry + 1);
            } catch (RuntimeException ignored) {}
            int end = editing ? right - 18 - 14 - 14 - 18 - 76 - 6
                    : e.condition.isBlank() ? right - 6 : right - 12 - font.width(e.condition) - 8;
            g.drawString(font, Component.literal(shortened(font, e.bait, end - (mx + 42))).withColor(baitColour(e.bait)), mx + 42, ry + 5, 0xFFFFFFFF, false);
        }
        g.disableScissor();
        if (pop != null) drawPopover(g, mouseX, mouseY);
    }

    private void drawPopover(GuiGraphics g, int mouseX, int mouseY) {
        g.nextStratum();
        int[] r = popRect();
        g.fill(px, py, px + pw, py + ph, 0x80000000);
        SoundsScreen.card(g, r[0] + 2, r[1] + 2, r[2], r[3], 0x80000000);
        SoundsScreen.card(g, r[0], r[1], r[2], r[3], 0xFF141B24);
        SoundsScreen.outline(g, r[0], r[1], r[2], r[3], SoundsScreen.ACC);
        g.drawString(font, shortened(font, pop.title(), r[2] - 12), r[0] + 6, r[1] + 6, SoundsScreen.TXT, false);
        SoundsScreen.card(g, r[0] + 5, r[1] + 18, r[2] - 10, 16, WELL);
        SoundsScreen.outline(g, r[0] + 5, r[1] + 18, r[2] - 10, 16, SoundsScreen.ACC);
        if (pop.picker()) {
            List<String> ps = picks();
            int top = r[1] + 40;
            java.util.Set<String> have = new java.util.HashSet<>();
            for (BaitAbuse.Entry e : BaitAbuse.of(pop.place(), pop.goal())) have.add(e.bait.toLowerCase(Locale.ROOT));
            for (int i = 0; i < pickRows() && pickScroll + i < ps.size(); i++) {
                String n = ps.get(pickScroll + i);
                int yy = top + i * 16;
                boolean hot = mouseX >= r[0] + 3 && mouseX < r[0] + r[2] - 3 && mouseY >= yy && mouseY < yy + 16;
                if (hot) SoundsScreen.card(g, r[0] + 3, yy, r[2] - 6, 16, SoundsScreen.CARD2);
                if (n.startsWith("\u0001")) {
                    g.drawString(font, shortened(font, "+ Add \"" + n.substring(1) + "\"", r[2] - 16), r[0] + 8, yy + 4, SoundsScreen.ACC, false);
                    continue;
                }
                try {
                    ItemStack pic = picture(n);
                    if (pic != null && !pic.isEmpty()) {
                        g.pose().pushMatrix();
                        g.pose().translate(r[0] + 6, yy + 1);
                        g.pose().scale(0.875f, 0.875f);
                        g.renderItem(pic, 0, 0);
                        g.pose().popMatrix();
                    }
                } catch (RuntimeException ignored) {}
                boolean added = have.contains(n.toLowerCase(Locale.ROOT));
                int room = r[2] - 30 - (added ? font.width("added") + 6 : 0);
                g.drawString(font, Component.literal(shortened(font, n, room)).withColor(baitColour(n)), r[0] + 22, yy + 4, 0xFFFFFFFF, false);
                if (added) g.drawString(font, "added", r[0] + r[2] - 8 - font.width("added"), yy + 4, SoundsScreen.FAINT, false);
            }
            if (ps.isEmpty()) g.drawString(font, "Type a bait's name", r[0] + 8, top + 4, SoundsScreen.FAINT, false);
            if (ps.size() > pickRows()) g.drawString(font, "scroll for more", r[0] + 6, r[1] + r[3] - 16, SoundsScreen.FAINT, false);
        }
        // its box and buttons, over the dimmed page
        popBox.render(g, mouseX, mouseY, 0f);
        for (var c : children()) if (c instanceof SoundsScreen.Flat f && f.getY() >= r[1] && f.getY() < r[1] + r[3] && f.getX() >= r[0]) f.render(g, mouseX, mouseY, 0f);
    }
    //endregion

    @Override
    public void onClose() {
        if (pop != null) { closePop(); return; }
        BaitAbuse.save();
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
