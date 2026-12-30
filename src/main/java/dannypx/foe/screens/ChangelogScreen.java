package dannypx.foe.screens;

import dannypx.foe.handler.io.ChangelogFetcherHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * FOE+'s changelog in a solid window like the FOE+ menu: every version down the left (newest first), and the chosen
 * version's notes on the right, split into New, Changed and Fixed, each item a bold title with its details under it.
 */
public class ChangelogScreen extends Screen implements ChangelogFetcherHandler.Listener, MenuScale.Fits {
    static final int EDGE = 0xFF34506C, RIM = 0xFF162638, WIN = 0xFF0D1A28, LIST = 0xFF0B1724, SEL = 0xFF1B3450,
            ACCENT = 0xFFFFC83C, GOLD = 0xFFFFD966, DIM = 0xFF96AABE, BODY = 0xFFB9C3D0, WELL = 0xFF08121C, WARN = 0xFFFF5C5C;
    static final int HEAD = 40, FOOT = 30, P = 12, LIST_W = 104, ROW_H = 24;

    private record Section(String label, int color, List<String[]> items) {}

    /// "New", "Changed", "Fixed", then anything else, each with its colour.
    private static final String[][] KINDS = {{"new", "✦ NEW"}, {"changed", "✎ CHANGED"}, {"fixed", "✔ FIXED"}};
    private static final int[] KIND_COLORS = {0xFF6BE37A, 0xFF6EBEFF, 0xFFFF8C64};
    private static final Pattern AUTHOR = Pattern.compile("\\s+by\\s+@\\S+\\s*$");
    private static final Pattern KIND = Pattern.compile("^(New|Changed|Fixed)\\s*:\\s*", Pattern.CASE_INSENSITIVE);

    /// One drawn line of the notes: text (or a section bar), where, how.
    private record Line(FormattedCharSequence text, int color, int indent, int y, int kind) {}
    private static final int TEXT = 0, BAR = 1, DOT = 2, WARNING = 3;

    private final Screen parent;
    private int wx, wy, ww, wh;
    private int selected = 0;
    private double scroll = 0, listScroll = 0;
    private int contentH = 0;
    private final List<Line> lines = new ArrayList<>();
    private final List<Integer> barColors = new ArrayList<>();
    private boolean dragging = false;

    public ChangelogScreen(Screen parent) {
        super(Component.literal("FOE+ Changelog"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        ww = Math.min(640, width - 16);
        wh = Math.min(420, height - 16);
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
        addRenderableWidget(new Flat(wx + ww - P - 70, wy + wh - FOOT + 6, 70, 18, Component.literal("Done"), b -> onClose()));
        ChangelogFetcherHandler.instance().addListener(this);
        ChangelogFetcherHandler.instance().fetch(false);
        rebuild();
    }

    @Override
    public void removed() {
        ChangelogFetcherHandler.instance().removeListener(this);
        super.removed();
    }

    @Override
    public void onChangelogUpdated() {
        Minecraft.getInstance().execute(this::rebuild);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<ChangelogFetcherHandler.ChangelogEntry> entries() {
        List<ChangelogFetcherHandler.ChangelogEntry> e = ChangelogFetcherHandler.instance().getEntries();
        return e == null ? List.of() : e;
    }

    private static String version(ChangelogFetcherHandler.ChangelogEntry e) {
        return e.versionNumber().replaceFirst("\\+.*$", "");
    }

    // region Layout
    private int contentX() { return wx + P + LIST_W + 12; }
    private int contentW() { return wx + ww - P - 8 - contentX(); }
    private int top() { return wy + HEAD + 4; }
    private int bottom() { return wy + wh - FOOT; }

    /// The chosen version's notes, laid out: warnings (a "# ..." line) in red, then New / Changed / Fixed / Other.
    private void rebuild() {
        lines.clear();
        barColors.clear();
        scroll = 0;
        List<ChangelogFetcherHandler.ChangelogEntry> all = entries();
        if (all.isEmpty() || font == null) { contentH = 0; return; }
        selected = Math.max(0, Math.min(selected, all.size() - 1));
        ChangelogFetcherHandler.ChangelogEntry e = all.get(selected);
        int w = contentW() - 4, y = 26;

        List<String> warnings = new ArrayList<>();
        List<List<String[]>> groups = new ArrayList<>();
        for (int i = 0; i <= KINDS.length; i++) groups.add(new ArrayList<>());
        for (String raw : e.changelog().split("\n")) {
            String l = raw.trim();
            if (l.isEmpty() || l.startsWith("##")) continue;
            if (l.startsWith("# ")) { warnings.add(l.substring(2).trim()); continue; }
            if (l.startsWith("- ") || l.startsWith("* ")) l = l.substring(2).trim();
            l = AUTHOR.matcher(l).replaceFirst("").replace("**", "").replace("`", "");
            int g = KINDS.length;
            Matcher k = KIND.matcher(l);
            if (k.find()) {
                String kind = k.group(1).toLowerCase(Locale.ROOT);
                for (int i = 0; i < KINDS.length; i++) if (KINDS[i][0].equals(kind)) g = i;
                l = l.substring(k.end());
            }
            // "Title: details" (a short title before the first colon), else all details
            int colon = l.indexOf(": ");
            String title = colon > 0 && colon <= 70 ? l.substring(0, colon) : l;
            String rest = colon > 0 && colon <= 70 ? l.substring(colon + 2) : "";
            if (!title.isEmpty()) title = Character.toUpperCase(title.charAt(0)) + title.substring(1);
            if (!rest.isEmpty()) rest = Character.toUpperCase(rest.charAt(0)) + rest.substring(1);
            groups.get(g).add(new String[]{title, rest});
        }
        for (String warn : warnings) {
            for (FormattedCharSequence s : font.split(Component.literal(warn), w)) {
                lines.add(new Line(s, WARN, 0, y, WARNING));
                y += 11;
            }
            y += 6;
        }
        for (int g = 0; g < groups.size(); g++) {
            List<String[]> items = groups.get(g);
            if (items.isEmpty()) continue;
            int color = g < KINDS.length ? KIND_COLORS[g] : 0xFFD0D8E4;
            String label = (g < KINDS.length ? KINDS[g][1] : "• OTHER") + "  (" + items.size() + ")";
            lines.add(new Line(Component.literal(label).getVisualOrderText(), color, 0, y, BAR));
            barColors.add(color);
            y += 22;
            for (String[] it : items) {
                boolean first = true;
                for (FormattedCharSequence s : font.split(Component.literal(it[0]).withStyle(st -> st.withBold(true)), w - 12)) {
                    if (first) lines.add(new Line(null, color, 2, y + 3, DOT));
                    lines.add(new Line(s, 0xFFFFFFFF, 12, y, TEXT));
                    y += 11;
                    first = false;
                }
                if (!it[1].isEmpty()) for (FormattedCharSequence s : font.split(Component.literal(it[1]), w - 12)) {
                    lines.add(new Line(s, BODY, 12, y, TEXT));
                    y += 10;
                }
                y += 6;
            }
            y += 4;
        }
        contentH = y;
    }
    // endregion

    // region Drawing
    private static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int edge, int fill) {
        g.fill(x, y, x + w, y + h, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractBackground(g, mouseX, mouseY, delta);
        g.fill(0, 0, width, height, 0x60000000);
        for (int i = 1; i <= 6; i++) box(g, wx - 2 - i, wy - 2 - i, ww + 4 + 2 * i, wh + 4 + 2 * i, ((int) (0x30 * (1 - i / 7f))) << 24, 0);
        box(g, wx - 2, wy - 2, ww + 4, wh + 4, EDGE, RIM);
        box(g, wx - 1, wy - 1, ww + 2, wh + 2, RIM, WIN);
        g.text(font, Component.literal("FOE+ Changelog").withStyle(st -> st.withBold(true)), wx + P, wy + 9, 0xFFFFFFFF, true);
        g.text(font, "What's new in each version", wx + P, wy + 22, DIM, false);
        g.fill(wx + P, wy + HEAD - 2, wx + ww - P, wy + HEAD - 1, EDGE);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        List<ChangelogFetcherHandler.ChangelogEntry> all = entries();
        int top = top(), bottom = bottom();

        // the versions down the left
        int lx = wx + P;
        box(g, lx, top, LIST_W, bottom - top - 4, EDGE, LIST);
        g.enableScissor(lx + 1, top + 1, lx + LIST_W - 1, bottom - 5);
        for (int i = 0; i < all.size(); i++) {
            int ry = top + 2 + i * ROW_H - (int) listScroll;
            if (ry + ROW_H < top || ry > bottom) continue;
            boolean on = i == selected, hot = !on && mouseX >= lx && mouseX < lx + LIST_W && mouseY >= ry && mouseY < ry + ROW_H && mouseY < bottom - 4;
            if (on) { g.fill(lx + 1, ry, lx + LIST_W - 1, ry + ROW_H - 2, SEL); g.fill(lx + 1, ry, lx + 3, ry + ROW_H - 2, ACCENT); }
            else if (hot) g.fill(lx + 1, ry, lx + LIST_W - 1, ry + ROW_H - 2, 0xFF13263A);
            ChangelogFetcherHandler.ChangelogEntry e = all.get(i);
            g.text(font, Component.literal(version(e)).withStyle(st -> st.withBold(true)), lx + 8, ry + 3, on ? GOLD : 0xFFDCE1EB, false);
            g.text(font, e.datePublished(), lx + 8, ry + 13, 0xFF8296AA, false);
            if (i == 0) g.text(font, "latest", lx + LIST_W - 6 - font.width("latest"), ry + 3, 0xFF6BE37A, false);
        }
        g.disableScissor();

        // the chosen version's notes on the right
        int cx = contentX(), cw = contentW();
        String error = ChangelogFetcherHandler.instance().getError();
        if (all.isEmpty()) {
            String msg = error != null ? "Couldn't load the changelog: " + error : "Loading the changelog...";
            g.text(font, msg, cx, top + 4, error != null ? WARN : DIM, false);
            return;
        }
        ChangelogFetcherHandler.ChangelogEntry e = all.get(Math.min(selected, all.size() - 1));
        int view = bottom - 4 - top;
        double max = Math.max(0, contentH - view);
        scroll = Math.max(0, Math.min(scroll, max));
        g.enableScissor(cx, top, cx + cw, bottom - 4);
        int oy = top - (int) scroll;
        g.text(font, Component.literal("FOE+ " + version(e)).withStyle(st -> st.withBold(true)), cx, oy + 4, GOLD, true);
        g.text(font, e.datePublished(), cx + font.width(Component.literal("FOE+ " + version(e)).withStyle(net.minecraft.ChatFormatting.BOLD)) + 8, oy + 4, DIM, false);
        int bar = 0;
        for (Line l : lines) {
            int y = oy + l.y();
            if (y > bottom || y + 22 < top) { if (l.kind() == BAR) bar++; continue; }
            switch (l.kind()) {
                case BAR -> {
                    int c = barColors.get(bar++);
                    int fill = 0xFF000000 | (((c >> 16 & 255) * 22 / 100) << 16) | (((c >> 8 & 255) * 22 / 100) << 8) | ((c & 255) * 22 / 100);
                    g.fill(cx, y - 4, cx + cw - 4, y + 12, fill);
                    g.fill(cx, y - 4, cx + 2, y + 12, c);
                    g.text(font, l.text(), cx + 8, y, c, false);
                }
                case DOT -> g.fill(cx + l.indent(), y, cx + l.indent() + 4, y + 4, l.color());
                default -> g.text(font, l.text(), cx + l.indent(), y, l.color(), false);
            }
        }
        g.disableScissor();
        // scrollbar
        int sx = wx + ww - P - 4;
        g.fill(sx, top, sx + 3, bottom - 4, WELL);
        if (max > 0) {
            int th = Math.max(16, view * view / Math.max(1, contentH));
            int ty = top + (int) ((view - th) * (scroll / max));
            g.fill(sx, ty, sx + 3, ty + th, EDGE);
        }
        g.text(font, "Scroll for more · pick a version on the left", wx + P, wy + wh - FOOT + 11, 0xFF8296AA, false);
    }
    // endregion

    // region Input
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX < wx + P + LIST_W) {
            int rows = entries().size() * ROW_H, view = bottom() - 4 - top();
            listScroll = Math.max(0, Math.min(Math.max(0, rows - view + 4), listScroll - scrollY * ROW_H));
        } else scroll -= scrollY * 24;
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int lx = wx + P, top = top();
        if (event.button() == 1 && mx >= lx && mx < lx + LIST_W && my >= top && my < bottom() - 4) {
            int i = (int) ((my - top - 2 + listScroll) / ROW_H);
            if (i >= 0 && i < entries().size() && i != selected) {
                selected = i;
                rebuild();
            }
            return true;
        }
        int sx = wx + ww - P - 4;
        if (event.button() == 1 && mx >= sx - 2 && mx <= sx + 5 && my >= top && my < bottom()) {
            dragging = true;
            dragTo(my);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging) { dragTo(event.y()); return true; }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return super.mouseReleased(event);
    }

    private void dragTo(double my) {
        int view = bottom() - 4 - top();
        double max = Math.max(0, contentH - view);
        double f = (my - top()) / Math.max(1, view);
        scroll = Math.max(0, Math.min(max, f * max));
    }
    // endregion

    /// A flat button in the window's colours.
    private static final class Flat extends Button {
        Flat(int x, int y, int w, int h, Component text, OnPress press) {
            super(x, y, w, h, text, press, DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int fill = isHoveredOrFocused() ? 0xFF3B78BE : 0xFF2962A0;
            g.fill(getX(), getY(), getX() + width, getY() + height, 0xFF1C4673);
            g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, fill);
            var font = Minecraft.getInstance().font;
            g.text(font, getMessage(), getX() + (width - font.width(getMessage())) / 2, getY() + (height - 8) / 2, 0xFFFFFFFF, false);
        }
    }
}
