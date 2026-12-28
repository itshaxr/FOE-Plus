package dannypx.foe.screens;

import com.google.gson.JsonElement;
import dannypx.foe.handler.logic.EventStats;
import dannypx.foe.handler.logic.Last24h;
import dannypx.foe.handler.logic.SessionStatsHandler;
import dannypx.foe.handler.logic.SessionStatsHandler.PetPull;
import dannypx.foe.handler.logic.SessionSummary;
import dannypx.foe.handler.logic.SessionSummary.EventDetail;
import dannypx.foe.handler.logic.SessionSummary.EventLine;
import dannypx.foe.handler.logic.SessionSummary.LastVariant;
import dannypx.foe.handler.store.History;
import dannypx.foe.handler.store.History.Contest;
import dannypx.foe.handler.store.PetNameColours;
import dannypx.foe.handler.store.PetPrices;
import dannypx.foe.handler.store.RewardIcons;
import dannypx.foe.helper.FoeChat;
import dannypx.foe.helper.FoeLocations;
import dannypx.foe.helper.ItemIcons;
import dannypx.foe.helper.Safe;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntConsumer;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Session Summary page (O → Fishing → Session Summary, its key, /foe session, or a last session's
 * [Open card] in chat). Along the top: when (this session, the last one, the last 24 hours, all time) and what (the
 * summary, your pets, the events you fished in, the contests that paid you). Events and contests are a list with the one
 * you picked beside it. Copy puts what's shown on the clipboard as text; Screenshot saves just this page. The menu opens
 * wider for it; in a smaller window its parts go under each other and scroll, and a list and what's picked in it take turns.
 */
final class SessionPage implements MenuPage {
    private static final int SEC = 0xFF35C9B4, SEC_DARK = 0xFF124A48, PANEL = 0xFF101F32, LINE = 0xFF1D3650, CARD = 0xFF14283F, CARD_EDGE = 0xFF23425F, WELL = 0xFF0A1624, SAY = 0xFF8EA6BD, LIT = 0xFF1E4468, ON_SAY = 0xFFB9E9E1;
    private static final int GREEN = 0xFF6BE37A, GOLD = 0xFFFFCE54, PINK = 0xFFFF77FF, AQUA = 0xFF6FE3FF, THUMB = 0xFF34506C;

    static final int NOW = 0, LAST = 1, DAY = 2, ALL = 3;
    static final int SUMMARY = 0, PETS = 1, EVENTS = 2, CONTESTS = 3;
    private static final String[] PERIODS = {"This session", "Last session", "Last 24h", "All time"}, SHORT = {"This", "Last", "24h", "All"},
            VIEWS = {"Summary", "Pets", "Events", "Contests"}, ICONS = {"session", "petprices", "minievent", "winners"},
            WAYS = {"Pulled", "Contest", "Quest", "Daily", "Event"};
    /// How tall a panel with five bars, or a big picture, is.
    private static final int PANEL_H = 118;

    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h, footY, footW;
    private EditBox find;
    private String query = "";

    private int period = NOW, view = SUMMARY;
    /// The event or contest picked: its place in the list (the latest first), and which it is, so new ones don't move it.
    private int row = 0;
    private EventLine event;
    private Contest contest;
    /// In a smaller window: what's picked is showing, not its list; and the pets' numbers, not their list.
    private boolean opened = false, petNumbers = false;

    //region What it shows
    private SessionSummary.Snapshot shot = new SessionSummary.Snapshot();
    private long readAt = 0L, since = 0L;
    private List<EventLine> events = List.of();
    private List<Contest> contests = List.of();
    private Totals totals = Totals.of(List.of());
    /// The pets the search finds (all of them without one), the latest first, and what they add up to.
    private List<PetPull> pets = List.of();
    private int petsInAll = 0;
    private int[] petRarities = new int[5], petQualities = new int[SessionBook.QUALITY_WORDS.length];
    private PetPull bestPet;
    private final PetPull[] bestOf = new PetPull[WAYS.length];
    private final Map<JsonElement, ItemStack> pictures = new IdentityHashMap<>();

    /// Every contest shown added up.
    private record Totals(int[] places, double money, double xp, int shards, int pets, List<Map.Entry<String, Integer>> won) {
        static Totals of(List<Contest> all) {
            int[] places = new int[4];
            double money = 0, xp = 0;
            int shards = 0, pets = 0;
            Map<String, Integer> won = new java.util.TreeMap<>();
            for (Contest c : all) {
                places[c.rank >= 1 && c.rank <= 3 ? c.rank - 1 : 3]++;
                money += c.money;
                xp += c.xp;
                shards += c.shards;
                if (c.items != null) for (var e : c.items.entrySet()) {
                    if (e.getKey().endsWith(" Pet")) pets += e.getValue();
                    // (shards have their own number)
                    if (!e.getKey().endsWith(" Shard")) won.merge(e.getKey(), e.getValue(), Integer::sum);
                }
            }
            List<Map.Entry<String, Integer>> most = new ArrayList<>(won.entrySet());
            most.sort((a, b) -> b.getValue() - a.getValue());
            return new Totals(places, money, xp, shards, pets, most);
        }
    }

    /// Reads it all again when it's due: a few times a second for this session, else once a second.
    private void read(boolean now) {
        long t = System.currentTimeMillis();
        if (!now && t - readAt < (period == NOW ? 250L : 1000L)) return;
        readAt = t;
        if (period == LAST && SessionSummary.last() == null) period = NOW;
        SessionSummary.Snapshot s = switch (period) {
            case LAST -> SessionSummary.last();
            case DAY -> SessionBook.daySnapshot();
            case ALL -> SessionBook.allTimeSnapshot();
            default -> SessionSummary.current();
        };
        shot = s;
        List<EventLine> ev = new ArrayList<>();
        if (s.events != null) for (EventLine e : s.events) if (e != null && e.what() != null) ev.addFirst(e);
        List<Contest> co = new ArrayList<>();
        for (Contest c : SessionBook.contestsShown(period == DAY))
            if (c != null && (period >= DAY || s.startedAt > 0 && c.at >= s.startedAt && (period == NOW || c.at <= s.endedAt))) co.addFirst(c);
        contests = co;
        totals = Totals.of(co);
        // the one picked is still the one picked
        if (view == EVENTS && event != null) {
            int at = -1;
            for (int i = 0; i < ev.size() && at < 0; i++) if (same(event, ev.get(i))) at = i;
            if (at < 0 && kept) { ev.addFirst(event); at = 0; }
            row = at < 0 ? Math.max(0, Math.min(row, ev.size() - 1)) : at;
        }
        events = ev;
        if (view == EVENTS) event = ev.isEmpty() ? null : ev.get(Math.max(0, Math.min(row, ev.size() - 1)));
        if (view == CONTESTS) {
            int at = contest == null ? -1 : co.indexOf(contest);
            row = at < 0 ? Math.max(0, Math.min(row, co.size() - 1)) : at;
            contest = co.isEmpty() ? null : co.get(row);
        }
        readPets();
    }

    /// The event picked is one opened from its chat line: shown even if the list hasn't got it.
    private boolean kept = false;

    /// Whether two lines are the same event (one that's on is made anew each time, and has ended a moment later).
    static boolean same(EventLine a, EventLine b) {
        if (a == b) return true;
        if (!a.what().equals(b.what()) || !Objects.equals(a.place(), b.place())) return false;
        if (a.on() && b.on()) return true;
        long gap = b.at() - a.at();
        return a.on() ? gap > -60_000L && gap < 60_000L : !b.on() && Math.abs(gap) <= 1_000L;
    }

    private void readPets() {
        List<PetPull> every = shot.petPulls == null ? List.of() : shot.petPulls;
        petsInAll = every.size();
        String q = query.trim();
        var match = q.isEmpty() ? null : PetSearch.matcher(q);
        List<PetPull> out = new ArrayList<>();
        petRarities = new int[5];
        petQualities = new int[SessionBook.QUALITY_WORDS.length];
        bestPet = null;
        java.util.Arrays.fill(bestOf, null);
        for (int i = every.size() - 1; i >= 0; i--) {
            PetPull p = every.get(i);
            if (p == null || p.name() == null || match != null && !match.test(p)) continue;
            out.add(p);
            int r = PetPrices.rarityIndex(p.rarity()), k = SessionBook.qualityRank(p.rating());
            if (r >= 0 && r < petRarities.length) petRarities[r]++;
            if (k >= 0 && k < petQualities.length) petQualities[k]++;
            if (bestPet == null || pct(p) > pct(bestPet)) bestPet = p;
            for (int n = 0; n < WAYS.length; n++) if (WAYS[n].equals(p.source()) && (bestOf[n] == null || pct(p) > pct(bestOf[n]))) bestOf[n] = p;
        }
        pets = out;
    }

    private void go(int period, int view) {
        this.period = period;
        this.view = period == ALL && view == SUMMARY ? PETS : view;
        row = 0;
        event = null;
        contest = null;
        kept = opened = petNumbers = false;
        listAt = mainAt = tableAt = 0;
        if (find != null) find.setFocused(false);
        read(true);
    }
    //endregion

    //region The page
    @Override public String title() { return "Session Summary"; }

    /// (on a screenshot: whose it is, and when)
    @Override
    public String blurb() {
        if (shooting == 0) return "What you caught, earned and won.";
        String when = period == LAST ? date("MMM d", shot.endedAt) : period == ALL ? "since " + date("MMM d", since) : date("MMM d", System.currentTimeMillis());
        return shot.player + " on FOE+, " + (period == DAY ? "last 24 hours to " : "") + when + (period == ALL ? "" : ", " + SessionSummary.duration(shot.fishMs) + " fished");
    }

    @Override public int[] most() { return new int[]{900, 490}; }

    @Override
    public void opened() {
        Safe.run("pet name colors", PetNameColours::learnFromInventory);
        pictures.clear();
        query = "";
        if (find != null) find.setValue("");
        since = SessionBook.allTimeSnapshot().startedAt;
        go(NOW, SUMMARY);
    }

    /// Straight to one part of it (after `opened`); `e`: this event's own page, null for the latest.
    SessionPage at(int period, int view, EventLine e) {
        go(period == LAST && SessionSummary.last() == null ? NOW : period, view);
        if (e != null) {
            event = e;
            kept = opened = shows = true;
            read(true);
        }
        return this;
    }

    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h; this.footY = footY;
        mainMost = 0;
        boolean typing = find != null && find.isFocused();
        find = new EditBox(font, 0, 0, 100, 10, Component.literal("Search your pets"));
        find.setBordered(false);
        find.setMaxLength(48);
        find.setHint(Component.literal("Search your pets").withColor(SAY));
        find.setTextColor(TITLE);
        find.setValue(query);
        find.setResponder(t -> {
            // the rest of the word you're typing, greyed (Tab or → fills it in)
            find.setSuggestion(PetSearch.suggestion(t, shot.petPulls));
            if (t.equals(query)) return;
            query = t;
            tableAt = 0;
            readPets();
        });
        find.setSuggestion(PetSearch.suggestion(query, shot.petPulls));
        find.visible = false;
        find.setFocused(typing);
        return List.of(find);
    }

    /// Room for everything at once.
    private boolean roomy() { return w >= 700 && h >= 330; }

    /// Room for a list and what's picked in it side by side.
    private boolean split() { return w >= 560; }

    @Override
    public void draw(GuiGraphics g, int mouseX, int mouseY) {
        read(false);
        // (a screenshot has nothing pointed at)
        if (shooting > 0) ink.begin(g, -9999, -9999);
        else ink.begin(g, mouseX, mouseY);
        bars.clear();
        find.visible = false;
        int top = y + tabs(), ph = y + h - top;
        switch (view) {
            case PETS -> pets(top, ph);
            case EVENTS -> events(top, ph);
            case CONTESTS -> contests(top, ph);
            default -> summary(top, ph);
        }
        if (!find.visible) find.setFocused(false);
        foot();
        if (shooting > 0 && ++shooting == 4) shoot();
    }

    /// When and what, side by side or one under the other. Returns the height they take, with the gap under them.
    private int tabs() {
        SessionSummary.Snapshot last = SessionSummary.last();
        String[] tips = {"This session, counted as you play", last == null ? "None yet: it's kept when you log out" : "The session you last logged out of",
                "Everything from the last 24 hours. It moves along as time does", "Every pet, event and contest, kept for good"};
        int from = period == ALL ? 1 : 0, n = 4 - from;
        int[] counts = {-1, petsInAll, events.size(), contests.size()};
        // each as wide as what's on it
        int[] pw = new int[4], vw = new int[4];
        int whens = -4, whats = -4;
        for (int i = 0; i < 4; i++) whens += (pw[i] = font.width(PERIODS[i]) + 16) + 4;
        for (int i = from; i < 4; i++) whats += (vw[i] = 25 + font.width(VIEWS[i]) + (counts[i] < 0 ? 0 : 5 + font.width(num(counts[i]))) + 7) + 4;
        if (whens + 16 + whats > w) {
            int th = 16;
            for (int i = 0; i < 4; i++) {
                int k = i, l = x + i * (w + 4) / 4, cw = x + (i + 1) * (w + 4) / 4 - 4 - l;
                tab(l, y, cw, th, font.width(PERIODS[i]) + 6 <= cw ? PERIODS[i] : SHORT[i], period == i, i != LAST || last != null, tips[i], () -> go(k, view));
            }
            for (int i = from; i < 4; i++) {
                int k = i, l = x + (i - from) * (w + 4) / n, cw = x + (i - from + 1) * (w + 4) / n - 4 - l;
                String s = counts[i] < 0 ? VIEWS[i] : VIEWS[i] + " " + num(counts[i]);
                if (font.width(s) + 6 > cw) s = VIEWS[i];
                boolean words = font.width(s) + 4 <= cw;
                tab(l, y + th + 3, cw, th, words ? s : "", view == i, true, VIEWS[i], () -> go(period, k));
                if (!words) picture(ink.g, ICONS[i], l + (cw - 12) / 2, y + th + 5, 12);
            }
            return 2 * th + 3 + 5;
        }
        int th = 20, tx = x;
        for (int i = 0; i < 4; i++) {
            int k = i;
            tab(tx, y, pw[i], th, PERIODS[i], period == i, i != LAST || last != null, tips[i], () -> go(k, view));
            tx += pw[i] + 4;
        }
        // more on the one picked, between the two
        long counting = Last24h.since(), now = System.currentTimeMillis();
        String about = switch (period) {
            case LAST -> last == null ? "" : date("MMM d, h:mma", last.endedAt);
            case DAY -> counting > now - 24L * 3_600_000L + 60_000L ? "Since " + date("EEE h:mma", counting) : "";
            case ALL -> "Since " + date("MMM d", since);
            default -> SessionSummary.duration(SessionStatsHandler.instance().fishTimeMs()) + " fished";
        };
        if (tx + 6 + font.width(about) + 12 <= x + w - whats) ink.text(about, tx + 6, y + 6, SAY);
        tx = x + w - whats;
        for (int i = from; i < 4; i++) {
            int k = i;
            boolean on = view == i, o = ink.hot(tx, y, vw[i], th, null, () -> go(period, k));
            box(ink.g, tx, y, vw[i], th, on ? SEC : o ? HudInk.LIGHT : CARD_EDGE, on ? SEC_DARK : o ? LIT : PANEL);
            picture(ink.g, ICONS[i], tx + 4, y + 2, 16);
            ink.text(VIEWS[i], tx + 25, y + 6, on || o ? HudInk.WHITE : TITLE);
            if (counts[i] >= 0) ink.text(num(counts[i]), tx + 30 + font.width(VIEWS[i]), y + 6, on ? ON_SAY : SAY);
            tx += vw[i] + 4;
        }
        return th + 7;
    }

    private void tab(int l, int ty, int tw, int th, String s, boolean on, boolean can, String tip, Runnable run) {
        boolean o = can && ink.hot(l, ty, tw, th, tip, run);
        if (!can && ink.over(l, ty, tw, th)) ink.hint = tip;
        box(ink.g, l, ty, tw, th, on ? SEC : o ? HudInk.LIGHT : CARD_EDGE, on ? SEC_DARK : o ? LIT : PANEL);
        ink.centre(s, l + tw / 2, ty + (th - 8) / 2, !can ? OFF : on || o ? HudInk.WHITE : TITLE);
    }

    private void foot() {
        long t = System.currentTimeMillis();
        String copy = t - copiedAt < 1500L ? "Copied" : "Copy", save = t - savedAt < 1500L ? "Saved" : "Screenshot";
        int bw = font.width("Screenshot") + 16, r = x + w - 64 - 6 - bw;
        ink.btn(r, footY, bw, FOOT, save, false, false, shooting == 0, "Save just this page to your screenshots", () -> shooting = 1);
        bw = font.width("Copied") + 12;
        r -= bw + 6;
        ink.btn(r, footY, bw, FOOT, copy, false, false, true, "Copy it as text, to paste anywhere", this::copy);
        footW = r - 8 - x;
    }

    @Override
    public Component hint() {
        String s = ink.hint != null ? ink.hint
                : find != null && find.isFocused() ? "Try a pet, 90+, amazing, epic, contest or a place"
                : shot.player + (period == ALL ? ", since " + date("MMM d", since) : ", " + SessionSummary.duration(shot.fishMs) + " fished");
        return Component.literal(footW < 40 ? "" : ink.fit(s, footW)).withColor(DIM);
    }

    @Override public int footRoom() { return Math.max(0, footW); }
    //endregion

    //region Scrolling
    /// How far each part is scrolled: the lists in rows, the rest in pixels; and how far that can go.
    private int listAt = 0, listMost = 0, tableAt = 0, tableMost = 0, mainAt = 0, mainMost = 0;
    /// The picked one is to be brought into its list's view.
    private boolean shows = false;

    /// A scrollbar: where it is, how much of it is seen, how far it goes and what moving it does.
    private record Bar(int x, int y, int h, int thumb, int most, IntConsumer set) {}
    private final List<Bar> bars = new ArrayList<>();
    private Bar held;
    private double grab;

    private void bar(int bx, int by, int bh, int seen, int all, int at, int most, IntConsumer set) {
        int thumb = Math.max(12, Math.min(bh, (int) ((long) bh * seen / Math.max(1, all))));
        Bar b = new Bar(bx, by, bh, thumb, most, set);
        bars.add(b);
        int ty = by + (bh - thumb) * at / Math.max(1, most);
        boolean o = ink.over(bx - 2, by, 7, bh) || held != null && held.x == bx && held.y == by;
        ink.g.fill(bx, by, bx + 3, by + bh, WELL);
        ink.g.fill(bx, ty, bx + 3, ty + thumb, o ? SEC : THUMB);
    }

    /// Draws what can be taller than its room: `body` gets where it starts and how wide it is, and returns where it ends.
    private void scrolling(int px, int top, int pw, int ph, java.util.function.IntBinaryOperator body) {
        mainAt = Math.max(0, Math.min(mainAt, mainMost));
        boolean bar = mainMost > 0;
        ink.g.enableScissor(px, top, px + pw, top + ph);
        ink.clip(top, top + ph);
        int end = body.applyAsInt(top - mainAt, bar ? pw - 7 : pw) + mainAt;
        ink.clip(-10000, 10000);
        ink.g.disableScissor();
        mainMost = Math.max(0, end - top - ph);
        if (bar && mainMost > 0) bar(px + pw - 3, top, ph, ph, end - top, Math.min(mainAt, mainMost), mainMost, v -> mainAt = v);
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        int by = -(int) Math.signum(dy);
        if (view == PETS && !petNumbers || view == PETS && roomy()) {
            if (tableMost <= 0) return false;
            tableAt = Math.max(0, Math.min(tableMost, tableAt + by * 3));
            return true;
        }
        if ((view == EVENTS || view == CONTESTS) && (split() ? mx < x + listW() + 4 : !opened)) {
            if (listMost <= 0) return false;
            listAt = Math.max(0, Math.min(listMost, listAt + by));
            return true;
        }
        if (mainMost <= 0) return false;
        mainAt = Math.max(0, Math.min(mainMost, mainAt + by * 24));
        return true;
    }

    @Override
    public boolean click(double mx, double my) {
        if (shooting > 0) return true;
        if (find.visible && find.isMouseOver(mx, my)) return false;
        find.setFocused(false);
        for (Bar b : bars) if (mx >= b.x - 2 && mx < b.x + 5 && my >= b.y && my < b.y + b.h) {
            held = b;
            grab = b.thumb / 2.0;
            drag(mx, my);
            return true;
        }
        return ink.click(mx, my);
    }

    @Override
    public boolean drag(double mx, double my) {
        if (held == null) return false;
        double f = (my - grab - held.y) / Math.max(1, held.h - held.thumb);
        held.set.accept((int) Math.round(Math.max(0, Math.min(1, f)) * held.most));
        return true;
    }

    @Override
    public boolean letGo(double mx, double my) {
        boolean was = held != null;
        held = null;
        return was;
    }

    /// Tab fills in the word you're typing; Enter leaves the search, Esc clears it. Esc also goes back to a list.
    @Override
    public boolean key(KeyEvent e) {
        int k = e.key();
        if (find != null && find.visible && find.isFocused()) {
            boolean end = find.getCursorPosition() == find.getValue().length();
            if (k == GLFW.GLFW_KEY_TAB || k == GLFW.GLFW_KEY_RIGHT && end) {
                String rest = PetSearch.suggestion(find.getValue(), shot.petPulls);
                if (rest.isEmpty()) return k == GLFW.GLFW_KEY_TAB;
                find.setValue(find.getValue() + rest + " ");
                find.moveCursorToEnd(false);
                return true;
            }
            if (k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER) {
                find.setFocused(false);
                return true;
            }
            if (k == GLFW.GLFW_KEY_ESCAPE) {
                find.setValue("");
                find.setFocused(false);
                return true;
            }
            return false;
        }
        if (k != GLFW.GLFW_KEY_ESCAPE) return false;
        if (view == PETS && petNumbers && !roomy()) petNumbers = false;
        else if ((view == EVENTS || view == CONTESTS) && opened && !split()) opened = false;
        else return false;
        mainAt = 0;
        return true;
    }
    //endregion

    //region Words
    private static String num(double n) { return String.format(Locale.US, "%,d", Math.round(n)); }

    /// ("9:47pm" where there's no space before the am or pm)
    private static String date(String f, long at) {
        String s = new SimpleDateFormat(f, Locale.ENGLISH).format(new Date(at));
        return f.endsWith("mma") ? s.replace("AM", "am").replace("PM", "pm") : s;
    }

    private static float pct(PetPull p) { return PetSearch.pct(p); }

    private static String percent(PetPull p) { return pct(p) > 0 ? String.format(Locale.ROOT, "%.0f%%", pct(p)) : "?%"; }

    private static String bare(String pet) { return pet == null ? "" : pet.replaceFirst("\\s+Pet$", ""); }

    private static String rating(String s) { return s == null ? "" : s.replace("ʙᴇʟᴏᴡ ᴀᴠᴇʀᴀɢᴇ", "ʙᴇʟᴏᴡ ᴀᴠɢ."); }

    private static int[] five(int[] n) { return n == null ? new int[5] : n.length < 5 ? java.util.Arrays.copyOf(n, 5) : n; }

    /// A pet's own colour, lifted where it's too dark to read here.
    private static int seen(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        double light = .3 * r + .59 * g + .11 * b;
        if (light < 125) {
            double k = Math.min(125 / Math.max(1, light), 255.0 / Math.max(1, Math.max(r, Math.max(g, b))));
            r = (int) (r * k); g = (int) (g * k); b = (int) (b * k);
        }
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private static int rarity(String r) { return 0xFF000000 | SessionSummary.rarityColor(r); }

    /// The server's badge for a rarity, a variant or Gigantic, else its word.
    private static Component mark(String key) {
        if (key == null || key.isEmpty()) return Component.empty();
        if (key.equals("gigantic")) return SessionBook.kindBadge(key);
        Component b = SessionBook.badge(key);
        return b.getString().isEmpty() ? Component.literal(SessionSummary.rarityName(key)).withColor(SessionSummary.rarityColor(key)) : b;
    }

    /// A fish's own badges: its rarity, then what kind of variant it is (`kind` as well, if its name doesn't say so).
    private static List<Component> marks(SessionSummary.FishName name, String rarity, String kind) {
        List<Component> out = new ArrayList<>();
        if (rarity != null && !rarity.isEmpty()) out.add(mark(rarity));
        for (String k : name.kinds()) out.add(SessionBook.kindBadge(k));
        if (kind != null && !kind.isEmpty() && !name.kinds().contains(kind)) out.add(SessionBook.kindBadge(kind));
        return out;
    }

    private ItemStack icon(JsonElement e) {
        if (e == null) return null;
        if (pictures.size() > 200) pictures.clear();
        return pictures.computeIfAbsent(e, k -> Safe.get("session picture", () -> ItemIcons.decode(k), ItemStack.EMPTY));
    }

    private static ItemStack prize(String name) {
        return name.endsWith(" Pet") ? PetNameColours.head(name) : RewardIcons.picture(name);
    }

    private static String prizeName(String name) { return name.replace("Bait Package", "Bait Pack"); }
    //endregion

    //region Parts
    private int panel(String title, int px, int py, int pw, int ph) {
        ink.g.fill(px, py, px + pw, py + ph, PANEL);
        ink.g.fill(px, py, px + pw, py + 2, SEC);
        if (title != null) ink.g.drawString(font, StudioScreen.bold(title), px + 9, py + 9, HudInk.WHITE, false);
        return py + 24;
    }

    private void item(ItemStack s, int px, int py, float k) {
        if (s == null || s.isEmpty()) return;
        ink.g.pose().pushMatrix();
        ink.g.pose().translate(px, py);
        ink.g.pose().scale(k, k);
        ink.g.renderItem(s, 0, 0);
        ink.g.pose().popMatrix();
    }

    /// A number: its picture (`pic`, else the menu's own), its name, the number, and a small note after the name.
    private record Stat(String icon, ItemStack pic, String label, String value, int colour, String note, String tip) {
        Stat(String icon, ItemStack pic, String label, String value, int colour) { this(icon, pic, label, value, colour, "", null); }
    }

    /// Numbers in rows of `cols`, each `sh` tall. Returns where they end.
    private int stats(List<Stat> all, int px, int py, int pw, int cols, int sh) {
        int gap = sh >= 34 ? 6 : 4;
        for (int i = 0; i < all.size(); i++) {
            int l = px + i % cols * (pw + gap) / cols, r = px + (i % cols + 1) * (pw + gap) / cols - gap;
            stat(all.get(i), l, py + i / cols * (sh + gap), r - l, sh);
        }
        return py + (all.size() + cols - 1) / cols * (sh + gap) - gap;
    }

    private void stat(Stat s, int px, int py, int pw, int sh) {
        GuiGraphics g = ink.g;
        if (ink.over(px, py, pw, sh) && s.tip != null) ink.hint = s.tip;
        box(g, px, py, pw, sh, CARD_EDGE, PANEL);
        int side = pw >= 100 ? sh : 0, tx = px + side + (side > 0 && sh >= 34 ? 7 : 6), room = px + pw - 5 - tx;
        if (side > 0) {
            int big = sh >= 34 ? 24 : 16, off = (sh - big) / 2;
            g.fill(px + 1, py + 1, px + sh - 1, py + sh - 1, WELL);
            if (s.pic != null && !s.pic.isEmpty()) item(s.pic, px + off, py + off, big / 16f);
            else picture(g, s.icon, px + off, py + off, big);
        }
        ink.text(s.label, tx, py + (sh >= 34 ? 7 : 5), SAY);
        if (!s.note.isEmpty() && font.width(s.label) + 8 + font.width(s.note) <= room) ink.right(s.note, px + pw - 7, py + (sh >= 34 ? 7 : 5), SAY);
        Component v = StudioScreen.bold(s.value);
        float k = sh >= 34 ? Math.max(1f, Math.min(1.5f, room / (float) Math.max(1, font.width(v)))) : 1f;
        g.pose().pushMatrix();
        g.pose().translate(tx, py + (sh >= 34 ? 19 + (1.5f - k) * 4 : 16));
        g.pose().scale(k, k);
        g.drawString(font, v, 0, 0, s.colour, false);
        g.pose().popMatrix();
    }

    /// A row for each: its badge, a bar as long as it is of the most, how many, and (`share`) what part of all that is.
    private void bars(String[] keys, int[] counts, int[] colours, int px, int py, int pw, int step, boolean share) {
        int total = 0, most = 1, bw = 0, nw = font.width("888");
        for (int c : counts) { total += c; most = Math.max(most, c); nw = Math.max(nw, font.width(num(c))); }
        for (String k : keys) bw = Math.max(bw, font.width(mark(k)));
        int sw = share && pw >= 200 ? font.width("100%") + 8 : 0, l = px + bw + 8, r = px + pw - sw - nw - 8;
        for (int i = 0; i < keys.length; i++) {
            int ty = py + i * step;
            ink.g.drawString(font, mark(keys[i]), px, ty, 0xFFFFFFFF, false);
            fill(l, ty + 1, r, 6, counts[i], most, colours[i]);
            ink.right(num(counts[i]), px + pw - sw, ty, counts[i] > 0 ? HudInk.WHITE : SAY);
            if (sw > 0) ink.right(total == 0 ? "0%" : Math.round(counts[i] * 100f / total) + "%", px + pw, ty, SAY);
        }
    }

    private void fill(int l, int ty, int r, int high, int n, int most, int colour) {
        if (r - l < 6) return;
        ink.g.fill(l, ty, r, ty + high, WELL);
        if (n <= 0) return;
        int e = l + Math.max(2, (int) ((long) (r - l) * n / Math.max(1, most)));
        if (colour == SessionBook.CANDY_STRIPES) SessionBook.candyStripes(ink.g, l, ty, e, ty + high);
        else ink.g.fill(l, ty, e, ty + high, 0xFF000000 | colour);
    }

    private static int[] rarityColours() {
        int[] out = new int[SessionSummary.RARITIES.length];
        for (int i = 0; i < out.length; i++) out[i] = SessionSummary.rarityColor(SessionSummary.RARITIES[i]);
        return out;
    }

    /// A fish, big: its picture, name, badges and a line or two about it.
    private void big(String title, ItemStack pic, String name, String rarity, String kind, String says, int colour, int px, int py, int pw, int ph, String none) {
        GuiGraphics g = ink.g;
        int ty = panel(title, px, py, pw, ph), size = Math.min(64, ph - 36), tx = px + 9 + size + 9, tw = px + pw - 9 - tx, ly = ty + 2;
        box(g, px + 9, ty, size, size, CARD_EDGE, WELL);
        if (name == null) {
            ink.text(none, tx, ty + size / 2 - 4, SAY);
            return;
        }
        item(pic, px + 9 + (size - 48) / 2, ty + (size - 48) / 2, 3f);
        SessionSummary.FishName parts = SessionSummary.fishName(name);
        for (FormattedCharSequence line : font.split(StudioScreen.bold(parts.fish()), tw)) { g.drawString(font, line, tx, ly, rarity(rarity), false); ly += 10; }
        ly += 2;
        int bx = tx;
        for (Component b : marks(parts, rarity, kind)) {
            if (bx > tx && bx + font.width(b) > tx + tw) { bx = tx; ly += 10; }
            g.drawString(font, b, bx, ly, 0xFFFFFFFF, false);
            bx += font.width(b) + 4;
        }
        ink.text(says, tx, ly + 13, colour);
    }

    /// The best (or last) of something, on a line.
    private record Best(String label, ItemStack pic, String name, int colour, List<Component> marks, String right, PetPull pet) {
        static Best none(String label) { return new Best(label, null, null, 0, List.of(), "", null); }
    }

    private Best best(String label, String fish, String rarity, String kind, JsonElement pic, int colour, String right) {
        if (fish == null || fish.isEmpty()) return Best.none(label);
        SessionSummary.FishName n = SessionSummary.fishName(fish);
        return new Best(label, icon(pic), n.fish(), colour != 0 ? 0xFF000000 | colour : rarity(rarity), marks(n, rarity, kind), right, null);
    }

    private Best best(String label, LastVariant v, String when) {
        return v == null ? Best.none(label) : best(label, v.fish(), v.rarity(), v.kind(), v.icon(), v.color(), date(when, v.at()));
    }

    private static Best best(String label, PetPull p) {
        if (p == null) return Best.none(label);
        List<Component> m = new ArrayList<>();
        m.add(mark(p.rarity()));
        if (p.rating() != null && !p.rating().isEmpty()) m.add(Component.literal(rating(p.rating())).withColor(p.ratingColor()));
        return new Best(label, PetNameColours.head(p.name()), bare(p.name()), seen(p.shownColor()), m, percent(p), p);
    }

    /// Those lines: each across the whole width where there's room and few of them, else as small cards. Returns their end.
    private int bests(List<Best> all, int px, int py, int pw) {
        GuiGraphics g = ink.g;
        if (pw >= 420 && all.size() <= 3) {
            for (int i = 0; i < all.size(); i++, py += 26) {
                Best b = all.get(i);
                g.fill(px, py, px + pw, py + 24, CARD);
                ink.text(b.label, px + 8, py + 8, SAY);
                int nx = px + 86;
                if (b.name == null) { ink.text("None", nx, py + 8, SAY); continue; }
                if (b.pic != null && !b.pic.isEmpty()) { item(b.pic, nx, py + 4, 1f); nx += 22; }
                ink.text(b.name, nx, py + 8, b.colour);
                nx += font.width(b.name) + 6;
                if (b.pet != null && (b.pet.luckMaxed() || b.pet.scaleMaxed())) {
                    SessionBook.drawMaxIcons(g, b.pet, nx - 3, py + 8);
                    nx += 16;
                }
                for (Component m : b.marks) { g.drawString(font, m, nx, py + 8, 0xFFFFFFFF, false); nx += font.width(m) + 4; }
                ink.right(b.right, px + pw - 8, py + 8, GOLD);
            }
            return py - 2;
        }
        int cols = pw >= 360 ? 2 : 1, high = 27;
        for (int i = 0; i < all.size(); i++) {
            Best b = all.get(i);
            int l = px + i % cols * (pw + 4) / cols, r = px + (i % cols + 1) * (pw + 4) / cols - 4, cy = py + i / cols * (high + 3), tx = l + 6;
            g.fill(l, cy, r, cy + high, CARD);
            if (b.pic != null && !b.pic.isEmpty()) { item(b.pic, l + 4, cy + 5, 1f); tx = l + 26; }
            ink.text(b.label, tx, cy + 4, SAY);
            if (b.name == null) { ink.text("None", tx, cy + 15, SAY); continue; }
            ink.right(b.right, r - 6, cy + 4, GOLD);
            ink.text(ink.fit(b.name, r - 6 - tx), tx, cy + 15, b.colour);
            int nx = tx + font.width(b.name) + 4;
            if (b.pet != null) SessionBook.drawMaxIcons(g, b.pet, nx, cy + 15);
            // its badges beside the label, or else beside the name
            int up = r - 6 - font.width(b.right) - 6, down = r - 6, upLeft = tx + font.width(b.label) + 6, downLeft = nx + (b.pet != null ? 16 : 0);
            for (int k = b.marks.size() - 1; k >= 0; k--) {
                Component m = b.marks.get(k);
                int mw = font.width(m);
                if (up - mw >= upLeft) { g.drawString(font, m, up - mw, cy + 4, 0xFFFFFFFF, false); up -= mw + 4; }
                else if (down - mw >= downLeft) { g.drawString(font, m, down - mw, cy + 15, 0xFFFFFFFF, false); down -= mw + 4; }
            }
        }
        return py + (all.size() + cols - 1) / cols * (high + 3) - 3;
    }
    //endregion

    //region Summary
    private void summary(int top, int ph) {
        SessionSummary.Snapshot s = shot;
        double hours = s.fishMs / 3_600_000.0;
        PetPull p = bestPet;
        List<Stat> all = List.of(
                new Stat("catch", null, "Fish", num(s.fish), HudInk.WHITE, Math.round(s.perHour) + " an hour", null),
                new Stat("variants", null, "Variants", num(s.variants), HudInk.WHITE),
                new Stat("petprices", p == null ? null : PetNameColours.head(p.name()), "Pets", num(s.pets), HudInk.WHITE),
                new Stat("itemprices", RewardIcons.picture("Continental Shard"), "Shards", num(s.shards), HudInk.WHITE, hours > .05 ? String.format(Locale.US, "%.1f an hour", s.shards / hours) : "", null),
                new Stat("money", null, "Earned", "+" + SessionSummary.money(s.earned()), GREEN, "", s.earned() > 0 ? "Sold " + SessionSummary.money(s.sold) + ", rewards " + SessionSummary.money(s.rewards) : null),
                new Stat("tip", null, "Tipped", SessionSummary.money(s.tipped), GOLD, s.tips > 0 ? s.tips + (s.tips == 1 ? " tip" : " tips") : "", null),
                new Stat("quests", null, "Quests", num(s.quests), HudInk.WHITE),
                new Stat("alerts", RewardIcons.picture("Titan Fang"), "Cryptid items", num(s.cryptids), HudInk.WHITE));
        if (roomy()) {
            int gy = stats(all, x, top, w, 4, 38) + 8, gh = (top + ph - gy - 8) / 2, gw = (w - 16) / 3;
            for (int i = 0; i < 6; i++) {
                int l = x + i % 3 * (gw + 8), low = i / 3;
                part(i, l, gy + low * (gh + 8), i % 3 == 2 ? x + w - l : gw, low == 0 ? gh : top + ph - gy - gh - 8);
            }
            return;
        }
        scrolling(x, top, w, ph, (sy, sw) -> {
            int gy = stats(all, x, sy, sw, sw >= 480 ? 4 : 2, 28) + 6, cols = sw >= 660 ? 3 : sw >= 400 ? 2 : 1, gw = (sw - (cols - 1) * 6) / cols;
            int[] order = cols == 3 ? new int[]{0, 1, 2, 3, 4, 5} : new int[]{0, 3, 1, 4, 2, 5};
            for (int i = 0; i < 6; i++) part(order[i], x + i % cols * (gw + 6), gy + i / cols * (PANEL_H + 6), gw, PANEL_H);
            return gy + (6 + cols - 1) / cols * (PANEL_H + 6) - 6;
        });
    }

    /// One of the Summary's six panels.
    private void part(int which, int px, int py, int pw, int ph) {
        SessionSummary.Snapshot s = shot;
        int step = Math.min(18, (ph - 28) / 5);
        switch (which) {
            case 0 -> big("Best catch", s.icon(), s.bestName, s.bestRarity, null, s.bestValue > 0 ? "Worth " + SessionSummary.money(s.bestValue) : "", GOLD, px, py, pw, ph, "No catches yet");
            case 1 -> bars(SessionSummary.RARITIES, five(s.fishRarities), rarityColours(), px + 9, panel("Fish by rarity", px, py, pw, ph), pw - 18, step, true);
            case 2 -> places(px, py, pw, ph);
            case 3 -> {
                LastVariant v = LastVariant.shown(s.lastVariant);
                big("Last variant", v == null ? null : icon(v.icon()), v == null ? null : v.fish(), v == null ? null : v.rarity(), v == null ? null : v.kind(),
                        v == null ? "" : date(period == NOW ? "h:mm a" : "EEE, h:mm a", v.at()), SAY, px, py, pw, ph, "None yet");
            }
            case 4 -> {
                int[] c = five(s.variantCounts), n = java.util.Arrays.copyOf(c, 5);
                // (Candy Cane: the variants that are none of the other four)
                n[4] = Math.max(0, s.variants - c[0] - c[1] - c[2] - c[3]);
                bars(new String[]{"albino", "melanistic", "trophy", "fabled", "candycane"}, n, new int[]{0xF2F2F2, 0x54606E, 0xE8B23A, 0xFC3E35, SessionBook.CANDY_STRIPES},
                        px + 9, panel("Variants", px, py, pw, ph), pw - 18, step, true);
            }
            default -> paid(px, py, pw, ph);
        }
    }

    private void places(int px, int py, int pw, int ph) {
        int ty = panel("Where you fished", px, py, pw, ph);
        var all = shot.places;
        if (all == null || all.isEmpty()) { ink.text("Nowhere yet", px + 9, ty, SAY); return; }
        long most = 1;
        for (var p : all) most = Math.max(most, p.ms());
        for (int i = 0; i < all.size() && i < Math.min(5, (ph - 24) / 18); i++, ty += 19) {
            var p = all.get(i);
            String key = null;
            for (var q : VariantBook.PLACES) if (FoeLocations.fromName(q.name()) != null && FoeLocations.fromName(q.name()) == FoeLocations.fromName(p.name())) key = q.icon();
            if (key != null) ink.g.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/item/customitems/locations/" + key + ".png"), px + 9, ty - 4, 0f, 0f, 16, 16, 16, 16, -1);
            int l = key == null ? px + 9 : px + 31;
            ink.g.drawString(font, FoeLocations.styledName(p.name()), l, ty - 2, 0xFFFFFFFF, true);
            ink.right(SessionSummary.duration(p.ms()), px + pw - 9, ty - 2, HudInk.WHITE);
            fill(l, ty + 9, px + pw - 9, 2, (int) (p.ms() / 1000), (int) (most / 1000), SEC);
        }
    }

    /// What the contests paid.
    private void paid(int px, int py, int pw, int ph) {
        SessionSummary.Snapshot s = shot;
        int ty = panel("Contests", px, py, pw, ph);
        if (s.contests <= 0) { ink.text("None placed yet", px + 9, ty, SAY); return; }
        String[][] k = {{"Placed in", num(s.contests)}, {"Best place", s.contestBestRank > 0 ? "#" + s.contestBestRank : "?"}, {"Money", "+" + SessionSummary.money(s.contestMoney)},
                {"Level XP", SessionSummary.money(s.contestXp).substring(1)}, {"Shards", num(s.contestShards)}};
        int[] c = {HudInk.WHITE, GOLD, GREEN, AQUA, HudInk.WHITE};
        // (closer together in a low panel: what it paid stays inside)
        int row = Math.max(10, Math.min(13, (py + ph - 21 - ty) / 5));
        for (int i = 0; i < 5; i++) {
            ink.text(k[i][0], px + 9, ty + i * row, SAY);
            ink.right(k[i][1], px + pw - 9, ty + i * row, c[i]);
        }
        int ix = px + 8, iy = Math.min(ty + 5 * row + 3, py + ph - 19), left = s.contestItems == null ? 0 : s.contestItems.size();
        if (left > 0) for (var e : s.contestItems.entrySet()) {
            String n = e.getValue() > 1 ? "x" + e.getValue() : "";
            int iw = 18 + (n.isEmpty() ? 0 : font.width(n) + 4);
            // (the last bit of room is for how many more there are)
            if (ix + iw > px + pw - (left > 1 ? 28 : 6)) { ink.text("+" + left, ix + 2, iy + 5, SAY); break; }
            item(prize(e.getKey()), ix, iy, 1f);
            ink.text(n, ix + 17, iy + 5, SAY);
            if (ink.over(ix, iy, iw, 16)) ink.hint = (e.getValue() > 1 ? e.getValue() + " " : "") + prizeName(e.getKey());
            ix += iw + 2;
            left--;
        }
    }
    //endregion

    //region Pets
    private void pets(int top, int ph) {
        if (roomy()) {
            int lw = 240, y2 = top + 80 + 6, y3 = y2 + 116 + 6;
            bestPet(x, top, lw, 80);
            ways(x, y2, lw, 116);
            qualities(x, y3, lw, top + ph - y3);
            table(x + lw + 8, top, w - lw - 8, ph);
            return;
        }
        if (!petNumbers) { table(x, top, w, ph); return; }
        if (ink.btn(x, top, w, 16, "Back to every pet", false, false, true, null, () -> { petNumbers = false; mainAt = 0; })) ink.hint = "Every pet, the latest first";
        scrolling(x, top + 20, w, ph - 20, (sy, sw) -> {
            int cols = sw >= 440 ? 2 : 1, cw = (sw - (cols - 1) * 6) / cols, r = cols == 1 ? x : x + cw + 6;
            bestPet(x, sy, cw, 80);
            int a = sy + 86, b = cols == 1 ? a + 122 : sy;
            ways(x, a, cw, 116);
            qualities(r, b, cw, 24 + 9 * 11 + 4);
            b += 24 + 9 * 11 + 10;
            bars(SessionSummary.RARITIES, petRarities, rarityColours(), r + 9, panel("By rarity", r, b, cw, 24 + 5 * 15), cw - 18, 14, true);
            return Math.max(a + 116, b + 24 + 5 * 15);
        });
    }

    private void bestPet(int px, int py, int pw, int ph) {
        GuiGraphics g = ink.g;
        PetPull p = bestPet;
        int ty = panel(query.isBlank() ? "Best pet" : "Best match", px, py, pw, ph), size = 50, tx = px + 9 + size + 9;
        box(g, px + 9, ty, size, size, CARD_EDGE, WELL);
        if (p == null) { ink.text(petsInAll == 0 ? "No pets yet" : "None match", tx, ty + 21, SAY); return; }
        item(PetNameColours.head(p.name()), px + 10, ty + 1, 3f);
        Component name = StudioScreen.bold(bare(p.name()));
        g.drawString(font, name, tx, ty + 2, seen(p.shownColor()), false);
        SessionBook.drawMaxIcons(g, p, tx + font.width(name) + 4, ty + 2);
        g.drawString(font, mark(p.rarity()), tx, ty + 14, 0xFFFFFFFF, false);
        String q = rating(p.rating());
        ink.text(q, tx, ty + 27, 0xFF000000 | p.ratingColor());
        ink.text(percent(p), tx + (q.isEmpty() ? 0 : font.width(q) + 4), ty + 27, GOLD);
        ink.text((p.source() == null || p.source().isEmpty() ? "" : p.source() + ", ") + date("MMM d", p.at()), tx, ty + 40, SAY);
    }

    /// The best pet of each way you get one.
    private void ways(int px, int py, int pw, int ph) {
        int ty = panel("Best of each", px, py, pw, ph);
        for (int i = 0; i < WAYS.length; i++, ty += 18) {
            PetPull p = bestOf[i];
            ink.text(WAYS[i], px + 9, ty + 3, SAY);
            if (p == null) { ink.text(query.isBlank() ? "None yet" : "None", px + 56, ty + 3, SAY); continue; }
            item(PetNameColours.head(p.name()), px + 54, ty - 1, 1f);
            int r = px + pw - 9 - font.width("100%") - 6, mw = font.width(mark(p.rarity()));
            boolean room = r - mw - 4 >= px + 73 + font.width(bare(p.name())) + 18;
            ink.text(ink.fit(bare(p.name()), (room ? r - mw - 4 : r) - px - 73), px + 73, ty + 3, seen(p.shownColor()));
            if (room) {
                SessionBook.drawMaxIcons(ink.g, p, px + 73 + font.width(bare(p.name())) + 3, ty + 3);
                ink.g.drawString(font, mark(p.rarity()), r - mw, ty + 3, 0xFFFFFFFF, false);
            }
            ink.right(percent(p), px + pw - 9, ty + 3, GOLD);
        }
    }

    private void qualities(int px, int py, int pw, int ph) {
        int ty = panel("How good they are", px, py, pw, ph), step = Math.min(12, (ph - 26) / petQualities.length), most = 1, nw = font.width("888"), ww = 0;
        for (int c : petQualities) { most = Math.max(most, c); nw = Math.max(nw, font.width(num(c))); }
        for (String s : SessionBook.QUALITY_WORDS) ww = Math.max(ww, font.width(s));
        for (int i = 0; i < petQualities.length; i++, ty += step) {
            ink.text(SessionBook.QUALITY_WORDS[i], px + 9, ty, 0xFF000000 | SessionBook.QUALITY_COLOURS[i]);
            fill(px + 9 + ww + 7, ty + 2, px + pw - 9 - nw - 7, 4, petQualities[i], most, SessionBook.QUALITY_COLOURS[i]);
            ink.right(num(petQualities[i]), px + pw - 9, ty, petQualities[i] > 0 ? HudInk.WHITE : SAY);
        }
    }

    /// Package-private for tests: which of the table's columns fit `room` (pet and % always; then quality, rarity, when,
    /// how and where), given how wide each is.
    static boolean[] columns(int[] widths, int room) {
        boolean[] on = new boolean[widths.length];
        int left = room;
        for (int c : new int[]{0, 4, 3, 1, 5, 2, 6}) {
            if (widths[c] > left && c != 0 && c != 4) break;
            on[c] = true;
            left -= widths[c];
        }
        return on;
    }

    /// Every pet, the latest first: what it is, how you got it, how good it is, when and where. Under how many there are of
    /// each rarity and the search.
    private void table(int px, int top, int pw, int ph) {
        GuiGraphics g = ink.g;
        panel(null, px, top, pw, ph);
        int l = px + 9, r = px + pw - 9, fr = r;
        if (!roomy()) {
            String s = "Best";
            int bw = font.width(s) + 14;
            ink.btn(r - bw, top + 7, bw, 16, s, false, false, true, "The best ones, and how many of each", () -> { petNumbers = true; mainAt = 0; });
            fr = r - bw - 5;
        }
        int fw = Math.min(150, fr - l), all = 0;
        for (int i = 0; i < 5; i++) all += font.width(mark(SessionSummary.RARITIES[i])) + 4 + font.width(num(petRarities[i]));
        int room = fr - 130 - 10 - l - all;
        if (room >= 4 * 5) {
            int gap = Math.min(9, room / 4), hx = l;
            for (int i = 0; i < 5; i++) {
                Component m = mark(SessionSummary.RARITIES[i]);
                g.drawString(font, m, hx, top + 11, 0xFFFFFFFF, false);
                hx += font.width(m) + 4;
                ink.text(num(petRarities[i]), hx, top + 11, petRarities[i] > 0 ? HudInk.WHITE : SAY);
                hx += font.width(num(petRarities[i])) + gap;
            }
            fw = 130;
        } else fw = Math.min(200, fr - l);
        int fx = fr - fw;
        box(g, fx, top + 7, fw, 16, find.isFocused() ? SEC : CARD_EDGE, WELL);
        lens(g, fx + 5, top + 11, SAY);
        find.setX(fx + 16);
        find.setY(top + 11);
        find.setWidth(fw - 20);
        find.visible = true;

        int hy = top + 31;
        tableMost = 0;
        if (pets.isEmpty()) {
            String s = petsInAll > 0 ? "No pets match \"" + query.trim() + "\". Try a pet (capybara), a % (90+, 50-60), a quality (amazing), a rarity (epic), how you got it (contest) or a place."
                    : period == NOW ? "No pets yet this session. Every one you get shows here, with how good it is." : period == LAST ? "You got no pets that session."
                    : period == DAY ? "No pets in the last 24 hours." : "No pets yet. Every one you get is kept here, with how good it is.";
            for (FormattedCharSequence line : font.split(Component.literal(s), Math.min(300, pw - 18))) { g.drawString(font, line, l, hy, SAY, false); hy += 11; }
            return;
        }
        String when = period == NOW ? "h:mma" : "MMM d, h:mma";
        String[] heads = {"Pet", "Rarity", "From", "Quality", "", "When", "Where"};
        int rar = 0, qual = 0, place = 0;
        for (String k : SessionSummary.RARITIES) rar = Math.max(rar, font.width(mark(k)));
        for (String k : SessionBook.QUALITY_WORDS) qual = Math.max(qual, font.width(rating(k)));
        for (var p : VariantBook.PLACES) place = Math.max(place, font.width(FoeLocations.styledName(SessionBook.shortPlace(p.name()))));
        int[] cw = {pw >= 220 ? 104 : 90, rar + 7, font.width("Contest") + 7, qual + 6, font.width("100%") + 9, font.width(period == NOW ? "12:00pm" : "Dec 30, 12:00pm") + 7, place};
        boolean[] on = columns(cw, r - l - 2);
        int[] cx = new int[7];
        int spare = r - l - 2, shown = 0, at = l;
        for (int i = 0; i < 7; i++) if (on[i]) { spare -= cw[i]; shown++; }
        // (what's left over goes to the name, up to a point, then between the others)
        int more = Math.max(0, Math.min(spare, 24)), between = shown < 2 ? 0 : Math.max(0, (spare - more) / (shown - 1));
        cw[0] += more;
        for (int i = 0; i < 7; i++) if (on[i]) { cx[i] = at; at += cw[i] + between; }
        int pr = cx[4] + cw[4] - 9;
        for (int i = 0; i < 7; i++) if (on[i]) ink.text(heads[i], cx[i], hy, SAY);
        g.fill(l, hy + 11, r, hy + 12, LINE);

        int first = hy + 14, rh = 13, rows = Math.max(1, (top + ph - 4 - first) / rh);
        tableMost = Math.max(0, pets.size() - rows);
        tableAt = Math.max(0, Math.min(tableAt, tableMost));
        for (int i = 0; i < rows && tableAt + i < pets.size(); i++) {
            PetPull p = pets.get(tableAt + i);
            int ry = first + i * rh;
            boolean o = ink.over(l - 4, ry, pw - 14, rh);
            if (o) {
                g.fill(l - 4, ry, r, ry + rh, LIT);
                // what there's no column for
                List<String> rest = new ArrayList<>();
                if (!on[1]) rest.add(SessionSummary.rarityName(p.rarity()));
                if (!on[3]) rest.add(SessionSummary.rarityName(PetSearch.plain(p.rating())));
                if (!on[2] && p.source() != null) rest.add(p.source());
                if (!on[5]) rest.add(date(when, p.at()));
                if (!on[6] && p.place() != null) rest.add(p.place());
                rest.removeIf(String::isBlank);
                if (!rest.isEmpty()) ink.hint = String.join(", ", rest);
            } else if ((tableAt + i) % 2 == 1) g.fill(l - 4, ry, r, ry + rh, CARD);
            item(PetNameColours.head(p.name()), l - 1, ry, .8f);
            int marks = (p.luckMaxed() ? 8 : 0) + (p.scaleMaxed() ? 8 : 0);
            String n = ink.fit(bare(p.name()), cw[0] - 19 - (marks > 0 ? marks + 3 : 0));
            ink.text(n, l + 15, ry + 3, seen(p.shownColor()));
            SessionBook.drawMaxIcons(g, p, l + 15 + font.width(n) + 3, ry + 3);
            if (on[1]) g.drawString(font, mark(p.rarity()), cx[1], ry + 3, 0xFFFFFFFF, false);
            if (on[2] && p.source() != null) ink.text(p.source(), cx[2], ry + 3, SessionBook.sourceColour(p.source()));
            if (on[3]) ink.text(rating(p.rating()), cx[3], ry + 3, 0xFF000000 | p.ratingColor());
            ink.right(percent(p), pr, ry + 3, HudInk.WHITE);
            if (on[5]) ink.text(date(when, p.at()), cx[5], ry + 3, SAY);
            if (on[6] && p.place() != null && !p.place().isBlank()) g.drawString(font, FoeLocations.styledName(SessionBook.shortPlace(p.place())), cx[6], ry + 3, 0xFFFFFFFF, false);
        }
        if (tableMost > 0) bar(px + pw - 6, first, top + ph - 5 - first, rows, pets.size(), tableAt, tableMost, v -> tableAt = v);
    }
    //endregion

    //region Events and contests
    private int listW() { return !split() ? w : w >= 700 ? 240 : 206; }

    /// A list, the picked one lit. `draw` draws one of them at (left, top, right).
    private interface Drawn { void at(int i, int l, int ry, int r, boolean on); }

    private void list(int top, int ph, int size, Drawn draw) {
        int lw = listW(), rh = 30, ry = top + 5, rows = Math.max(1, (ph - 8) / rh);
        panel(null, x, top, lw, ph);
        listMost = Math.max(0, size - rows);
        if (shows) {
            shows = false;
            if (row < listAt || row >= listAt + rows) listAt = row - rows / 2;
        }
        listAt = Math.max(0, Math.min(listAt, listMost));
        int r = x + lw - (listMost > 0 ? 7 : 0);
        for (int i = listAt; i < size && i < listAt + rows; i++, ry += rh) {
            int k = i;
            boolean on = row == i && split(), o = ink.hot(x, ry, r - x, rh, null, () -> pick(k));
            if (on || o) ink.g.fill(x, ry, r, ry + rh, on ? SEC_DARK : 0xFF1A3552);
            if (on) ink.g.fill(x, ry, x + 2, ry + rh, SEC);
            draw.at(i, x + 8, ry, r - 6, on || o);
        }
        if (listMost > 0) bar(x + lw - 6, top + 6, ph - 11, rows, size, listAt, listMost, v -> listAt = v);
    }

    private void pick(int i) {
        row = i;
        kept = false;
        opened = true;
        mainAt = mainMost = 0;
        if (view == EVENTS) event = events.get(i);
        else contest = contests.get(i);
    }

    /// Nothing in the list: what goes there.
    private void nothing(int top, int ph, String title, String says) {
        int ty = panel(title, x, top, w, ph);
        for (FormattedCharSequence line : font.split(Component.literal(says), Math.min(360, w - 18))) { ink.g.drawString(font, line, x + 9, ty, SAY, false); ty += 11; }
    }

    /// The picked one's name along its panel's top, with a way back to the list where they take turns. `when` goes under it
    /// if there's no room beside it. Returns where the rest starts.
    private int head(int px, int top, int pw, int ph, String name, int colour, String place, String when) {
        GuiGraphics g = ink.g;
        panel(null, px, top, pw, ph);
        int l = px + 9, r = px + pw - 9;
        if (!split()) {
            ink.arrow(l - 3, top + 6, 16, "left", false, true, "Back to the list", () -> { opened = false; mainAt = 0; });
            l += 18;
        }
        Component n = StudioScreen.bold(name), at = place == null || place.isEmpty() ? null : FoeLocations.styledName(place);
        if (l + font.width(n) > r) n = Component.literal(ink.fit(name, r - l));
        g.drawString(font, n, l, top + 11, colour, false);
        int nx = l + font.width(n) + 8, ty = top + 11;
        if (at != null) {
            // (the place under the name where they don't fit side by side)
            if (nx + font.width(at) > r) { nx = l; ty += 12; }
            g.drawString(font, at, nx, ty, 0xFFFFFFFF, true);
            nx += font.width(at) + 10;
        }
        if (nx + font.width(when) > r) { ty += 12; ink.text(ink.fit(when, r - l), l, ty, SAY); }
        else ink.right(when, r, ty, SAY);
        return ty + 14;
    }

    private static int eventColour(String what) {
        return switch (what) {
            case "Fish Frenzy" -> 0xFF55FFFF;
            case "Gold Rush" -> 0xFFFFB52E;
            case "Christmas Event" -> 0xFFFF6060;
            default -> PINK;
        };
    }

    /// An event that goes on for days: its time is from your first catch to your last, not how long you fished.
    private static boolean days(EventLine e) { return "Christmas Event".equals(e.what()) || "Mini Event".equals(e.what()); }

    private static String span(long ms) {
        long hours = Math.round(ms / 3_600_000.0);
        return hours >= 36 ? Math.round(hours / 24.0) + " days" : hours >= 2 ? hours + " hours" : SessionSummary.duration(ms);
    }

    private static String eventIcon(String what) {
        return switch (what) {
            case "Fish Frenzy" -> "catch";
            case "Gold Rush" -> "money";
            case "Christmas Event" -> "christmas";
            default -> "minievent";
        };
    }

    private void events(int top, int ph) {
        if (events.isEmpty()) {
            nothing(top, ph, period == NOW ? "No events yet this session" : period == LAST ? "No events that session" : period == DAY ? "No events in the last 24 hours" : "No events yet",
                    "Fish in a Fish Frenzy, a mini event or a Gold Rush and it shows here, with everything you got in it.");
            return;
        }
        if (split() || !opened) list(top, ph, events.size(), (i, l, ry, r, lit) -> {
            EventLine e = events.get(i);
            picture(ink.g, eventIcon(e.what()), l, ry + 7, 16);
            ink.text(e.what(), l + 22, ry + 5, eventColour(e.what()));
            int nx = l + 22 + font.width(e.what()) + 6;
            if (e.place() != null && !e.place().isEmpty()) {
                Component p = FoeLocations.styledName(SessionBook.shortPlace(e.place()));
                if (nx + font.width(p) <= r) ink.g.drawString(font, p, nx, ry + 5, 0xFFFFFFFF, false);
            }
            String fish = num(e.fish()) + " fish", when = e.on() ? "On now" : date("MMM d, h:mm a", e.at());
            ink.text(when, l + 22, ry + 17, e.on() ? GREEN : SAY);
            ink.right(fish, r, ry + 17, lit ? HudInk.WHITE : SAY);
            nx = l + 22 + font.width(when) + 6;
            if (e.best() && !e.on() && nx + font.width("Best yet") + 6 <= r - font.width(fish)) ink.text("Best yet", nx, ry + 17, GOLD);
        });
        if (split()) event(event, x + listW() + 8, top, w - listW() - 8, ph);
        else if (opened) event(event, x, top, w, ph);
    }

    private void event(EventLine e, int px, int top, int pw, int ph) {
        if (e == null) return;
        String when = (e.on() ? "On now" : date("EEE, MMM d, h:mm a", e.at())) + (e.ms() <= 0 ? "" : days(e) ? ", over " + span(e.ms()) : ", fished " + SessionSummary.duration(e.ms()));
        int from = head(px, top, pw, ph, e.what(), eventColour(e.what()), e.place(), when);
        EventDetail d = e.detail();
        boolean christmas = "Christmas Event".equals(e.what());
        boolean weekend = d != null && !christmas && (d.bestPulled() != null || d.bestEventPet() != null || d.bestQuestPet() != null || d.questShards() > 0 || d.missionShards() > 0);
        scrolling(px + 9, from, pw - 14, top + ph - 4 - from, (sy, room) -> {
            GuiGraphics g = ink.g;
            int l = px + 9, iw = Math.min(room, pw - 18), ty = sy;
            boolean full = iw >= 440;
            List<Stat> all = new ArrayList<>();
            String hourly = e.ms() > 60_000L && !days(e) ? Math.round(e.fish() * 3_600_000.0 / e.ms()) + "/h" : "";
            String shards = d != null && d.questShards() + d.missionShards() > 0 ? num(d.questShards()) + " from quests, " + num(d.missionShards()) + " from missions" : null;
            all.add(new Stat("catch", null, "Fish", num(e.fish()), HudInk.WHITE, hourly, hourly.isEmpty() ? null : hourly.replace("/h", " fish an hour")));
            all.add(new Stat("money", null, "Worth", d == null ? "?" : SessionSummary.money(d.value()), GOLD, "", "What the fish you caught in it are worth"));
            all.add(new Stat("petprices", null, "Pets", num(e.pets()), HudInk.WHITE));
            all.add(new Stat("itemprices", RewardIcons.picture("Continental Shard"), "Shards", num(e.shards()), HudInk.WHITE, "", shards));
            if (christmas && d != null) {
                all.add(new Stat("candycane", null, "Candy Canes", num(d.candyTotal()), 0xFFFF6060));
                all.add(new Stat("candycane", null, "Unique", d.candyUnique() + (d.candyUniqueOf() > 0 ? "/" + d.candyUniqueOf() : ""), 0xFFFF6060, "", "The different Candy Cane fish you've caught"));
            }
            boolean six = all.size() == 6;
            ty = stats(all, l, ty, iw, six ? full ? 3 : 2 : full ? 4 : 2, full && !six ? 36 : 28) + 6;
            if (d == null) {
                for (FormattedCharSequence line : font.split(Component.literal("This event was before FOE+ kept what you got in each one."), iw)) { g.drawString(font, line, l, ty, SAY, false); ty += 11; }
                return ty;
            }
            List<Best> bests = new ArrayList<>();
            bests.add(best("Best fish", d.bestFish(), d.bestFishRarity(), null, d.bestFishIcon(), d.bestFishColor(), d.bestFishValue() > 0 ? SessionSummary.money(d.bestFishValue()) : ""));
            bests.add(best("Last variant", LastVariant.shown(d.lastVariant()), e.on() || days(e) ? "EEE h:mma" : "h:mma"));
            if (christmas) bests.add(best("Last Candy Cane", d.lastCandy(), "EEE h:mma"));
            if (christmas || weekend) {
                bests.add(best("Best pulled", d.bestPulled()));
                if (weekend) bests.add(best("Best event pet", d.bestEventPet()));
                bests.add(best("Best quest pet", d.bestQuestPet()));
            } else if (d.bestPet() == null) bests.add(Best.none("Best pet"));
            else bests.add(best("Best pet", new PetPull(d.bestPet(), d.bestPetRarity(), d.bestPetRating() == null ? "" : d.bestPetRating(), d.bestPetRatingColor(), d.bestPetPercent(), e.at(), e.place(), d.bestPetSource())));
            ty = bests(bests, l, ty, iw) + 6;

            // its fish by rarity, and its variants
            int half = full ? (iw - 14) / 2 : iw, step = six || weekend ? 13 : 17;
            g.fill(l, ty, l + iw, ty + 1, LINE);
            ink.text("Fish by rarity", l, ty + 6, SAY);
            bars(SessionSummary.RARITIES, five(d.rarities()), rarityColours(), l, ty + 19, half, step, false);
            int end = ty + 19 + 5 * step, vx = full ? l + half + 14 : l, vy = full ? ty : end + 2;
            List<String> keys = new ArrayList<>(List.of("albino", "melanistic", "trophy", "fabled"));
            // (Gigantic is a size: the mini event counts the variants only)
            if (!"Mini Event".equals(e.what())) keys.addFirst("gigantic");
            Map<String, Integer> got = new java.util.HashMap<>();
            if (d.variantNames() != null) for (var v : d.variantNames().entrySet()) got.merge(v.getKey().toLowerCase(Locale.ROOT).replace(" ", ""), v.getValue(), Integer::sum);
            got.put("gigantic", d.gigantic());
            if (christmas || got.getOrDefault("candycane", 0) > 0) keys.add("candycane");
            int[] counts = new int[keys.size()], colours = new int[keys.size()];
            for (int i = 0; i < counts.length; i++) {
                counts[i] = got.getOrDefault(keys.get(i), 0);
                colours[i] = switch (keys.get(i)) {
                    case "gigantic" -> 0xCC4A4A;
                    case "albino" -> 0xF2F2F2;
                    case "melanistic" -> 0x54606E;
                    case "trophy" -> 0xE8B23A;
                    case "fabled" -> 0xFC3E35;
                    default -> SessionBook.CANDY_STRIPES;
                };
            }
            ink.text("Variants", vx, vy + 6, SAY);
            if (d.cryptids() > 0) ink.right(num(d.cryptids()) + (d.cryptids() == 1 ? " cryptid item" : " cryptid items"), vx + half, vy + 6, 0xFFFFD34F);
            int vs = keys.size() == 6 && step == 17 ? 14 : step;
            bars(keys.toArray(String[]::new), counts, colours, vx, vy + 19, half, vs, false);
            ty = Math.max(end, vy + 19 + keys.size() * vs) + 1;

            g.fill(l, ty, l + iw, ty + 1, LINE);
            ink.text("Pet qualities", l, ty + 6, SAY);
            int[] q = new int[SessionBook.QUALITY_WORDS.length];
            if (d.petQualities() != null) for (var v : d.petQualities().entrySet()) {
                int r = SessionBook.qualityRank(v.getKey());
                if (r >= 0 && r < q.length) q[r] += v.getValue();
            }
            int cols = Math.max(1, Math.min(5, iw / 86));
            for (int i = 0; i < q.length; i++) {
                String word = rating(SessionBook.QUALITY_WORDS[i]);
                int qx = l + i % cols * iw / cols, qy = ty + 18 + i / cols * 12;
                ink.text(word, qx, qy, 0xFF000000 | SessionBook.QUALITY_COLOURS[i]);
                ink.text(num(q[i]), qx + font.width(word) + 5, qy, q[i] > 0 ? HudInk.WHITE : SAY);
            }
            return ty + 18 + (q.length + cols - 1) / cols * 12;
        });
    }

    private static int placeColour(int rank) { return rank == 1 ? 0xFFFFD34F : rank == 2 ? 0xFFD8D8E0 : rank == 3 ? 0xFFD9915A : SAY; }

    private static String contestName(Contest c) { return c.type == null || c.type.isEmpty() ? "Contest" : c.type; }

    private void contests(int top, int ph) {
        if (contests.isEmpty()) {
            nothing(top, ph, period == NOW ? "No contests yet this session" : period == LAST ? "No contests that session" : period == DAY ? "No contests in the last 24 hours" : "No contests yet",
                    "Every contest that pays you is kept here, with your place and what you won.");
            return;
        }
        if (split() || !opened) list(top, ph, contests.size(), (i, l, ry, r, lit) -> {
            Contest c = contests.get(i);
            ink.centre(c.rank > 0 ? "#" + c.rank : "?", l + 8, ry + 11, placeColour(c.rank));
            ink.text(ink.fit(contestName(c), r - l - 22), l + 22, ry + 5, lit ? HudInk.WHITE : TITLE);
            String when = date("MMM d", c.at);
            if (c.location != null && !c.location.isEmpty()) {
                Component p = FoeLocations.styledName(c.location);
                if (l + 22 + font.width(p) + 6 > r - font.width(when)) p = FoeLocations.styledName(SessionBook.shortPlace(c.location));
                ink.g.drawString(font, p, l + 22, ry + 17, 0xFFFFFFFF, false);
            }
            ink.right(when, r, ry + 17, SAY);
        });
        if (split()) contest(contest, x + listW() + 8, top, w - listW() - 8, ph);
        else if (opened) contest(contest, x, top, w, ph);
    }

    /// What a contest paid, one to a card: a pet with the one you won, when FOE+ saw it. {name, how many, PetPull or null}
    private List<Object[]> prizes(Contest c) {
        List<Object[]> out = new ArrayList<>();
        if (c.items == null) return out;
        List<PetPull> all = period >= DAY ? shot.petPulls : allPets();
        Set<PetPull> used = new HashSet<>();
        for (var e : c.items.entrySet()) if (e.getKey().endsWith(" Pet")) for (int k = 0; k < Math.max(1, e.getValue()); k++) {
            PetPull won = null;
            long gap = 15L * 60_000L;
            for (PetPull p : all) {
                if (used.contains(p) || !e.getKey().equals(p.name()) || !"Contest".equals(p.source()) || Math.abs(p.at() - c.at) >= gap) continue;
                gap = Math.abs(p.at() - c.at);
                won = p;
            }
            if (won != null) used.add(won);
            out.add(new Object[]{e.getKey(), 1, won});
        }
        for (var e : c.items.entrySet()) if (!e.getKey().endsWith(" Pet")) out.add(new Object[]{e.getKey(), e.getValue(), null});
        return out;
    }

    /// The prizes of the contest shown, worked out once each time it's read (not every frame).
    private Contest prizesOf;
    private long prizesAt;
    private List<Object[]> prizes = List.of();

    private static List<PetPull> allPets() { return History.pets(); }

    private void contest(Contest c, int px, int top, int pw, int ph) {
        if (c == null) return;
        if (prizesOf != c || prizesAt != readAt) {
            prizesOf = c;
            prizesAt = readAt;
            prizes = prizes(c);
        }
        int from = head(px, top, pw, ph, contestName(c), GOLD, c.location, date("EEE, MMM d, h:mm a", c.at));
        scrolling(px + 9, from, pw - 14, top + ph - 4 - from, (sy, room) -> {
            GuiGraphics g = ink.g;
            int l = px + 9, iw = Math.min(room, pw - 18), ty = sy;
            boolean full = iw >= 440;
            ty = stats(List.of(
                    new Stat("winners", null, "Place", c.rank > 0 ? "#" + c.rank : "?", c.rank > 0 ? placeColour(c.rank) : HudInk.WHITE, c.outOf > 0 ? "of " + num(c.outOf) : "", null),
                    new Stat("money", null, "Money", c.money > 0 ? "+" + SessionSummary.money(c.money) : "$0", GREEN),
                    new Stat("stats", new ItemStack(Items.EXPERIENCE_BOTTLE), "Level XP", SessionSummary.money(c.xp).substring(1), AQUA),
                    new Stat("itemprices", RewardIcons.picture("Continental Shard"), "Shards", num(c.shards), HudInk.WHITE)), l, ty, iw, full ? 4 : 2, full ? 36 : 28) + 11;
            ink.text("What you won", l, ty, SAY);
            ty += 13;
            if (prizes.isEmpty()) { ink.text(iw >= 170 ? "No items, just the prizes above" : "Just the prizes above", l, ty, SAY); ty += 14; }
            int cols = full ? 2 : iw >= 300 ? 2 : 1, cw = (iw - (cols - 1) * 6) / cols;
            for (int i = 0; i < prizes.size(); i++) {
                String name = (String) prizes.get(i)[0];
                int count = (int) prizes.get(i)[1], bx = l + i % cols * (cw + 6), by = ty + i / cols * 46;
                PetPull won = (PetPull) prizes.get(i)[2];
                box(g, bx, by, cw, 40, CARD_EDGE, CARD);
                g.fill(bx + 1, by + 1, bx + 39, by + 39, WELL);
                item(prize(name), bx + 4, by + 4, 2f);
                String many = count > 1 ? "x" + num(count) : "";
                ink.right(many, bx + cw - 8, by + 16, GOLD);
                int learnt = name.endsWith(" Pet") ? PetNameColours.get(name, null) : 0;
                if (won == null) { ink.text(ink.fit(prizeName(name), cw - 54 - font.width(many) - 4), bx + 46, by + 16, learnt != 0 ? seen(learnt) : HudInk.WHITE); continue; }
                ink.text(name, bx + 46, by + 6, seen(won.shownColor()));
                SessionBook.drawMaxIcons(g, won, bx + 46 + font.width(name) + 3, by + 6);
                g.drawString(font, mark(won.rarity()), bx + 46, by + 17, 0xFFFFFFFF, false);
                String q = rating(won.rating());
                ink.text(q, bx + 46, by + 28, 0xFF000000 | won.ratingColor());
                ink.text(percent(won), bx + 46 + (q.isEmpty() ? 0 : font.width(q) + 4), by + 28, GOLD);
            }
            ty += (prizes.size() + cols - 1) / cols * 46;
            if (contests.size() < 2) return ty;
            // all of them together, at the foot when there's room
            int half = full ? (iw - 14) / 2 : iw, chips = Math.min(6, totals.won.size()), across = iw >= 400 ? 3 : iw >= 260 ? 2 : 1;
            int need = 22 + (full ? 64 : 128) + 6 + (chips + across - 1) / across * 24;
            ty = Math.max(ty + 4, sy + top + ph - 4 - from - need - 2);
            g.fill(l, ty, l + iw, ty + 1, LINE);
            ink.text(period == ALL ? "All " + num(contests.size()) + " contests" : num(contests.size()) + " contests " + (period == DAY ? "in 24 hours" : period == LAST ? "that session" : "this session"), l, ty + 8, SAY);
            ty += 22;
            String[] names = {"1st", "2nd", "3rd", "Lower"};
            int most = 1;
            for (int n : totals.places) most = Math.max(most, n);
            for (int k = 0; k < 4; k++) {
                int yy = ty + k * 16, tint = placeColour(k + 1);
                ink.text(names[k], l, yy, tint);
                fill(l + 38, yy + 1, l + half - 30, 6, totals.places[k], most, tint);
                ink.right(num(totals.places[k]), l + half, yy, totals.places[k] > 0 ? HudInk.WHITE : SAY);
            }
            String[][] sum = {{"Money", "+" + SessionSummary.money(totals.money)}, {"Level XP", SessionSummary.money(totals.xp).substring(1)}, {"Shards", num(totals.shards)}, {"Pets", num(totals.pets)}};
            int[] sc = {GREEN, AQUA, HudInk.WHITE, HudInk.WHITE};
            int sx = full ? l + half + 14 : l;
            if (!full) ty += 64;
            for (int k = 0; k < 4; k++) {
                ink.text(sum[k][0], sx, ty + k * 16, SAY);
                ink.right(sum[k][1], l + iw, ty + k * 16, sc[k]);
            }
            ty += 70;
            for (int k = 0; k < chips; k++) {
                var e = totals.won.get(k);
                int cx = l + k % across * (iw + 6) / across, cr = l + (k % across + 1) * (iw + 6) / across - 6, cy = ty + k / across * 24;
                String many = "x" + num(e.getValue());
                g.fill(cx, cy, cr, cy + 20, CARD);
                item(prize(e.getKey()), cx + 3, cy + 2, 1f);
                ink.text(ink.fit(prizeName(e.getKey()), cr - 6 - font.width(many) - 5 - cx - 23), cx + 23, cy + 6, TITLE);
                ink.right(many, cr - 6, cy + 6, GOLD);
            }
            return ty + (chips + across - 1) / across * 24;
        });
    }
    //endregion

    //region Copy and Screenshot
    private long copiedAt = 0L, savedAt = 0L;
    /// Taking a screenshot: how many frames it has been drawn with nothing pointed at (0: not taking one).
    private int shooting = 0;

    private void copy() {
        Minecraft.getInstance().keyboardHandler.setClipboard(Safe.get("session copy", this::words, ""));
        copiedAt = System.currentTimeMillis();
    }

    /// What's shown, as plain text.
    private String words() {
        if (view == SUMMARY) return SessionSummary.plain(shot, period == LAST);
        List<String> out = new ArrayList<>();
        String when = period == ALL ? "all time" : period == DAY ? "last 24 hours" : period == LAST ? "last session" : "this session";
        if (view == PETS) {
            out.add(shot.player + "'s pets, " + when + (query.isBlank() ? "" : ", \"" + query.trim() + "\"") + ": " + num(pets.size()));
            out.add(counted(SessionSummary.RARITIES, petRarities));
            out.add(counted(SessionBook.QUALITY_WORDS, petQualities));
            if (bestPet != null) out.add("Best: " + words(bestPet));
            for (int i = 0; i < WAYS.length; i++) if (bestOf[i] != null) out.add("Best " + (i == 0 ? "pulled" : WAYS[i].toLowerCase(Locale.ROOT) + " pet") + ": " + words(bestOf[i]));
        } else if (view == EVENTS && event != null) {
            EventLine e = event;
            EventDetail d = e.detail();
            out.add(e.what() + (e.place() == null || e.place().isEmpty() ? "" : ", " + e.place()) + (e.on() ? ", on now" : ", " + date("MMM d, h:mm a", e.at())) + (e.ms() <= 0 ? "" : days(e) ? ", over " + span(e.ms()) : ", " + SessionSummary.duration(e.ms()) + " fished"));
            out.add("Fish " + num(e.fish()) + ", pets " + num(e.pets()) + ", shards " + num(e.shards()) + ", variants " + num(e.variants()) + (d == null ? "" : ", worth " + SessionSummary.money(d.value())));
            if (d != null) {
                if ("Christmas Event".equals(e.what())) out.add("Candy Canes " + num(d.candyTotal()) + ", unique " + d.candyUnique() + (d.candyUniqueOf() > 0 ? "/" + d.candyUniqueOf() : ""));
                out.add(counted(SessionSummary.RARITIES, five(d.rarities())));
                if (d.bestFish() != null) out.add("Best fish: " + d.bestFish() + " (" + SessionSummary.money(d.bestFishValue()) + ")");
                if (d.bestPet() != null) out.add("Best pet: " + bare(d.bestPet()) + String.format(Locale.ROOT, " (%.0f%%)", d.bestPetPercent() > 0 && d.bestPetPercent() <= 1 ? d.bestPetPercent() * 100 : d.bestPetPercent()));
            }
        } else if (view == CONTESTS && contest != null) {
            Contest c = contest;
            out.add(contestName(c) + (c.location == null || c.location.isEmpty() ? "" : ", " + c.location) + ", " + date("MMM d, h:mm a", c.at));
            out.add((c.rank > 0 ? "Place #" + c.rank + (c.outOf > 0 ? " of " + c.outOf : "") + ", " : "") + "+" + SessionSummary.money(c.money) + ", " + SessionSummary.money(c.xp).substring(1) + " lxp, " + num(c.shards) + " shards");
            List<String> won = new ArrayList<>();
            if (c.items != null) for (var e : c.items.entrySet()) if (!e.getKey().endsWith(" Shard")) won.add((e.getValue() > 1 ? e.getValue() + "x " : "") + prizeName(e.getKey()));
            if (!won.isEmpty()) out.add("Won " + String.join(", ", won));
            if (contests.size() > 1) out.add(num(contests.size()) + " contests, " + when + ": " + totals.places[0] + " first, " + totals.places[1] + " second, " + totals.places[2] + " third, +" + SessionSummary.money(totals.money));
        } else out.add("Nothing here yet, " + when);
        out.removeIf(String::isEmpty);
        out.add("(FOE+ Session Summary)");
        return String.join("\n", out);
    }

    /// "Common 223, Rare 20": the ones there are.
    private static String counted(String[] names, int[] n) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < names.length; i++) if (n[i] > 0) out.add(SessionSummary.rarityName(PetSearch.plain(names[i])) + " " + num(n[i]));
        return String.join(", ", out);
    }

    private static String words(PetPull p) {
        return bare(p.name()) + ", " + SessionSummary.rarityName(p.rarity()) + ", " + SessionSummary.rarityName(PetSearch.plain(p.rating())) + " " + percent(p);
    }

    /// Saves the page as it was last drawn (its scene, and everything over the buttons) to your screenshots folder.
    private void shoot() {
        Minecraft mc = Minecraft.getInstance();
        int l = x - 6, r = x + w + 6, b = y + h + 6;
        double k = MenuScale.gui(); // the picture's pixels in one of the menu's
        int t = (mc.screen instanceof FoeMainScreen m ? m.sceneTop() : y) - 6;
        // (after this frame is done)
        mc.schedule(() -> {
            shooting = 0;
            net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try {
                    int ix = (int) Math.round(l * k), iy = Math.max(0, (int) Math.round(t * k));
                    int iw = Math.min((int) Math.round((r - l) * k), image.getWidth() - ix), ih = Math.min((int) Math.round((b - t) * k), image.getHeight() - iy);
                    if (ix < 0 || iw <= 0 || ih <= 0) throw new IllegalStateException("page off screen");
                    var page = new com.mojang.blaze3d.platform.NativeImage(iw, ih, false);
                    image.copyRect(page, ix, iy, 0, 0, iw, ih, false, false);
                    java.io.File dir = new java.io.File(mc.gameDirectory, net.minecraft.client.Screenshot.SCREENSHOT_DIR);
                    String name = "foe-session-" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date()) + ".png";
                    java.io.File out = new java.io.File(dir, name);
                    net.minecraft.util.Util.ioPool().execute(() -> {
                        try {
                            dir.mkdirs();
                            page.writeToFile(out);
                            mc.execute(() -> {
                                savedAt = System.currentTimeMillis();
                                FoeChat.send(FoeChat.line("SCREENSHOT", FoeChat.AQUA).append(FoeChat.text("Your Session Summary is saved as "))
                                        .append(Component.literal(name).withStyle(st -> st.withColor(ChatFormatting.WHITE).withUnderlined(true)
                                                .withClickEvent(new ClickEvent.OpenFile(out.getAbsoluteFile()))
                                                .withHoverEvent(new HoverEvent.ShowText(Component.literal("Open it"))))));
                            });
                        } catch (Exception e) {
                            mc.execute(() -> FoeChat.info("Couldn't save the screenshot", FoeChat.RED));
                        } finally {
                            page.close();
                        }
                    });
                } catch (Exception e) {
                    mc.execute(() -> FoeChat.info("Couldn't save the screenshot", FoeChat.RED));
                } finally {
                    image.close();
                }
            });
        });
    }
    //endregion
}
