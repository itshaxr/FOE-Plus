package dannypx.foe.screens;

import dannypx.foe.helper.Swatch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * The O menu's buttons, switches, sliders and colours for the screens that change your HUDs (the HUD Editor, Move HUDs
 * and HUD Presets). Drawn afresh each frame; whatever is drawn as clickable is what a click then finds.
 */
final class HudInk {
    static final int WHITE = 0xFFFFFFFF, TITLE = FoeSettingsScreen.TITLE, TEXT = FoeSettingsScreen.TEXT, SOFT = FoeSettingsScreen.SOFT,
            DIM = FoeSettingsScreen.DIM, OFF = FoeSettingsScreen.OFF, ACCENT = FoeSettingsScreen.ACCENT, LIGHT = 0xFF7CC8FF, HEAD = 0xFF5B9BFF;

    private record Hot(int x, int y, int w, int h, Runnable run) {}
    private record Bar(int x, int y, int w, int min, int max, IntConsumer set) {}

    private final List<Hot> hots = new ArrayList<>();
    private final List<Bar> bars = new ArrayList<>();
    private Bar held;
    /// Only what's between these can be pointed at (what scrolls, inside its frame).
    private int clipTop, clipBottom;
    GuiGraphicsExtractor g;
    Font font;
    int mx, my;
    /// What the thing under the mouse does, in words.
    String hint;

    void begin(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        this.g = g;
        font = Minecraft.getInstance().font;
        mx = mouseX;
        my = mouseY;
        hots.clear();
        bars.clear();
        hint = null;
        clip(-10000, 10000);
    }

    void clip(int top, int bottom) {
        clipTop = top;
        clipBottom = bottom;
    }

    boolean over(int x, int y, int w, int h) {
        return held == null && mx >= x && mx < x + w && my >= Math.max(y, clipTop) && my < Math.min(y + h, clipBottom);
    }

    /// Makes a place clickable. True while the mouse is on it.
    boolean hot(int x, int y, int w, int h, String tip, Runnable run) {
        int top = Math.max(y, clipTop), bottom = Math.min(y + h, clipBottom);
        if (bottom > top) hots.add(new Hot(x, top, w, bottom - top, run));
        boolean o = over(x, y, w, h);
        if (o && tip != null) hint = tip;
        return o;
    }

    //region Words
    void text(String s, int x, int y, int colour) {
        g.text(font, s, x, y, colour, false);
    }

    void right(String s, int x, int y, int colour) {
        text(s, x - font.width(s), y, colour);
    }

    void centre(String s, int x, int y, int colour) {
        text(s, x - font.width(s) / 2, y, colour);
    }

    void head(String s, int x, int y) {
        g.text(font, StudioScreen.bold(s), x, y, HEAD, false);
    }

    String fit(String s, int room) {
        return font.width(s) <= room ? s : font.plainSubstrByWidth(s, Math.max(0, room - font.width("..."))).stripTrailing() + "...";
    }
    //endregion

    //region Boxes
    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge, int fill) {
        FoeMainScreen.box(g, x, y, w, h, edge, fill);
    }

    /// A small window, as the O menu's: its rim, its shadow, its night blue.
    static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        for (int i = 1; i <= 3; i++) box(g, x - i, y - i, w + 2 * i, h + 2 * i, ((int) (0x38 * (1 - i / 4f))) << 24, 0);
        box(g, x, y, w, h, FoeSettingsScreen.RIM, 0xF20B1828);
    }

    /// The box behind some settings.
    void panel(int x, int y, int w, int h) {
        box(g, x, y, w, h, FoeSettingsScreen.PANEL, FoeSettingsScreen.PANEL);
    }

    /// A few words on a small box, its middle at `cx`, kept on the screen.
    static void tag(GuiGraphicsExtractor g, Component text, int cx, int y, int screenW) {
        Font font = Minecraft.getInstance().font;
        int w = font.width(text) + 12, x = Math.max(2, Math.min(screenW - w - 2, cx - w / 2));
        box(g, x, y, w, 15, FoeSettingsScreen.RIM, 0xF20B1828);
        g.text(font, text, x + 6, y + 4, TEXT, false);
    }

    /// A picture to pick: lit from behind, its name along the bottom, blue when it's the one. True when pointed at.
    boolean card(int x, int y, int w, int h, String name, boolean on, String tip, Runnable run) {
        boolean o = hot(x, y, w, h, tip, run);
        int glow = on ? ACCENT : o ? LIGHT : 0xFF23425F;
        if (on || o) box(g, x - 1, y - 1, w + 2, h + 2, glow & 0x60FFFFFF, 0);
        box(g, x, y, w, h, glow, FoeSettingsScreen.PANEL);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - (name == null ? 1 : 14), o ? 0xFF2A5580 : 0xFF1B3654, FoeSettingsScreen.PANEL);
        if (name == null) return o;
        strip(x, y, w, h, 14, on, o);
        centre(fit(name, w - 6), x + w / 2, y + h - 11, on || o ? WHITE : TEXT);
        return o;
    }

    /// The strip along a card's bottom its name is on.
    void strip(int x, int y, int w, int h, int high, boolean on, boolean o) {
        g.fill(x + 1, y + h - high, x + w - 1, y + h - 1, on ? 0xFF17486F : o ? 0xFF1E4468 : 0xFF0D1A2A);
    }
    //endregion

    //region Buttons and switches
    boolean btn(int x, int y, int w, int h, String s, boolean on, boolean main, boolean active, String tip, Runnable run) {
        boolean o = active ? hot(x, y, w, h, tip, run) : over(x, y, w, h);
        if (!active && o && tip != null) hint = tip;
        StudioScreen.paint(g, font, x, y, w, h, s, on, main, active, o && active);
        return o;
    }

    /// Buttons side by side, one of them picked, across `w`.
    void pick(int x, int y, int w, int h, String[] all, int picked, String[] tips, IntConsumer pick) {
        int each = (w - 2 * (all.length - 1)) / all.length;
        for (int i = 0; i < all.length; i++) {
            int n = i, bx = x + i * (each + 2);
            btn(bx, y, i == all.length - 1 ? x + w - bx : each, h, all[i], i == picked, false, true, tips == null ? null : tips[i], () -> pick.accept(n));
        }
    }

    void toggle(int x, int y, boolean on, Object key, String tip, Runnable flip) {
        hot(x - 3, y - 3, 30, 18, tip, flip);
        ToggleSwitch.draw(g, x, y, 24, 12, on, key);
    }

    /// A name with an arrow button each side, to go through a few of them.
    boolean arrow(int x, int y, int s, String way, boolean on, boolean active, String tip, Runnable run) {
        boolean o = btn(x, y, s, s, "", on, false, active, tip, run);
        icon(way, x + (s - 9) / 2, y + (s - 9) / 2, !active ? OFF : on || o ? 0xFFFEFEFE : TEXT);
        return o;
    }

    private static final Map<String, String[]> ICONS = Map.of(
            "down", new String[]{".........", "....#....", "....#....", "....#....", "..#####..", "...###...", "....#....", ".........", "........."},
            "up", new String[]{".........", "....#....", "...###...", "..#####..", "....#....", "....#....", "....#....", ".........", "........."},
            "left", new String[]{".........", ".........", "...#.....", "..##.....", ".######..", "..##.....", "...#.....", ".........", "........."},
            "right", new String[]{".........", ".........", ".....#...", ".....##..", "..######.", ".....##..", ".....#...", ".........", "........."},
            "both", new String[]{".........", ".........", "..#...#..", ".##...##.", "#########", ".##...##.", "..#...#..", ".........", "........."},
            "before", new String[]{".........", ".....#...", "....##...", "...###...", "..####...", "...###...", "....##...", ".....#...", "........."},
            "after", new String[]{".........", "...#.....", "...##....", "...###...", "...####..", "...###...", "...##....", "...#.....", "........."});

    /// A picture in pixels, 9 by 9 (a server's font can draw an arrow as something else).
    void icon(String name, int x, int y, int colour) {
        String[] rows = ICONS.get(name);
        for (int r = 0; r < rows.length; r++) for (int c = 0; c < 9; c++) {
            if (rows[r].charAt(c) != '#') continue;
            int from = c;
            while (c + 1 < 9 && rows[r].charAt(c + 1) == '#') c++;
            g.fill(x + from, y + r, x + c + 1, y + r + 1, colour);
        }
    }

    /// A slider, its value after it.
    void slider(int x, int y, int w, int min, int max, int value, String unit, String tip, IntConsumer set) {
        int track = w - 30;
        if (y + 8 > clipTop && y < clipBottom) bars.add(new Bar(x, y, track, min, max, set));
        boolean o = over(x - 4, y - 3, track + 8, 14) || held != null && held.x == x && held.y == y;
        if (o && tip != null) hint = tip;
        int at = Math.round((Math.max(min, Math.min(max, value)) - min) / (float) (max - min) * track);
        g.fill(x, y + 3, x + track, y + 5, 0xFF34506C);
        g.fill(x, y + 3, x + at, y + 5, ACCENT);
        box(g, x + at - 3, y - 1, 6, 10, o ? 0xFFFEFEFE : LIGHT, 0xFF3A92D6);
        right(value + unit, x + w, y, TITLE);
    }

    /// Ready colours, then any colour from the wheel, across `w`. -1 is the thing's own colour.
    void colours(int x, int y, int w, int[] all, int now, String own, IntConsumer pick, Runnable wheel) {
        boolean found = false;
        int n = all.length + 1, h = 14;
        for (int i = 0; i < n; i++) {
            boolean last = i == n - 1, picked = last ? !found : all[i] == now;
            found |= picked;
            int c = last ? now : all[i], at = i, sx = x + i * (w + 4) / n, cw = x + (i + 1) * (w + 4) / n - 4 - sx;
            boolean o = hot(sx - 1, y - 1, cw + 2, h + 2, last ? "Any color you like" : c < 0 ? own : null, last ? wheel : () -> pick.accept(all[at]));
            if (picked || o) box(g, sx - 2, y - 2, cw + 4, h + 4, picked ? 0xFFFEFEFE : LIGHT, 0);
            if (last && !picked) {
                int[] rainbow = {0xFFFF5F6D, 0xFFFFA14D, 0xFFFFD84D, 0xFF4FD06A, 0xFF4F9BFF, 0xFFB06CFF};
                for (int k = 0; k < 6; k++) g.fill(sx + cw * k / 6, y, sx + cw * (k + 1) / 6, y + h, rainbow[k]);
            } else if (c < 0) {
                box(g, sx, y, cw, h, FoeSettingsScreen.EDGE, FoeSettingsScreen.WELL);
                centre(cw >= 26 ? "Own" : "A", sx + cw / 2 + 1, y + 3, SOFT);
            } else box(g, sx, y, cw, h, (c >> 16 & 0xFF) + (c >> 8 & 0xFF) + (c & 0xFF) < 190 ? 0xFF46627E : Swatch.solid(c), Swatch.solid(c));
        }
    }
    //endregion

    //region Bars: a row of things in a small window
    static final int BAR = 26, SIDE = 7, IN = 5, H = BAR - 2 * IN;

    /// A few things that go together on a bar: how wide they are, and how they're drawn from an x.
    record Group(int w, IntConsumer draw) {}

    static int barWidth(List<Group> groups) {
        int w = 2 * IN + (groups.size() - 1) * (2 * SIDE + 1);
        for (Group p : groups) w += p.w;
        return w;
    }

    /// A bar just as wide as what's on it, a thin line between its groups. Its buttons start IN down.
    int[] bar(List<Group> groups, int cx, int y, int screenW) {
        int w = barWidth(groups), x = Math.max(4, Math.min(screenW - w - 4, cx - w / 2));
        window(g, x, y, w, BAR);
        int at = x + IN;
        for (int i = 0; i < groups.size(); i++) {
            groups.get(i).draw.accept(at);
            at += groups.get(i).w + SIDE;
            if (i < groups.size() - 1) g.fill(at, y + 6, at + 1, y + BAR - 6, FoeSettingsScreen.RULE);
            at += SIDE + 1;
        }
        return new int[]{x, y, w, BAR};
    }

    /// Buttons side by side, each as wide as its word. `on`: the one that's lit (-1: none).
    Group buttons(int y, String[] all, int on, String[] tips, Runnable[] run, java.util.function.IntPredicate off) {
        Font f = Minecraft.getInstance().font;
        int w = -2;
        for (String s : all) w += f.width(s) + 14 + 2;
        return new Group(w, x -> {
            for (int i = 0; i < all.length; i++) {
                int bw = f.width(all[i]) + 14;
                btn(x, y, bw, H, all[i], i == on, false, !off.test(i), tips == null ? null : tips[i], run[i]);
                x += bw + 2;
            }
        });
    }

    /// The way out.
    Group done(int y, Runnable close) {
        int w = Minecraft.getInstance().font.width("Done") + 20;
        return new Group(w, x -> btn(x, y, w, H, "Done", false, true, true, null, close));
    }
    //endregion

    //region The mouse
    boolean click(double x, double y) {
        for (Bar b : bars) if (x >= b.x - 4 && x < b.x + b.w + 4 && y >= b.y - 3 && y < b.y + 11) {
            held = b;
            drag(x);
            return true;
        }
        for (int i = hots.size() - 1; i >= 0; i--) {
            Hot h = hots.get(i);
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
                net.minecraft.client.gui.components.AbstractWidget.playButtonClickSound(Minecraft.getInstance().getSoundManager());
                h.run.run();
                return true;
            }
        }
        return false;
    }

    boolean dragging() {
        return held != null;
    }

    boolean drag(double x) {
        if (held == null) return false;
        double f = Math.max(0, Math.min(1, (x - held.x) / held.w));
        held.set.accept((int) Math.round(held.min + f * (held.max - held.min)));
        return true;
    }

    boolean letGo() {
        boolean was = held != null;
        held = null;
        return was;
    }
    //endregion
}
