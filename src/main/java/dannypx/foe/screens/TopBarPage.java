package dannypx.foe.screens;

import dannypx.foe.config.Configs;
import dannypx.foe.screens.element.hud.TopBarElement;
import dannypx.foe.screens.element.hud.TopBarElement.Piece;
import dannypx.foe.type.TopBarClock;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Top Bar page (O → HUDs → Top Bar): the bar itself over the menu, its pieces to drag along it, and under
 * the scene a switch for each of them, and the real time's settings.
 */
final class TopBarPage implements MenuPage {
    private static final int SEC = 0xFF5B95FF, PANEL = 0xFF101F32, EDGE = 0xFF23425F, LINE = 0xFF1D3650, AMBER = 0xFFF5B82E, LIT = 0xFF7CC8FF;
    private static final String[] BOXES = {"You", "Where you are", "Your numbers"}, TIMES = {"Your time", "Server time", "Both"},
            SAYS = {"Your computer's time", "Eastern time, which FishOnMC's events go by", "Yours, then the server's (Eastern time)"};
    private static final int HEAD = 20, UNDER = 54, GAP = 6;

    /// Where a piece goes: into which group, before which of those showing there (group -1: on its own, its middle at
    /// `mark`), and where on the bar that is.
    private record Goal(int group, int before, float mark, boolean snapped) {
        Goal(int group, int before, float mark) {
            this(group, before, mark, false);
        }
    }
    /// Snapping: this close to what's on the bar it joins it, and this close to the middle of the bar, or of the room
    /// between two, it goes right there.
    private static final int JOIN = 12, LINE_UP = 7;

    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h;
    /// The bar's pieces as they were last drawn.
    private List<TopBarElement.Spot> spots = List.of();
    /// The piece being dragged (null: none), where the mouse is, and how far it's been.
    private Piece held = null;
    private double atX, atY, went;
    private float heldW;

    @Override public String title() { return "Top Bar"; }

    @Override public String blurb() { return "Switch things on, then drag them where you want on the bar above."; }

    /// Room over the menu for the bar.
    @Override
    public int[] most() {
        return new int[]{700, Math.max(240, Math.min(380, MenuScale.height() - 2 * (barH() + 4)))};
    }

    private static int barH() { return TopBarElement.previewHeight(MenuScale.factor()); }

    @Override public void opened() { held = null; }

    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h;
        held = null;
        return List.of();
    }

    @Override
    public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        spots = TopBarElement.preview(g, MenuScale.factor());
        int cw = (w - 2 * GAP) / 3, high = h - UNDER - GAP;
        for (int b = 0; b < 3; b++) {
            List<Piece> all = TopBarElement.start().get(b);
            int bx = x + b * (cw + GAP), wide = b == 2 ? x + w - bx : cw, rh = Math.min(30, (high - HEAD - 3) / 6);
            box(g, bx, y, wide, high, EDGE, PANEL);
            g.fill(bx + 1, y + 1, bx + wide - 1, y + 3, SEC);
            g.text(font, StudioScreen.bold(BOXES[b]), bx + 9, y + 8, TITLE, false);
            for (int i = 0; i < all.size(); i++) {
                if (i > 0) g.fill(bx + 9, y + HEAD + i * rh, bx + wide - 9, y + HEAD + i * rh + 1, LINE);
                row(all.get(i), bx + 1, y + HEAD + i * rh + 1, wide - 2, rh - 1);
            }
            if (b != 0) continue;
            // the two that go where there's room between the rest
            var c = Configs.hudConfig;
            for (int i = 4; i < 6; i++) g.fill(bx + 9, y + HEAD + i * rh, bx + wide - 9, y + HEAD + i * rh + 1, LINE);
            row("Community event", c.topBarShowCommunity.get(), false, "While there's one. It goes in the biggest gap by itself", bx + 1, y + HEAD + 4 * rh + 1, wide - 2, rh - 1, c.topBarShowCommunity::accept);
            row("Chummer", c.chummerInTopBar.get(), false, "While you're near one. It goes between the left and the middle by itself", bx + 1, y + HEAD + 5 * rh + 1, wide - 2, rh - 1, c.chummerInTopBar::accept);
        }
        under(g);
        onBar(g);
    }

    /// The pieces on the bar itself, each in a thin box: lit when pointed at, and a line where the held one goes.
    private void onBar(GuiGraphicsExtractor g) {
        int high = barH();
        for (TopBarElement.Spot s : spots) {
            int from = (int) Math.floor(s.from()) - 2, wide = (int) Math.ceil(s.to()) + 2 - from;
            boolean o = held == null && ink.over(from, 0, wide, high);
            box(g, from, 3, wide, high - 6, o || s.piece() == held ? LIT : 0x507CC8FF, o || s.piece() == held ? 0x407CC8FF : 0);
            if (o) ink.hint = s.piece().label + ": drag it along the bar";
        }
        if (held == null || went < 3) return;
        Goal to = goal();
        int at = Math.round(to.mark);
        // between two: a line there; by itself: how much room it takes
        if (to.group >= 0) g.fill(at - 1, 0, at + 1, high, 0xFFFEFEFE);
        else {
            box(g, Math.round(to.mark - heldW / 2) - 2, 3, Math.round(heldW) + 4, high - 6, 0xFFFEFEFE, 0x50FFFFFF);
            if (to.snapped) g.fill(at, 0, at + 1, high, LIT);
        }
        int tw = font.width(held.label) + 12, tx = Math.max(2, Math.min(MenuScale.width() - tw - 2, (int) atX - tw / 2));
        box(g, tx, high + 2, tw, 15, LIT, 0xFF1E4468);
        ink.text(held.label, tx + 6, high + 6, 0xFFFEFEFE);
    }

    private void row(Piece p, int rx, int ry, int rw, int high) {
        boolean on = p.on(), out = TopBarElement.noRoom(p) && Configs.hudConfig.showTopBar.get();
        row(p.label, on, out, out ? "It doesn't fit on your screen with the rest: switch something else off" : on ? "Take it off the bar" : "Put it on the bar", rx, ry, rw, high, p::on);
    }

    private void row(String name, boolean on, boolean out, String tip, int rx, int ry, int rw, int high, java.util.function.Consumer<Boolean> set) {
        boolean o = ink.hot(rx, ry, rw, high, tip, () -> {
            set.accept(!on);
            Configs.hudConfig.save();
        });
        if (o) ink.g.fill(rx, ry, rx + rw, ry + high, 0xFF1A3350);
        int ty = ry + (high - 7) / 2;
        // (a narrow window: its name says it, in the same color)
        boolean says = out && font.width(name) + font.width("No room") <= rw - 8 - 38 - 8;
        ink.text(ink.fit(name, rw - 8 - 38), rx + 8, ty, out && !says ? AMBER : o ? 0xFFFEFEFE : on ? TEXT : FoeSettingsScreen.SOFT);
        if (says) ink.right("No room", rx + rw - 38, ty, AMBER);
        ToggleSwitch.draw(ink.g, rx + rw - 32, ry + (high - 12) / 2, 24, 12, on, "topbar:" + name);
    }

    /// The real time, and the rest of the bar's settings.
    private void under(GuiGraphicsExtractor g) {
        int top = y + h - UNDER;
        g.fill(x, top, x + w, y + h, PANEL);
        g.fill(x, top, x + w, top + 2, SEC);
        var c = Configs.hudConfig;
        ink.text("Real time", x + 9, top + 12, TITLE);
        int from = x + 9 + font.width("Real time") + 10, full = font.width("24-hour") + 8 + 24 + 9, wide = Math.min(240, w - (from - x) - full - 12);
        ink.pick(from, top + 8, wide, 16, TIMES, c.topBarShowClock.get() ? c.topBarClock.get().ordinal() : -1, SAYS, i -> {
            c.topBarClock.accept(TopBarClock.values()[i]);
            c.topBarShowClock.accept(true);
            c.save();
        });
        boolean f = c.topBarClock24.get();
        ink.text("24-hour", x + w - full, top + 12, TEXT);
        ink.toggle(x + w - 9 - 24, top + 10, f, "topbar:24", f ? "Show it as 1:30 PM" : "Show it as 13:30", () -> {
            c.topBarClock24.accept(!f);
            c.save();
        });
        g.fill(x + 9, top + 29, x + w - 9, top + 30, LINE);

        boolean shows = c.showTopBar.get();
        ink.text("Show the top bar", x + 9, top + 38, TITLE);
        ink.toggle(x + 9 + font.width("Show the top bar") + 10, top + 36, shows, "topbar:show", shows ? "Hide the whole bar" : "Show the bar on your screen", () -> {
            c.showTopBar.accept(!shows);
            c.save();
        });
        boolean snap = c.topBarSnap.get();
        int sx = x + 9 + font.width("Show the top bar") + 10 + 24 + 16;
        ink.text("Snap", sx, top + 38, TITLE);
        ink.toggle(sx + font.width("Snap") + 8, top + 36, snap, "topbar:snap", snap ? "On: things line up as you drag them (hold Shift not to)" : "Off: things stay just where you let go (hold Shift to line them up)", () -> {
            c.topBarSnap.accept(!snap);
            c.save();
        });
        String more = "More options", back = "FOE+'s order";
        int mw = font.width(more) + 14, bw = font.width(back) + 14;
        ink.btn(x + w - 9 - mw, top + 34, mw, 16, more, false, false, true, "Its size, background and XP bar color", () -> openConfig("hud_config.topBarGroup"));
        ink.btn(x + w - 9 - mw - 4 - bw, top + 34, bw, 16, back, false, false, TopBarElement.moved(), "Put everything back where FOE+ has it", TopBarElement::startOver);
    }

    /// The pieces of a group that show, in order.
    private static List<Piece> in(int group) {
        return TopBarElement.order().get(group).pieces().stream().filter(Piece::on).toList();
    }

    /// Where the held piece goes if it's let go now: between two others when it's on them (or right beside them), else
    /// where the mouse is.
    private Goal goal() {
        float wide = MenuScale.width();
        int n = TopBarElement.order().size();
        float[] from = new float[n], to = new float[n];
        java.util.Arrays.fill(from, Float.MAX_VALUE);
        for (TopBarElement.Spot s : spots) if (s.piece() != held) {
            from[s.group()] = Math.min(from[s.group()], s.from());
            to[s.group()] = Math.max(to[s.group()], s.to());
        }
        boolean snap = snaps();
        // (without snapping: only right on top of them, as they can't be on one another)
        float half = heldW / 2, near = snap ? JOIN : 0;
        Goal best = null;
        for (TopBarElement.Spot s : spots) {
            int g = s.group();
            if (s.piece() == held || atX < from[g] - near || atX > to[g] + near) continue;
            int i = in(g).indexOf(s.piece());
            best = nearer(best, new Goal(g, i, s.from() - 4));
            best = nearer(best, new Goal(g, i + 1, s.to() + 4));
        }
        if (best != null) return best;
        // an empty side
        if (snap && to[0] == 0 && atX - half < JOIN) return new Goal(0, 0, 6);
        if (snap && to[2] == 0 && atX + half > wide - JOIN) return new Goal(2, 0, wide - 6);
        // by itself, clear of what's on either side of it
        float gap = TopBarElement.FREE_GAP * TopBarElement.previewScale(MenuScale.factor()), low = gap, high = wide - gap;
        for (int g = 0; g < n; g++) if (to[g] > 0) {
            if (to[g] < atX) low = Math.max(low, to[g] + gap);
            else if (from[g] > atX) high = Math.min(high, from[g] - gap);
        }
        float mid = Math.max(low + half, Math.min(high - half, (float) atX));
        if (snap) {
            float line = Math.abs(atX - wide / 2) < LINE_UP ? wide / 2 : Math.abs(atX - (low + high) / 2) < LINE_UP ? (low + high) / 2 : -1;
            if (line >= 0 && line - half >= low && line + half <= high) {
                // (the very middle, with nothing else in the middle: that's where FOE+ has its own)
                return line == wide / 2 && to[1] == 0 ? new Goal(1, 0, line) : new Goal(-1, 0, line, true);
            }
        }
        return new Goal(-1, 0, mid);
    }

    /// Whether what's dragged lines up: as the switch says, or the other way while Shift's held.
    private static boolean snaps() {
        return Configs.hudConfig.topBarSnap.get() != Minecraft.getInstance().hasShiftDown();
    }

    private Goal nearer(Goal a, Goal b) {
        return a == null || Math.abs(b.mark - atX) < Math.abs(a.mark - atX) ? b : a;
    }

    @Override
    public Component hint() {
        return Component.literal(held != null ? "Let go to put it there. Hold Shift " + (Configs.hudConfig.topBarSnap.get() ? "to place it freely" : "to line it up") : ink.hint != null ? ink.hint : "Drag things along the bar at the top of your screen");
    }

    @Override public int footRoom() { return w - 72; }

    @Override
    public boolean click(double mx, double my) {
        if (my < barH()) for (TopBarElement.Spot s : spots) if (mx >= s.from() - 2 && mx < s.to() + 2) {
            held = s.piece();
            heldW = s.to() - s.from();
            atX = mx;
            atY = my;
            went = 0;
            return true;
        }
        return ink.click(mx, my);
    }

    @Override
    public boolean drag(double mx, double my) {
        if (held == null) return false;
        went += Math.abs(mx - atX) + Math.abs(my - atY);
        atX = mx;
        atY = my;
        return true;
    }

    @Override
    public boolean letGo(double mx, double my) {
        if (held == null) return false;
        drag(mx, my);
        Goal to = goal();
        Piece p = held;
        held = null;
        // (a click, not a drag)
        if (went < 3) return true;
        List<TopBarElement.Group> now = new ArrayList<>();
        for (TopBarElement.Group g : TopBarElement.order()) now.add(new TopBarElement.Group(g.at(), new ArrayList<>(g.pieces())));
        List<Piece> shown = to.group < 0 ? List.of() : in(to.group);
        for (TopBarElement.Group g : now) g.pieces().remove(p);
        if (to.group < 0) now.add(new TopBarElement.Group(Math.round(to.mark / MenuScale.width() * 1000) / 10f, new ArrayList<>(List.of(p))));
        else {
            // before the first one from there on that isn't the piece itself
            Piece next = null;
            for (int i = to.before; i < shown.size() && next == null; i++) if (shown.get(i) != p) next = shown.get(i);
            List<Piece> into = now.get(to.group).pieces();
            // (or after the last one that shows)
            int at = next != null ? into.indexOf(next) : 0;
            if (next == null) for (int i = 0; i < into.size(); i++) if (into.get(i).on()) at = i + 1;
            into.add(at, p);
        }
        for (int i = now.size() - 1; i >= 3; i--) if (now.get(i).pieces().isEmpty()) now.remove(i);
        if (!now.equals(TopBarElement.order())) TopBarElement.order(now);
        return true;
    }

    @Override public boolean scrolled(double mx, double my, double dy) { return false; }

    @Override public boolean key(KeyEvent e) { return false; }
}
