package dannypx.foe.screens;

import dannypx.foe.handler.logic.SessionSummary;
import dannypx.foe.handler.logic.TradeLog;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Trade History (O → Tools, or /foe trades): every trade you've finished, newest first, with what you came out ahead or
 * behind on each. On the left the list (search by player; All, Ahead or Behind) under the total of them all; on the
 * right the trade picked: what you gave and what you got, item by item, each at its worth when the trade finished,
 * and the verdict. Worth is from your own prices then (fish at their sell value, pets a range).
 */
public class TradeHistoryScreen extends Screen {
    private static final int RED = 0xFFE06464, WELL = AutotipScreen.WELL;
    private static final int ROW = 22, ITEM = 22;

    private final Screen parent;
    private int px, py, pw, ph, sx, sw, dx, dw, listTop, listBottom, colTop, colBottom;
    private EditBox search;
    private String query = "";
    /// 0 all, 1 ahead, -1 behind.
    private int filter = 0;
    private TradeLog.Trade picked;
    private int listScroll = 0, gaveScroll = 0, gotScroll = 0;

    public TradeHistoryScreen(Screen parent) {
        super(Component.literal("Trade History"));
        this.parent = parent;
    }

    private List<TradeLog.Trade> shown() {
        List<TradeLog.Trade> out = new ArrayList<>();
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (TradeLog.Trade t : TradeLog.trades()) {
            if (!q.isEmpty() && !t.partner.toLowerCase(Locale.ROOT).contains(q)) continue;
            if (filter != 0 && t.verdict() != filter) continue;
            out.add(t);
        }
        return out;
    }

    @Override
    protected void init() {
        pw = Math.min(width - 12, 480);
        ph = Math.min(height - 12, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        sx = px + 10;
        sw = Math.min(150, (pw - 20) * 33 / 100);
        dx = sx + sw + 12;
        dw = px + pw - 10 - dx;
        listTop = py + 117;
        listBottom = py + ph - 10;
        colTop = py + 58;
        colBottom = py + ph - 62;

        int doneW = SoundsScreen.fit("Done");
        addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - doneW, py + 10, doneW, 18, Component.literal("Done"), true, b -> onClose()));

        search = new EditBox(font, sx + 5, py + 82, sw - 10, 10, Component.literal("Search player"));
        search.setBordered(false);
        search.setMaxLength(32);
        search.setValue(query);
        search.setHint(Component.literal("Search player...").withColor(SoundsScreen.FAINT & 0xFFFFFF));
        search.setResponder(v -> {
            query = v;
            listScroll = 0;
        });
        addRenderableWidget(search);

        String[] names = {"All", "Ahead", "Behind"};
        int[] values = {0, 1, -1};
        int cx = sx;
        for (int i = 0; i < names.length; i++) {
            int v = values[i];
            int w = font.width(names[i]) + 12;
            addRenderableWidget(new SoundsScreen.Flat(cx, py + 98, w, 14, Component.literal(names[i]),
                    filter == v ? SoundsScreen.Look.MAIN : SoundsScreen.Look.NORMAL, b -> {
                filter = v;
                listScroll = 0;
                rebuildWidgets();
            }));
            cx += w + 3;
        }

        List<TradeLog.Trade> list = shown();
        if (picked == null || !TradeLog.trades().contains(picked)) picked = list.isEmpty() ? null : list.getFirst();
        if (picked != null) {
            int dw2 = SoundsScreen.fit("Delete");
            addRenderableWidget(new SoundsScreen.Flat(px + pw - 10 - dw2, py + 39, dw2, 14, Component.literal("Delete"), SoundsScreen.Look.DANGER, b -> {
                TradeLog.Trade t = picked;
                minecraft.setScreen(new net.minecraft.client.gui.screens.ConfirmScreen(yes -> {
                    if (yes) {
                        TradeLog.delete(t);
                        picked = null;
                    }
                    minecraft.setScreen(this);
                }, Component.literal("Delete this trade?"), Component.literal("The trade with " + t.partner + " is taken out of your Trade History. It can't be undone."),
                        Component.literal("Delete").withStyle(ChatFormatting.RED), Component.literal("Cancel")));
            }).tip("Take this trade out of your history"));
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.renderBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, 0x60000000);
        SoundsScreen.card(g, px, py, pw, ph, SoundsScreen.BG);
        SoundsScreen.outline(g, px, py, pw, ph, SoundsScreen.LINE);
        g.fill(px + 12, py + 10, px + 15, py + 26, SoundsScreen.ACC);
        g.drawString(font, Component.literal("Trade History").withStyle(ChatFormatting.BOLD), px + 20, py + 10, SoundsScreen.TXT, false);
        g.drawString(font, "Every finished trade, with foe+'s value estimate", px + 20, py + 21, SoundsScreen.DIM, false);
        g.fill(px + 10, py + 34, px + pw - 10, py + 35, SoundsScreen.LINE);

        // all of them: how many, and what you've come out with
        List<TradeLog.Trade> all = TradeLog.trades();
        long net = 0;
        for (TradeLog.Trade t : all) net += t.net();
        SoundsScreen.card(g, sx, py + 41, sw, 30, SoundsScreen.CARD);
        g.drawString(font, "ALL TRADES", sx + 6, py + 45, SoundsScreen.FAINT, false);
        g.drawString(font, Component.literal(String.valueOf(all.size())).withStyle(ChatFormatting.BOLD), sx + 6, py + 57, SoundsScreen.TXT, false);
        g.drawString(font, all.size() == 1 ? "trade" : "trades", sx + 8 + font.width(Component.literal(String.valueOf(all.size())).withStyle(ChatFormatting.BOLD)), py + 57, SoundsScreen.DIM, false);
        g.drawString(font, "NET", sx + sw - 6 - font.width("NET"), py + 45, SoundsScreen.FAINT, false);
        Component n = Component.literal(signed(net)).withStyle(ChatFormatting.BOLD);
        g.drawString(font, n, sx + sw - 6 - font.width(n), py + 57, net > 0 ? SoundsScreen.GREEN : net < 0 ? RED : SoundsScreen.DIM, false);

        // the search well
        SoundsScreen.card(g, sx, py + 78, sw, 16, WELL);
        SoundsScreen.outline(g, sx, py + 78, sw, 16, search != null && search.isFocused() ? SoundsScreen.ACC : SoundsScreen.LINE);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        renderList(g, mouseX, mouseY);
        renderPicked(g, mouseX, mouseY);
    }

    private void renderList(GuiGraphics g, int mouseX, int mouseY) {
        List<TradeLog.Trade> list = shown();
        if (list.isEmpty()) {
            String msg = TradeLog.trades().isEmpty() ? "No trades yet" : "No trades match";
            g.drawString(font, msg, sx + 6, listTop + 6, SoundsScreen.FAINT, false);
            if (TradeLog.trades().isEmpty()) {
                int y = listTop + 20;
                for (var line : font.split(Component.literal("Trades you finish from now on show up here."), sw - 12)) {
                    g.drawString(font, line, sx + 6, y, SoundsScreen.FAINT, false);
                    y += 10;
                }
            }
            return;
        }
        int rows = Math.max(1, (listBottom - listTop) / (ROW + 2));
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, list.size() - rows)));
        g.enableScissor(sx, listTop, sx + sw, listBottom);
        for (int i = 0; i < rows && listScroll + i < list.size(); i++) {
            TradeLog.Trade t = list.get(listScroll + i);
            int y = listTop + i * (ROW + 2);
            boolean sel = t == picked;
            boolean hot = !sel && mouseX >= sx && mouseX < sx + sw && mouseY >= y && mouseY < y + ROW;
            SoundsScreen.card(g, sx, y, sw, ROW, sel ? SoundsScreen.CARD2 : hot ? 0xFF1C2531 : SoundsScreen.CARD);
            if (sel) {
                SoundsScreen.outline(g, sx, y, sw, ROW, 0xFF2E5C73);
                g.fill(sx, y + 3, sx + 2, y + ROW - 3, SoundsScreen.ACC);
            }
            String v = verdictShort(t);
            int vc = t.verdict() > 0 ? SoundsScreen.GREEN : t.verdict() < 0 ? RED : SoundsScreen.DIM;
            g.drawString(font, font.plainSubstrByWidth(t.partner, sw - 14 - font.width(v)), sx + 7, y + 3, SoundsScreen.TXT, false);
            g.drawString(font, when(t.at), sx + 7, y + 12, SoundsScreen.FAINT, false);
            g.drawString(font, v, sx + sw - 6 - font.width(v), y + 7, vc, false);
        }
        g.disableScissor();
        if (list.size() > rows) {
            int h = listBottom - listTop;
            g.fill(sx + sw + 3, listTop, sx + sw + 5, listBottom, 0xFF1A222D);
            int bar = Math.max(8, h * rows / list.size());
            int top = listTop + (h - bar) * listScroll / Math.max(1, list.size() - rows);
            SoundsScreen.card(g, sx + sw + 3, top, 2, bar, 0xFF4A5868);
        }
    }

    private void renderPicked(GuiGraphics g, int mouseX, int mouseY) {
        TradeLog.Trade t = picked;
        if (t == null) {
            SoundsScreen.centered(g, font, TradeLog.trades().isEmpty() ? "Finish a trade and it'll show here" : "Pick a trade on the left",
                    dx + dw / 2, py + ph / 2 - 4, SoundsScreen.FAINT);
            return;
        }
        Component who = Component.literal(t.partner).withStyle(ChatFormatting.BOLD);
        g.drawString(font, who, dx, py + 42, SoundsScreen.TXT, false);
        String about = date(t.at) + (t.place == null ? "" : "  ·  ");
        int ax = dx + font.width(who) + 8;
        int room = px + pw - 10 - SoundsScreen.fit("Delete") - 6 - ax;
        g.drawString(font, font.plainSubstrByWidth(about, room), ax, py + 42, SoundsScreen.DIM, false);
        if (t.place != null && font.width(about) < room)
            g.drawString(font, dannypx.foe.helper.FoeLocations.styledName(font.plainSubstrByWidth(t.place, room - font.width(about))), ax + font.width(about), py + 42, 0xFFFFFFFF, false);

        int cw = (dw - 6) / 2;
        gaveScroll = column(g, dx, cw, "YOU GAVE", 0xFFFFAA55, t.gave, t.gaveLow(), t.gaveHigh(), gaveScroll, mouseX, mouseY);
        gotScroll = column(g, dx + cw + 6, cw, "YOU GOT", SoundsScreen.GREEN, t.got, t.gotLow(), t.gotHigh(), gotScroll, mouseX, mouseY);

        // the verdict, and a bar of the two sides
        int vy = colBottom + 6, vh = 34;
        int v = t.verdict();
        int fill = v > 0 ? 0xFF15301F : v < 0 ? 0xFF33171A : SoundsScreen.CARD;
        int edge = v > 0 ? 0xFF2E6B45 : v < 0 ? 0xFF6B2A2F : SoundsScreen.LINE;
        SoundsScreen.card(g, dx, vy, dw, vh, fill);
        SoundsScreen.outline(g, dx, vy, dw, vh, edge);
        long lo = t.gotLow() - t.gaveHigh(), hi = t.gotHigh() - t.gaveLow();
        String words;
        String amount = "";
        int amountColor = SoundsScreen.TXT;
        if (v > 0) {
            words = "You came out ahead by about ";
            amount = TradeLog.range(Math.max(0, lo), hi);
            amountColor = SoundsScreen.GREEN;
        } else if (v < 0) {
            words = "You came out behind by about ";
            amount = TradeLog.range(Math.max(0, -hi), -lo);
            amountColor = RED;
        } else words = lo != hi ? "About even (it depends on the pets' prices)" : "About even";
        g.drawString(font, words, dx + 8, vy + 6, SoundsScreen.TXT, false);
        if (!amount.isEmpty())
            g.drawString(font, Component.literal(amount).withStyle(ChatFormatting.BOLD), dx + 8 + font.width(words), vy + 6, amountColor, false);
        long gaveMid = (t.gaveLow() + t.gaveHigh()) / 2, gotMid = (t.gotLow() + t.gotHigh()) / 2;
        int bx = dx + 8, bl = dw - 16;
        if (gaveMid + gotMid > 0) {
            int split = (int) Math.round(bl * (double) gaveMid / (gaveMid + gotMid));
            if (split > 0) SoundsScreen.card(g, bx, vy + 20, split, 6, 0xFFFFAA55);
            if (bl - split - 1 > 0) SoundsScreen.card(g, bx + split + 1, vy + 20, bl - split - 1, 6, SoundsScreen.GREEN);
        } else SoundsScreen.card(g, bx, vy + 20, bl, 6, SoundsScreen.LINE);
        String note = "Estimates from your own prices when the trade finished.";
        g.drawString(font, font.plainSubstrByWidth(note, dw), dx, vy + vh + 4, SoundsScreen.FAINT, false);
    }

    /// One side's column: its items (scrolling when there are more than fit) and its total. Returns the scroll.
    private int column(GuiGraphics g, int x, int w, String title, int color, List<TradeLog.Entry> items, long low, long high,
                       int scroll, int mouseX, int mouseY) {
        SoundsScreen.card(g, x, colTop, w, colBottom - colTop, SoundsScreen.CARD);
        g.fill(x + 1, colTop, x + w - 1, colTop + 2, color);
        g.drawString(font, title, x + 7, colTop + 6, color, false);
        int top = colTop + 19, bottom = colBottom - 21;
        int rows = Math.max(1, (bottom - top) / ITEM);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, items.size() - rows)));
        if (items.isEmpty()) g.drawString(font, "Nothing", x + 7, top + 4, SoundsScreen.FAINT, false);
        int unpriced = 0;
        for (TradeLog.Entry e : items) if (!e.priced) unpriced++;
        for (int i = 0; i < rows && scroll + i < items.size(); i++) {
            TradeLog.Entry e = items.get(scroll + i);
            int y = top + i * ITEM;
            SoundsScreen.card(g, x + 5, y, w - 10 - (items.size() > rows ? 4 : 0), ITEM - 2, SoundsScreen.CARD2);
            ItemStack pic = picture(e);
            if (!pic.isEmpty()) g.renderItem(pic, x + 7, y + 2);
            String value = e.priced ? TradeLog.range(e.low, e.high) : "—";
            int right = x + w - 9 - (items.size() > rows ? 4 : 0);
            int nameRoom = right - font.width(value) - 6 - (x + 26);
            String name = e.name + (e.count > 1 && !e.kind.equals("money") ? " x" + dannypx.foe.handler.store.PetPrices.format(e.count) : "");
            g.drawString(font, font.plainSubstrByWidth(name, Math.max(10, nameRoom)), x + 26, y + 2, 0xFF000000 | e.color, false);
            g.drawString(font, font.plainSubstrByWidth(e.sub == null ? "" : e.sub, right - (x + 26)), x + 26, y + 11, SoundsScreen.FAINT, false);
            g.drawString(font, value, right - font.width(value), y + 2, e.priced ? SoundsScreen.TXT : SoundsScreen.FAINT, false);
            if (mouseX >= x + 5 && mouseX < right && mouseY >= y && mouseY < y + ITEM - 2) {
                List<net.minecraft.util.FormattedCharSequence> tip = new ArrayList<>();
                tip.add(Component.literal(name).withColor(e.color).getVisualOrderText());
                if (e.sub != null && !e.sub.isEmpty()) tip.add(Component.literal(e.sub).withStyle(ChatFormatting.GRAY).getVisualOrderText());
                tip.add(Component.literal(e.priced ? "Worth " + value : "No price set for it").withStyle(ChatFormatting.GOLD).getVisualOrderText());
                g.setTooltipForNextFrame(tip, mouseX, mouseY);
            }
        }
        if (items.size() > rows) {
            int h = rows * ITEM - 2;
            g.fill(x + w - 7, top, x + w - 5, top + h, 0xFF1A222D);
            int bar = Math.max(8, h * rows / items.size());
            int bt = top + (h - bar) * scroll / Math.max(1, items.size() - rows);
            SoundsScreen.card(g, x + w - 7, bt, 2, bar, 0xFF4A5868);
        }
        g.fill(x + 7, colBottom - 18, x + w - 7, colBottom - 17, SoundsScreen.LINE);
        g.drawString(font, "Total", x + 7, colBottom - 12, SoundsScreen.DIM, false);
        String total = TradeLog.range(low, high) + (unpriced > 0 ? "+" : "");
        g.drawString(font, total, x + w - 8 - font.width(total), colBottom - 12, SoundsScreen.TXT, false);
        return scroll;
    }

    private static ItemStack picture(TradeLog.Entry e) {
        return TradeLog.picture(e);
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double x = event.x(), y = event.y();
        if (x >= sx && x < sx + sw && y >= listTop && y < listBottom) {
            int i = (int) ((y - listTop) / (ROW + 2));
            List<TradeLog.Trade> list = shown();
            if (listScroll + i < list.size() && (y - listTop) % (ROW + 2) < ROW) {
                picked = list.get(listScroll + i);
                gaveScroll = gotScroll = 0;
                if (search.isFocused()) { search.setFocused(false); setFocused(null); }
                rebuildWidgets();
                return true;
            }
        }
        if (getFocused() instanceof EditBox box) { box.setFocused(false); setFocused(null); }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (vertical == 0) return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
        int step = vertical > 0 ? -1 : 1;
        if (mouseX >= sx && mouseX < sx + sw + 6 && mouseY >= listTop && mouseY < listBottom) {
            listScroll = Math.max(0, listScroll + step);
            return true;
        }
        int cw = (dw - 6) / 2;
        if (mouseY >= colTop && mouseY < colBottom) {
            if (mouseX >= dx && mouseX < dx + cw) { gaveScroll = Math.max(0, gaveScroll + step); return true; }
            if (mouseX >= dx + cw + 6 && mouseX < dx + dw) { gotScroll = Math.max(0, gotScroll + step); return true; }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    /// "+$120K", "-$45K", "$0".
    private static String signed(long v) {
        if (v == 0) return "$0";
        return (v > 0 ? "+" : "-") + SessionSummary.money(Math.abs(v));
    }

    private static String verdictShort(TradeLog.Trade t) {
        return t.verdict() == 0 ? "even" : signed(t.net());
    }

    /// "5m ago", "2h ago", "Yesterday", "Nov 28".
    private static String when(long at) {
        long s = Math.max(0, (System.currentTimeMillis() - at) / 1000);
        if (s < 60) return "Just now";
        if (s < 3600) return (s / 60) + "m ago";
        java.util.Calendar now = java.util.Calendar.getInstance(), then = java.util.Calendar.getInstance();
        then.setTimeInMillis(at);
        boolean today = now.get(java.util.Calendar.YEAR) == then.get(java.util.Calendar.YEAR)
                && now.get(java.util.Calendar.DAY_OF_YEAR) == then.get(java.util.Calendar.DAY_OF_YEAR);
        if (today) return (s / 3600) + "h ago";
        now.add(java.util.Calendar.DAY_OF_YEAR, -1);
        boolean yesterday = now.get(java.util.Calendar.YEAR) == then.get(java.util.Calendar.YEAR)
                && now.get(java.util.Calendar.DAY_OF_YEAR) == then.get(java.util.Calendar.DAY_OF_YEAR);
        if (yesterday) return "Yesterday";
        return SessionSummary.date(at);
    }

    /// "Nov 30, 9:42 PM".
    private static String date(long at) {
        return new java.text.SimpleDateFormat("MMM d, h:mm a", Locale.ENGLISH).format(new java.util.Date(at));
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
