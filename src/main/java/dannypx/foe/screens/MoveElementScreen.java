package dannypx.foe.screens;

import dannypx.foe.handler.store.CustomHudDataHandler;
import dannypx.foe.handler.store.CustomHudIconDataHandler;
import dannypx.foe.handler.store.HudLooks;
import dannypx.foe.type.Alignment;
import dannypx.foe.type.tuple.Pair;
import dannypx.foe.config.Configs;
import dannypx.foe.screens.element.Element;
import dannypx.foe.screens.element.hud.*;
import dannypx.foe.screens.widget.MovableBoxWidget;
import me.fzzyhmstrs.fzzy_config.api.ConfigApiJava;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean;
import me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedChoice;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedFloat;
import me.fzzyhmstrs.fzzy_config.validation.number.ValidatedInt;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * FOE's HUD editor ("Move HUD Elements"), rebuilt on FOE-R's drag boxes.
 * Shows FOE's HUDs (contest, quests, daily quests, all-time stats, pet, bait, catch popup), FOE-R's
 * notifications and your custom HUDs. Drag to move, left-click to switch the anchor corner,
 * scroll over a box to resize it, middle-click for its settings. The top bar is fixed: its strip
 * is shown at the top and scrolling over it resizes the bar. Layout ported from FOECollab's
 * MoveHudScreen (AGPL-3.0).
 */
public class MoveElementScreen extends Screen {
    private final Screen parentScreen;
    /// Your custom HUDs and icons that are shown, each with its name.
    private final List<Pair<String, Element>> customHudElements = new ArrayList<>();
    /// Their sizes, as settings the slider and the wheel can change (kept while this is open), and where each is saved.
    private final Map<String, ValidatedFloat> customScales = new HashMap<>();
    private final Map<ValidatedFloat, java.util.function.Consumer<Float>> customSize = new HashMap<>();
    /// What Hide does to them.
    private final Map<MovableBoxWidget, Runnable> hides = new HashMap<>();
    /// Scale setting behind each drag box, for scroll-to-resize.
    private final Map<MovableBoxWidget, ValidatedFloat> scales = new HashMap<>();
    /// Done before a box is sized with the scroll wheel (the FOE-R small bars: fixed where they are first).
    private final Map<MovableBoxWidget, Runnable> beforeResize = new HashMap<>();
    /// HUDs set beside another: drawn next to it here, moving with it.
    private final List<Element> docked = new ArrayList<>();

    /// The box being dragged with Ctrl held (to set it beside another), or null.
    private MovableBoxWidget ctrlDragging() {
        if (!minecraft.hasControlDown() || minecraft.hasShiftDown()) return null;
        return dragging != null && hudIds.containsKey(dragging) ? dragging : null;
    }

    /// Where a HUD let go on `target` (held Ctrl) goes: at its `left` or right, `down` of the way down it (0 its top, 1 its
    /// bottom). Dropped on one that's at that side already, it's stacked with it: `with` that one, `at` of the ones there
    /// over it. x, y, w and h: where that is (screen units; no height: a line between two).
    private record Side(boolean left, float down, String with, int at, String words, int x, int y, int w, int h) {}

    private Side sideOf(MovableBoxWidget target, MovableBoxWidget dragged) {
        boolean left = leftHalf(target);
        String id = hudIds.get(target);
        if (id == null || !(target.element() instanceof PanelElement host) || !(dragged.element() instanceof PanelElement self)) return new Side(left, 0f, null, 0, "", target.getX(), target.getY(), 2, target.getHeight());
        int tall = host.ownHeight(host), mine = self.ownHeight(host), room = Math.max(0, tall - mine);
        float raw = room == 0 ? 0f : Math.max(0f, Math.min(1f, (dragged.getY() - target.getY()) / (float) room)), down = raw;
        // near its top, middle or bottom: right there
        for (float snap : new float[]{0f, 0.5f, 1f}) if (Math.abs(raw - snap) < 0.12f) down = snap;

        // the ones at that side already, from where each starts to where it ends
        List<String> there = HudCombine.sideOn(id, left);
        String with = null;
        int all = mine;
        for (String other : there) {
            int[] at = spanOf(other);
            if (at == null) continue;
            all += at[1] - at[0];
            if (over(at, target.getY() + Math.round(room * down), mine)) {
                // (the snap put it on that one: not the snap then)
                if (!over(at, target.getY() + Math.round(room * raw), mine)) down = raw;
                else with = other;
            }
        }
        // no room for one more of its own there: with the nearest
        if (with == null && !there.isEmpty() && all > Math.max(tall, target.getHeight()) + 8) {
            int middle = dragged.getY() + dragged.getHeight() / 2, near = Integer.MAX_VALUE;
            for (String other : there) {
                int[] at = spanOf(other);
                if (at == null) continue;
                int far = Math.abs(middle - (at[0] + at[1]) / 2);
                if (far < near) { near = far; with = other; }
            }
        }
        if (with != null) {
            Spot spot = spotIn(HudCombine.part(with, true), dragged.getY() + dragged.getHeight() / 2, true);
            if (spot != null) return new Side(left, down, with, spot.at(), spot.words(), spot.x(), spot.y(), spot.w(), 0);
        }
        String words = down <= 0f ? there.isEmpty() ? "" : ", at the top" : down >= 1f ? ", at the bottom" : Math.abs(down - 0.5f) < 0.01f ? ", in the middle" : ", part way down";
        int h = Math.min(target.getHeight(), mine);
        return new Side(left, down, null, 0, words, left ? target.getX() - 3 : target.getX() + target.getWidth() + 1, target.getY() + Math.round(room * down), 2, h);
    }

    /// Whether one `h` tall at `y` is on the one from at[0] to at[1]: the middle of either is in the other.
    private static boolean over(int[] at, int y, int h) {
        int middle = y + h / 2, theirs = (at[0] + at[1]) / 2;
        return middle >= at[0] && middle <= at[1] || theirs >= y && theirs <= y + h;
    }

    /// From where to where one that's beside a HUD is on screen (with the ones stacked under it), or null.
    private static int[] spanOf(String id) {
        PanelElement p = HudCombine.part(id, true);
        if (p == null || p.sections.isEmpty()) return null;
        int y = p.sections.getFirst().y();
        return new int[]{y, y + p.columnHeight()};
    }

    /// Among a HUD and the ones inside it: under how many of them, and the line it goes to (screen units).
    private record Spot(int at, String words, int x, int y, int w) {}

    /// Where one dropped at `my` goes among `p` and those inside it; `first`: over them all too.
    private static Spot spotIn(PanelElement p, double my, boolean first) {
        // (each one starts at the line with its title)
        List<PanelElement.Section> s = p == null ? List.of() : List.copyOf(p.sections);
        if (s.isEmpty()) return null;
        int bottom = s.getFirst().y() + p.ownHeight(p), at = first ? 0 : 1;
        for (int i = at; i < s.size(); i++) if (my >= (s.get(i).y() + (i + 1 < s.size() ? s.get(i + 1).y() : bottom)) / 2.0 - 2) at = i + 1;
        String words = at == 0 ? ", over " + HudCombine.name(s.getFirst().id()) : ", under " + HudCombine.name(s.get(at - 1).id());
        return new Spot(at, words, s.getFirst().x(), at < s.size() ? s.get(at).y() + 1 : bottom - 10, s.getFirst().w());
    }

    /// The HUD `id` as it's drawn in `box` here: the box's own one, or one beside it.
    private PanelElement drawnOf(MovableBoxWidget box, String id) {
        return id.equals(hudIds.get(box)) && box.element() instanceof PanelElement p ? p : HudCombine.part(id, true);
    }

    /// The part of `target`'s box the mouse is over: the HUD holding the ones there (its own, or one that's beside it).
    private String partUnderMouse(MovableBoxWidget target) {
        String id = hudIds.get(target);
        var window = minecraft.getWindow();
        double mx = minecraft.mouseHandler.getScaledXPos(window), my = minecraft.mouseHandler.getScaledYPos(window);
        for (String side : id == null ? List.<String>of() : HudCombine.besideOn(id)) {
            int[] at = spanOf(side);
            if (at == null) continue;
            PanelElement.Section s = HudCombine.part(side, true).sections.getFirst();
            if (mx >= s.x() - 4 && mx < s.x() + s.w() + 4 && my >= at[0] && my < at[1]) return side;
        }
        return id;
    }

    /// Whether the mouse is on the left half of `target` (the dragged HUD then goes on its left).
    private boolean leftHalf(MovableBoxWidget target) {
        var window = minecraft.getWindow();
        double mx = minecraft.mouseHandler.getScaledXPos(window);
        return mx < target.getX() + target.getWidth() / 2.0;
    }
    /// The HUD each drag box is (the ones that can be combined).
    private final Map<MovableBoxWidget, String> hudIds = new HashMap<>();

    /// The HUD box under the mouse, other than `dragged`, or null (any HUD, so a drop on one that can't take it can
    /// say why).
    private MovableBoxWidget boxUnderMouse(MovableBoxWidget dragged) {
        var window = minecraft.getWindow();
        double mx = minecraft.mouseHandler.getScaledXPos(window), my = minecraft.mouseHandler.getScaledYPos(window);
        for (var w : hudIds.keySet()) {
            if (w == dragged || !w.visible) continue;
            if (mx >= w.getX() && mx < w.getX() + w.getWidth() && my >= w.getY() && my < w.getY() + w.getHeight()) return w;
        }
        // the mouse slipped off: the box the dragged one's middle is over
        if (dragged != null) {
            double cx = dragged.getX() + dragged.getWidth() / 2.0, cy = dragged.getY() + dragged.getHeight() / 2.0;
            for (var w : hudIds.keySet()) {
                if (w == dragged || !w.visible) continue;
                if (cx >= w.getX() && cx < w.getX() + w.getWidth() && cy >= w.getY() && cy < w.getY() + w.getHeight()) return w;
            }
        }
        return null;
    }

    /// What a Shift-drop of `dragged` onto `target` would do: {host, member} to combine, or null with `why` set.
    private String[] combineFor(String dragged, String target, String[] why) {
        if (!dannypx.foe.screens.element.hud.HudCombine.combinable(dragged)) {
            why[0] = dannypx.foe.screens.element.hud.HudCombine.name(dragged) + " can't go inside another HUD";
            return null;
        }
        if (!dannypx.foe.screens.element.hud.HudCombine.combinable(target)) {
            why[0] = "HUDs can't go inside " + dannypx.foe.screens.element.hud.HudCombine.name(target);
            return null;
        }
        // dropped onto a HUD: it goes inside that one; when it already holds HUDs (the Timers), the one dropped on
        // goes inside it instead
        if (dannypx.foe.screens.element.hud.HudCombine.canCombine(target, dragged)) return new String[]{target, dragged};
        if (dannypx.foe.screens.element.hud.HudCombine.canCombine(dragged, target)) return new String[]{dragged, target};
        why[0] = "Both of these hold other HUDs";
        return null;
    }

    /// The box being dragged with Shift held, or null.
    private MovableBoxWidget shiftDragging() {
        if (!minecraft.hasShiftDown()) return null;
        return dragging != null && hudIds.containsKey(dragging) ? dragging : null;
    }

    /// The box being dragged with the left button, or null.
    private MovableBoxWidget dragging;
    /// It has moved since it was clicked.
    private boolean moved;

    /// A small button on a HUD in the mover (move a part up or down, two columns, split it off): where, what it shows,
    /// what it says when pointed at, and what it does.
    /// The buttons' pictures: a bright off-white (pure white fills don't show in every setup).
    static final int ICON = 0xFFEAEAEA;

    private record PartButton(int x, int y, String glyph, int colour, boolean on, String tip, Runnable action) {
        static final int SIZE = 11;

        boolean over(double mx, double my) {
            return mx >= x && mx < x + SIZE && my >= y && my < y + SIZE;
        }
    }

    private final List<PartButton> partButtons = new ArrayList<>();
    /// The box the buttons are on (kept while the mouse is on it or its buttons).
    private MovableBoxWidget buttonsOn;

    /// The buttons for the HUD box under the mouse: on each part's line (its own title for the top one) ▲ ▼ to change
    /// the order, ⫼ for two columns and ✕ to split it off.
    private void makePartButtons(int mouseX, int mouseY) {
        partButtons.clear();
        MovableBoxWidget box = null;
        if (dragging == null) {
            if (buttonsOn != null && hudIds.containsKey(buttonsOn) && (buttonsOn.isMouseOver(mouseX, mouseY) || nearButtons(buttonsOn, mouseX, mouseY)))
                box = buttonsOn;
            else if (!ink.over(card[0] - 2, card[1] - 2, card[2] + 4, card[3] + 4) && !ink.over(strip[0] - 2, strip[1] - 2, strip[2] + 4, strip[3] + 4) && !ink.over(list[0] - 2, list[1] - 2, list[2] + 4, list[3] + 4)) for (var w : hudIds.keySet()) if (w.isMouseOver(mouseX, mouseY)) { box = w; break; }
        }
        buttonsOn = box;
        if (box == null || !(box.element() instanceof PanelElement p)) return;
        String hostId = hudIds.get(box);
        if (!dannypx.foe.screens.element.hud.HudCombine.combinable(hostId)) return;
        List<String> members = HudCombine.membersOn(hostId), sides = HudCombine.besideOn(hostId);
        // one beside it: its own ✕, over its own column (and with others stacked there, one for each, and its order)
        for (String side : sides) {
            PanelElement part = HudCombine.part(side, true);
            if (part == null) continue;
            List<String> under = HudCombine.membersOn(side);
            for (PanelElement.Section s : List.copyOf(part.sections)) {
                String id = s.id();
                int at = under.indexOf(id);
                if (at < 0 && !id.equals(side)) continue;
                String name = HudCombine.name(id);
                List<PartButton> row = new ArrayList<>();
                if (at >= 0) row.add(new PartButton(0, 0, "up", ICON, false, "Move " + name + " up", () -> HudCombine.up(id)));
                if (at < under.size() - 1) row.add(new PartButton(0, 0, "down", ICON, false, "Move " + name + " down", () -> HudCombine.down(id)));
                row.add(outButton(id, 0, 0));
                int x = s.x() + s.w() - row.size() * (PartButton.SIZE + 1) + 1;
                int y = at < 0 ? Math.max(s.y(), box.getY() + 2) : s.y() + (s.h() - PartButton.SIZE) / 2;
                for (PartButton b : row) {
                    partButtons.add(new PartButton(x, y, b.glyph(), b.colour(), b.on(), b.tip(), b.action()));
                    x += PartButton.SIZE + 1;
                }
            }
        }
        for (PanelElement.Section s : List.copyOf(p.sections)) {
            String id = s.id();
            boolean top = id.equals(hostId);
            int idx = members.indexOf(id);
            if (!top && idx < 0) continue;
            String name = dannypx.foe.screens.element.hud.HudCombine.name(id);
            List<PartButton> row = new ArrayList<>();
            if (!top) row.add(new PartButton(0, 0, "up", ICON, false,
                    idx == 0 ? "Move " + name + " to the top" : "Move " + name + " up",
                    () -> dannypx.foe.screens.element.hud.HudCombine.up(id)));
            if (!members.isEmpty() && (top || idx < members.size() - 1)) row.add(new PartButton(0, 0, "down", ICON, false,
                    "Move " + name + " down", () -> dannypx.foe.screens.element.hud.HudCombine.down(id)));
            PanelElement self = top ? p : HudCombine.part(id, true);
            if (self != null && self.hasIcons() || PICTURED.contains(id)) {
                // one with pictures (Pet, Bait): narrow, its pictures in a row under its title, or wide, with them beside
                // its text. Never its lines in two columns: that made it very long. (Under another HUD it's always
                // narrow, and with no pictures now there's nothing to switch.)
                if (top && p.hasIcons()) {
                    boolean joined = !members.isEmpty(), narrow = HudLooks.narrow(id, joined) && !HudLooks.get(id).twoColumns;
                    boolean wide = !narrow;
                    row.add(new PartButton(0, 0, "cols", wide ? 0xFF6BE36B : ICON, wide,
                            wide ? name + ": make it narrow (pictures under its title)" : name + ": make it wide (pictures beside its text)",
                            () -> HudLooks.setNarrow(id, joined, wide)));
                } else if (HudLooks.get(id).twoColumns) {
                    row.add(new PartButton(0, 0, "cols", 0xFF6BE36B, true, name + ": back to one column", () -> {
                        HudLooks.edit(id).twoColumns = false;
                        HudLooks.save();
                    }));
                }
            } else {
                boolean two = dannypx.foe.handler.store.HudLooks.get(id).twoColumns;
                row.add(new PartButton(0, 0, "cols", two ? 0xFF6BE36B : ICON, two,
                        two ? name + ": back to one column" : name + ": two columns (for lots of short lines)",
                        () -> {
                            var look = dannypx.foe.handler.store.HudLooks.edit(id);
                            look.twoColumns = !look.twoColumns;
                            dannypx.foe.handler.store.HudLooks.save();
                        }));
            }
            // every HUD in the box can come out of it, the top one too
            if (!top || !members.isEmpty() || !sides.isEmpty()) row.add(outButton(id, 0, 0));
            // right-aligned on the part's line, inside the box
            int x = s.x() + s.w() - row.size() * (PartButton.SIZE + 1) + 1;
            int y = s.y() + (s.h() - PartButton.SIZE) / 2;
            if (top) y = Math.max(s.y(), box.getY() + 2);
            for (PartButton b : row) {
                partButtons.add(new PartButton(x, y, b.glyph(), b.colour(), b.on(), b.tip(), b.action()));
                x += PartButton.SIZE + 1;
            }
        }
    }

    /// The HUDs with pictures (also when they've none to show now: no pet, no bait).
    private static final java.util.Set<String> PICTURED = java.util.Set.of("PetPanelElement", "BaitPanelElement");

    private PartButton outButton(String id, int x, int y) {
        return new PartButton(x, y, "split", 0xFFFF6B6B, false, "Take " + HudCombine.name(id) + " out", () -> takeOut(List.of(id)));
    }

    //region Taking HUDs out of a joined box
    /// Takes these out of the box they're in, each to a clear spot: its own place when nothing's there, else the nearest
    /// one. The last is picked, so you see which box is its own now.
    private void takeOut(List<String> ids) {
        List<String> out = new ArrayList<>();
        partsOpen = false;
        for (String id : ids) {
            int[] was = null;
            for (var e : hudIds.entrySet()) if (HudCombine.box(e.getValue()).contains(id)) was = e.getKey().frame();
            if (!HudCombine.takeOut(id)) continue;
            out.add(HudCombine.name(id));
            clear(id, was, ids.size() > 1 ? List.of(strip, card) : List.of());
        }
        if (out.isEmpty()) return;
        say(out.size() == 1 ? out.getFirst() + " is on its own now: drag it where you want it" : "They're all on their own now: drag them where you want them", ChatFormatting.GREEN);
    }

    private void say(String text, ChatFormatting colour) {
        dropNote = Component.literal(text).withStyle(colour);
        dropNoteAt = net.minecraft.util.Util.getMillis();
    }

    /// A HUD that's just come out of a box (which was at `was`): off every other HUD, and picked.
    private void clear(String id, int[] was) {
        clear(id, was, List.of());
    }

    /// `also`: off these too (the bars, when there's more than one: they only make way for the one picked).
    private void clear(String id, int[] was, List<int[]> also) {
        dannypx.foe.handler.store.HudHold.settled(id);
        rebuildWidgets();
        MovableBoxWidget box = boxOf(id);
        if (box == null) return;
        // (the warnings are under Popups)
        if (kind(box.element()) != tab && kind(box.element()) == 1) {
            tab = 1;
            rebuildWidgets();
            box = boxOf(id);
            if (box == null) return;
        }
        List<int[]> others = new ArrayList<>(also);
        for (MovableBoxWidget o : boxesBottomToTop()) {
            if (o == box || !o.visible || kind(o.element()) == 1 || o.getWidth() <= 0) continue;
            int[] r = o.frame();
            // well apart from the box it came out of: right against it, it still looked like one box
            others.add(was != null && covered(r[0], r[1], r[2], r[3], was) > 0 ? new int[]{r[0] - 9, r[1] - 9, r[2] + 18, r[3] + 18} : r);
        }
        if (barStripHeight() > 0) others.add(new int[]{0, 0, width, barStripHeight()});
        int[] f = box.frame(), to = clearSpot(f, was == null ? f : was, others, width, height);
        if (to[0] != f[0] || to[1] != f[1]) {
            int zone = zone(box);
            box.placeAt(box.getX() + to[0] - f[0], box.getY() + to[1] - f[1], box.element().alignment);
            settle(box, zone);
        }
        box.raise();
        pick(box);
    }

    private MovableBoxWidget boxOf(String id) {
        for (var e : hudIds.entrySet()) if (e.getValue().equals(id)) return e.getKey();
        return null;
    }

    /// Where a box goes to be off all `others`: where it is when it's clear there, else the nearest clear spot to `near`
    /// (the one that covers the least when there's none). No Minecraft in it, for tests.
    static int[] clearSpot(int[] box, int[] near, List<int[]> others, int sw, int sh) {
        if (box[0] >= 0 && box[1] >= 0 && box[0] + box[2] <= sw && box[1] + box[3] <= sh && over(box[0], box[1], box, others, 0) == 0) return new int[]{box[0], box[1]};
        int[] best = {box[0], box[1]};
        long least = Long.MAX_VALUE;
        double nearest = Double.MAX_VALUE;
        for (int y = 2; y + box[3] <= sh - 2; y += 2) for (int x = 2; x + box[2] <= sw - 2; x += 2) {
            long covers = over(x, y, box, others, 3);
            if (covers > least) continue;
            // how far apart the two are, then how far off being in line
            int gapX = Math.max(0, Math.max(near[0] - x - box[2], x - near[0] - near[2])), gapY = Math.max(0, Math.max(near[1] - y - box[3], y - near[1] - near[3]));
            double far = Math.hypot(gapX, gapY) + (Math.min(Math.abs(x - near[0]), Math.abs(x + box[2] - near[0] - near[2])) + Math.min(Math.abs(y - near[1]), Math.abs(y + box[3] - near[1] - near[3]))) * 0.1;
            if (covers == least && far >= nearest) continue;
            least = covers;
            nearest = far;
            best = new int[]{x, y};
        }
        return best;
    }

    private static long over(int x, int y, int[] box, List<int[]> others, int room) {
        long n = 0;
        for (int[] o : others) n += covered(x - room, y - room, box[2] + 2 * room, box[3] + 2 * room, o);
        return n;
    }

    /// The HUD Editor's "Take out": the same, without this being open.
    static void takeOut(Screen from, String id) {
        MoveElementScreen s = new MoveElementScreen(from);
        s.init(from.width, from.height);
        s.takeOut(List.of(id));
    }

    /// The parts of the box picked, to take one out (or all of them), over the button that opened it.
    private boolean partsOpen = false;
    private int partsX;

    private void drawParts(GuiGraphicsExtractor g, MovableBoxWidget box, int first, int last) {
        String id = box == null ? null : hudIds.get(box);
        List<String> parts = id == null ? List.of() : HudCombine.box(id);
        if (!partsOpen || parts.size() < 3) { partsOpen = false; return; }
        String top = "Take one out of the box:", all = "Split them all";
        int w = Math.max(this.font.width(top), this.font.width(all)) + 18;
        for (String p : parts) w = Math.max(w, this.font.width(HudCombine.name(p)) + 38);
        int h = 21 + (parts.size() + 1) * 17 + 8, x = Math.max(4, Math.min(width - w - 4, partsX - w / 2)), y = first - h - GAP >= 4 ? first - h - GAP : last + GAP;
        list = new int[]{x, y, w, h};
        HudInk.window(g, x, y, w, h);
        ink.text(top, x + 9, y + 8, HudInk.SOFT);
        int ry = y + 21;
        for (String p : parts) {
            boolean o = ink.hot(x + 4, ry, w - 8, 17, null, () -> takeOut(List.of(p)));
            if (o) g.fill(x + 4, ry, x + w - 4, ry + 17, 0xFF172C45);
            for (int i = 0; i < 5; i++) {
                g.fill(x + 11 + i, ry + 6 + i, x + 12 + i, ry + 7 + i, 0xFFFF6B6B);
                g.fill(x + 15 - i, ry + 6 + i, x + 16 - i, ry + 7 + i, 0xFFFF6B6B);
            }
            ink.text(HudCombine.name(p), x + 24, ry + 5, o ? HudInk.WHITE : HudInk.TEXT);
            ry += 17;
        }
        g.fill(x + 9, ry + 2, x + w - 9, ry + 3, FoeSettingsScreen.RULE);
        boolean o = ink.hot(x + 4, ry + 5, w - 8, 17, null, () -> takeOut(parts.subList(1, parts.size())));
        if (o) g.fill(x + 4, ry + 5, x + w - 4, ry + 22, 0xFF172C45);
        ink.text(all, x + 9, ry + 10, o ? HudInk.WHITE : HudInk.TEXT);
    }
    //endregion

    private boolean nearButtons(MovableBoxWidget box, double mx, double my) {
        for (PartButton b : partButtons) if (b.over(mx, my)) return true;
        return false;
    }

    private void renderPartButtons(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        makePartButtons(mouseX, mouseY);
        if (partButtons.isEmpty()) return;
        g.nextStratum();
        for (PartButton b : partButtons) {
            boolean hot = b.over(mouseX, mouseY);
            int s = PartButton.SIZE;
            drawPartButton(g, this.font, b.x(), b.y(), b.glyph(), b.colour(), b.on(), hot);
            if (hot) g.setTooltipForNextFrame(this.font, Component.literal(b.tip()), mouseX, mouseY);
        }
    }

    /// One part button: a dark square with an edge (green when it's on, white when pointed at) and its picture,
    /// drawn in pixels (a server's font can draw ▲ ▼ as something else).
    static void drawPartButton(GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, int x, int y, String glyph, int colour, boolean on, boolean hot) {
        int s = PartButton.SIZE;
        int edge = hot ? 0xFFF2F2F2 : on ? 0xFF6BE36B : 0xFFA8B4C0;
        g.fill(x, y, x + s, y + s, hot ? 0xF8505A60 : 0xF8181C20);
        g.fill(x, y, x + s, y + 1, edge);
        g.fill(x, y + s - 1, x + s, y + s, edge);
        g.fill(x, y + 1, x + 1, y + s - 1, edge);
        g.fill(x + s - 1, y + 1, x + s, y + s - 1, edge);
        int c = (colour & 0xFFFFFF) == 0xFFFFFF ? ICON : colour | 0xFF000000;
        switch (glyph) {
            case "up" -> {
                // an arrow, point up: the head, then its stem
                for (int i = 0; i < 3; i++) g.fill(x + 5 - i, y + 2 + i, x + 6 + i, y + 3 + i, c);
                g.fill(x + 5, y + 5, x + 6, y + 9, c);
            }
            case "down" -> {
                g.fill(x + 5, y + 2, x + 6, y + 6, c);
                for (int i = 0; i < 3; i++) g.fill(x + 5 - i, y + 8 - i, x + 6 + i, y + 9 - i, c);
            }
            case "cols" -> {
                g.fill(x + 3, y + 3, x + 5, y + s - 3, c);
                g.fill(x + s - 5, y + 3, x + s - 3, y + s - 3, c);
            }
            case "beside" -> {
                // lines of text on the left, a picture on the right
                g.fill(x + 2, y + 3, x + 5, y + 4, c);
                g.fill(x + 2, y + 5, x + 5, y + 6, c);
                g.fill(x + 2, y + 7, x + 5, y + 8, c);
                g.fill(x + 6, y + 3, x + 9, y + 4, c);
                g.fill(x + 6, y + 7, x + 9, y + 8, c);
                g.fill(x + 6, y + 4, x + 7, y + 7, c);
                g.fill(x + 8, y + 4, x + 9, y + 7, c);
            }
            case "split" -> {
                for (int i = 0; i < 5; i++) {
                    g.fill(x + 3 + i, y + 3 + i, x + 4 + i, y + 4 + i, c);
                    g.fill(x + s - 4 - i, y + 3 + i, x + s - 3 - i, y + 4 + i, c);
                }
            }
            default -> g.text(font, glyph, x + (s - font.width(glyph)) / 2 + 1, y + 2, c, false);
        }
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubled) {
        before = snapshot();
        if (event.button() == 1) {
            if (ink.click(event.x(), event.y())) return true;
            if (inside(card, event) || inside(list, event)) return true;
            if (inside(strip, event)) {
                stripGrab = new double[]{event.x() - strip[0], event.y() - strip[1]};
                return true;
            }
            for (PartButton b : partButtons) {
                if (b.over(event.x(), event.y())) {
                    b.action().run();
                    minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                    partButtons.clear();
                    rebuildWidgets();
                    return true;
                }
            }
        }
        // on HUD boxes (and nothing else): the one drawn on top takes the click, and a left click raises it
        MovableBoxWidget top = null;
        boolean otherUnder = false;
        for (var c : children()) {
            if (c instanceof MovableBoxWidget w) { if (w.visible && w.isMouseOver(event.x(), event.y())) top = w; }
            else if (c.isMouseOver(event.x(), event.y())) otherUnder = true;
        }
        if (top != null && !otherUnder) {
            List<MovableBoxWidget> order = boxesBottomToTop();
            for (MovableBoxWidget w : order) if (w.visible && w.isMouseOver(event.x(), event.y())) top = w;
            if (event.button() == 1) {
                top.raise();
                pick(top);
            }
            if (top.mouseClicked(event, doubled)) {
                setFocused(top);
                if (event.button() == 1) setDragging(true);
                dragging = event.button() == 1 ? top : null;
                zoneBefore = zone(top);
                pressed = new double[]{event.x(), event.y()};
                moved = false;
                return true;
            }
        }
        if (event.button() == 1) pick(null);
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        if (dragging != null) dragging.still = !moved;
        boolean r = ink.letGo() | super.mouseReleased(event);
        // (a click that didn't move it changed nothing)
        if (dragging != null && !moved) before = null;
        if (dragging != null && moved && !minecraft.hasShiftDown() && !minecraft.hasControlDown()) settle(dragging, zoneBefore);
        dragging = null;
        stripGrab = null;
        remember();
        return r;
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double dx, double dy) {
        if (ink.drag(event.x())) return true;
        if (stripGrab != null) {
            stripAt = new float[]{(float) ((event.x() - stripGrab[0] + strip[2] / 2.0) / width), (float) ((event.y() - stripGrab[1]) / height)};
            return true;
        }
        if (dragging != null && !moved) {
            // a click with a little wobble isn't a drag: picking a HUD never nudges it
            double x = event.x() - pressed[0], y = event.y() - pressed[1];
            if (Math.abs(x) < 4 && Math.abs(y) < 4) return true;
            moved = true;
            sidewaysOpen = partsOpen = false;
            return super.mouseDragged(event, x, y);
        }
        return super.mouseDragged(event, dx, dy);
    }

    private static boolean inside(int[] r, net.minecraft.client.input.MouseButtonEvent e) {
        return e.x() >= r[0] - 2 && e.x() < r[0] + r[2] + 2 && e.y() >= r[1] - 2 && e.y() < r[1] + r[3] + 2;
    }

    //region Undo: the layout as it was before each change
    private final java.util.ArrayDeque<com.google.gson.JsonObject> undo = new java.util.ArrayDeque<>();
    private com.google.gson.JsonObject before;

    /// Keeps the layout from before the last click, if it changed it.
    private void remember() {
        if (before == null) return;
        if (!before.equals(snapshot())) keep(before);
        before = null;
    }

    /// The layout now, and which way each HUD widens.
    private com.google.gson.JsonObject snapshot() {
        com.google.gson.JsonObject out = dannypx.foe.handler.store.SetupShare.layoutSnapshot();
        for (PanelElement p : panelsOnce()) {
            var w = new com.google.gson.JsonArray();
            HudLooks.Look l = HudLooks.get(p.lookId());
            w.add(l.widens == null ? "AUTO" : l.widens);
            w.add(l.side == null ? "" : l.side);
            // (and what its || button changes)
            w.add(l.twoColumns);
            w.add(l.iconsBeside);
            w.add(l.iconsAbove);
            out.add(p.lookId(), w);
        }
        out.add("customs", customSnapshot());
        return out;
    }

    private void keep(com.google.gson.JsonObject was) {
        undo.push(was);
        while (undo.size() > 40) undo.removeLast();
    }

    /// When it was last sized with the wheel or moved with the keys: a run of those is one change.
    private long steppedAt;

    private void beforeStep() {
        long now = net.minecraft.util.Util.getMillis();
        if (now - steppedAt > 900) keep(snapshot());
        steppedAt = now;
    }

    private void undo() {
        before = null;
        if (undo.isEmpty()) return;
        com.google.gson.JsonObject was = undo.pop();
        dannypx.foe.handler.store.SetupShare.putLayout(was);
        putCustoms(was.getAsJsonObject("customs"));
        // and which way each HUD widens
        for (PanelElement p : panelsOnce()) {
            var w = was.getAsJsonArray(p.lookId());
            HudLooks.Look now = HudLooks.get(p.lookId());
            if (w == null || w.get(0).getAsString().equals(now.widens == null ? "AUTO" : now.widens) && w.get(1).getAsString().equals(now.side == null ? "" : now.side)
                    && w.get(2).getAsBoolean() == now.twoColumns && w.get(3).getAsBoolean() == now.iconsBeside && w.get(4).getAsBoolean() == now.iconsAbove) continue;
            HudLooks.Look l = HudLooks.edit(p.lookId());
            l.widens = w.get(0).getAsString();
            l.side = w.get(1).getAsString();
            l.twoColumns = w.get(2).getAsBoolean();
            l.iconsBeside = w.get(3).getAsBoolean();
            l.iconsAbove = w.get(4).getAsBoolean();
            HudLooks.save();
        }
        steppedAt = 0;
        rebuildWidgets();
    }
    //endregion

    //region What's picked, and which boxes are being moved
    /// 0 the HUDs, 1 the popups, 2 the bars.
    private int tab = 0;
    /// Lining up with other HUDs while you drag: off until you switch it on.
    private static boolean snap = false;
    /// The box picked, by its key (the boxes are made anew after each change), or its look's name to pick at the start.
    private String picked, pickId;
    private final Map<MovableBoxWidget, ValidatedBoolean> shows = new HashMap<>();

    private static int kind(Element e) {
        if (e instanceof CatchPopupElement || e instanceof PetPopupElement || e instanceof CatchRingElement || e instanceof NotifierElement
                || e instanceof GearWarningPanelElement || e instanceof InventoryWarningPanelElement) return 1;
        if (e instanceof EquipmentBarMoveElement || e instanceof GameHotbarElement || e instanceof FoeRBarElement || e instanceof FoeRGroupElement) return 2;
        return 0;
    }

    /// The boxes of this tab can be moved; the popups are only there in theirs (they'd cover the middle of the screen).
    private void sort() {
        for (MovableBoxWidget w : boxesBottomToTop()) {
            int k = kind(w.element());
            w.visible = k != 1 || tab == 1;
            w.active = k == tab;
            if (pickId != null && pickId.equals(hudIds.get(w))) picked = MovableBoxWidget.keyOf(w.element());
            w.picked = MovableBoxWidget.keyOf(w.element()).equals(picked);
            w.others = !snap ? null : () -> {
                List<int[]> out = new ArrayList<>();
                for (MovableBoxWidget o : boxesBottomToTop()) if (o != w && o.visible && o.getWidth() > 0) out.add(o.frame());
                return out;
            };
        }
        pickId = null;
    }

    private void pick(MovableBoxWidget w) {
        if (w == null || !MovableBoxWidget.keyOf(w.element()).equals(picked)) sidewaysOpen = partsOpen = false;
        picked = w == null ? null : MovableBoxWidget.keyOf(w.element());
        for (MovableBoxWidget o : boxesBottomToTop()) o.picked = o == w;
    }

    private MovableBoxWidget pickedBox() {
        for (MovableBoxWidget w : boxesBottomToTop()) if (w.picked && w.active && w.visible) return w;
        return null;
    }

    private void tab(int t) {
        tab = t;
        listOpen = false;
        pick(null);
        rebuildWidgets();
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent e) {
        if (e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_Z && minecraft.hasControlDown()) {
            undo();
            return true;
        }
        int dx = e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_LEFT ? -1 : e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_RIGHT ? 1 : 0;
        int dy = e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_UP ? -1 : e.key() == dannypx.foe.compat.GLFW.GLFW_KEY_DOWN ? 1 : 0;
        if (dx != 0 || dy != 0) {
            MovableBoxWidget w = pickedBox();
            if (w != null && dragging == null) {
                beforeStep();
                int by = minecraft.hasShiftDown() ? 10 : 1;
                int zone = zone(w);
                w.placeAt(w.getX() + dx * by, w.getY() + dy * by, w.element().alignment);
                settle(w, zone);
            }
            return true;
        }
        return super.keyPressed(e);
    }
    //endregion

    //region The bar, the picked HUD's bar over it, and the list
    private final HudInk ink = new HudInk();
    /// Where each is (x, y, width, height); far away when it isn't there.
    private static final int[] AWAY = {-9999, -9999, 0, 0};
    private int[] strip = AWAY, list = AWAY, card = AWAY;
    /// Where the bar has been dragged to: its middle across and its top (0-1 of the screen).
    private static float[] stripAt = null;
    private double[] stripGrab;
    private boolean listOpen = false;
    /// Said until a HUD has been picked or dragged once.
    private static boolean knowsHow = false;

    private static final int BAR = HudInk.BAR, GAP = 6;

    private void drawTools(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        MovableBoxWidget box = pickedBox();
        int cx = stripAt == null ? width / 2 : Math.round(stripAt[0] * width);
        int y = barTop(box);
        if (dragging != null && moved) {
            // nothing in the way of what you're dragging, but for what else can be done with it
            strip = list = card = AWAY;
            knowsHow = true;
            if (hudIds.containsKey(dragging) && !minecraft.hasShiftDown() && !minecraft.hasControlDown())
                HudInk.tag(g, say("Hold ", "Shift", " to put it inside another HUD, ", "Ctrl", " to join them side by side"), width / 2, height - 78, width);
            return;
        }
        g.nextStratum();
        if (box != null) knowsHow = true;
        int over = y - BAR - GAP >= 4 ? y - BAR - GAP : y + BAR + GAP;
        card = box == null ? AWAY : ink.bar(pickedGroups(box, over + HudInk.IN), cx, over, width);
        strip = ink.bar(mainGroups(y + HudInk.IN), cx, y, width);
        int first = Math.min(strip[1], box == null ? strip[1] : card[1]), last = Math.max(strip[1], box == null ? strip[1] : card[1]) + BAR;
        drawList(g, cx, first, last);
        if (!listOpen) drawSideways(g, box, first, last);
        if (!listOpen && !sidewaysOpen) drawParts(g, box, first, last);
        String hint = ink.hint;
        if (hint == null && box == null && !listOpen && !knowsHow && tab == 0) hint = "Drag a HUD to move it, or click it to change it";
        if (hint == null && tab == 2 && mouseY < barStripHeight()) hint = "Scroll to size the top bar";
        if (hint != null) {
            // clear of the list too, when it's open
            int top = list == AWAY ? first : Math.min(first, list[1]);
            HudInk.tag(g, Component.literal(hint), cx, top - 20 >= 2 ? top - 20 : Math.max(last, list[1] + list[3]) + 5, width);
        }
    }

    /// "Hold Shift to ...": the keys white, the rest grey.
    private static Component say(String... parts) {
        var out = Component.empty();
        for (int i = 0; i < parts.length; i++) out.append(Component.literal(parts[i]).withStyle(i % 2 == 0 ? ChatFormatting.RESET : ChatFormatting.WHITE));
        return out;
    }

    /// Kept while a size is being dragged, so the bar doesn't jump under the mouse.
    private int heldTop = -1;

    /// The bar's top: where it was dragged to, else near the bottom, or higher when the HUD picked is there.
    private int barTop(MovableBoxWidget box) {
        if (stripAt != null) return Math.max(4, Math.min(height - BAR - 4, Math.round(stripAt[1] * height)));
        if (ink.dragging() && heldTop >= 0) return heldTop;
        int usual = height - 64 - BAR, top = usual;
        if (box != null) {
            int w = HudInk.barWidth(pickedGroups(box, 0));
            for (int y = usual; y >= 40; y -= 6) if (covered(width / 2 - w / 2 - 4, y - BAR - GAP - 4, w + 8, 2 * BAR + GAP + 8, box.frame()) == 0) { top = y; break; }
        }
        return heldTop = top;
    }

    private List<HudInk.Group> mainGroups(int ty) {
        List<HudInk.Group> out = new ArrayList<>();
        out.add(ink.buttons(ty, new String[]{"HUDs", "Popups", "Bars"}, tab, new String[]{"Your HUDs", "What pops up: catches, pets and warnings", "The hotbar and equipment bar"},
                new Runnable[]{() -> tab(0), () -> tab(1), () -> tab(2)}, i -> false));
        int sw = this.font.width("Snap");
        out.add(new HudInk.Group(sw + 6 + 24, x -> {
            Runnable flip = () -> { snap = !snap; sort(); };
            boolean o = ink.hot(x, ty, sw + 6, HudInk.H, "Line up with other HUDs as you drag", flip);
            ink.text("Snap", x, ty + 5, o ? HudInk.WHITE : HudInk.TEXT);
            ink.toggle(x + sw + 6, ty + 2, snap, "mover:snap", "Line up with other HUDs as you drag", flip);
        }));
        out.add(ink.buttons(ty, new String[]{"Undo", "Show / hide", "Presets"}, listOpen ? 1 : -1,
                new String[]{undo.isEmpty() ? "Nothing to undo yet" : "Take back the last change (Ctrl + Z)", "Turn HUDs on or off", "Save this layout, or switch to another"},
                new Runnable[]{this::undo, () -> { listOpen = !listOpen; sidewaysOpen = partsOpen = false; }, () -> minecraft.gui.setScreen(new HudPresetsScreen(this))}, i -> i == 0 && undo.isEmpty()));
        out.add(ink.done(ty, this::onClose));
        // (a very small window: Done stays on the screen, Snap goes)
        if (HudInk.barWidth(out) > width - 8) out.remove(1);
        return out;
    }

    /// The HUD picked: its size, which way it grows, and where the rest of it is.
    private List<HudInk.Group> pickedGroups(MovableBoxWidget box, int ty) {
        List<HudInk.Group> out = pickedGroups(box, ty, 0);
        for (int less = 1; less <= 3 && HudInk.barWidth(out) > width - 8; less++) out = pickedGroups(box, ty, less);
        return out;
    }

    /// `less`, for a small screen: 1 without the words before the controls, 2 with a shorter name too, 3 without its name.
    private List<HudInk.Group> pickedGroups(MovableBoxWidget box, int ty, int less) {
        boolean tight = less > 0;
        List<HudInk.Group> out = new ArrayList<>();
        String id = hudIds.get(box);
        String name = less < 2 || id == null ? title(box) : HudCombine.name(id) + (HudCombine.box(id).size() > 1 ? " + " + (HudCombine.box(id).size() - 1) : "");
        if (less < 3) out.add(new HudInk.Group(this.font.width(StudioScreen.bold(name)) + 4, x -> ink.g.text(this.font, StudioScreen.bold(name), x + 4, ty + 5, HudInk.TITLE, false)));
        ValidatedFloat scale = scales.get(box);
        if (scale != null) {
            float[] r = range(scale);
            int lw = tight ? 4 : this.font.width("Size") + 9, sw = tight ? 56 : 100;
            out.add(new HudInk.Group(lw + sw, x -> {
                if (!tight) ink.text("Size", x, ty + 5, HudInk.SOFT);
                ink.slider(x + lw, ty + 4, sw, 0, 100, percent(scale), "%", "Or scroll over it", v -> {
                    Runnable first = beforeResize.get(box);
                    if (first != null) first.run();
                    float to = Math.round((r[0] + (r[1] - r[0]) * v / 100f) * 100f) / 100f;
                    if (to != scale.get()) resize(scale, to - scale.get());
                });
            }));
        }
        Alignment a = box.element().alignment;
        List<Alignment> across = new ArrayList<>(), updown = new ArrayList<>();
        for (Alignment b : box.anchors()) {
            if (up(b) == up(a) && middle(b) == middle(a)) across.add(b);
            if (side(b) == side(a) && !middle(b)) updown.add(b);
        }
        across.sort(java.util.Comparator.comparingInt(MoveElementScreen::side));
        updown.sort(java.util.Comparator.comparing(MoveElementScreen::up));
        if (updown.size() > 1) {
            int lw = tight ? 0 : this.font.width("Grows") + 6;
            HudInk.Group ways = ink.buttons(ty, new String[]{"Down", "Up"}, up(a) ? 1 : 0,
                    new String[]{"New lines go under it: its top stays put", "New lines push it up: its bottom stays put"},
                    new Runnable[]{() -> turn(box, updown.get(0)), () -> turn(box, updown.get(1))}, i -> false);
            out.add(new HudInk.Group(lw + ways.w(), x -> {
                if (!tight) ink.text("Grows", x, ty + 5, HudInk.SOFT);
                ways.draw().accept(x + lw);
            }));
        }
        if (across.size() > 1) {
            boolean auto = id != null && isAuto(id);
            String now = (tight ? "" : "Sideways: ") + (auto ? "Auto" : WIDENS[side(a)]);
            HudInk.Group open = ink.buttons(ty, new String[]{now}, sidewaysOpen ? 0 : -1, new String[]{"Where it makes room for a longer line"},
                    new Runnable[]{() -> { sidewaysOpen = !sidewaysOpen; listOpen = partsOpen = false; }}, i -> false);
            out.add(new HudInk.Group(open.w(), x -> {
                sidewaysX = x + open.w() / 2;
                open.draw().accept(x);
            }));
        }
        // more than one HUD in this box: the way to take them apart
        List<String> parts = id == null ? List.of() : HudCombine.box(id);
        if (parts.size() > 1) {
            boolean two = parts.size() == 2;
            HudInk.Group apart = ink.buttons(ty, new String[]{"Split"}, partsOpen ? 0 : -1,
                    new String[]{two ? "Take " + HudCombine.name(parts.get(1)) + " out of this box" : "Take HUDs out of this box"},
                    new Runnable[]{() -> { if (two) takeOut(List.of(parts.get(1))); else { partsOpen = !partsOpen; listOpen = sidewaysOpen = false; } }}, i -> false);
            out.add(new HudInk.Group(apart.w(), x -> {
                partsX = x + apart.w() / 2;
                apart.draw().accept(x);
            }));
        }
        ValidatedBoolean show = shows.get(box);
        List<String> does = new ArrayList<>(), tips = new ArrayList<>();
        List<Runnable> run = new ArrayList<>();
        if (id != null && panelsOnce().stream().anyMatch(p -> p.lookId().equals(id))) { does.add("Look"); tips.add("Its colors, lines and title"); run.add(() -> look(id)); }
        does.add("Settings"); tips.add("What it shows"); run.add(box::openConfig);
        if (show != null) { does.add("Hide"); tips.add("Turn it off (Show / hide brings it back)"); run.add(() -> { if (id != null && HudEditorScreen.showSetting(id) != null) flip(id, false); else flip(show); }); }
        Runnable hide = hides.get(box);
        if (hide != null) { does.add("Hide"); tips.add("Turn it off (Show / hide brings it back)"); run.add(hide); }
        out.add(ink.buttons(ty, does.toArray(new String[0]), -1, tips.toArray(new String[0]), run.toArray(new Runnable[0]), i -> false));
        return out;
    }

    //region Which way it widens: by where it's dropped, or as you pick
    private static final String[] WIDENS = {"Right", "Both ways", "Left"}, WIDENS_KEY = {"RIGHT", "BOTH", "LEFT"};
    private boolean sidewaysOpen = false;
    /// The middle of the button that opens it, and the part of the screen the HUD being dragged came from.
    private int sidewaysX, zoneBefore;
    /// Where the mouse went down on the HUD.
    private double[] pressed = {0, 0};

    private static boolean isAuto(String id) {
        return HudLooks.auto(id);
    }

    /// The part of the screen it's on: 0 the left, 1 the middle, 2 the right.
    private int zone(MovableBoxWidget box) {
        int[] f = box.frame();
        return zone(f[0], f[2], width);
    }

    /// Package-private for tests: near the middle line counts as the middle.
    static int zone(int x, int w, int screen) {
        float off = x + w / 2f - screen / 2f;
        return Math.abs(off) <= Math.max(6, screen * 0.03f) ? 1 : off < 0 ? 0 : 2;
    }

    /// Package-private for tests: the side a HUD there stays put by (0 its left, 1 its middle, 2 its right): the side of
    /// the screen it's on, or the hotbar's when it's right beside that (so it never grows over it).
    static int hold(int x, int y, int w, int h, int screenW, int screenH) {
        int bar = screenW / 2 - 91, end = screenW / 2 + 91;
        if (y + h > screenH - 40) {
            if (x + w <= bar + 4 && x + w >= bar - 34) return 2;
            if (x >= end - 4 && x <= end + 34) return 0;
        }
        return zone(x, w, screenW);
    }

    /// After a HUD was moved: on Auto, it's held by the side it's on now.
    private void settle(MovableBoxWidget box, int zoneBefore) {
        String id = hudIds.get(box);
        if (id == null || !(box.element() instanceof PanelElement)) return;
        dannypx.foe.handler.store.HudHold.settled(id);
        // at the top of the screen it's held by its top, at the bottom by its bottom: it has nowhere to grow there
        List<int[]> others = new ArrayList<>();
        for (MovableBoxWidget o : hudIds.keySet()) if (o != box && o.visible && o.getWidth() > 0) others.add(new int[]{o.getX(), o.getY(), o.getWidth(), o.getHeight()});
        Alignment held = dannypx.foe.handler.store.HudHold.better(new int[]{box.getX(), box.getY(), box.getWidth(), box.getHeight()}, box.element().alignment, width, height, others, false);
        if (held != box.element().alignment && box.anchors().contains(held)) box.placeAt(box.getX(), box.getY(), held);
        if (!isAuto(id)) return;
        int[] f = box.frame();
        hold(box, id, hold(f[0], f[1], f[2], f[3], width, height), zone(box) != zoneBefore);
    }

    /// Holds it by a side, just where it is. Its lines and pictures only change sides with it when it went to another
    /// part of the screen (`mirror`).
    private void hold(MovableBoxWidget box, String id, int by, boolean mirror) {
        Alignment a = box.element().alignment, to = null;
        for (Alignment b : box.anchors()) if (up(b) == up(a) && middle(b) == middle(a) && side(b) == by) to = b;
        if (to == null) return;
        if (id != null && box.element() instanceof PanelElement) {
            boolean shown = HudLooks.get(id).onRight(side(a) == 2);
            String keep = mirror || shown == (by == 2) ? "" : shown ? "RIGHT" : "LEFT";
            if (!keep.equals(HudLooks.get(id).side)) {
                HudLooks.edit(id).side = keep;
                HudLooks.save();
            }
        }
        if (to != a) box.placeAt(box.getX(), box.getY(), to);
    }

    private void widen(MovableBoxWidget box, String id, int pick) {
        if (id != null) {
            dannypx.foe.handler.store.HudHold.settled(id);
            HudLooks.edit(id).widens = pick < 0 ? "AUTO" : WIDENS_KEY[pick];
            HudLooks.save();
        }
        int[] f = box.frame();
        hold(box, id, pick < 0 ? hold(f[0], f[1], f[2], f[3], width, height) : pick, false);
    }

    /// The choices, each with a little picture and what it does.
    private void drawSideways(GuiGraphicsExtractor g, MovableBoxWidget box, int first, int last) {
        if (!sidewaysOpen || box == null) return;
        String id = hudIds.get(box);
        Alignment a = box.element().alignment;
        boolean auto = id != null && isAuto(id);
        List<Integer> picks = new ArrayList<>();
        if (id != null) picks.add(-1);
        for (int i = 0; i < 3; i++) for (Alignment b : box.anchors()) if (up(b) == up(a) && middle(b) == middle(a) && side(b) == i) { picks.add(i); break; }
        if (picks.size() < 2) return;
        String[] what = {"Its left side stays put", "Its middle stays put", "Its right side stays put"};
        String autoSays = "By the side of the screen you drop it on", top = "When a line gets longer, make room:";
        int w = Math.max(this.font.width(top), 44 + this.font.width(autoSays)) + 18, h = 22 + picks.size() * 24 + 4;
        int x = Math.max(4, Math.min(width - w - 4, sidewaysX - w / 2)), y = first - h - GAP >= 4 ? first - h - GAP : last + GAP;
        list = new int[]{x, y, w, h};
        HudInk.window(g, x, y, w, h);
        ink.text(top, x + 9, y + 8, HudInk.SOFT);
        for (int i = 0; i < picks.size(); i++) {
            int p = picks.get(i), ry = y + 22 + i * 24;
            boolean on = p < 0 ? auto : !auto && side(a) == p;
            boolean o = ink.hot(x + 4, ry, w - 8, 23, null, () -> widen(box, id, p));
            if (on || o) g.fill(x + 4, ry, x + w - 4, ry + 23, on ? 0xFF164A73 : 0xFF172C45);
            if (on) g.fill(x + 4, ry, x + 6, ry + 23, 0xFF3FA9F5);
            // the box, and the room it takes: on Auto, as it is for this HUD now
            int way = p < 0 ? auto ? side(a) : -1 : p, bx = x + 12, by = ry + 6;
            int body = way == 0 ? bx : way == 2 ? bx + 12 : bx + 6;
            if (way != 2) for (int k = body + 14; k < (way == 0 ? bx + 26 : bx + 25); k += 2) g.fill(k, by + 1, k + 1, by + 10, 0xFF7CC8FF);
            if (way != 0) for (int k = body - 2; k >= (way == 2 ? bx + 1 : bx + 1); k -= 2) g.fill(k, by + 1, k + 1, by + 10, 0xFF7CC8FF);
            g.fill(body, by, body + 13, by + 11, on ? 0xFFE8F4FF : 0xFFA9BCD0);
            g.fill(body + 2, by + 3, body + 11, by + 4, 0xFF27405C);
            g.fill(body + 2, by + 6, body + 8, by + 7, 0xFF27405C);
            ink.text(p < 0 ? "Auto" : WIDENS[p], x + 46, ry + 3, on || o ? HudInk.WHITE : HudInk.TEXT);
            ink.text(p < 0 ? autoSays : what[p], x + 46, ry + 13, HudInk.SOFT);
        }
    }
    //endregion

    /// What the box is called: with the HUDs joined to it, as they move with it.
    private String title(MovableBoxWidget box) {
        String name = box.element().message == null ? "HUD" : hides.containsKey(box) ? CustomHudElement.shortName(box.element().message.getString())
                : HudEditorScreen.nameOf(box.element().message.getString().replaceFirst(" Element$", ""));
        String id = hudIds.get(box);
        if (id != null) {
            List<String> with = new ArrayList<>(HudCombine.box(id));
            with.removeFirst();
            if (with.size() == 1) name += " + " + HudCombine.name(with.getFirst());
            else if (with.size() > 1) name += " + " + with.size();
        }
        return this.font.width(name) <= 110 ? name : this.font.plainSubstrByWidth(name, 104).stripTrailing() + "...";
    }

    /// What pops up and isn't a panel, with its switch: only what this HUD Style shows.
    private record Pop(String name, ValidatedBoolean show) {}

    private static List<Pop> pops() {
        var c = Configs.hudConfig;
        List<Pop> out = new ArrayList<>();
        out.add(new Pop("Notifications", c.showNotifierElement));
        if (dannypx.foe.handler.store.HudStylePopups.fishFloats()) out.add(new Pop("Catch popup", c.showCatchPopup));
        if (dannypx.foe.handler.store.HudStylePopups.petFloats()) out.add(new Pop("Pet popup", c.showPetPopup));
        out.add(new Pop("Catch Ring", c.catchRingOn));
        return out;
    }

    private void drawList(GuiGraphicsExtractor g, int cx, int first, int last) {
        list = AWAY;
        if (!listOpen) return;
        List<PanelElement> all = new ArrayList<>();
        for (PanelElement p : panelsOnce()) if (HudEditorScreen.showSetting(p.lookId()) != null) all.add(p);
        List<Pop> pops = pops();
        List<Custom> customs = customs();
        int count = all.size() + pops.size() + customs.size(), cols = 3, col = Math.max(126, Math.min(144, (width - 12) / 3));
        // (wider rather than higher than there's room for, with a lot of custom HUDs)
        while (cols < count && ((count + cols - 1) / cols) * 16 + 12 > Math.max(first, height - last) - 2 * GAP && (cols + 1) * col + 2 <= width - 8) cols++;
        int rows = (count + cols - 1) / cols, w = cols * col + 2, h = rows * 16 + 12;
        int x = Math.max(4, Math.min(width - w - 4, cx - w / 2)), y = first - h - GAP >= 4 ? first - h - GAP : last + GAP;
        list = new int[]{x, y, w, h};
        HudInk.window(g, x, y, w, h);
        for (int i = all.size() + pops.size(); i < count; i++) {
            Custom c = customs.get(i - all.size() - pops.size());
            int lx = x + 7 + i / rows * col, ly = y + 6 + i % rows * 16;
            boolean o = ink.hot(lx, ly, col - 6, 16, null, () -> {
                c.show(!c.shown());
                rebuildWidgets();
            });
            if (o) g.fill(lx, ly, lx + col - 6, ly + 16, 0xFF172C45);
            ToggleSwitch.draw(g, lx + 4, ly + 3, 20, 10, c.shown(), "mover:" + c.key());
            ink.text(ink.fit(c.name(), col - 38), lx + 30, ly + 4, o ? HudInk.WHITE : c.shown() ? HudInk.TEXT : HudInk.DIM);
        }
        for (int i = 0; i < all.size() + pops.size(); i++) {
            String key = i < all.size() ? all.get(i).lookId() : pops.get(i - all.size()).name();
            Pop pop = i < all.size() ? null : pops.get(i - all.size());
            boolean on = pop == null ? HudEditorScreen.isOn(key) : pop.show().get();
            int lx = x + 7 + i / rows * col, ly = y + 6 + i % rows * 16;
            boolean o = ink.hot(lx, ly, col - 6, 16, null, pop == null ? () -> flip(key, true) : () -> {
                // (where it is, when it's switched on)
                if (!pop.show().get()) tab = 1;
                flip(pop.show());
            });
            if (o) g.fill(lx, ly, lx + col - 6, ly + 16, 0xFF172C45);
            ToggleSwitch.draw(g, lx + 4, ly + 3, 20, 10, on, "mover:" + key);
            ink.text(ink.fit(pop == null ? HudEditorScreen.nameOf(all.get(i)) : key, col - 38), lx + 30, ly + 4, o ? HudInk.WHITE : on ? HudInk.TEXT : HudInk.DIM);
        }
    }

    private List<PanelElement> names;

    private List<PanelElement> panelsOnce() {
        if (names == null) names = HudEditorScreen.panels();
        return names;
    }

    private void flip(String lookId, boolean pick) {
        HudEditorScreen.turn(lookId);
        if (pick && HudEditorScreen.isOn(lookId)) pickId = lookId;
        rebuildWidgets();
    }

    private void flip(ValidatedBoolean show) {
        show.accept(!show.get());
        Configs.hudConfig.save();
        rebuildWidgets();
    }

    private static long covered(int x, int y, int w, int h, int[] r) {
        return (long) Math.max(0, Math.min(x + w, r[0] + r[2]) - Math.max(x, r[0])) * Math.max(0, Math.min(y + h, r[1] + r[3]) - Math.max(y, r[1]));
    }

    /// 0 its left side stays put, 1 its middle, 2 its right side.
    private static int side(Alignment a) {
        return switch (a) { case TOP_RIGHT, RIGHT, BOTTOM_RIGHT -> 2; case TOP, BOTTOM, CENTER -> 1; default -> 0; };
    }

    private static boolean up(Alignment a) {
        return a == Alignment.BOTTOM_LEFT || a == Alignment.BOTTOM || a == Alignment.BOTTOM_RIGHT;
    }

    /// Held by the middle of its left or right side (a custom HUD can be).
    private static boolean middle(Alignment a) {
        return a == Alignment.LEFT || a == Alignment.RIGHT || a == Alignment.CENTER;
    }

    private void turn(MovableBoxWidget box, Alignment a) {
        if (hudIds.get(box) != null) dannypx.foe.handler.store.HudHold.settled(hudIds.get(box));
        box.placeAt(box.getX(), box.getY(), a);
    }
    //endregion

    /// The HUD boxes in the order they're drawn: the ones never clicked as added, then the rest by when they were
    /// last clicked (the latest on top).
    private List<MovableBoxWidget> boxesBottomToTop() {
        List<MovableBoxWidget> out = new ArrayList<>();
        for (var c : children()) if (c instanceof MovableBoxWidget w) out.add(w);
        out.sort(java.util.Comparator.comparingLong(MovableBoxWidget::raised));   // stable: ties keep their order
        return out;
    }

    /// A message shown for a moment after a Shift-drop.
    private Component dropNote;
    private long dropNoteAt;

    public MoveElementScreen(Screen parent) {
        super(Component.literal("Move HUDs"));
        this.parentScreen = parent;
    }

    /// Opens it with a HUD picked (by its look's name), or at the popups.
    static MoveElementScreen on(Screen parent, String lookId, boolean popups) {
        MoveElementScreen s = new MoveElementScreen(parent);
        s.at(lookId, popups);
        return s;
    }

    void at(String lookId, boolean popups) {
        tab = popups ? 1 : 0;
        picked = null;
        pickId = lookId;
    }

    /// To the HUD Editor with this one: back to it, when that's where this was opened from.
    private void look(String id) {
        if (parentScreen instanceof HudEditorScreen e) {
            e.edit(id);
            minecraft.gui.setScreen(e);
        } else minecraft.gui.setScreen(HudEditorScreen.on(this, id));
    }

    /// The hotbar is drawn here, to drag: not by the game too.
    public static boolean showsHotbar() {
        return Minecraft.getInstance().gui.screen() instanceof MoveElementScreen || Minecraft.getInstance().gui.screen() instanceof SetupLookScreen;
    }

    @Override
    protected void init() {
        super.init();
        scales.clear();
        beforeResize.clear();
        hudIds.clear();
        this.assembleCustomHudElements();
        this.clearDocked();
        this.shows.clear();
        this.hides.clear();
        this.addWidgets();
        this.sort();
    }

    private void clearDocked() {
        docked.clear();
    }

    private void assembleCustomHudElements() {
        customHudElements.clear();
        // (one that's hidden has no box: an empty one lay over the others and took their clicks)
        for (Custom c : customs()) if (c.shown()) customHudElements.add(Pair.of(c.id(), c.icon()
                ? new CustomHudIconElement(CustomHudIconDataHandler.instance().getCustomHudIconData().customHudIconDataList.get(c.id()), Component.literal(c.id()), true)
                : new CustomHudElement(CustomHudDataHandler.instance().getCustomHudData().customHudRawDataList.get(c.id()), Component.literal(c.id()), true)));
    }

    /// One of your custom HUDs or icons: its name, and whether it's shown.
    private record Custom(String id, boolean icon, boolean shown) {
        String key() { return (icon ? "icon:" : "hud:") + id; }

        String name() { return CustomHudElement.shortName(id); }

        void show(boolean on) {
            if (icon) CustomHudIconDataHandler.instance().show(id, on);
            else CustomHudDataHandler.instance().show(id, on);
        }
    }

    private static List<Custom> customs() {
        List<Custom> out = new ArrayList<>();
        CustomHudDataHandler.instance().getCustomHudData().customHudRawDataList.forEach((id, h) -> out.add(new Custom(id, false, h.isShowElement())));
        CustomHudIconDataHandler.instance().getCustomHudIconData().customHudIconDataList.forEach((id, h) -> out.add(new Custom(id, true, h.isShowElement())));
        out.sort(java.util.Comparator.comparing(Custom::icon).thenComparing(Custom::id, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /// A custom HUD or icon: moved to the pixel, sized, hidden and opened in its maker, like the others.
    private void addCustom(String id, Element element) {
        boolean icon = element instanceof CustomHudIconElement;
        Custom custom = new Custom(id, icon, true);
        MovableBoxWidget box = new MovableBoxWidget(this.minecraft, element, Alignment.getAll(), new MovableBoxWidget.Callback() {
            @Override
            public void onRelease(int xPercent, int yPercent, Alignment alignment) {
                onReleaseExact(xPercent / 100f, yPercent / 100f, alignment);
            }

            @Override
            public void onReleaseExact(float x, float y, Alignment alignment) {
                if (icon) CustomHudIconDataHandler.instance().move(id, x, y, alignment);
                else CustomHudDataHandler.instance().move(id, x, y, alignment);
            }

            @Override
            public void onConfig() {
                Minecraft mc = Minecraft.getInstance();
                mc.gui.setScreen(icon ? CustomHudIconMakerScreen.on(mc.gui.screen(), id) : CustomHudMakerScreen.on(mc.gui.screen(), id));
            }
        });
        float now = icon ? CustomHudIconDataHandler.instance().getCustomHudIconData().customHudIconDataList.get(id).getScale()
                : CustomHudDataHandler.instance().getCustomHudData().customHudRawDataList.get(id).getScale();
        ValidatedFloat scale = customScales.get(custom.key());
        // (made again when it was set bigger in its maker than the slider went)
        if (scale == null || now > range(scale)[1]) {
            if (scale != null) customSize.remove(scale);
            scale = new ValidatedFloat(1f, Math.max(2f, now), 0.1f);
            customScales.put(custom.key(), scale);
            customSize.put(scale, v -> {
                if (icon) CustomHudIconDataHandler.instance().size(id, v);
                else CustomHudDataHandler.instance().size(id, v);
            });
        }
        if (scale.get() != now) scale.accept(Math.max(0.1f, now));
        scales.put(box, scale);
        hides.put(box, () -> {
            custom.show(false);
            rebuildWidgets();
        });
        this.addRenderableWidget(box);
    }

    /// Your custom HUDs' places, sizes and whether they show (for Undo).
    private static com.google.gson.JsonObject customSnapshot() {
        var out = new com.google.gson.JsonObject();
        CustomHudDataHandler.instance().getCustomHudData().customHudRawDataList.forEach((id, h) -> out.add("hud:" + id, spot(h.xAt(), h.yAt(), h.getScale(), h.getAlignment(), h.isShowElement())));
        CustomHudIconDataHandler.instance().getCustomHudIconData().customHudIconDataList.forEach((id, h) -> out.add("icon:" + id, spot(h.xAt(), h.yAt(), h.getScale(), h.getAlignment(), h.isShowElement())));
        return out;
    }

    private static com.google.gson.JsonArray spot(float x, float y, float scale, Alignment a, boolean shown) {
        var out = new com.google.gson.JsonArray();
        out.add(x); out.add(y); out.add(scale); out.add(a.name()); out.add(shown);
        return out;
    }

    private static void putCustoms(com.google.gson.JsonObject was) {
        if (was == null) return;
        var now = customSnapshot();
        for (var e : was.entrySet()) {
            // (only what's changed since, and is still there)
            if (!now.has(e.getKey()) || now.get(e.getKey()).equals(e.getValue())) continue;
            var a = e.getValue().getAsJsonArray();
            boolean icon = e.getKey().startsWith("icon:");
            String id = e.getKey().substring(icon ? 5 : 4);
            float x = a.get(0).getAsFloat(), y = a.get(1).getAsFloat(), scale = a.get(2).getAsFloat();
            Alignment by = Alignment.valueOf(a.get(3).getAsString());
            if (icon) {
                CustomHudIconDataHandler.instance().move(id, x, y, by);
                CustomHudIconDataHandler.instance().size(id, scale);
            } else {
                CustomHudDataHandler.instance().move(id, x, y, by);
                CustomHudDataHandler.instance().size(id, scale);
            }
            new Custom(id, icon, true).show(a.get(4).getAsBoolean());
        }
    }

    /// One FOE panel: only added while it is switched on, like FOE's editor.
    private void addPanel(Element element, ValidatedBoolean show, ValidatedInt x, ValidatedInt y,
                          ValidatedChoice<Alignment> alignment, ValidatedFloat scale, List<Alignment> anchors) {
        if (show != null && !show.get()) return;
        // one that isn't drawn has no box: an empty one lay over the others and took their clicks
        if (element instanceof PanelElement p && !p.turnedOn()) return;
        // a HUD inside another (that's showing) moves with that one
        String id = element instanceof dannypx.foe.screens.element.hud.PanelElement p ? p.lookId() : null;
        if (id != null && dannypx.foe.screens.element.hud.HudCombine.movesWithHost(id)) return;
        // beside another HUD that's showing: a column of that one's box (it moves with it), no box of its own
        if (id != null && dannypx.foe.screens.element.hud.HudCombine.movesBeside(id)) return;
        MovableBoxWidget[] self = new MovableBoxWidget[1];
        MovableBoxWidget widget = new MovableBoxWidget(this.minecraft, element, anchors, new MovableBoxWidget.Callback() {
            /// The exact place of the last release (kept with the setting's whole percent).
            private float exactX = -1, exactY = -1;

            @Override
            public void onReleaseExact(float fx, float fy, Alignment newAlignment) {
                exactX = fx;
                exactY = fy;
                onRelease(Math.round(fx * 100f), Math.round(fy * 100f), newAlignment);
                exactX = -1;
                exactY = -1;
            }

            private void place() {
                if (exactX >= 0) {
                    dannypx.foe.helper.HudFine.set(x, exactX);
                    dannypx.foe.helper.HudFine.set(y, exactY);
                }
            }

            @Override
            public void onRelease(int xPercent, int yPercent, Alignment newAlignment) {
                // held Shift and dropped onto another HUD: put it inside that one (it keeps its own place for later)
                // held Ctrl and dropped onto another HUD: beside it (on the side the mouse is on), side by side
                MovableBoxWidget besideOnto = id != null && !MovableBoxWidget.placing && minecraft.hasControlDown() && !minecraft.hasShiftDown() ? boxUnderMouse(self[0]) : null;
                if (besideOnto != null) {
                    String target = hudIds.get(besideOnto);
                    Side side = sideOf(besideOnto, self[0]);
                    if (target != null && dannypx.foe.screens.element.hud.HudCombine.canSetBeside(target, id)) {
                        // (dropped on one that's at that side: stacked with it, over or under)
                        if (side.with() != null) HudCombine.stackBeside(side.with(), id, side.at());
                        else HudCombine.setBeside(target, id, side.left(), side.down());
                        dropNote = Component.literal(dannypx.foe.screens.element.hud.HudCombine.name(id) + " is now combined into "
                                + dannypx.foe.screens.element.hud.HudCombine.name(target) + ", on its " + (side.left() ? "left" : "right") + side.words()).withStyle(ChatFormatting.GREEN);
                    } else {
                        dropNote = Component.literal(target == null ? "That HUD can't have one beside it"
                                : dannypx.foe.screens.element.hud.HudCombine.name(id) + " can't go beside " + dannypx.foe.screens.element.hud.HudCombine.name(target)).withStyle(ChatFormatting.RED);
                    }
                    dropNoteAt = net.minecraft.util.Util.getMillis();
                    minecraft.execute(() -> rebuildWidgets());
                    return;
                }
                MovableBoxWidget onto = id != null && !MovableBoxWidget.placing && minecraft.hasShiftDown() ? boxUnderMouse(self[0]) : null;
                if (onto != null) {
                    String[] why = new String[1];
                    String[] pair = combineFor(id, partUnderMouse(onto), why);
                    if (pair != null) {
                        // where you're pointing, among the ones in it
                        Spot spot = pair[1].equals(id) ? spotIn(drawnOf(onto, pair[0]), minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()), false) : null;
                        if (spot != null) HudCombine.combine(pair[0], pair[1], spot.at() - 1);
                        else HudCombine.combine(pair[0], pair[1]);
                        dropNote = Component.literal(dannypx.foe.screens.element.hud.HudCombine.name(pair[1]) + " is now inside "
                                + dannypx.foe.screens.element.hud.HudCombine.name(pair[0]) + (spot != null && spot.at() > 1 ? spot.words() : "")).withStyle(ChatFormatting.GREEN);
                        dropNoteAt = net.minecraft.util.Util.getMillis();
                        // the host keeps its place; the one put inside it keeps its own for when it's split off
                        if (pair[0].equals(id)) {
                            x.accept(xPercent);
                            y.accept(yPercent);
                            place();
                            if (alignment != null) alignment.accept(newAlignment);
                            Configs.hudConfig.save();
                        }
                        minecraft.execute(() -> rebuildWidgets());
                        return;
                    }
                    dropNote = Component.literal(why[0]).withStyle(ChatFormatting.RED);
                    dropNoteAt = net.minecraft.util.Util.getMillis();
                }
                x.accept(xPercent);
                y.accept(yPercent);
                place();
                if (alignment != null) alignment.accept(newAlignment);
                Configs.hudConfig.save();
            }

            @Override
            public void onConfig() {
                FoeSettingsScreen.open(show != null ? show : x);
            }
        });
        self[0] = widget;
        if (id != null) hudIds.put(widget, id);
        if (show != null) shows.put(widget, show);
        if (scale != null) scales.put(widget, scale);
        this.addRenderableWidget(widget);
    }

    private void addWidgets() {
        var hud = Configs.hudConfig;

        addPanel(new ContestPanelElement(true), hud.showContestPanel, hud.contestPanelXPosition, hud.contestPanelYPosition,
                hud.contestPanelAlignment, hud.contestPanelScale, Alignment.getCornersAndCenters());
        addPanel(new DailyQuestPanelElement(true), hud.showDailyQuestPanel, hud.dailyQuestPanelXPosition, hud.dailyQuestPanelYPosition,
                hud.dailyQuestPanelAlignment, hud.dailyQuestPanelScale, Alignment.getCornersAndCenters());
        addPanel(new StatsPanelElement(true), hud.showStatsPanel, hud.statsPanelXPosition, hud.statsPanelYPosition,
                hud.statsPanelAlignment, hud.statsPanelScale, Alignment.getCornersAndCenters());
        addPanel(new QuestPanelElement(true), hud.showQuestPanel, hud.questPanelXPosition, hud.questPanelYPosition,
                hud.questPanelAlignment, hud.questPanelScale, Alignment.getCornersAndCenters());
        addPanel(new PetPanelElement(true), hud.showPetPanel, hud.petPanelXPosition, hud.petPanelYPosition,
                hud.petPanelAlignment, hud.petPanelScale, Alignment.getCornersAndCenters());
        addPanel(new BaitPanelElement(true), hud.showBaitPanel, hud.baitPanelXPosition, hud.baitPanelYPosition,
                hud.baitPanelAlignment, hud.baitPanelScale, Alignment.getCornersAndCenters());
        addPanel(new AlertPanelElement(true), hud.showAlertPanel, hud.alertPanelXPosition, hud.alertPanelYPosition,
                hud.alertPanelAlignment, hud.alertPanelScale, Alignment.getCornersAndCenters());
        addPanel(new LuckScalePanelElement(true), hud.showLuckScalePanel, hud.luckScalePanelXPosition, hud.luckScalePanelYPosition,
                hud.luckScalePanelAlignment, hud.luckScalePanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.PowerPanelElement(true), hud.showPowerPanel, hud.powerPanelXPosition, hud.powerPanelYPosition,
                hud.powerPanelAlignment, hud.powerPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.TimersPanelElement(true), hud.showTimersPanel, hud.timersPanelXPosition, hud.timersPanelYPosition,
                hud.timersPanelAlignment, hud.timersPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.CommunityPanelElement(true), hud.showCommunityPanel, hud.communityPanelXPosition, hud.communityPanelYPosition,
                hud.communityPanelAlignment, hud.communityPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.CrewPanelElement(true), hud.showCrewPanel, hud.crewPanelXPosition, hud.crewPanelYPosition,
                hud.crewPanelAlignment, hud.crewPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.EventsPanelElement(true), hud.showEventsPanel, hud.eventsPanelXPosition, hud.eventsPanelYPosition,
                hud.eventsPanelAlignment, hud.eventsPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.MiniEventPanelElement(true), hud.showMiniEventPanel, hud.miniEventPanelXPosition, hud.miniEventPanelYPosition,
                hud.miniEventPanelAlignment, hud.miniEventPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.SeasonEventPanelElement(true), hud.showSeasonEventPanel, hud.seasonEventPanelXPosition, hud.seasonEventPanelYPosition,
                hud.seasonEventPanelAlignment, hud.seasonEventPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.CandyCanePanelElement(true), hud.seasonEventCandyOwnPanel, hud.candyCanePanelXPosition, hud.candyCanePanelYPosition,
                hud.candyCanePanelAlignment, hud.candyCanePanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.SessionStatsPanelElement(true), hud.showSessionStatsPanel, hud.sessionStatsPanelXPosition, hud.sessionStatsPanelYPosition,
                hud.sessionStatsPanelAlignment, hud.sessionStatsPanelScale, Alignment.getCornersAndCenters());
        // (there too when only the inventory warning is in it)
        if (dannypx.foe.screens.element.hud.HudCombine.on("GearWarningPanelElement"))
            addPanel(new GearWarningPanelElement(true), hud.showGearWarning.get() ? hud.showGearWarning : null, hud.gearWarningXPosition, hud.gearWarningYPosition,
                hud.gearWarningAlignment, hud.gearWarningScale, Alignment.getCornersAndCenters());
        if (HudEditorScreen.isOn("InventoryWarningPanelElement"))
            addPanel(new dannypx.foe.screens.element.hud.InventoryWarningPanelElement(true), hud.showInventoryWarningPanel,
                    hud.inventoryWarningPanelXPosition, hud.inventoryWarningPanelYPosition,
                    hud.inventoryWarningPanelAlignment, hud.inventoryWarningPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.ChummerPanelElement(true), hud.showChummerPanel, hud.chummerPanelXPosition, hud.chummerPanelYPosition,
                hud.chummerPanelAlignment, hud.chummerPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.FpsPanelElement(true), hud.showFpsPanel, hud.fpsPanelXPosition, hud.fpsPanelYPosition,
                hud.fpsPanelAlignment, hud.fpsPanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.InstancePanelElement(true), hud.showInstancePanel, hud.instancePanelXPosition, hud.instancePanelYPosition,
                hud.instancePanelAlignment, hud.instancePanelScale, Alignment.getCornersAndCenters());
        addPanel(new dannypx.foe.screens.element.hud.LastCaughtPanelElement(true), hud.showLastCaughtPanel, hud.lastCaughtPanelXPosition, hud.lastCaughtPanelYPosition,
                hud.lastCaughtPanelAlignment, hud.lastCaughtPanelScale, Alignment.getCornersAndCenters());
        // the FOE+ style's equipment bar (the FOE-R style's bottom bar shows these itself)
        if (hud.showEquipmentBar.get() && !(dannypx.foe.screens.element.hud.FoeRBoxes.on() && hud.showFoeRHotbar.get())) addEquipmentBar();
        // the game's hotbar (foe+ style; FOE-R has its bottom bar)
        if (!dannypx.foe.screens.element.hud.FoeRBoxes.on() || !hud.showFoeRHotbar.get()) addGameHotbar();
        // the FOE-R HUD Style's boxes: only there (and so only here) with that style
        if (dannypx.foe.screens.element.hud.FoeRBoxes.on()) {
            addPanel(new dannypx.foe.screens.element.hud.ProfileElement(true), hud.showProfileElement, hud.profileElementXPosition, hud.profileElementYPosition,
                    hud.profileElementAlignment, hud.profileElementScale, Alignment.getTopCorners());
            addPanel(new dannypx.foe.screens.element.hud.PetElement(true), hud.showPetElement, hud.petElementXPosition, hud.petElementYPosition,
                    hud.petElementAlignment, hud.petElementScale, Alignment.getTopCorners());
            addPanel(new dannypx.foe.screens.element.hud.LocationElement(true), hud.showLocationElement, hud.locationElementXPosition, hud.locationElementYPosition,
                    hud.locationElementAlignment, hud.locationElementScale, Alignment.getTopCorners());
            // the bottom bar's rod parts and armour bars: anywhere, any size
            if (hud.showFoeRHotbar.get()) {
                addBar();
                if (hud.foeRHotbarParts.get()) addGroup(false, hud.foeRHotbarPartsScale);
                if (hud.foeRHotbarArmor.get()) addGroup(true, hud.foeRHotbarArmorScale);
            }
        }
        // the words that float up (not there while a fish shows as a notification box, as in FOE-R)
        if (dannypx.foe.handler.store.HudStylePopups.fishFloats()) addPanel(new CatchPopupElement(true), hud.showCatchPopup, hud.catchPopupXPosition, hud.catchPopupYPosition,
                null, hud.catchPopupScale, List.of(Alignment.TOP));
        // the pet popup has its own place (shown while pets pop up in the middle, FOE style)
        if (dannypx.foe.handler.store.HudStylePopups.petFloats())
            addPanel(new dannypx.foe.screens.element.hud.PetPopupElement(true), hud.showPetPopup, hud.petPopupXPosition, hud.petPopupYPosition,
                    null, hud.petPopupScale, List.of(Alignment.TOP));
        if (hud.catchRingOn.get()) {
            dannypx.foe.screens.element.hud.CatchRingElement ring = new dannypx.foe.screens.element.hud.CatchRingElement();
            MovableBoxWidget ringWidget = new MovableBoxWidget(this.minecraft, ring, List.of(Alignment.TOP_LEFT), new MovableBoxWidget.Callback() {
                @Override
                public void onRelease(int xPercent, int yPercent, Alignment newAlignment) {
                    float[] c = ring.centrePercent();
                    hud.catchRingX.accept(c[0]);
                    hud.catchRingY.accept(c[1]);
                    Configs.hudConfig.save();
                }

                @Override
                public void onConfig() {
                    FoeSettingsScreen.open(hud.catchRingOn);
                }
            });
            scales.put(ringWidget, hud.catchRingScale);
            this.addRenderableWidget(ringWidget);
        }
        addPanel(new NotifierElement(true), hud.showNotifierElement, hud.notifierElementXPosition, hud.notifierElementYPosition,
                hud.notifierElementAlignment, hud.notifierElementScale, Alignment.getCorners());

        for (Pair<String, Element> element : customHudElements) addCustom(element.value1(), element.value2());

        if (Configs.debugConfig.debugMode.get()) {
            this.addRenderableWidget(new MovableBoxWidget(this.minecraft, new _DebugField(true), Alignment.getCorners(), new MovableBoxWidget.Callback() {
                @Override
                public void onRelease(int xPercent, int yPercent, Alignment alignment) {
                    Configs.debugConfig.debugFieldXPosition.accept(xPercent);
                    Configs.debugConfig.debugFieldYPosition.accept(yPercent);
                    Configs.debugConfig.debugFieldAlignment.accept(alignment);
                    Configs.debugConfig.save();
                }

                @Override
                public void onConfig() {
                    FoeSettingsScreen.open(Configs.debugConfig.debugFieldElement);
                }
            }));
        }
    }

    private int barStripHeight() {
        return dannypx.foe.screens.element.hud.TopBarElement.shown()
                ? Math.round((16 + this.font.lineHeight) * Configs.hudConfig.topBarScale.get())
                : 0;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, this.width, this.height, 0x59000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float delta) {
        // the HUD boxes are drawn after the rest, each on its own layer, the last one clicked on top
        MovableBoxWidget.deferred = true;
        try {
            super.extractRenderState(guiGraphics, mouseX, mouseY, delta);
        } finally {
            MovableBoxWidget.deferred = false;
        }
        // the ones that aren't being moved first, darker
        for (MovableBoxWidget w : boxesBottomToTop()) if (w.visible && !w.active) w.drawNow(guiGraphics, mouseX, mouseY, delta);
        guiGraphics.nextStratum();
        if (tab != 0) guiGraphics.fill(0, 0, this.width, this.height, 0x80000000);
        for (MovableBoxWidget w : boxesBottomToTop()) if (w.visible && w.active) w.drawNow(guiGraphics, mouseX, mouseY, delta);
        // HUDs beside another: next to it, faintly outlined so you can see they're there
        for (Element e : docked) {
            guiGraphics.nextStratum();
            e.render(guiGraphics);
            if (e instanceof dannypx.foe.screens.element.hud.PanelElement p) {
                int[] r = dannypx.foe.screens.element.hud.PanelElement.COPY_DRAWN.get(p.lookId());
                if (r != null) guiGraphics.outline(r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, 0x6655FF55);
            }
        }
        guiGraphics.nextStratum();

        int bar = barStripHeight();
        if (bar > 0 && tab == 2) guiGraphics.outline(0, 0, this.width, bar, 0x99FFFFFF);
        renderSize(guiGraphics);
        drawTools(guiGraphics, mouseX, mouseY);
        renderPartButtons(guiGraphics, mouseX, mouseY);
        renderCombine(guiGraphics);
    }

    /// While Shift-dragging over another HUD: that one outlined green (and what will happen) or red (and why not).
    /// After a drop, what happened.
    private void renderCombine(GuiGraphicsExtractor g) {
        Component text = null;
        int tx = this.width / 2, ty = this.height / 2;
        MovableBoxWidget sideDrag = ctrlDragging();
        if (sideDrag != null) {
            MovableBoxWidget target = boxUnderMouse(sideDrag);
            String id = hudIds.get(sideDrag);
            if (target != null) {
                String tid = hudIds.get(target);
                boolean ok = tid != null && dannypx.foe.screens.element.hud.HudCombine.canSetBeside(tid, id);
                Side side = sideOf(target, sideDrag);
                int colour = ok ? 0xFF55FF55 : 0xFFFF5555;
                // the bar shows where it will sit: as tall as it is, as far down as you hold it (on one that's there
                // already: a line where it goes among them)
                if (ok) g.fill(side.x() - (side.h() == 0 ? 2 : 0), side.y() - (side.h() == 0 ? 1 : 2), side.x() + side.w() + (side.h() == 0 ? 2 : 0), side.y() + side.h() + (side.h() == 0 ? 1 : 2), colour);
                g.outline(target.getX() - 2, target.getY() - 2, target.getWidth() + 4, target.getHeight() + 4, colour);
                text = ok ? Component.literal("Let go to combine " + dannypx.foe.screens.element.hud.HudCombine.name(id) + " into "
                        + dannypx.foe.screens.element.hud.HudCombine.name(tid) + ", on its " + (side.left() ? "left" : "right") + side.words()).withStyle(ChatFormatting.GREEN)
                        : Component.literal(tid == null ? "That HUD can't have one beside it" : dannypx.foe.screens.element.hud.HudCombine.name(id) + " can't go beside "
                        + dannypx.foe.screens.element.hud.HudCombine.name(tid)).withStyle(ChatFormatting.RED);
                tx = target.getX() + target.getWidth() / 2;
                ty = target.getY() - 16 >= 2 ? target.getY() - 16 : target.getY() + target.getHeight() + 5;
            } else {
                text = Component.literal("Drop onto another HUD to combine them side by side").withStyle(ChatFormatting.YELLOW);
                tx = sideDrag.getX() + sideDrag.getWidth() / 2;
                ty = sideDrag.getY() - 16 >= 2 ? sideDrag.getY() - 16 : sideDrag.getY() + sideDrag.getHeight() + 5;
            }
        }
        MovableBoxWidget dragged = sideDrag != null ? null : shiftDragging();
        if (sideDrag != null) {
            // shown above
        } else if (dragged != null) {
            MovableBoxWidget target = boxUnderMouse(dragged);
            if (target != null) {
                String[] why = new String[1];
                String into = partUnderMouse(target);
                String[] pair = combineFor(hudIds.get(dragged), into, why);
                // a line where it goes, among the ones in it
                Spot spot = pair != null && pair[0].equals(into) ? spotIn(drawnOf(target, into), minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()), false) : null;
                if (spot != null) g.fill(spot.x() - 2, spot.y() - 1, spot.x() + spot.w() + 2, spot.y() + 1, 0xFF55FF55);
                int colour = pair != null ? 0xFF55FF55 : 0xFFFF5555;
                g.outline(target.getX() - 3, target.getY() - 3, target.getWidth() + 6, target.getHeight() + 6, colour);
                g.outline(target.getX() - 2, target.getY() - 2, target.getWidth() + 4, target.getHeight() + 4, colour);
                text = pair != null
                        ? Component.literal("Let go to show " + dannypx.foe.screens.element.hud.HudCombine.name(pair[1]) + " inside "
                        + dannypx.foe.screens.element.hud.HudCombine.name(pair[0]) + (spot != null && spot.at() > 1 ? spot.words() : "")).withStyle(ChatFormatting.GREEN)
                        : Component.literal(why[0]).withStyle(ChatFormatting.RED);
                tx = target.getX() + target.getWidth() / 2;
                ty = target.getY() - 16 >= 2 ? target.getY() - 16 : target.getY() + target.getHeight() + 5;
            } else {
                text = Component.literal("Drop onto another HUD to put it inside").withStyle(ChatFormatting.YELLOW);
                tx = dragged.getX() + dragged.getWidth() / 2;
                ty = dragged.getY() - 16 >= 2 ? dragged.getY() - 16 : dragged.getY() + dragged.getHeight() + 5;
            }
        } else if (dropNote != null && net.minecraft.util.Util.getMillis() - dropNoteAt < 2500) {
            text = dropNote;
            ty = this.height - this.font.lineHeight * 3 - 14;
        }
        if (text == null) return;
        HudInk.tag(g, text, tx, ty, this.width);
    }

    /// The equipment bar (FOE+ style), to drag and size.
    private void addEquipmentBar() {
        var el = new dannypx.foe.screens.element.hud.EquipmentBarMoveElement();
        MovableBoxWidget w = new MovableBoxWidget(this.minecraft, el, List.of(Alignment.TOP_LEFT), new MovableBoxWidget.Callback() {
            @Override
            public void onRelease(int xPercent, int yPercent, Alignment newAlignment) {
                el.save();
            }

            @Override
            public void onConfig() {
                FoeSettingsScreen.open(Configs.hudConfig.equipmentBarScale);
            }
        });
        scales.put(w, Configs.hudConfig.equipmentBarScale);
        this.addRenderableWidget(w);
    }

    /// The game's hotbar (foe+ style), to drag and size.
    private void addGameHotbar() {
        var el = new dannypx.foe.screens.element.hud.GameHotbarElement();
        MovableBoxWidget w = new MovableBoxWidget(this.minecraft, el, List.of(Alignment.TOP_LEFT), new MovableBoxWidget.Callback() {
            @Override
            public void onRelease(int xPercent, int yPercent, Alignment newAlignment) {
                el.save();
            }

            @Override
            public void onConfig() {
                FoeSettingsScreen.open(Configs.hudConfig.gameHotbarScale);
            }
        });
        scales.put(w, Configs.hudConfig.gameHotbarScale);
        this.addRenderableWidget(w);
    }

    /// The FOE-R bottom bar itself, to drag and size.
    private void addBar() {
        var el = new dannypx.foe.screens.element.hud.FoeRBarElement();
        MovableBoxWidget w = new MovableBoxWidget(this.minecraft, el, List.of(Alignment.TOP_LEFT), new MovableBoxWidget.Callback() {
            @Override
            public void onRelease(int xPercent, int yPercent, Alignment newAlignment) {
                el.save();
            }

            @Override
            public void onConfig() {
                FoeSettingsScreen.open(Configs.hudConfig.foeRHotbarScale);
            }
        });
        scales.put(w, Configs.hudConfig.foeRHotbarScale);
        this.addRenderableWidget(w);
    }

    /// The FOE-R bottom bar's rod parts (or armour) bar, to drag and size.
    private void addGroup(boolean armor, ValidatedFloat scale) {
        var el = new dannypx.foe.screens.element.hud.FoeRGroupElement(armor);
        MovableBoxWidget w = new MovableBoxWidget(this.minecraft, el, List.of(Alignment.TOP_LEFT), new MovableBoxWidget.Callback() {
            @Override
            public void onRelease(int xPercent, int yPercent, Alignment newAlignment) {
                el.save();
            }

            @Override
            public void onConfig() {
                FoeSettingsScreen.open(Configs.hudConfig.foeRHotbarArmor);
            }
        });
        scales.put(w, scale);
        beforeResize.put(w, el::save);
        this.addRenderableWidget(w);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount != 0) {
            float step = verticalAmount > 0 ? 0.05f : -0.05f;

            // Over the top bar strip: resize the bar.
            if (tab == 2 && mouseY < barStripHeight()) {
                beforeStep();
                resize(Configs.hudConfig.topBarScale, step);
                return true;
            }

            for (Map.Entry<MovableBoxWidget, ValidatedFloat> entry : scales.entrySet()) {
                if (entry.getKey().isMouseOver(mouseX, mouseY)) {
                    beforeStep();
                    Runnable first = beforeResize.get(entry.getKey());
                    if (first != null) first.run();
                    resize(entry.getValue(), step);
                    return true;
                }
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void resize(ValidatedFloat scale, float step) {
        float next = Math.round((scale.get() + step) * 100f) / 100f;
        // never past the smallest it's drawn at, so scrolling back up makes it bigger at once
        if (step < 0) next = Math.max(next, Math.min(scale.get(), dannypx.foe.utils.HudScale.smallest(0.1f)));
        scale.accept(next);
        var custom = customSize.get(scale);
        if (custom != null) custom.accept(next);
        else Configs.hudConfig.save();
        this.rebuildWidgets();
        sized = scale;
        sizedAt = net.minecraft.util.Util.getMillis();
    }

    /// The box last resized and when: its size shows as a percentage for a moment after each scroll.
    private ValidatedFloat sized;
    private long sizedAt;
    private static final long SIZE_SHOWN_MS = 1500;

    /// How big a box is, from 0% (the smallest it can be) to 100% (the biggest).
    static int percent(float value, float min, float max) {
        if (max <= min) return 100;
        return Math.max(0, Math.min(100, Math.round((value - min) / (max - min) * 100f)));
    }

    /// The smallest and biggest a size setting goes.
    private static float[] range(ValidatedFloat scale) {
        try {
            java.lang.reflect.Method lo = me.fzzyhmstrs.fzzy_config.validation.number.ValidatedNumber.class.getDeclaredMethod("getMinValue");
            java.lang.reflect.Method hi = me.fzzyhmstrs.fzzy_config.validation.number.ValidatedNumber.class.getDeclaredMethod("getMaxValue");
            lo.setAccessible(true); hi.setAccessible(true);
            float least = ((Number) lo.invoke(scale)).floatValue(), most = ((Number) hi.invoke(scale)).floatValue();
            // (from the smallest it's drawn at, so the whole slider does something)
            return new float[]{Math.min(most, dannypx.foe.utils.HudScale.smallest(least)), most};
        } catch (ReflectiveOperationException | RuntimeException e) {
            return new float[]{0.5f, 2.0f};
        }
    }

    private static int percent(ValidatedFloat scale) {
        float[] r = range(scale);
        return percent(scale.get(), r[0], r[1]);
    }

    private void renderSize(GuiGraphicsExtractor g) {
        if (sized == null || ink.dragging() || net.minecraft.util.Util.getMillis() - sizedAt > SIZE_SHOWN_MS) return;
        int cx, y;
        if (sized == Configs.hudConfig.topBarScale) {
            cx = this.width / 2;
            y = barStripHeight() + 4;
        } else {
            MovableBoxWidget box = null;
            for (Map.Entry<MovableBoxWidget, ValidatedFloat> entry : scales.entrySet())
                if (entry.getValue() == sized) box = entry.getKey();
            // (the bar says it for the one picked)
            if (box == null || box.picked) return;
            cx = box.getX() + box.getWidth() / 2;
            // above the box, or below it when there's no room above
            y = box.getY() - 14 >= 2 ? box.getY() - 14 : box.getY() + box.getHeight() + 3;
        }
        Component text = Component.literal("Size ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(percent(sized) + "%").withStyle(ChatFormatting.WHITE));
        HudInk.tag(g, text, cx, y, this.width);
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parentScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
