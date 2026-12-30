package dannypx.foe.screens;

import dannypx.foe.handler.logic.SessionSummary;
import dannypx.foe.handler.logic.TradeLog;
import dannypx.foe.helper.FoeLocations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import dannypx.foe.compat.GLFW;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * The FOE+ menu's Trade History page (O → Money → Trade History, its key, or /foe trades): every trade you've finished,
 * newest first. Down the left how many and what you came out with over all of them, a search by player, and the list; on
 * the right the trade picked: what you gave and what you got, item by item, each at its worth when the trade finished,
 * and whether you came out ahead. A narrow window has one at a time: the list, then the trade.
 */
final class TradePage implements MenuPage {
    private static final int SEC = 0xFFF5B82E, SEC_DARK = 0xFF5C3F0C, PANEL = 0xFF101F32, LINE = 0xFF1D3650, CARD = 0xFF14283F, CARD_EDGE = 0xFF23425F, WELL = 0xFF0A1624,
            SAY = 0xFF8EA6BD, GREEN = 0xFF6BE37A, RED = 0xFFFF7B7B, GAVE = 0xFFFFAA55, FIELD = 16, WIDE = 480, LIST_W = 176, ROW = 25, ITEM = 24;

    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h;
    private EditBox find;
    /// 0 all, 1 ahead, -1 behind.
    private static int filter = 0;
    private TradeLog.Trade picked;
    /// On a narrow window: the trade is open, over the list.
    private boolean open = false;
    private int scroll = 0, gaveScroll = 0, gotScroll = 0;
    /// Delete clicked once (a second click does it), and when.
    private TradeLog.Trade sure;
    private long sureAt = 0L;
    private int[] gaveAt = {0, 0, 0, 0}, gotAt = {0, 0, 0, 0};

    @Override public String title() { return "Trade History"; }

    @Override public String blurb() { return "Every trade you finished, and whether it was fair."; }

    @Override
    public void opened() {
        open = false;
        picked = null;
        scroll = 0;
        if (find != null) find.setValue("");
    }

    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font;
        this.x = x; this.y = y; this.w = w; this.h = h;
        EditBox b = new EditBox(font, 0, 0, 100, 10, Component.literal("Search player"));
        b.setBordered(false);
        b.setMaxLength(32);
        b.setTextColor(TITLE);
        b.setHint(Component.literal("Search a player").withColor(SAY));
        if (find != null) {
            b.setValue(find.getValue());
            b.setFocused(find.isFocused());
        }
        b.setResponder(t -> scroll = 0);
        find = b;
        find.visible = false;
        return List.of(find);
    }

    private boolean wide() { return w >= WIDE; }

    private List<TradeLog.Trade> shown() {
        List<TradeLog.Trade> out = new ArrayList<>();
        String q = find.getValue().trim().toLowerCase(Locale.ROOT);
        for (TradeLog.Trade t : TradeLog.trades())
            if ((q.isEmpty() || t.partner.toLowerCase(Locale.ROOT).contains(q)) && (filter == 0 || t.verdict() == filter)) out.add(t);
        return out;
    }

    //region Drawing
    @Override
    public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        ink.begin(g, mouseX, mouseY);
        List<TradeLog.Trade> shown = shown();
        if (picked != null && !TradeLog.trades().contains(picked)) picked = null;
        if (picked == null) {
            open = false;
            if (!shown.isEmpty()) picked = shown.getFirst();
        }
        // (a search or Ahead / Behind that leaves it out: the first of those it finds)
        if (!open && !shown.isEmpty() && !shown.contains(picked)) {
            picked = shown.getFirst();
            gaveScroll = gotScroll = 0;
        }
        if (sure != null && System.currentTimeMillis() - sureAt > 6_000L) sure = null;
        find.visible = wide() || !open;
        if (!find.visible) find.setFocused(false);
        if (wide() || !open) list(shown, x, wide() ? LIST_W : w);
        if (wide()) trade(x + LIST_W + PAD, w - LIST_W - PAD);
        else if (open) trade(x, w);
    }

    private void bar(int x, int top, int h, int see, int all, int at, int most) {
        int size = Math.max(12, h * see / Math.max(1, all));
        ink.g.fill(x, top, x + 3, top + h, 0xFF071220);
        ink.g.fill(x, top + (h - size) * at / Math.max(1, most), x + 3, top + (h - size) * at / Math.max(1, most) + size, 0xFF34506C);
    }

    private void list(List<TradeLog.Trade> shown, int x, int w) {
        GuiGraphicsExtractor g = ink.g;
        int l = x + 9, r = x + w - 9;
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 2, SEC);
        // all of them: how many, and what you've come out with
        List<TradeLog.Trade> all = TradeLog.trades();
        long net = 0;
        for (TradeLog.Trade t : all) net += t.net();
        Component n = StudioScreen.bold(String.format(Locale.ROOT, "%,d", all.size()));
        g.text(font, n, l, y + 10, TITLE, false);
        ink.text(all.size() == 1 ? "trade" : "trades", l + font.width(n) + 4, y + 10, SAY);
        Component sum = StudioScreen.bold(signed(net));
        g.text(font, sum, r - font.width(sum), y + 10, net > 0 ? GREEN : net < 0 ? RED : SAY, false);
        if (ink.over(r - font.width(sum) - 2, y + 7, font.width(sum) + 4, 14)) ink.hint = "What you came out with over all of them, about";

        box(g, l, y + 24, r - l, FIELD, find.isFocused() ? SEC : 0xFF2D4C6A, WELL);
        lens(g, l + 6, y + 28, DIM);
        find.setX(l + 17);
        find.setY(y + 28);
        find.setWidth(r - l - 22);

        String[] names = {"All", "Ahead", "Behind"};
        int[] values = {0, 1, -1};
        int px = l, each = (r - l - 8) / 3;
        for (int i = 0; i < 3; i++) {
            int v = values[i], pw = i == 2 ? r - px : each;
            boolean on = filter == v, o = ink.hot(px, y + 44, pw, 15, null, () -> { filter = v; scroll = 0; });
            box(g, px, y + 44, pw, 15, on ? SEC : o ? 0xFF3E6C94 : TILE_EDGE, on ? SEC_DARK : o ? TILE_HOT : TILE);
            ink.centre(names[i], px + pw / 2, y + 48, on ? TITLE : o ? TEXT : DIM);
            px += pw + 4;
        }

        int top = y + 64, room = y + h - 4 - top;
        if (shown.isEmpty()) {
            ink.centre(all.isEmpty() ? "No trades yet" : "No trades like that", x + w / 2, top + room / 2 - 12, TEXT);
            if (all.isEmpty()) ink.centre("They show here once finished", x + w / 2, top + room / 2 + 1, DIM);
            return;
        }
        int see = Math.max(1, room / ROW), row = Math.min(ROW + 4, room / see), most = Math.max(0, shown.size() - see);
        scroll = Math.max(0, Math.min(scroll, most));
        int right = x + w - (most > 0 ? 7 : 0);
        for (int i = 0; i < see && i + scroll < shown.size(); i++) {
            TradeLog.Trade t = shown.get(i + scroll);
            int ry = top + i * row;
            boolean on = t == picked && wide();
            boolean o = ink.hot(x + 4, ry, right - x - 8, row - 1, null, () -> {
                picked = t;
                gaveScroll = gotScroll = 0;
                sure = null;
                open = !wide();
            });
            if (on) {
                g.fill(x + 4, ry, right - 4, ry + row - 1, SEC_DARK);
                g.fill(x + 4, ry, x + 6, ry + row - 1, SEC);
            } else {
                if (o) g.fill(x + 4, ry, right - 4, ry + row - 1, 0xFF152A42);
                if (i > 0) g.fill(l, ry - 1, right - 9, ry, LINE);
            }
            int fy = ry + (row - 1 - 17) / 2, ty = ry + (row - 1 - 19) / 2 + 1;
            face(t.partner, x + 11, fy, 17);
            String v = t.verdict() == 0 ? "Even" : signed(t.net());
            ink.right(v, right - 10, ry + (row - 1 - 8) / 2 + 1, t.verdict() > 0 ? GREEN : t.verdict() < 0 ? RED : DIM);
            ink.text(ink.fit(t.partner, right - 10 - font.width(v) - 5 - (x + 34)), x + 34, ty, TITLE);
            ink.text(when(t.at), x + 34, ty + 11, on ? 0xFFD9C08A : DIM);
        }
        if (most > 0) bar(x + w - 6, top, see * row - 1, see, shown.size(), scroll, most);
    }

    private static PlayerSkin skin(String name) {
        var con = Minecraft.getInstance().getConnection();
        PlayerInfo on = con == null ? null : con.getPlayerInfo(name);
        return on != null ? on.getSkin() : DefaultPlayerSkin.get(UUID.nameUUIDFromBytes(name.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)));
    }

    private void face(String name, int x, int y, int size) {
        PlayerFaceExtractor.extractRenderState(ink.g, skin(name), x, y, size, 0xFFFFFFFF);
    }

    /// The trade picked: who, when and where, both sides, and how you came out.
    private void trade(int x, int w) {
        GuiGraphicsExtractor g = ink.g;
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + w, y + 2, SEC);
        TradeLog.Trade t = picked;
        if (t == null) {
            ink.centre(TradeLog.trades().isEmpty() ? "Finish a trade and it shows here" : "Pick a trade on the left", x + w / 2, y + h / 2 - 4, DIM);
            return;
        }
        int l = x + 9, r = x + w - 9, right = r;
        boolean asked = t == sure;
        String del = asked ? "Sure?" : "Delete";
        int dw = font.width("Delete") + 14;
        boolean od = ink.hot(right - dw, y + 9, dw, FIELD, asked ? "Click again: it can't be undone" : "Take this trade out of your history", () -> {
            if (t == sure) {
                TradeLog.delete(t);
                sure = null;
                picked = null;
            } else {
                sure = t;
                sureAt = System.currentTimeMillis();
            }
        });
        box(g, right - dw, y + 9, dw, FIELD, od || asked ? 0xFFC9555F : 0xFF8E3A42, asked ? 0xFF8E2A32 : od ? 0xFF6B2A34 : 0xFF51212A);
        g.centeredText(font, del, right - dw / 2, y + 14, 0xFFFFD6D6);
        right -= dw + 6;
        if (!wide()) {
            ink.btn(right - 40, y + 9, 40, FIELD, "Back", false, false, true, "Back to your trades", () -> open = false);
            right -= 46;
        }
        face(t.partner, l, y + 8, 20);
        Component who = StudioScreen.bold(t.partner);
        if (l + 27 + font.width(who) <= right) g.text(font, who, l + 27, y + 9, TITLE, false);
        else ink.text(ink.fit(t.partner, right - l - 27), l + 27, y + 9, TITLE);
        String date = date(t.at);
        ink.text(ink.fit(date, right - l - 27), l + 27, y + 20, SAY);
        int ax = l + 27 + font.width(date) + 7;
        if (t.place != null && ax + font.width(t.place) <= right) g.text(font, FoeLocations.styledName(t.place), ax, y + 20, 0xFFFFFFFF, false);

        int top = y + 35, verdictH = 36, bottom = y + h - 8 - verdictH - 6, cw = (r - l - 6) / 2;
        gaveAt = new int[]{l, top, cw, bottom - top};
        gotAt = new int[]{l + cw + 6, top, r - l - cw - 6, bottom - top};
        gaveScroll = side(gaveAt, "You gave", GAVE, t.gave, t.gaveLow(), t.gaveHigh(), gaveScroll);
        gotScroll = side(gotAt, "You got", GREEN, t.got, t.gotLow(), t.gotHigh(), gotScroll);
        verdict(t, l, bottom + 6, r - l, verdictH);
    }

    /// One side: its items (scrolling when there are more than fit), and its total. Returns the scroll.
    private int side(int[] at, String title, int colour, List<TradeLog.Entry> items, long low, long high, int scroll) {
        GuiGraphicsExtractor g = ink.g;
        int x = at[0], y = at[1], w = at[2], h = at[3];
        box(g, x, y, w, h, CARD_EDGE, CARD);
        g.fill(x + 1, y, x + w - 1, y + 2, colour);
        int unpriced = 0;
        for (TradeLog.Entry e : items) if (!e.priced) unpriced++;
        g.text(font, StudioScreen.bold(title), x + 7, y + 8, colour, false);
        String total = TradeLog.range(low, high) + (unpriced > 0 ? "+" : "");
        ink.right(total, x + w - 7, y + 8, TITLE);
        if (unpriced > 0 && ink.over(x + w - 7 - font.width(total), y + 6, font.width(total), 12)) ink.hint = unpriced + (unpriced == 1 ? " thing has" : " things have") + " no price set";
        g.fill(x + 7, y + 19, x + w - 7, y + 20, LINE);
        int top = y + 21, rows = Math.max(1, (h - 23) / ITEM), most = Math.max(0, items.size() - rows);
        scroll = Math.max(0, Math.min(scroll, most));
        if (items.isEmpty()) ink.text("Nothing", x + 7, top + 8, DIM);
        int right = x + w - 7 - (most > 0 ? 5 : 0);
        for (int i = 0; i < rows && scroll + i < items.size(); i++) {
            TradeLog.Entry e = items.get(scroll + i);
            int ry = top + i * ITEM;
            if (i > 0) g.fill(x + 7, ry, right, ry + 1, LINE);
            boolean o = ink.over(x + 1, ry, w - 2, ITEM);
            if (o) g.fill(x + 2, ry + 1, right + 4, ry + ITEM, 0xFF1B3450);
            ItemStack pic = TradeLog.picture(e);
            if (pic != null && !pic.isEmpty()) {
                try {
                    g.item(pic, x + 6, ry + 4);
                } catch (RuntimeException ignored) {
                    // (a picture the pack hasn't)
                }
            }
            String value = e.priced ? TradeLog.range(e.low, e.high) : "No price";
            ink.right(value, right, ry + 4, e.priced ? TITLE : DIM);
            String name = e.name + (e.count > 1 && !"money".equals(e.kind) ? " x" + dannypx.foe.handler.store.PetPrices.format(e.count) : ""), sub = e.sub == null ? "" : e.sub;
            int beside = right - font.width(value) - 5 - (x + 27);
            String cut = ink.fit(name, beside);
            // (a name too long for beside its price goes on under it, in place of what it is)
            List<FormattedCharSequence> over = cut.equals(name) ? List.of() : font.split(Component.literal(name), beside);
            if (over.size() == 2 && font.width(over.get(1)) <= right - (x + 27)) {
                for (int k = 0; k < 2; k++) g.text(font, over.get(k), x + 27, ry + 4 + k * 10, 0xFF000000 | e.color, false);
            } else {
                ink.text(cut, x + 27, ry + 4, 0xFF000000 | e.color);
                ink.text(ink.fit(sub, right - (x + 27)), x + 27, ry + 14, DIM);
            }
            if (o) {
                List<FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(name).withColor(e.color).getVisualOrderText());
                if (!sub.isEmpty()) tip.add(Component.literal(sub).withColor(DIM & 0xFFFFFF).getVisualOrderText());
                tip.add(Component.literal(e.priced ? "Worth " + value + " then" : "No price was set for it").withColor(SEC & 0xFFFFFF).getVisualOrderText());
                g.setTooltipForNextFrame(tip, ink.mx, ink.my);
            }
        }
        if (most > 0) bar(x + w - 6, top, rows * ITEM - 1, rows, items.size(), scroll, most);
        return scroll;
    }

    /// How you came out, and the two sides against each other.
    private void verdict(TradeLog.Trade t, int x, int y, int w, int h) {
        GuiGraphicsExtractor g = ink.g;
        int v = t.verdict();
        box(g, x, y, w, h, v > 0 ? 0xFF2F8A4A : v < 0 ? 0xFF8E3A42 : CARD_EDGE, v > 0 ? 0xFF173D25 : v < 0 ? 0xFF3A1A22 : CARD);
        long lo = t.gotLow() - t.gaveHigh(), hi = t.gotHigh() - t.gaveLow();
        String words = v > 0 ? "You came out ahead by about " : v < 0 ? "You came out behind by about " : lo != hi ? "About even: it depends on the pets' prices" : "About even";
        String amount = v > 0 ? TradeLog.range(Math.max(0, lo), hi) : v < 0 ? TradeLog.range(Math.max(0, -hi), -lo) : "";
        Component bold = StudioScreen.bold(amount);
        if (font.width(words) + font.width(bold) > w - 16) words = v > 0 ? "Ahead by about " : v < 0 ? "Behind by about " : "About even";
        ink.text(words, x + 8, y + 8, TITLE);
        g.text(font, bold, x + 8 + font.width(words), y + 8, v > 0 ? GREEN : RED, false);
        long gave = (t.gaveLow() + t.gaveHigh()) / 2, got = (t.gotLow() + t.gotHigh()) / 2;
        int bx = x + 8, bw = w - 16, by = y + h - 13;
        g.fill(bx, by, bx + bw, by + 6, 0xFF071220);
        if (gave + got > 0) {
            int split = (int) Math.round(bw * (double) gave / (gave + got));
            if (split > 0) g.fill(bx, by, bx + split, by + 6, GAVE);
            if (bw - split - 1 > 0) g.fill(bx + split + 1, by, bx + bw, by + 6, GREEN);
        }
    }

    /// "+$120K", "-$45K", "$0".
    private static String signed(long v) {
        return v == 0 ? "$0" : (v > 0 ? "+" : "-") + SessionSummary.money(Math.abs(v));
    }

    /// "5m ago", "2h ago", "Yesterday", "Nov 28".
    private static String when(long at) {
        long s = Math.max(0, (System.currentTimeMillis() - at) / 1000);
        if (s < 60) return "Just now";
        if (s < 3600) return s / 60 + "m ago";
        Calendar now = Calendar.getInstance(), then = Calendar.getInstance();
        then.setTimeInMillis(at);
        if (sameDay(now, then)) return s / 3600 + "h ago";
        now.add(Calendar.DAY_OF_YEAR, -1);
        return sameDay(now, then) ? "Yesterday" : SessionSummary.date(at);
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    /// "Nov 30, 9:42 PM".
    private static String date(long at) {
        return new java.text.SimpleDateFormat("MMM d, h:mm a", Locale.ENGLISH).format(new java.util.Date(at));
    }
    //endregion

    //region The mouse and the keys
    @Override
    public Component hint() {
        String s = ink.hint != null ? ink.hint : TradeLog.trades().isEmpty() ? "" : w >= WIDE ? "Worth goes by your own prices when each trade finished" : "Worth by your prices back then";
        return Component.literal(ink.fit(s, w - 72)).withColor(DIM);
    }

    @Override public int footRoom() { return w - 72; }

    @Override
    public boolean click(double x, double y) {
        TradeLog.Trade asked = sure;
        boolean hit = ink.click(x, y);
        // anything else clicked: no longer asking
        if (asked != null && asked == sure) sure = null;
        if (hit) find.setFocused(false);
        return hit;
    }

    private static boolean in(int[] r, double x, double y) {
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        int by = -(int) Math.signum(dy);
        boolean trade = wide() || open;
        if (trade && in(gaveAt, mx, my)) gaveScroll += by;
        else if (trade && in(gotAt, mx, my)) gotScroll += by;
        else if ((wide() || !open) && mx >= x && mx < x + (wide() ? LIST_W : w) && my >= y && my < y + h) scroll += by;
        else return false;      // (kept within them as they're drawn)
        return true;
    }

    @Override
    public boolean key(KeyEvent e) {
        int key = e.key();
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (!wide() && open) { open = false; return true; }
            if (!find.getValue().isEmpty()) { find.setValue(""); find.setFocused(false); return true; }
            return false;
        }
        // up and down the list
        if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP) {
            List<TradeLog.Trade> all = shown();
            int i = all.indexOf(picked) + (key == GLFW.GLFW_KEY_DOWN ? 1 : -1);
            if (i >= 0 && i < all.size()) {
                picked = all.get(i);
                gaveScroll = gotScroll = 0;
                if (i < scroll) scroll = i;
                int see = Math.max(1, (h - 68) / ROW);
                if (i >= scroll + see) scroll = i - see + 1;
            }
            return true;
        }
        return false;
    }
    //endregion
}
