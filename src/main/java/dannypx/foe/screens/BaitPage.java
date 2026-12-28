package dannypx.foe.screens;

import dannypx.foe.handler.logic.PetLocationHandler;
import dannypx.foe.handler.store.BaitAbuse;
import dannypx.foe.handler.store.BaitPictures;
import dannypx.foe.handler.store.VariantTracker;
import dannypx.foe.helper.BaitTargets;
import dannypx.foe.helper.FishRarity;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.helper.WikiBaits;
import dannypx.foe.item.FishingRodTagObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Bait Abuse page (O → Fishing → Bait Abuse, or its key): the best baits at each place for each goal,
 * best first. The places down the left, opening on the one you're at; its goals side by side, each with the fish of it
 * that live there and its baits in order; under them, what the bait you point at pulls there. "Edit list" makes it yours:
 * drag a bait to move it (onto another to tie them), or pick it for its buttons and what it needs. A narrow window has the
 * places on a page of their own.
 */
final class BaitPage implements MenuPage {
    private static final int SEC = 0xFF35C9B4, SEC_DARK = 0xFF0F4F52, PANEL = 0xFF101F32, LINE = 0xFF1D3650, CARD = 0xFF14283F, CARD_EDGE = 0xFF23425F,
            WELL = 0xFF0D1C2E, GREEN = 0xFF6BE37A, AMBER = 0xFFFFC857, PICKED = 0xFF7CC8FF, FIRST_EDGE = 0xFF2B8F86, FIRST = 0xFF1C7A72, SAY = 0xFF8EA6BD;
    private static final int WIDE = 480, LIST_W = 164, BAR = 36, FIELD = 16;
    private static final List<String> RARITIES = List.of("Common", "Rare", "Epic", "Legendary", "Mythical");
    private static final String LEVELING = "Pet Leveling";

    /// What the page shows: the baits, the places (a narrow window), a bait to add, or a name to give.
    private enum Mode { BAITS, PLACES, ADD, ASK }

    private final HudInk ink = new HudInk();
    private Font font;
    private EditBox find, name, note;
    private int x, y, w, h, footY;

    /// The place shown, kept while the game runs.
    private static String at = "";
    private Mode mode = Mode.BAITS;
    private boolean editing = false;
    /// The bait picked while editing.
    private BaitAbuse.Entry picked;
    private int scroll = 0, placeScroll = 0, most = 0, placeMost = 0;
    /// The bait last pointed at (its place, its goal, its name).
    private BaitAbuse.Entry shown;
    private BaitAbuse.Entry pointed;

    /// Adding a bait: where, and for what.
    private String addPlace = "", addGoal = "";

    /// A name to give: what for, the ones to pick from, what happens with it, and what's wrong with it.
    private record Ask(String title, String hint, List<String> picks, boolean goals, String start, Consumer<String> done) {}
    private Ask ask;
    private String wrong = "";

    /// Something red clicked once (a second click does it), and when.
    private String sure = "";
    private long sureAt = 0L;

    /// A bait being dragged: from where, and whether it has moved yet.
    private record Slot(BaitAbuse.Entry e, String goal, int x, int y, int w, int h, boolean two) {}
    private final List<Slot> slots = new ArrayList<>();
    /// Between which the baits can be seen (when they scroll).
    private int viewTop, viewBottom;
    /// The bait just added is to be scrolled to.
    private boolean reveal = false;
    private BaitAbuse.Entry held;
    private double heldX, heldY;
    private boolean dragging = false;
    private int mx, my;

    //region Opening it
    /// Opened: at the place you're at, else where it was last.
    @Override public String title() { return "Bait Abuse"; }

    @Override public String blurb() { return "The best baits at each place, best first."; }

    @Override
    public void opened() {
        mode = Mode.BAITS;
        editing = false;
        picked = shown = held = null;
        scroll = placeScroll = 0;
        String here = here();
        if (here != null) at = here;
    }

    /// Your place's name on the list, or null.
    private static String here() {
        FoeLocations.Location l = PetLocationHandler.currentLocation();
        if (l != null) for (String p : BaitAbuse.places()) if (FoeLocations.fromName(p) == l) return p;
        return null;
    }

    /// Gives it its room in the menu (and the row along its foot), and returns its text boxes to add to the screen.
    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h; this.footY = footY;
        find = field(find, "Search", 40, t -> scroll = placeScroll = 0);
        name = field(name, "Name", 40, t -> { scroll = 0; wrong = ""; });
        note = field(note, "Only when", 24, t -> {
            if (picked == null || picked.condition.equals(t)) return;
            picked.condition = t;
            BaitAbuse.save();
        });
        note.setTextColor(AMBER);
        if (picked != null) note.setValue(picked.condition);
        layBoxes();
        return List.of(find, name, note);
    }

    private EditBox field(EditBox was, String label, int longest, Consumer<String> typed) {
        EditBox b = new EditBox(font, 0, 0, 100, 10, Component.literal(label));
        b.setBordered(false);
        b.setMaxLength(longest);
        b.setTextColor(TITLE);
        if (was != null) {
            b.setValue(was.getValue());
            b.setFocused(was.isFocused());
        }
        b.setResponder(typed);
        return b;
    }

    boolean typing() {
        return find != null && (find.isFocused() || name.isFocused() || note.isFocused());
    }

    private void unfocus() {
        find.setFocused(false);
        name.setFocused(false);
        note.setFocused(false);
    }

    private boolean wide() { return w >= WIDE; }
    private int rx() { return wide() ? x + LIST_W + PAD : x; }
    private int rw() { return wide() ? w - LIST_W - PAD : w; }
    private boolean searching() { return mode != Mode.ADD && mode != Mode.ASK && !editing && !find.getValue().isBlank(); }
    /// Room for what a bait pulls, under the baits.
    private boolean about() { return h >= 220 && rw() >= 300; }
    //endregion

    //region What's clicked
    private void go(String place) {
        at = place;
        scroll = 0;
        picked = shown = null;
        find.setValue("");
        unfocus();
        mode = Mode.BAITS;
    }

    private void pick(BaitAbuse.Entry e) {
        picked = e;
        note.setFocused(false);
        note.setValue(e == null ? "" : e.condition);
    }

    private void edit(boolean on) {
        editing = on;
        mode = Mode.BAITS;
        scroll = placeScroll = 0;
        find.setValue("");
        unfocus();
        pick(null);
    }

    private void add(String place, String goal) {
        addPlace = place;
        addGoal = goal;
        mode = Mode.ADD;
        type("");
    }

    private void ask(Ask a) {
        ask = a;
        mode = Mode.ASK;
        type(a.start());
    }

    private void type(String start) {
        scroll = 0;
        wrong = "";
        unfocus();
        name.setValue(start);
        name.moveCursorToEnd(false);
        name.setFocused(true);
    }

    private void back() {
        mode = Mode.BAITS;
        scroll = 0;
        ask = null;
        unfocus();
    }

    private void added(String bait) {
        if (bait.isBlank()) return;
        for (BaitAbuse.Entry e : BaitAbuse.of(addPlace, addGoal)) if (same(e.bait, bait)) return;
        BaitAbuse.Entry e = BaitAbuse.addLast(addPlace, addGoal, bait);
        back();
        at = addPlace;
        pick(e);
        reveal = true;
    }

    private void newPlace() {
        List<String> left = new ArrayList<>();
        for (var p : VariantBook.PLACES) {
            FoeLocations.Location l = FoeLocations.fromName(p.name());
            if (BaitAbuse.places().stream().noneMatch(o -> l != null && FoeLocations.fromName(o) == l)) left.add(p.name());
        }
        ask(new Ask("New place", "Its name", left, false, "", v -> {
            if (BaitAbuse.places().stream().anyMatch(o -> o.equalsIgnoreCase(v))) { wrong = v + " is on your list already"; return; }
            newGoal(v);
        }));
    }

    private void newGoal(String place) {
        ask(new Ask("New goal at " + place, "Or a name of your own", goalsLeft(place), true, "", v -> {
            if (has(place, v)) wrong = v + " is there already";
            else add(place, v);
        }));
    }

    private void changeGoal(String place, String goal) {
        ask(new Ask("Change " + goal + " to", "Or a name of your own", goalsLeft(place), true, RARITIES.contains(goal) || goal.equals(LEVELING) ? "" : goal, v -> {
            if (!v.equalsIgnoreCase(goal) && has(place, v)) { wrong = v + " is there already"; return; }
            BaitAbuse.renameGoal(place, goal, v);
            back();
        }));
    }

    private static boolean has(String place, String goal) {
        return BaitAbuse.goals(place).stream().anyMatch(g -> g.equalsIgnoreCase(goal));
    }

    private static List<String> goalsLeft(String place) {
        List<String> out = new ArrayList<>(RARITIES);
        out.add(LEVELING);
        out.removeIf(g -> has(place, g));
        return out;
    }

    private void rename(String place) {
        ask(new Ask("Rename " + place, "Its name", List.of(), false, place, v -> {
            if (!v.equalsIgnoreCase(place) && BaitAbuse.places().stream().anyMatch(o -> o.equalsIgnoreCase(v))) { wrong = v + " is on your list already"; return; }
            BaitAbuse.renamePlace(place, v);
            at = v;
            back();
        }));
    }

    private void submit() {
        String v = name.getValue().trim();
        if (mode == Mode.ASK) {
            if (!v.isEmpty() && ask != null) ask.done().accept(v);
        } else if (mode == Mode.ADD) {
            List<Pick> all = picks();
            // (what you typed is a bait's name in full: that one)
            for (Pick p : all) if (!p.have() && !p.own() && p.name().equalsIgnoreCase(v)) { added(p.name()); return; }
            for (Pick p : all) if (!p.have() && !p.own()) { added(p.name()); return; }
            for (Pick p : all) if (p.own()) { added(p.name()); return; }
        }
    }

    /// Does it on the second click.
    private void sure(String what, Runnable run) {
        if (sure(what)) {
            sure = "";
            run.run();
        } else {
            sure = what;
            sureAt = System.currentTimeMillis();
        }
    }

    private boolean sure(String what) {
        return sure.equals(what) && System.currentTimeMillis() - sureAt < 4_000L;
    }

    /// Leaves what's open on it, a step at a time; false when there's nothing left but the page itself.
    boolean stepBack() {
        if (dragging) { held = null; dragging = false; return true; }
        if (mode == Mode.ADD || mode == Mode.ASK) { back(); return true; }
        if (!find.getValue().isEmpty()) { find.setValue(""); find.setFocused(false); return true; }
        if (mode == Mode.PLACES) { mode = Mode.BAITS; unfocus(); return true; }
        if (editing) { edit(false); return true; }
        return false;
    }
    //endregion

    //region Names and pictures
    /// A bait's picture: by its name, else by the bait that name means ("Shiner/Minnow": Shiner Live Bait's).
    private static ItemStack picture(String bait) {
        ItemStack pic = BaitPictures.pictureFor(bait);
        if (pic != null && !pic.isEmpty()) return pic;
        WikiBaits.Bait b = WikiBaits.findAny(bait);
        return b == null || b.name().equalsIgnoreCase(bait) ? ItemStack.EMPTY : BaitPictures.pictureFor(b.name());
    }

    private static String rarity(String bait) {
        WikiBaits.Bait b = WikiBaits.findAny(bait);
        String seen = BaitPictures.rarityFor(b == null ? bait : b.name());
        return seen != null && !seen.isEmpty() ? seen : b == null ? "" : b.rarity();
    }

    private static int baitColour(String bait) {
        String r = rarity(bait);
        int c = r.isEmpty() ? -1 : FoeLocations.rarityColor(r);
        return 0xFF000000 | (c >= 0 ? c : 0xE0E0E0);
    }

    /// Whether two names are the same bait's (the sheet spells some its own way).
    private static boolean same(String a, String b) {
        if (a.equalsIgnoreCase(b)) return true;
        WikiBaits.Bait x = WikiBaits.findAny(a), y = WikiBaits.findAny(b);
        return x != null && y != null && x.name().equals(y.name());
    }

    /// What the wiki says about a bait, or null.
    private static BaitTargets.Target target(String bait) {
        WikiBaits.Bait b = WikiBaits.findAny(bait);
        String k = BaitTargets.key(b == null ? bait : b.name());
        for (BaitTargets.Target t : BaitTargets.all()) if (BaitTargets.key(t.name()).equals(k)) return t;
        return null;
    }

    /// The bait on your rod, as Bait Prices names it, or null.
    private static String onRod() {
        FishingRodTagObject rod = dannypx.foe.handler.logic.InventoryHandler.instance().getCurrentFishingRod();
        if (rod == null || rod.getActiveBait().isEmpty()) return null;
        String n = BaitPictures.listedName(rod.getActiveBait().getFirst().getItemStack());
        return n.isBlank() ? null : n;
    }

    /// Package-private for tests: whether a line of the list means the bait on your rod: that very name, or, for one the
    /// sheet writes loosely ("Crank", "White Rooster"), one it could mean.
    static boolean means(String entry, String rod) {
        if (rod == null) return false;
        if (BaitTargets.key(entry).equals(BaitTargets.key(rod))) return true;
        for (WikiBaits.Bait b : WikiBaits.all()) if (BaitTargets.key(b.name()).equals(BaitTargets.key(entry))) return false;
        return WikiBaits.findAny(entry, List.of(new WikiBaits.Bait(rod, "", ""))) != null;
    }

    private static VariantBook.Place placeOf(String name) {
        FoeLocations.Location l = FoeLocations.fromName(name);
        if (l != null) for (var p : VariantBook.PLACES) if (FoeLocations.fromName(p.name()) == l) return p;
        return null;
    }

    /// A place's name as the game colors it (one FOE+ doesn't know: grey).
    private static Component placeName(String p) {
        return FoeLocations.fromName(p) == null ? Component.literal(p).withColor(0xC3CCD8) : FoeLocations.styledName(p);
    }

    /// A goal's rarity ("epic"), or null (pet leveling, and your own).
    private static String rarityOf(String goal) {
        String g = goal.toLowerCase(Locale.ROOT).trim();
        for (String r : RARITIES) if (g.equals(r.toLowerCase(Locale.ROOT))) return g;
        return null;
    }

    /// The fish there of a rarity.
    private final Map<String, List<VariantTracker.Species>> fishCache = new HashMap<>();

    private List<VariantTracker.Species> fishOf(String place, String rarity) {
        var p = placeOf(place);
        if (p == null || rarity == null) return List.of();
        return fishCache.computeIfAbsent(p.id() + "|" + rarity, k -> {
            List<VariantTracker.Species> out = new ArrayList<>();
            for (var s : VariantTracker.instance().speciesAt(p.id())) if (rarity.equals(FishRarity.of(p.id(), s.id()))) out.add(s);
            return out;
        });
    }

    /// The fish there a bait pulls, the rarest first.
    private List<VariantTracker.Species> pulls(String place, BaitTargets.Target t) {
        var p = placeOf(place);
        if (p == null || t == null) return List.of();
        return fishCache.computeIfAbsent(p.id() + "|by " + t.name(), k -> {
            List<VariantTracker.Species> out = new ArrayList<>();
            for (var s : VariantTracker.instance().speciesAt(p.id())) if (t.species().contains(BaitTargets.key(s.name()))) out.add(s);
            out.sort(Comparator.comparingInt(s -> {
                String r = FishRarity.of(p.id(), s.id());
                for (int i = 0; i < RARITIES.size(); i++) if (RARITIES.get(i).equalsIgnoreCase(r)) return -i;
                return 1;
            }));
            return out;
        });
    }

    private final Map<String, Optional<Identifier>> fishPictures = new HashMap<>();

    private Identifier fishPicture(String id) {
        return fishPictures.computeIfAbsent(id, k -> {
            var all = Minecraft.getInstance().getResourceManager();
            for (String s : new String[]{id, VariantTracker.pictureAlias(id)}) {
                Identifier i = VariantBook.fishPicture("normal", s);
                if (all.getResource(i).isPresent()) return Optional.of(i);
            }
            return Optional.empty();
        }).orElse(null);
    }

    /// An item `room` across at most, each of its pixels a whole number of the screen's.
    private void item(ItemStack s, int x, int y, int room) {
        if (s == null || s.isEmpty()) return;
        double gui = MenuScale.gui();
        float k = (float) (Math.max(1, Math.floor(room * gui / 16 + 0.001)) / gui), off = (room - 16 * k) / 2;
        ink.g.pose().pushMatrix();
        ink.g.pose().translate(x + off, y + off);
        ink.g.pose().scale(k, k);
        try {
            ink.g.renderItem(s, 0, 0);
        } catch (RuntimeException ignored) {
            // (a picture the pack hasn't)
        }
        ink.g.pose().popMatrix();
    }

    /// Whether a line of the list has every word searched for.
    static boolean matches(BaitAbuse.Entry e, String search) {
        String all = (e.bait + " " + e.place + " " + e.goal + " " + e.condition).toLowerCase(Locale.ROOT);
        for (String word : search.toLowerCase(Locale.ROOT).trim().split("\\s+")) if (!all.contains(word)) return false;
        return true;
    }
    //endregion

    //region Drawing
    /// Puts the text boxes where they're drawn, and shows only those in use.
    private void layBoxes() {
        boolean list = mode == Mode.PLACES || wide() && mode == Mode.BAITS;
        find.visible = list && !editing || mode == Mode.BAITS && !editing && rw() >= 300;
        name.visible = mode == Mode.ADD || mode == Mode.ASK;
        note.visible = mode == Mode.BAITS && editing && picked != null;
        for (EditBox b : new EditBox[]{find, name, note}) if (!b.visible) b.setFocused(false);
    }

    private void lay(EditBox b, int x, int y, int w, String hint) {
        b.setX(x + 6);
        b.setY(y + 4);
        b.setWidth(w - 10);
        b.setHint(Component.literal(hint).withColor(SAY));
        box(ink.g, x, y, w, FIELD, b.isFocused() ? SEC : 0xFF2D4C6A, 0xFF0A1624);
    }

    /// Everything but the text boxes themselves (widgets, drawn after this).
    @Override
    public void draw(GuiGraphics g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        mx = mouseX;
        my = mouseY;
        slots.clear();
        List<String> places = BaitAbuse.places();
        if (mode != Mode.ADD && mode != Mode.ASK && places.stream().noneMatch(p -> p.equalsIgnoreCase(at))) at = places.isEmpty() ? "" : places.getFirst();
        if (picked != null && !BaitAbuse.all().contains(picked)) pick(null);
        pointed = null;
        layBoxes();
        if (wide()) places(places, x, y, LIST_W, h);
        int rx = rx(), rw = rw();
        g.fill(rx, y, rx + rw, y + h, PANEL);
        g.fill(rx, y, rx + rw, y + 2, SEC);
        if (mode == Mode.ADD) adding(rx + 9, rw - 18);
        else if (mode == Mode.ASK) asking(rx + 9, rw - 18);
        else if (searching()) results(rx + 9, rw - 18);
        else if (mode == Mode.PLACES) placesPage(places, rx + 9, rw - 18);
        else baits(rx + 9, rw - 18);
        foot();
        if (pointed != null) shown = pointed;
        if (dragging && held != null) ghost();
    }

    /// Its buttons along the menu's foot, left of Done.
    private void foot() {
        int r = x + w - 64 - 6;
        if (mode == Mode.ADD || mode == Mode.ASK) {
            ink.btn(r - 54, footY, 54, FOOT, "Back", false, false, true, null, this::back);
            footW = w - 64 - 6 - 54 - 8;
            return;
        }
        String e = editing ? "Stop editing" : "Edit list";
        int ew = font.width(e) + 16;
        ink.btn(r - ew, footY, ew, FOOT, e, editing, false, true, editing ? "It's saved as you go" : "Move, tie, add or take away baits, goals and places", () -> edit(!editing));
        footW = w - 64 - 6 - ew - 8;
        if (!editing) return;
        String reset = "Reset to FOE+'s";
        int ow = font.width(reset) + 16;
        if (footW < ow + 6) return;
        red(r - ew - 6 - ow, footY, ow, FOOT, reset, "Every change you made goes: back to the list FOE+ came with", () -> {
            Minecraft mc = Minecraft.getInstance();
            ConfirmReset.restore(mc.screen, "the bait abuse list (every change you made to it)", () -> {
                BaitAbuse.reset();
                pick(null);
            });
        });
        footW -= ow + 6;
    }

    private int footW;

    /// How wide the words along the foot can be.
    @Override
    public int footRoom() { return footW; }

    /// What the menu says along its foot.
    @Override
    public Component hint() {
        String s = ink.hint != null ? ink.hint : mode == Mode.ADD ? "Click a bait to add it" : mode == Mode.ASK ? ""
                : searching() ? "Click one to go to its place"
                : editing ? picked == null ? "Drag a bait to move it, or click it to change it" : "Drag it to move it, onto another to tie them"
                : about() || shown == null ? "Point at a bait to see what it pulls there" : says(shown);
        if (font.width(s) > footW) s = ink.hint != null ? font.plainSubstrByWidth(s, footW) : "";
        return Component.literal(s).withColor(DIM);
    }

    /// "Leopard Frog: 90%, Largemouth Bass, Florida Bass", as much as fits the foot.
    private String says(BaitAbuse.Entry e) {
        BaitTargets.Target t = target(e.bait);
        if (t == null) return e.bait;
        StringBuilder s = new StringBuilder(e.bait + ": " + t.likelihood() + "%");
        for (var f : pulls(e.place, t)) if (font.width(s + ", " + f.name()) <= footW) s.append(", ").append(f.name());
        return s.toString();
    }

    private void red(int x, int y, int w, int h, String s, String tip, Runnable run) {
        boolean sureNow = s.equals("Sure?"), o = ink.hot(x, y, w, h, tip, run);
        box(ink.g, x, y, w, h, o || sureNow ? 0xFFC9555F : 0xFF8E3A42, sureNow ? 0xFF8E2A32 : o ? 0xFF6B2A34 : 0xFF51212A);
        ink.g.drawCenteredString(font, s, x + w / 2, y + (h - 8) / 2 + 1, 0xFFFFD6D6);
    }

    /// One that asks "Sure?" and does it on the second click.
    private void redSure(int x, int y, int w, int h, String key, String s, String tip, Runnable run) {
        boolean asked = sure(key);
        red(x, y, w, h, asked && w >= 34 ? "Sure?" : s, asked ? "Click again: it can't be undone" : tip, () -> sure(key, run));
    }

    //region The places
    private void places(List<String> places, int x, int y, int w, int h) {
        GuiGraphics g = ink.g;
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 2, SEC);
        int foot = editing ? 22 : 0, room = h - 5 - foot, n = Math.max(1, places.size());
        int row = Math.max(14, Math.min(15, room / n)), see = Math.min(n, room / row);
        placeMost = Math.max(0, n - see);
        placeScroll = Math.max(0, Math.min(placeScroll, placeMost));
        int top = y + 3 + Math.max(0, Math.min(4, (room - see * row) / 2));
        String here = here(), q = searching() ? find.getValue() : "";
        for (int i = 0; i < see && i + placeScroll < places.size(); i++)
            placeRow(places.get(i + placeScroll), x, top + i * row, w - (placeMost > 0 ? 6 : 0), row, here, q);
        if (placeMost > 0) bar(x + w - 4, top, see * row, see, n, placeScroll, placeMost);
        if (editing) ink.btn(x + 6, y + h - 21, w - 12, 17, "+ Add place", false, false, true, null, this::newPlace);
    }

    private void placeRow(String p, int x, int ry, int w, int row, String here, String q) {
        GuiGraphics g = ink.g;
        boolean on = p.equalsIgnoreCase(at) && mode != Mode.PLACES && !searching(), found = q.isEmpty() || BaitAbuse.all().stream().anyMatch(e -> e.place.equalsIgnoreCase(p) && matches(e, q));
        boolean o = ink.hot(x, ry, w, row, null, () -> go(p));
        if (on) {
            g.fill(x, ry, x + w, ry + row, SEC_DARK);
            g.fill(x, ry, x + 2, ry + row, SEC);
        } else if (o) g.fill(x, ry, x + w, ry + row, 0xFF152A42);
        var known = placeOf(p);
        if (known != null) g.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/item/customitems/locations/" + known.icon() + ".png"),
                x + 6, ry + (row - 16) / 2, 0f, 0f, 16, 16, 16, 16, found ? 0xFFFFFFFF : 0x60FFFFFF);
        int ty = ry + (row - 8) / 2 + 1, tx = x + 27, room = w - 27 - 6;
        boolean mine = p.equals(here);
        if (mine) {
            ink.right("here", x + w - 7, ty, GREEN);
            room -= font.width("here") + 6;
        }
        if (!found) ink.text(ink.fit(p, room), tx, ty, OFF);
        else if (font.width(p) <= room) g.drawString(font, placeName(p), tx, ty, 0xFFFFFFFF, true);
        else g.drawString(font, placeName(ink.fit(p, room)), tx, ty, 0xFFFFFFFF, true);
    }

    /// The places on a page of their own (a narrow window).
    private void placesPage(List<String> places, int x, int w) {
        if (!editing) search(x, y + 8, w);
        else ink.btn(x, y + 8, w, 17, "+ Add place", false, false, true, null, this::newPlace);
        int top = y + 30, room = h - 30 - 5, cols = Math.max(1, w / 150), row = 15, see = Math.max(1, room / row), rows = (places.size() + cols - 1) / cols;
        placeMost = Math.max(0, rows - see);
        placeScroll = Math.max(0, Math.min(placeScroll, placeMost));
        int each = (w - (placeMost > 0 ? 7 : 0)) / cols;
        String here = here();
        for (int r = 0; r < see; r++) for (int c = 0; c < cols; c++) {
            int i = (r + placeScroll) + c * rows;
            if (r + placeScroll < rows && i < places.size()) placeRow(places.get(i), x + c * each, top + r * row, each - 2, row, here, "");
        }
        if (placeMost > 0) bar(x + w - 3, top, see * row, see, rows, placeScroll, placeMost);
    }

    private void search(int x, int y, int w) {
        lay(find, x, y, w, "Find a bait or place");
        find.setX(x + 17);
        find.setWidth(w - 22);
        lens(ink.g, x + 6, y + 4, DIM);
    }

    private void bar(int x, int top, int h, int see, int all, int at, int most) {
        int size = Math.max(12, h * see / Math.max(1, all));
        ink.g.fill(x, top, x + 3, top + h, 0xFF071220);
        ink.g.fill(x, top + (h - size) * at / Math.max(1, most), x + 3, top + (h - size) * at / Math.max(1, most) + size, 0xFF34506C);
    }
    //endregion

    //region The baits
    private void baits(int x, int w) {
        GuiGraphics g = ink.g;
        int hy = y + 8, r = x + w;
        if (at.isEmpty()) {
            ink.centre("Your list is empty", x + w / 2, y + h / 2 - 9, TEXT);
            ink.centre(editing ? "Add a place to start it" : "Edit list adds to it", x + w / 2, y + h / 2 + 3, DIM);
            return;
        }
        String place = at;
        int tx = x;
        if (!wide()) {
            ink.btn(x, hy, 46, FIELD, "Places", false, false, true, "Every place", () -> { mode = Mode.PLACES; placeScroll = 0; });
            tx += 53;
        }
        // the heading: the place, and the search (or what can be done to the place)
        int top = y + 31;
        Component title = placeName(place).copy().withStyle(net.minecraft.ChatFormatting.BOLD);
        int free = r - tx;
        if (editing) {
            String[] names = {"+ Add goal", "Rename", "Delete place"};
            int all = -4;
            for (String n : names) all += font.width(n) + 12 + 4;
            // (under the name, where they don't fit beside it)
            int by = hy, bx = r - all;
            if (font.width(title) + 8 + all > free) {
                by = hy + 20;
                bx = x;
                top += 20;
            } else free -= all + 8;
            for (int i = 0; i < 3; i++) {
                int bw = font.width(names[i]) + 12;
                if (bx + bw > r + 1) { bx = x; by += 20; top += 20; }
                switch (i) {
                    case 0 -> ink.btn(bx, by, bw, FIELD, names[i], false, false, true, "Something else to fish for here", () -> newGoal(place));
                    case 1 -> ink.btn(bx, by, bw, FIELD, names[i], false, false, true, "Rename this place", () -> rename(place));
                    default -> redSure(bx, by, bw, FIELD, "place " + place, names[i], "The place goes, with every goal and bait at it", () -> { BaitAbuse.delete(place, null); at = ""; pick(null); });
                }
                bx += bw + 4;
            }
        } else if (find.visible) {
            int sw = Math.min(134, w / 2);
            search(r - sw, hy, sw);
            free -= sw + 8;
        }
        if (font.width(title) <= free) g.drawString(font, title, tx, hy + 4, 0xFFFFFFFF, true);
        else g.drawString(font, placeName(ink.fit(place, free)), tx, hy + 4, 0xFFFFFFFF, true);

        // under them: what a bait pulls, or what can be done to the one picked
        int bottom = y + h - 8;
        if (editing) {
            if (picked != null) bottom -= tools(x, y + h - 8, w) + 6;
            else if (about()) bottom -= BAR + 6;       // (its room kept, so nothing jumps when you pick one)
        } else if (about()) {
            bottom -= BAR + 6;
            about(x, y + h - 8 - BAR, w);
        }
        goals(place, x, top, w, bottom);
    }

    private static final int HEAD = 32, GAP_Y = 3, ADD_H = 17;

    /// The goals side by side, as many as fit across; the baits as big as there's room for, else they scroll.
    private void goals(String place, int x, int top, int w, int bottom) {
        List<String> goals = BaitAbuse.goals(place);
        int across = Math.max(1, Math.min(goals.size(), (w + 7) / (112 + 7)));
        // one goal has the room to itself: its baits two by two
        boolean two = goals.size() == 1 && w >= 250;
        int room = bottom - top;
        String rod = place.equals(here()) ? onRod() : null;
        for (int pass = 0; pass < 2; pass++) {
            int inner = w - (pass == 1 ? 7 : 0), cw = (inner - (across - 1) * 7) / across, cardW = two ? (cw - 6) / 2 : cw;
            // the least a card needs for the longest name on it
            int need = 24;
            for (String goal : goals) for (BaitAbuse.Entry e : BaitAbuse.of(place, goal)) need = Math.max(need, tall(e, cardW, false));
            int fixed = 0, cards = 0;
            for (int i = 0; i < goals.size(); i += across) {
                int most = 1;
                for (int k = i; k < Math.min(goals.size(), i + across); k++) most = Math.max(most, rows(place, goals.get(k), two));
                cards += most;
                fixed += HEAD + (i > 0 ? 8 : 0) + most * GAP_Y + (editing ? ADD_H : -GAP_Y);
            }
            int fit = (room - fixed) / Math.max(1, cards), high = Math.min(two ? 60 : 44, fit);
            if (high < need && pass == 0) continue;
            boolean scrolls = high < need;
            if (scrolls) high = Math.max(need, 26);
            int all = fixed + cards * high;
            this.most = scrolls ? Math.max(0, all - room) : 0;
            scroll = Math.max(0, Math.min(scroll, this.most));
            if (scrolls) {
                ink.clip(top, bottom);
                ink.g.enableScissor(x - 2, top - (scroll == 0 ? 3 : 0), x + w, bottom);
            }
            viewTop = scrolls ? top : -10000;
            viewBottom = scrolls ? bottom : 10000;
            int gy = top - scroll;
            for (int i = 0; i < goals.size(); i += across) {
                int most = 1;
                for (int k = i; k < Math.min(goals.size(), i + across); k++) {
                    goal(place, goals.get(k), x + (k - i) * (cw + 7), gy, cw, cardW, high, two, rod);
                    most = Math.max(most, rows(place, goals.get(k), two));
                }
                gy += HEAD + most * (high + GAP_Y) + (editing ? ADD_H : -GAP_Y) + 8;
            }
            if (scrolls) {
                if (dragging) dropLine();
                ink.g.disableScissor();
                ink.clip(-10000, 10000);
                bar(x + w - 3, top, room, room, all, scroll, this.most);
            } else if (dragging) dropLine();
            return;
        }
    }

    /// How many rows of cards a goal takes.
    private static int rows(String place, String goal, boolean two) {
        int n = two ? BaitAbuse.groups(place, goal).stream().mapToInt(g -> g.size() > 1 ? g.size() + g.size() % 2 : 1).sum() : BaitAbuse.of(place, goal).size();
        return Math.max(1, two ? (n + 1) / 2 : n);
    }

    /// One goal: its badge, the fish of it that live here, and its baits, best first.
    private void goal(String place, String goal, int x, int y, int w, int cardW, int high, boolean two, String rod) {
        GuiGraphics g = ink.g;
        String rarity = rarityOf(goal), badge = FishRarity.badgeOf(rarity);
        int free = w;
        if (editing) {
            boolean asked = sure("goal " + place + "|" + goal);
            int dw = asked ? 34 : 14;
            redSure(x + w - dw, y - 3, dw, 14, "goal " + place + "|" + goal, "x", "Take " + goal + " and its baits off " + place, () -> { BaitAbuse.delete(place, goal); pick(null); });
            free -= dw + 5;
            int nameW = badge != null ? font.width(badge) : font.width(StudioScreen.bold(goal));
            if (!asked && nameW + 6 + font.width("Change") <= free) {
                int cx = x + free - font.width("Change");
                boolean o = ink.hot(cx - 2, y - 3, font.width("Change") + 4, 14, "What these baits are for", () -> changeGoal(place, goal));
                ink.text("Change", cx, y, o ? 0xFFFFFFFF : PICKED);
                free -= font.width("Change") + 6;
            } else ink.hot(x, y - 3, Math.min(nameW, free), 14, "Click to change what these baits are for", () -> changeGoal(place, goal));
        }
        if (badge != null) {
            g.drawString(font, badge, x, y, 0xFFFFFFFF, false);
            List<VariantTracker.Species> fish = fishOf(place, rarity);
            int fits = (w + 1) / 17, n = fish.size() > fits ? fits - 1 : fish.size();
            for (int i = 0; i < n; i++) fish(fish.get(i), x + i * 17, y + 11);
            if (fish.size() > n) {
                StringBuilder rest = new StringBuilder();
                for (int i = n; i < fish.size(); i++) rest.append(rest.isEmpty() ? "" : ", ").append(fish.get(i).name());
                String more = "+" + (fish.size() - n);
                ink.text(more, x + n * 17 + 2, y + 16, DIM);
                if (ink.over(x + n * 17, y + 11, 17, 16)) ink.hint = rest.toString();
            }
        } else {
            Component title = StudioScreen.bold(goal);
            if (font.width(title) <= free) g.drawString(font, title, x, y, 0xFF55FFFF, true);
            else g.drawString(font, ink.fit(goal, free), x, y, 0xFF55FFFF, true);
            if (goal.toLowerCase(Locale.ROOT).contains("pet")) ink.text(ink.fit("The most pet XP", w), x, y + 14, DIM);
        }
        g.fill(x, y + HEAD - 4, x + w, y + HEAD - 3, LINE);

        int top = y + HEAD, i = 0;
        for (List<BaitAbuse.Entry> group : BaitAbuse.groups(place, goal)) {
            int n = group.size(), rank = group.getFirst().priority;
            if (two && n == 1) {
                card(group, goal, rank, x + i % 2 * (cardW + 6), top + i / 2 * (high + GAP_Y), cardW, high, high, true, rod);
                i++;
            } else if (two) {
                // tied ones on rows of their own, across both sides
                if (i % 2 == 1) i++;
                int lines = (n + 1) / 2;
                card(group, goal, rank, x, top + i / 2 * (high + GAP_Y), w, lines * high + (lines - 1) * GAP_Y, high, true, rod);
                i += lines * 2;
            } else {
                card(group, goal, rank, x, top + i * (high + GAP_Y), cardW, n * high + (n - 1) * GAP_Y, high, false, rod);
                i += n;
            }
        }
        if (editing) {
            int rows = rows(place, goal, two);
            ink.btn(x, top + rows * (high + GAP_Y), cardW, ADD_H, "+ Add bait", false, false, true, null, () -> add(place, goal));
        }
    }

    private void fish(VariantTracker.Species s, int x, int y) {
        Identifier pic = fishPicture(s.id());
        if (pic != null) ink.g.blit(RenderPipelines.GUI_TEXTURED, pic, x, y, 0f, 0f, 16, 16, 16, 16);
        if (ink.over(x, y, 17, 16)) ink.hint = s.name();
    }

    private static final int TAB = 17;

    /// How tall a card has to be for a bait's name (and what it needs) in a card this wide.
    private int tall(BaitAbuse.Entry e, int cardW, boolean big) {
        int lines = font.split(Component.literal(e.bait), cardW - TAB - (big ? 45 : 23) - 6).size();
        return lines * 10 + (e.condition.isBlank() ? 0 : 11) + 4;
    }

    /// One place in the order: a bait, or the ones tied for it, beside its number.
    private void card(List<BaitAbuse.Entry> es, String goal, int rank, int x, int y, int w, int h, int high, boolean two, String rod) {
        GuiGraphics g = ink.g;
        boolean first = rank == 1, tied = es.size() > 1;
        box(g, x, y, w, h, first ? FIRST_EDGE : CARD_EDGE, CARD);
        g.fill(x + 1, y + 1, x + TAB, y + h - 1, first ? FIRST : WELL);
        Component n = StudioScreen.bold(String.valueOf(rank));
        g.drawString(font, n, x + TAB / 2 + 1 - font.width(n) / 2, y + h / 2 - (tied ? 8 : 4), first ? 0xFFFFFFFF : TEXT, first);
        if (tied) ink.centre("tie", x + TAB / 2 + 1, y + h / 2 + 3, first ? 0xFFC8F5EE : DIM);
        int rows = tied && two ? (es.size() + 1) / 2 : es.size(), cols = tied && two ? 2 : 1, each = (w - TAB) / cols;
        for (int i = 0; i < es.size(); i++) {
            BaitAbuse.Entry e = es.get(i);
            int r = i / cols, c = i % cols, ex = x + TAB + c * each, ey = y + r * h / rows, eh = y + (r + 1) * h / rows - ey, ew = c == cols - 1 ? x + w - ex : each;
            slots.add(new Slot(e, goal, ex, ey, ew, eh, two));
            if (reveal && e == picked) {
                // (seen in full from the next frame on, with the button under it)
                if (ey + eh + 22 > viewBottom) scroll += ey + eh + 22 - viewBottom;
                else if (ey < viewTop) scroll -= viewTop - ey;
                reveal = false;
            }
            boolean o = ink.over(ex, ey, ew, eh) && !dragging, sel = editing && e == picked;
            if (editing) ink.hot(ex, ey, ew, eh, null, () -> {});     // (picked on the way down, in click)
            if (o) pointed = e;
            if (r > 0) g.fill(ex + 5, ey, ex + ew - 5, ey + 1, CARD_EDGE);
            boolean on = means(e.bait, rod);
            if (sel) box(g, ex, ey, ew, eh, PICKED, 0xFF1B3F60);
            else if (o) box(g, ex, ey, ew, eh, editing ? 0xFF4A7CA6 : first ? FIRST_EDGE : 0xFF3E6C94, 0xFF1B3450);
            boolean big = eh >= 50 && (ew >= 130) && tall(e, ew + TAB, true) <= eh;
            int size = big ? 32 : 16, px = ex + (big ? 6 : 3), nx = px + size + (big ? 7 : 4);
            item(picture(e.bait), px, ey + (eh - size) / 2, size);
            List<FormattedCharSequence> lines = font.split(Component.literal(e.bait), ex + ew - 6 - nx);
            int high2 = lines.size() * 10 + (e.condition.isBlank() ? 0 : 11);
            boolean told = on && high2 + 11 + 4 <= eh && font.width("On your rod") <= ex + ew - 3 - nx;
            if (on && !told) g.fill(ex + ew - 3, ey + 3, ex + ew - 1, ey + eh - 3, GREEN);
            int ty = ey + (eh - high2 - (told ? 11 : 0)) / 2 + 1, colour = baitColour(e.bait);
            for (FormattedCharSequence l : lines) { g.drawString(font, l, nx, ty, colour, false); ty += 10; }
            if (!e.condition.isBlank()) { ink.text(ink.fit(e.condition, ex + ew - 2 - nx), nx, ty + 1, AMBER); ty += 11; }
            if (told) ink.text("On your rod", nx, ty + 1, GREEN);
            else if (on && o) ink.hint = "On your rod";
            if (dragging && e == held) g.fill(ex, ey, ex + ew, ey + eh, 0xA00B1828);
        }
    }

    /// The bait pointed at: its picture, how likely it is to pull, and the fish here that it does.
    private void about(int x, int y, int w) {
        GuiGraphics g = ink.g;
        BaitAbuse.Entry e = shown != null && shown.place.equalsIgnoreCase(at) && BaitAbuse.all().contains(shown) ? shown : null;
        if (e == null) for (String goal : BaitAbuse.goals(at)) { e = BaitAbuse.of(at, goal).getFirst(); break; }
        if (e == null) return;
        box(g, x, y, w, BAR, CARD_EDGE, WELL);
        item(picture(e.bait), x + 8, y + 6, 24);
        BaitTargets.Target t = target(e.bait);
        String under = t != null ? t.likelihood() + "% likelihood" : capital(rarity(e.bait)) + (rarity(e.bait).isEmpty() ? "" : " bait");
        int nameW = Math.max(132 - 14, Math.max(font.width(e.bait), font.width(under)));
        ink.text(ink.fit(e.bait, w - 48), x + 40, y + (under.isEmpty() ? 14 : 9), baitColour(e.bait));
        ink.text(under, x + 40, y + 20, SAY);
        int fx = x + 40 + nameW + 14, end = x + w - 6;
        if (end - fx < 60) return;
        g.fill(fx - 7, y + 6, fx - 6, y + BAR - 6, LINE);
        List<VariantTracker.Species> fish = pulls(e.place, t);
        String none = t == null ? "Its fish aren't known yet" : "No fish listed for it here";
        if (fish.isEmpty()) {
            ink.text(ink.fit(none, end - fx), fx, y + 14, DIM);
            return;
        }
        ink.text("Pulls", fx, y + 14, SAY);
        fx += font.width("Pulls") + 6;
        // with their names when they all fit, over two lines if need be
        List<int[]> at2 = named(fish, end - fx);
        if (at2 != null) {
            int lines = at2.getLast()[1] + 1;
            for (int i = 0; i < fish.size(); i++) {
                int px = fx + at2.get(i)[0], py = lines == 1 ? y + 10 : y + 2 + at2.get(i)[1] * 16;
                fish(fish.get(i), px, py);
                ink.text(fish.get(i).name(), px + 19, py + 4, TEXT);
            }
            return;
        }
        int fits = (end - fx) / 19, n = fish.size() > fits ? fits - 1 : fish.size();
        for (int i = 0; i < n; i++) fish(fish.get(i), fx + i * 19, y + 10);
        if (fish.size() > n) {
            StringBuilder rest = new StringBuilder();
            for (int i = n; i < fish.size(); i++) rest.append(rest.isEmpty() ? "" : ", ").append(fish.get(i).name());
            ink.text("+" + (fish.size() - n), fx + n * 19 + 2, y + 14, DIM);
            if (ink.over(fx + n * 19, y + 8, 22, 20)) ink.hint = rest.toString();
        }
    }

    /// Where each fish and its name go ({across, line}), over two lines at most; null when they don't fit.
    private List<int[]> named(List<VariantTracker.Species> fish, int room) {
        List<int[]> out = new ArrayList<>();
        int across = 0, line = 0;
        for (var f : fish) {
            int need = 19 + font.width(f.name());
            if (need > room) return null;
            if (across > 0 && across + need > room) {
                if (++line > 1) return null;
                across = 0;
            }
            out.add(new int[]{across, line});
            across += need + 8;
        }
        return out;
    }

    private static String capital(String s) {
        return s == null || s.isEmpty() ? "" : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    /// While editing: the bait you clicked, what it needs, and what can be done to it. Its top is `bottom` less what it
    /// returns.
    private int tools(int x, int bottom, int w) {
        BaitAbuse.Entry e = picked;
        boolean tied = BaitAbuse.isTied(e);
        String[] all = {"Up", "Down", tied ? "Untie" : "Tie", "Remove"};
        int[] ws = new int[4];
        int sum = -4;
        for (int i = 0; i < 4; i++) sum += (ws[i] = font.width(i == 2 ? "Untie" : all[i]) + 14) + 4;
        boolean flat = w >= 36 + 110 + 10 + sum + 7;
        int h = flat ? BAR : 54, y = bottom - h;
        box(ink.g, x, y, w, h, PICKED, 0xFF12263B);
        item(picture(e.bait), x + 8, y + 10, 16);
        int nx = x + 30, noteW = flat ? Math.min(150, w - 30 - 10 - sum - 7) : w - 37;
        ink.text(ink.fit(e.bait, noteW), nx, y + 5, baitColour(e.bait));
        lay(note, nx, y + 16, noteW, "When? (1k+ Luck)");
        if (ink.over(nx, y + 16, noteW, FIELD)) ink.hint = "Only when... Empty: always";
        int bx = flat ? x + w - 7 - sum : x + 7, by = flat ? y + 10 : y + 35;
        boolean up = BaitAbuse.canStep(e, -1), down = BaitAbuse.canStep(e, 1), more = BaitAbuse.of(e.place, e.goal).size() > 1;
        ink.btn(bx, by, ws[0], FIELD, all[0], false, false, up, "One place better", () -> BaitAbuse.step(e, -1));
        bx += ws[0] + 4;
        ink.btn(bx, by, ws[1], FIELD, all[1], false, false, down, "One place worse", () -> BaitAbuse.step(e, 1));
        bx += ws[1] + 4;
        ink.btn(bx, by, ws[2], FIELD, all[2], tied, false, more, tied ? "A place of its own again" : "As good as the one above it", () -> BaitAbuse.tie(e));
        bx += ws[2] + 4;
        red(bx, by, ws[3], FIELD, all[3], "Take it off the list", () -> { BaitAbuse.take(e); pick(null); });
        return h;
    }
    //endregion

    //region Searching
    private void results(int x, int w) {
        String q = find.getValue();
        if (find.visible && mode != Mode.PLACES) {
            int sw = wide() ? 134 : w;
            search(x + w - sw, y + 8, sw);
            if (wide()) ink.g.drawString(font, StudioScreen.bold("Results"), x, y + 12, TITLE, false);
        } else search(x, y + 8, w);
        List<BaitAbuse.Entry> found = new ArrayList<>();
        for (String p : BaitAbuse.places()) for (String goal : BaitAbuse.goals(p)) for (BaitAbuse.Entry e : BaitAbuse.of(p, goal)) if (matches(e, q)) found.add(e);
        int top = y + 31, room = h - 31 - 8, high = 28, cols = Math.max(1, (w + 4) / 164), rows = (found.size() + cols - 1) / cols, see = Math.max(1, (room + 4) / (high + 4));
        if (found.isEmpty()) {
            ink.centre("Nothing on your list has that", x + w / 2, top + 24, TEXT);
            return;
        }
        most = Math.max(0, rows - see);
        scroll = Math.max(0, Math.min(scroll, most));
        int each = (w - (most > 0 ? 7 : 0) - (cols - 1) * 4) / cols;
        for (int i = scroll * cols; i < found.size() && i < (scroll + see) * cols; i++) {
            BaitAbuse.Entry e = found.get(i);
            int cx = x + i % cols * (each + 4), cy = top + (i / cols - scroll) * (high + 4);
            boolean o = ink.hot(cx, cy, each, high, null, () -> { go(e.place); shown = e; });
            box(ink.g, cx, cy, each, high, o ? SEC : CARD_EDGE, o ? 0xFF1B3450 : CARD);
            ink.g.fill(cx + 1, cy + 1, cx + TAB, cy + high - 1, e.priority == 1 ? FIRST : WELL);
            ink.centre(String.valueOf(e.priority), cx + TAB / 2 + 1, cy + 10, e.priority == 1 ? 0xFFFFFFFF : TEXT);
            item(picture(e.bait), cx + TAB + 4, cy + 6, 16);
            int tx = cx + TAB + 25, r = cx + each - 5;
            ink.text(ink.fit(e.bait, r - tx), tx, cy + 5, baitColour(e.bait));
            String badge = FishRarity.badgeOf(rarityOf(e.goal));
            int bw = badge != null ? font.width(badge) : font.width(e.goal);
            boolean fits = tx + bw + 30 <= r;
            if (fits) {
                if (badge != null) ink.g.drawString(font, badge, r - bw, cy + 16, 0xFFFFFFFF, false);
                else ink.text(e.goal, r - bw, cy + 16, 0xFF55FFFF);
            }
            ink.g.drawString(font, placeName(ink.fit(e.place, r - tx - (fits ? bw + 5 : 0))), tx, cy + 16, 0xFFFFFFFF, false);
        }
        if (most > 0) bar(x + w - 3, top, see * (high + 4) - 4, see, rows, scroll, most);
    }
    //endregion

    //region Adding a bait
    /// One to add: its name, whether it's there already, whether it works in that water, and whether it's just what you
    /// typed (for one FOE+ doesn't know yet).
    private record Pick(String name, String rarity, boolean have, boolean here, boolean own) {}

    private List<Pick> picksCache = List.of();
    private String picksFor = null;

    private List<Pick> picks() {
        String typed = name.getValue().trim(), key = addPlace + "|" + addGoal + "|" + typed;
        if (key.equals(picksFor)) return picksCache;
        List<Pick> out = new ArrayList<>();
        var p = placeOf(addPlace);
        Set<String> have = new HashSet<>();
        for (BaitAbuse.Entry e : BaitAbuse.of(addPlace, addGoal)) {
            WikiBaits.Bait b = WikiBaits.findAny(e.bait);
            have.add(BaitTargets.key(e.bait));
            if (b != null) have.add(BaitTargets.key(b.name()));
        }
        Map<String, BaitTargets.Target> known = new HashMap<>();
        for (BaitTargets.Target t : BaitTargets.all()) known.put(BaitTargets.key(t.name()), t);
        boolean exact = false;
        for (WikiBaits.Bait b : PricePage.everything()) {
            boolean all = true;
            for (String word : typed.toLowerCase(Locale.ROOT).split("\\s+")) if (!b.name().toLowerCase(Locale.ROOT).contains(word)) { all = false; break; }
            exact |= b.name().equalsIgnoreCase(typed);
            if (!all) continue;
            BaitTargets.Target t = known.get(BaitTargets.key(b.name()));
            out.add(new Pick(b.name(), b.rarity().toLowerCase(Locale.ROOT), have.contains(BaitTargets.key(b.name())), t == null || p == null || BaitTargets.worksAt(t, p.id()), false));
        }
        List<String> order = List.of("common", "rare", "epic", "legendary", "mythical", "special");
        out.sort(Comparator.comparing((Pick k) -> !k.here()).thenComparingInt(k -> order.contains(k.rarity()) ? order.indexOf(k.rarity()) : 9).thenComparing(Pick::name, String.CASE_INSENSITIVE_ORDER));
        if (!typed.isEmpty() && !exact) out.add(new Pick(typed, "", have.contains(BaitTargets.key(typed)), true, true));
        picksFor = key;
        return picksCache = out;
    }

    private void adding(int x, int w) {
        GuiGraphics g = ink.g;
        int hy = y + 8, top = y + 31;
        Component title = StudioScreen.bold("Add a bait");
        String badge = FishRarity.badgeOf(rarityOf(addGoal));
        Component goal = badge != null ? Component.literal(badge) : Component.literal(addGoal).withColor(0x55FFFF);
        int words = font.width(title) + 8 + font.width(goal) + 6 + font.width(addPlace), sw = 134;
        if (words + 8 + sw > w) { sw = w; top += 20; }
        lay(name, x + w - sw, sw == w ? hy + 20 : hy, sw, "Find a bait");
        g.drawString(font, title, x, hy + 4, TITLE, false);
        int tx = x + font.width(title) + 8;
        g.drawString(font, goal, tx, badge != null ? hy + 3 : hy + 4, 0xFFFFFFFF, false);
        tx += font.width(goal) + 6;
        if (x + w - (sw == w ? 0 : sw + 8) - tx > 20) g.drawString(font, placeName(ink.fit(addPlace, x + w - (sw == w ? 0 : sw + 8) - tx)), tx, hy + 4, 0xFFFFFFFF, true);

        List<Pick> all = picks();
        int high = 25, room = y + h - 8 - top, cols = Math.max(1, (w - 3) / 118), see = Math.max(1, (room + 4) / (high + 4)), rows = (all.size() + cols - 1) / cols;
        most = Math.max(0, rows - see);
        scroll = Math.max(0, Math.min(scroll, most));
        int each = (w - (most > 0 ? 7 : 0) - (cols - 1) * 4) / cols;
        // (as tall as fills the room when they're all seen but for a few pixels)
        high += Math.max(0, Math.min(4, (room + 4 - see * (high + 4)) / see));
        for (int i = scroll * cols; i < all.size() && i < (scroll + see) * cols; i++) {
            Pick k = all.get(i);
            int cx = x + i % cols * (each + 4), cy = top + (i / cols - scroll) * (high + 4);
            String tip = k.have() ? "On the list already" : k.own() ? "Add it under the name you typed" : !k.here() ? "Not for the water at " + addPlace : null;
            boolean o = ink.hot(cx, cy, each, high, tip, k.have() ? () -> {} : () -> added(k.name()));
            box(g, cx, cy, each, high, k.have() ? 0xFF2F8A4A : o ? SEC : CARD_EDGE, k.have() ? 0xFF173D25 : o ? 0xFF1B3450 : k.here() ? CARD : WELL);
            item(picture(k.name()), cx + 5, cy + (high - 16) / 2, 16);
            List<FormattedCharSequence> lines = font.split(Component.literal(k.own() ? "+ Add \"" + k.name() + "\"" : k.name()), each - 30);
            int n = Math.min(2, lines.size()), ty = cy + (high - n * 10) / 2 + 1, c = k.own() ? PICKED : baitColour(k.name());
            for (int l = 0; l < n; l++, ty += 10) g.drawString(font, lines.get(l), cx + 26, ty, k.here() ? c : dim(c), false);
        }
        if (most > 0) bar(x + w - 3, top, see * (high + 4) - 4, see, rows, scroll, most);
    }

    private static int dim(int c) {
        return 0xFF000000 | (c >> 16 & 255) * 55 / 100 << 16 | (c >> 8 & 255) * 55 / 100 << 8 | (c & 255) * 55 / 100;
    }
    //endregion

    //region Giving a name
    private void asking(int x, int w) {
        GuiGraphics g = ink.g;
        int hy = y + 8;
        g.drawString(font, StudioScreen.bold(ask.title()), x, hy + 4, TITLE, false);
        int top = y + 31;
        most = 0;
        if (!ask.picks().isEmpty()) {
            int cols = Math.max(1, (w + 6) / 126), each = (w - (cols - 1) * 6) / cols, high = 26;
            List<String> picks = ask.picks();
            int fits = Math.max(1, (y + h - 8 - 50 - top) / (high + 6)) * cols;
            for (int i = 0; i < picks.size() && i < fits; i++) {
                String p = picks.get(i);
                int cx = x + i % cols * (each + 6), cy = top + i / cols * (high + 6);
                boolean o = ink.hot(cx, cy, each, high, null, () -> ask.done().accept(p));
                box(g, cx, cy, each, high, o ? SEC : CARD_EDGE, o ? 0xFF1B3450 : CARD);
                String badge = ask.goals() ? FishRarity.badgeOf(rarityOf(p)) : null;
                if (badge != null) g.drawString(font, badge, cx + (each - font.width(badge)) / 2, cy + 9, 0xFFFFFFFF, false);
                else if (ask.goals()) ink.centre(p, cx + each / 2, cy + 9, 0xFF55FFFF);
                else {
                    Component n = placeName(ink.fit(p, each - 8));
                    g.drawString(font, n, cx + (each - font.width(n)) / 2, cy + 9, 0xFFFFFFFF, true);
                }
            }
            top += (Math.min(picks.size(), fits) + cols - 1) / cols * (high + 6) + 6;
        }
        int bw = 52, fw = Math.min(220, w - bw - 6);
        ink.text(ink.fit(ask.hint(), w), x, top, SAY);
        top += 12;
        lay(name, x, top, fw, "");
        ink.btn(x + fw + 6, top, bw, FIELD, "OK", false, !name.getValue().isBlank(), !name.getValue().isBlank(), null, this::submit);
        if (!wrong.isEmpty()) ink.text(ink.fit(wrong, w), x, top + 22, 0xFFFF8080);
    }
    //endregion

    //region Dragging
    /// Where it would go: beside which one, and how (-1 before it, 0 tied with it, 1 after it).
    private record Drop(Slot by, int where) {}

    private Drop drop() {
        Slot best = null;
        double near = 24;
        for (Slot s : slots) {
            if (s.y() + s.h() <= viewTop || s.y() >= viewBottom) continue;
            double dx = Math.max(0, Math.max(s.x() - mx, mx - (s.x() + s.w()))), dy = Math.max(0, Math.max(s.y() - my, my - (s.y() + s.h()))), d = Math.hypot(dx, dy);
            if (d < near) { near = d; best = s; }
        }
        if (best == null || best.e() == held) return null;
        double f = best.two() ? (mx - best.x()) / (double) best.w() : (my - best.y()) / (double) best.h();
        return new Drop(best, f < 0.3 ? -1 : f > 0.7 ? 1 : 0);
    }

    private void dropLine() {
        Drop d = drop();
        if (d == null) return;
        Slot s = d.by();
        GuiGraphics g = ink.g;
        if (d.where() == 0) {
            g.renderOutline(s.x(), s.y(), s.w(), s.h(), GREEN);
            g.renderOutline(s.x() + 1, s.y() + 1, s.w() - 2, s.h() - 2, GREEN);
        } else if (s.two()) {
            int lx = d.where() < 0 ? s.x() - TAB - 4 : s.x() + s.w() + 1;
            g.fill(lx, s.y(), lx + 2, s.y() + s.h(), GREEN);
        } else {
            int ly = d.where() < 0 ? s.y() - 3 : s.y() + s.h() + 1;
            g.fill(s.x() - TAB, ly, s.x() + s.w(), ly + 2, GREEN);
        }
        ink.hint = d.where() == 0 ? "Let go to tie it with " + s.e().bait : "Let go to put it " + (d.where() < 0 ? "above " : "below ") + s.e().bait;
    }

    /// The bait being dragged, at the mouse.
    private void ghost() {
        GuiGraphics g = ink.g;
        g.nextStratum();
        int gw = font.width(held.bait) + 32, gx = mx + 6, gy = my - 11;
        box(g, gx, gy, gw, 22, PICKED, 0xF01B3F60);
        item(picture(held.bait), gx + 4, gy + 3, 16);
        ink.text(held.bait, gx + 25, gy + 7, baitColour(held.bait));
    }
    //endregion
    //endregion

    //region The mouse and the keys
    @Override
    public boolean click(double x, double y) {
        String asked = sure;
        boolean hit = ink.click(x, y);
        // anything else clicked: no longer asking
        if (!asked.isEmpty() && asked.equals(sure)) sure = "";
        if (hit && editing && mode == Mode.BAITS) for (Slot s : slots) if (x >= s.x() && x < s.x() + s.w() && y >= Math.max(s.y(), viewTop) && y < Math.min(s.y() + s.h(), viewBottom)) {
            pick(s.e());
            held = s.e();
            heldX = x;
            heldY = y;
            dragging = false;
            break;
        }
        if (hit && mode != Mode.ADD && mode != Mode.ASK) unfocus();
        return hit;
    }

    @Override
    public boolean drag(double x, double y) {
        if (held == null) return false;
        if (!dragging && Math.hypot(x - heldX, y - heldY) < 4) return true;
        dragging = true;
        return true;
    }

    @Override
    public boolean letGo(double x, double y) {
        if (held == null) return false;
        mx = (int) x;
        my = (int) y;
        BaitAbuse.Entry e = held;
        boolean was = dragging;
        Drop d = was ? drop() : null;
        held = null;
        dragging = false;
        if (d != null) BaitAbuse.put(e, d.by().e(), d.where());
        return was;
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        int by = -(int) Math.signum(dy);
        if (wide() && mx >= x && mx < x + LIST_W && my >= y && my < y + h) placeScroll += by;
        else if (mx >= rx() && mx < rx() + rw() && my >= y && my < y + h) {
            if (mode == Mode.PLACES && !searching()) placeScroll += by;
            else scroll += mode == Mode.BAITS && !searching() ? by * 20 : by;
        } else return false;      // (kept within them as they're drawn)
        return true;
    }

    @Override
    public boolean key(KeyEvent e) {
        switch (e.key()) {
            case GLFW.GLFW_KEY_ESCAPE -> { return stepBack(); }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (name.isFocused()) submit();
                else if (note.isFocused()) note.setFocused(false);
                else return false;
            }
            default -> { return false; }
        }
        return true;
    }
    //endregion
}
