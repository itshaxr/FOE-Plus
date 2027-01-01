package dannypx.foe.screens;

import com.mojang.blaze3d.platform.NativeImage;
import dannypx.foe.FishOnMCExtras;
import dannypx.foe.config.Configs;
import dannypx.foe.handler.io.ReportLog;
import dannypx.foe.handler.io.ReportSender;
import dannypx.foe.handler.logic.CodeExecuterHandler;
import dannypx.foe.handler.logic.LoggerHandler;
import dannypx.foe.helper.FoeChat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static dannypx.foe.screens.FoeMainScreen.*;

/**
 * Report a bug and Suggest a feature (the buttons beside Done in the FOE+ menu, /foe report and /foe suggest): a few words,
 * what it's about and up to four screenshots, and for a bug this game's log if the player wants, cleaned first and there to
 * read before it goes. Send brings it to the FOE+ team (ReportSender). What's typed stays until it's sent, also when the
 * menu is closed.
 */
final class ReportPage implements MenuPage {
    private static final int BLUE = 0xFF3FA9F5, PANEL = 0xFF101F32, LINE = 0xFF1D3650, WELL = 0xFF0A1624, WELL_EDGE = 0xFF23425F, SAY = 0xFF8EA6BD, AMBER = 0xFFFFC857, RED = 0xFFFF8A8A;
    private static final int TITLE_MOST = 80, TEXT_MOST = 1500, PICTURES = 4, FIELD = 16, RIGHT_W = 250, WIDE = 600;
    /// A screenshot's size on the page.
    private static final int PW = 75, PH = 42;
    private static final String[] BUG_ABOUT = {"HUDs", "Menus", "Chat", "Fishing", "Pets", "Prices", "Crash", "Other"}, IDEA_ABOUT = {"HUDs", "Menus", "Chat", "Fishing", "Pets", "Prices", "Looks", "Other"};

    /// What's been filled in, one for each of the two.
    private static final class Draft {
        String title = "", text = "", about = "Other", why = null;
        final LinkedHashSet<Path> pictures = new LinkedHashSet<>();
        boolean log = false, sending = false, sent = false;

        void clear() {
            title = text = "";
            about = "Other";
            why = null;
            pictures.clear();
            log = false;
        }
    }

    private static final Draft BUG = new Draft(), IDEA = new Draft();
    private static String discord = "";

    private final boolean bug;
    private final Draft d;
    private final HudInk ink = new HudInk();
    private Font font;
    private int x, y, w, h, footY, footW;
    private EditBox title, name;
    private MultiLineEditBox text;
    /// Small windows: the words or the rest. And the log, open to read: from which line.
    private boolean second = false, reading = false;
    private int from = 0, shownLines = 1;

    ReportPage(boolean bug) {
        this.bug = bug;
        d = bug ? BUG : IDEA;
    }

    @Override public String title() { return bug ? "Report a bug" : "Suggest a feature"; }
    @Override public String blurb() { return bug ? "Tell us what went wrong. It goes to the FOE+ team's private Discord." : "Tell us what you'd like FOE+ to do. It goes to the FOE+ team's private Discord."; }
    @Override public int[] most() { return new int[]{760, 380}; }

    @Override
    public void opened() {
        reading = second = false;
        from = at = 0;
        if (d.sent) { d.sent = false; d.clear(); }
        look();
        log = null;
        if (d.log) readLog();
    }

    private boolean wide() { return w >= WIDE; }
    private boolean words() { return !reading && !d.sent && (wide() || !second); }

    //region Its text boxes
    @Override
    public List<EditBox> place(Font font, int x, int y, int w, int h, int footY) {
        this.font = font; this.x = x; this.y = y; this.w = w; this.h = h; this.footY = footY;
        title = field("Title", leftW() - 30, title, d.title, TITLE_MOST, t -> { d.title = t; d.why = null; });
        name = field("Discord name", leftW() - 38 - font.width(StudioScreen.bold("Discord name")), name, discord, 40, t -> discord = t);
        name.setHint(Component.literal("Optional, in case we have a question").withColor(DIM));
        boolean typing = text != null && text.isFocused();
        int[] r = textRoom();
        text = MultiLineEditBox.builder().setX(r[0]).setY(r[1]).setTextColor(TITLE).setTextShadow(false).setCursorColor(0xFFD0E4F5).setShowBackground(false).setShowDecorations(false)
                .build(font, r[2], r[3], Component.literal(bug ? "What happened?" : "How should it work?"));
        text.setCharacterLimit(TEXT_MOST);
        text.setValue(d.text);
        text.setValueListener(t -> { d.text = t; d.why = null; });
        text.setFocused(typing);
        text.visible = title.visible = name.visible = false;    // (until they're drawn where they go)
        return List.of(title, name);
    }

    @Override public List<AbstractWidget> more() { return List.of(text); }

    /// `bw`: how wide its words can be, known before it gets any, or it starts at their end.
    private EditBox field(String label, int bw, EditBox was, String value, int longest, Consumer<String> typed) {
        EditBox b = new EditBox(font, 0, 0, bw, 10, Component.literal(label));
        b.setBordered(false);
        b.setMaxLength(longest);
        b.setTextColor(TITLE);
        b.setValue(value);
        if (was != null && was.isFocused()) b.setFocused(true);
        else b.moveCursorToStart(false);     // (a long one seen from its start)
        b.setResponder(typed);
        return b;
    }

    private void lay(EditBox b, int bx, int by, int bw) {
        b.visible = true;
        b.setX(bx + 6);
        b.setY(by + 4);
        b.setWidth(bw - 10);
        box(ink.g, bx, by, bw, FIELD, b.isFocused() ? BLUE : WELL_EDGE, WELL);
    }

    private int top() { return wide() ? y : y + 21; }
    private int leftW() { return wide() ? w - RIGHT_W - PAD : w; }

    /// The rows the topics take, each {from, to}.
    private List<int[]> rows() {
        String[] all = bug ? BUG_ABOUT : IDEA_ABOUT;
        List<int[]> out = new ArrayList<>();
        int room = leftW() - 20, start = 0, used = 0;
        for (int i = 0; i < all.length; i++) {
            int bw = font.width(all[i]) + 10;
            if (i > start && used + 3 + bw > room) {
                out.add(new int[]{start, i});
                start = i;
                used = 0;
            }
            used += (i > start ? 3 : 0) + bw;
        }
        out.add(new int[]{start, all.length});
        return out;
    }

    /// Where the big text box's words go: under its heading, over what's along the bottom.
    private int[] textRoom() {
        int ty = top() + 11 + 39 + 13, under = 8 + 13 + rows().size() * 19 + 4 + FIELD + 9;
        return new int[]{x + 11, ty + 1, leftW() - 22, Math.max(24, y + h - under - ty - 2)};
    }

    private void unfocus() {
        title.setFocused(false);
        name.setFocused(false);
        text.setFocused(false);
    }
    //endregion

    //region Drawing
    private void panel(int px, int py, int pw, int ph) {
        ink.g.fill(px, py, px + pw, py + ph, PANEL);
        ink.g.fill(px, py, px + pw, py + 2, BLUE);
    }

    private void head(String s, int hx, int hy) { ink.g.drawString(font, StudioScreen.bold(s), hx, hy, TITLE, false); }

    private int say(String s, int sx, int sy, int sw, int colour) {
        for (FormattedCharSequence l : font.split(Component.literal(s), sw)) { ink.g.drawString(font, l, sx, sy, colour, false); sy += 10; }
        return sy;
    }

    private static String num(int n) { return String.format(java.util.Locale.ROOT, "%,d", n); }

    @Override
    public void draw(GuiGraphics g, int mx, int my) {
        ink.begin(g, mx, my);
        title.visible = name.visible = text.visible = false;
        if (d.sent) thanks();
        else if (reading) log();
        else {
            if (!wide()) ink.pick(x, y, w, 17, new String[]{"What you write", bug ? "Screenshots and log" : "Screenshots"}, second ? 1 : 0, null, i -> { second = i == 1; unfocus(); });
            if (words()) left();
            if (wide() || second) right(wide() ? x + w - RIGHT_W : x, wide() ? RIGHT_W : w);
        }
        if (!title.visible && title.isFocused() || !name.visible && name.isFocused() || !text.visible && text.isFocused()) unfocus();
        foot();
    }

    private void left() {
        int ty = top(), pw = leftW();
        panel(x, ty, pw, y + h - ty);
        int l = x + 10, r = x + pw - 10, in = r - l, cy = ty + 11;
        String first = bug ? "What's wrong, in a few words" : "Your idea, in a few words", next = bug ? "What happened?" : "How should it work?";
        head(first, l, cy);
        String n = d.title.length() + " / " + TITLE_MOST;
        if (font.width(StudioScreen.bold(first)) + font.width(n) + 8 < in) ink.right(n, r, cy, DIM);
        lay(title, l, cy + 13, in);
        cy += 39;
        head(next, l, cy);
        ink.right(num(d.text.length()) + " / " + num(TEXT_MOST), r, cy, d.text.length() >= TEXT_MOST ? AMBER : DIM);
        int[] room = textRoom();
        box(ink.g, l, cy + 13, in, room[3] + 2, text.isFocused() ? BLUE : WELL_EDGE, WELL);
        text.visible = true;
        cy += 13 + room[3] + 2 + 8;
        head("What's it about?", l, cy);
        cy += 13;
        String[] all = bug ? BUG_ABOUT : IDEA_ABOUT;
        for (int[] row : rows()) {
            int spare = in - 3 * (row[1] - row[0] - 1), bx = l;
            for (int i = row[0]; i < row[1]; i++) spare -= font.width(all[i]);
            int each = Math.min(24, spare / (row[1] - row[0]));
            for (int i = row[0]; i < row[1]; i++) {
                String s = all[i];
                int bw = i == row[1] - 1 && each < 24 ? r - bx : font.width(s) + each;
                ink.btn(bx, cy, bw, FIELD, s, s.equals(d.about), false, true, null, () -> {
                    boolean crash = d.about.equals("Crash") != s.equals("Crash");
                    d.about = s;
                    if (crash && d.log) readLog();
                });
                bx += bw + 3;
            }
            cy += 19;
        }
        cy += 4;
        int dw = font.width(StudioScreen.bold("Discord name"));
        head("Discord name", l, cy + 4);
        lay(name, l + dw + 8, cy, in - dw - 8);
    }

    private void right(int px, int pw) {
        GuiGraphics g = ink.g;
        int ty = top();
        panel(px, ty, pw, y + h - ty);
        int l = px + 10, r = px + pw - 10, in = r - l, cy = ty + 11, bottom = y + h;
        head("Screenshots", l, cy);
        ink.right(d.pictures.size() + " of " + PICTURES + " picked", r, cy, d.pictures.size() == PICTURES ? AMBER : SAY);
        cy += 14;
        // as many as there's room for, over what's under them
        int under = (bug ? 24 + 9 + 13 + 20 + 4 + 24 : 24) + 9 + 13 + (bug ? 20 : 10) + 4;
        int cols = Math.max(1, (in + 2) / (PW + 2)), rows = Math.max(1, Math.min(4, (bottom - cy - under + 5) / (PH + 5)));
        int gap = cols == 1 ? 0 : Math.min(8, (in - cols * PW) / (cols - 1)), each = cols * rows;
        List<Path> files = pictures();
        at = Math.max(0, Math.min(at, files.isEmpty() ? 0 : (files.size() - 1) / each * each)) / each * each;
        for (int i = 0; i < each && at + i < files.size(); i++) {
            Path f = files.get(at + i);
            int sx = l + i % cols * (PW + gap), sy = cy + i / cols * (PH + 5);
            boolean on = d.pictures.contains(f), full = !on && d.pictures.size() >= PICTURES;
            boolean o = ink.hot(sx, sy, PW, PH, full ? "Four at most: take one off first" : (OWN.contains(f) ? f.getFileName().toString() : TIME.format(new Date(when.getOrDefault(f, 0L)))) + (on ? ", click to take it off" : ", click to add it"), () -> {
                d.why = null;
                if (!d.pictures.remove(f) && d.pictures.size() < PICTURES) d.pictures.add(f);
            });
            Identifier t = thumb(f);
            if (t != null) g.blit(RenderPipelines.GUI_TEXTURED, t, sx, sy, 0, 0, PW, PH, PW, PH);
            else {
                g.fill(sx, sy, sx + PW, sy + PH, WELL);
                if (BROKEN.contains(f)) ink.centre("Can't be read", sx + PW / 2, sy + 17, DIM);
            }
            if (!on && (!o || full)) g.fill(sx, sy, sx + PW, sy + PH, 0x50071220);
            if (on || o && !full) { box(g, sx - 1, sy - 1, PW + 2, PH + 2, BLUE, 0); box(g, sx, sy, PW, PH, BLUE, 0); }
            if (on) {
                g.fill(sx + PW - 13, sy + 1, sx + PW - 1, sy + 13, BLUE);
                ink.centre(String.valueOf(new ArrayList<>(d.pictures).indexOf(f) + 1), sx + PW - 6, sy + 3, 0xFFFEFEFE);
            }
        }
        if (files.isEmpty()) {
            box(g, l, cy, in, rows * (PH + 5) - 5, WELL_EDGE, WELL);
            int my = cy + (rows * (PH + 5) - 5) / 2 - 9;
            ink.centre(looked ? "No screenshots yet" : "Looking...", l + in / 2, my, TEXT);
            if (looked) ink.centre("F2 takes one, or pick any picture", l + in / 2, my + 12, DIM);
        }
        cy += rows * (PH + 5) + 1;
        int pages = (files.size() + each - 1) / each, page = at / each + 1;
        ink.arrow(l, cy, 16, "left", false, at > 0, "Newer ones", () -> at -= each);
        ink.arrow(l + 19, cy, 16, "right", false, page < pages, "Older ones", () -> at += each);
        boolean full = d.pictures.size() >= PICTURES;
        int fw = font.width("Add a file") + 16, fx = r - 86 - 4 - fw;
        String where = pages <= 1 || page == 1 ? "Your newest" : page + " of " + pages;
        if (l + 42 + font.width(where) < fx - 4) ink.text(where, l + 42, cy + 4, SAY);
        ink.btn(fx, cy, fw, 16, "Add a file", false, false, !full && !choosing, full ? "Four at most: take one off first" : "Any picture on your PC. You can also drop one on this window", this::choose);
        boolean world = Minecraft.getInstance().level != null;
        ink.btn(r - 86, cy, 86, 16, "Take one now", false, false, world && !full, !world ? "Join a world first" : full ? "Four at most: take one off first"
                : "The menu closes, takes one and comes back", this::shoot);
        cy += 24;
        g.fill(l, cy, r, cy + 1, LINE);
        cy += 9;
        if (bug) {
            boolean crash = d.about.equals("Crash") && crashed;
            head("Attach my log", l, cy);
            ink.toggle(r - 24, cy - 2, d.log, "report:log", null, () -> {
                d.log = !d.log;
                if (d.log) readLog();
            });
            cy = say(crash ? "With your last crash report. Private chat and your PC username are taken out." : "Private, staff and crew chat and your PC username are taken out of it.", l, cy + 13, in, SAY) + 4;
            ink.btn(l, cy, 110, 16, d.log && log == null ? "Reading it..." : "See what's in it", false, false, d.log && log != null, d.log ? null : "Turn it on first", () -> { reading = true; from = 0; unfocus(); });
            cy += 24;
            g.fill(l, cy, r, cy + 1, LINE);
            cy += 9;
        }
        head("Sent with it", l, cy);
        cy += 13;
        ink.text(ink.fit(Minecraft.getInstance().getUser().getName() + ", FOE+ " + version().substring(1) + (bug ? ", Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name() : ""), in), l, cy, SAY);
        if (bug) ink.text(ink.fit(Configs.hudConfig.hudStyle.get().displayName() + " style, GUI scale " + (int) Minecraft.getInstance().getWindow().getGuiScale() + ", your mod list", in), l, cy + 11, SAY);
    }

    private ReportLog.Ready endOf = null;
    private int end = 0, endH = 0;

    /// A line of the log on the page (the server's own signs are pictures only its pack has: a square here).
    private List<FormattedCharSequence> wrapped(String s, int room) {
        return font.split(Component.literal(s.replace('\t', ' ').replaceAll("[\uE000-\uF8FF]", "\u25A1").replace('\u00a7', '&')), room);
    }

    /// The log as it goes out, to read.
    private void log() {
        panel(x, y, w, h);
        int l = x + 10, r = x + w - 10, cy = y + 11;
        head("Your log, as it will be sent", l, cy);
        ink.btn(r - 46, cy - 4, 46, 16, "Back", false, false, true, null, () -> reading = false);
        cy = say(log == null ? "Reading it..." : log.taken(), l, cy + 15, r - l, SAY) + 4;
        int bottom = y + h - 9;
        box(ink.g, l, cy, r - l, bottom - cy, WELL_EDGE, WELL);
        if (log == null) return;
        List<String> all = log.lines();
        int last = bottom - 11;
        if (endOf != log || endH != last - cy) {
            // from which line its last page starts
            endOf = log;
            endH = last - cy;
            int room = (last - cy - 6) / 10 + 1;
            end = all.size();
            while (end > 0 && (room -= Math.max(1, wrapped(all.get(end - 1), r - l - 20).size())) >= 0) end--;
        }
        from = Math.max(0, Math.min(from, end));
        int ty = cy + 6, i = from;
        for (; i < all.size() && ty <= last; i++) {
            String s = all.get(i);
            int c = s.endsWith("message taken out)") ? AMBER : s.startsWith("=====") ? BLUE : TEXT;
            List<FormattedCharSequence> rows = wrapped(s, r - l - 20);
            for (FormattedCharSequence row : rows) {
                if (ty > last) break;
                ink.g.drawString(font, row, l + 7, ty, c, false);
                ty += 10;
            }
            if (rows.isEmpty()) ty += 10;
        }
        shownLines = Math.max(1, i - from - 1);
        int bh = bottom - cy - 4, size = Math.max(14, bh * shownLines / Math.max(1, all.size())), by = cy + 2 + (bh - size) * from / Math.max(1, end);
        ink.g.fill(r - 5, cy + 2, r - 2, cy + 2 + bh, 0xFF071220);
        ink.g.fill(r - 5, by, r - 2, by + size, 0xFF34506C);
    }

    /// It arrived.
    private void thanks() {
        panel(x, y, w, h);
        int cx = x + w / 2, cy = y + h / 2 - 28;
        var t = StudioScreen.bold("Sent. Thank you!");
        ink.g.drawString(font, t, cx - font.width(t) / 2, cy, TITLE, false);
        ink.centre(bug ? "Your report is with the FOE+ team." : "Your idea is with the FOE+ team.", cx, cy + 15, SAY);
        ink.btn(cx - 60, cy + 34, 120, 18, bug ? "Report another" : "Suggest another", false, false, true, null, () -> { d.sent = false; d.clear(); });
    }

    private boolean ready() { return d.title.strip().length() >= 3 && d.text.strip().length() >= 3; }

    private void foot() {
        int r = x + w - 64 - 6;
        if (reading || d.sent) { footW = r - 8 - x; return; }
        String send = d.sending ? "Sending..." : bug ? "Send report" : "Send idea";
        boolean can = ready() && !d.sending && !(bug && d.log && log == null);
        int bw = font.width(send) + 20;
        boolean o = can && ink.hot(r - bw, footY, bw, FOOT, null, this::send);
        if (!can && !d.sending && ink.over(r - bw, footY, bw, FOOT)) ink.hint = ready() ? "Still reading your log" : "Fill in both boxes first";
        box(ink.g, r - bw, footY, bw, FOOT, !can ? 0xFF1D3046 : o ? 0xFF8BE8AE : 0xFF52D68A, !can ? 0xFF0F1D2E : o ? 0xFF2FB268 : 0xFF1F8A4E);
        ink.g.drawCenteredString(font, send, r - bw / 2, footY + 7, can ? 0xFFFEFEFE : 0xFF55687B);
        r -= bw + 6;
        if (!d.sending && !(d.title.isEmpty() && d.text.isEmpty() && d.pictures.isEmpty())) {
            bw = font.width("Clear") + 16;
            o = ink.hot(r - bw, footY, bw, FOOT, "Empty it and start over", () -> {
                d.clear();
                unfocus();
                title.setValue("");
                text.setValue("");
            });
            box(ink.g, r - bw, footY, bw, FOOT, o ? 0xFFC9555F : 0xFF8E3A42, o ? 0xFF6B2A34 : 0xFF51212A);
            ink.g.drawCenteredString(font, "Clear", r - bw / 2, footY + 7, 0xFFFFD6D6);
            r -= bw + 6;
        }
        footW = r - 2 - x;
    }

    @Override
    public Component hint() {
        if (d.why != null && !reading && ink.hint == null) return Component.literal(ink.font == null ? d.why : ink.fit(d.why, footW)).withColor(RED);
        String s = ink.hint != null ? ink.hint : d.sent ? "" : reading ? "Only what you see here is sent" : d.sending ? "You can close this, it keeps going" : "Nothing is sent until you press Send";
        return Component.literal(ink.font == null ? s : ink.fit(s, footW)).withColor(DIM);
    }

    @Override public int footRoom() { return Math.max(0, footW); }
    //endregion

    //region Keys and the wheel
    @Override
    public boolean click(double mx, double my) {
        if (!ink.click(mx, my)) return false;
        unfocus();
        return true;
    }

    @Override
    public boolean scrolled(double mx, double my, double dy) {
        if (reading) {
            from -= (int) Math.signum(dy) * 4;
            return true;
        }
        return false;
    }

    @Override
    public boolean key(KeyEvent e) {
        if (!reading) return false;
        switch (e.key()) {
            case GLFW.GLFW_KEY_ESCAPE -> reading = false;
            case GLFW.GLFW_KEY_DOWN -> from++;
            case GLFW.GLFW_KEY_UP -> from--;
            case GLFW.GLFW_KEY_PAGE_DOWN -> from += shownLines;
            case GLFW.GLFW_KEY_PAGE_UP -> from -= shownLines;
            case GLFW.GLFW_KEY_HOME -> from = 0;
            case GLFW.GLFW_KEY_END -> from = Integer.MAX_VALUE;
            default -> { return false; }
        }
        return true;
    }
    //endregion

    //region The log
    private ReportLog.Ready log = null;
    private int asked = 0;
    private static volatile boolean crashed = false;

    private void readLog() {
        int mine = ++asked;
        boolean crash = d.about.equals("Crash");
        log = null;
        Util.ioPool().execute(() -> {
            ReportLog.Ready got;
            try {
                got = ReportLog.read(crash);
            } catch (Exception | LinkageError e) {
                LoggerHandler.info("Report: couldn't read the log: " + e);
                got = null;
            }
            ReportLog.Ready now = got;
            Minecraft.getInstance().execute(() -> {
                if (mine != asked) return;
                if (now == null) { d.log = false; d.why = "Your log couldn't be read"; }
                log = now;
            });
        });
    }
    //endregion

    //region Sending it
    private void send() {
        d.sending = true;
        d.why = null;
        unfocus();
        Draft draft = d;
        ReportSender.send(new ReportSender.Report(bug, d.title.strip(), d.text.strip(), d.about, discord.strip(), List.copyOf(d.pictures), bug && d.log && log != null ? log.text() : null), why -> {
            draft.sending = false;
            draft.why = why;
            draft.sent = why == null;
            // (the menu is closed: told in chat)
            if (!(Minecraft.getInstance().screen instanceof FoeMainScreen m && m.showsReport(bug)))
                FoeChat.info(why == null ? bug ? "Your report was sent. Thank you!" : "Your idea was sent. Thank you!" : (bug ? "Your report wasn't sent: " : "Your idea wasn't sent: ") + why, why == null ? FoeChat.GREEN : FoeChat.RED);
        });
    }

    boolean isBug() { return bug; }
    //endregion

    //region The screenshots
    private static final SimpleDateFormat TIME = new SimpleDateFormat("MMM d, h:mm a", java.util.Locale.US);
    /// Your screenshots, the newest first, and when each was taken.
    private static volatile List<Path> files = List.of();
    private static volatile Map<Path, Long> when = Map.of();
    private static volatile boolean looked = false;
    private int at = 0;
    /// Pictures of your own from anywhere else, the last one added first. They're first on the page too.
    private static final List<Path> OWN = new ArrayList<>();
    private static boolean choosing = false;

    private static List<Path> pictures() {
        if (OWN.isEmpty()) return files;
        List<Path> all = new ArrayList<>(OWN);
        for (Path p : files) if (!OWN.contains(p)) all.add(p);
        return all;
    }

    /// Your computer's own window, to pick one or more.
    private void choose() {
        choosing = true;
        Thread t = new Thread(() -> {
            List<Path> got = new ArrayList<>();
            try {
                for (String s : picked()) if (!s.isBlank()) got.add(Path.of(s));
            } catch (Throwable e) {
                LoggerHandler.info("Report: couldn't pick a picture: " + e);
            }
            Minecraft.getInstance().execute(() -> {
                choosing = false;
                add(got);
            });
        }, "FOE+ picture chooser");
        t.setDaemon(true);
        t.start();
    }

    private static List<String> picked() {
        try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
            String[] ends = {"*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp", "*.PNG", "*.JPG", "*.JPEG"};
            org.lwjgl.PointerBuffer filters = stack.mallocPointer(ends.length);
            for (String e : ends) filters.put(stack.UTF8(e));
            filters.flip();
            String s = org.lwjgl.util.tinyfd.TinyFileDialogs.tinyfd_openFileDialog("Choose a picture", null, filters, "Pictures (PNG, JPG, GIF, BMP)", true);
            return s == null ? List.of() : List.of(s.split("\\|"));
        }
    }

    /// Pictures picked in that window, or dropped on the game's: added to the page, and to the report while there's room.
    void add(List<Path> some) {
        if (some.isEmpty() || d.sent || d.sending) return;
        List<Path> asked = some.stream().limit(20).map(p -> p.toAbsolutePath().normalize()).distinct().toList();
        Util.ioPool().execute(() -> {
            List<Path> good = asked.stream().filter(ReportSender::isPicture).toList();
            Minecraft.getInstance().execute(() -> {
                boolean left = false;
                for (Path p : good.reversed()) {
                    // (one of Minecraft's own: that one)
                    Path one = files.stream().filter(f -> f.toAbsolutePath().normalize().equals(p)).findFirst().orElse(p);
                    OWN.remove(one);
                    OWN.addFirst(one);
                }
                for (Path p : good) {
                    Path one = files.stream().filter(f -> f.toAbsolutePath().normalize().equals(p)).findFirst().orElse(p);
                    if (d.pictures.contains(one)) continue;
                    if (d.pictures.size() < PICTURES) d.pictures.add(one);
                    else left = true;
                }
                while (OWN.size() > 30) OWN.removeLast();
                at = 0;
                second = true;
                d.why = good.size() < asked.size() ? "Only PNG, JPG, GIF and BMP pictures can be added" : left ? "Four pictures at most: not all of them fit" : null;
            });
        });
    }

    private static Path folder() { return Minecraft.getInstance().gameDirectory.toPath().resolve(Screenshot.SCREENSHOT_DIR); }

    private static void look() {
        Path in = folder();
        List<Path> picked = Stream.concat(BUG.pictures.stream(), IDEA.pictures.stream()).toList();
        Util.ioPool().execute(() -> {
            Map<Path, Long> found = new LinkedHashMap<>();
            if (Files.isDirectory(in)) try (Stream<Path> all = Files.list(in)) {
                for (Path p : (Iterable<Path>) all::iterator) {
                    String n = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                    if (n.endsWith(".png")) found.put(p, Files.getLastModifiedTime(p).toMillis());
                }
            } catch (java.io.IOException | RuntimeException e) {
                LoggerHandler.info("Report: couldn't look through your screenshots: " + e);
            }
            List<Path> sorted = new ArrayList<>(found.keySet());
            sorted.sort((a, b) -> Long.compare(found.get(b), found.get(a)));
            crashed = ReportLog.crashed();
            // (picked, and deleted since)
            List<Path> gone = picked.stream().filter(p -> !Files.exists(p)).toList();
            if (!gone.isEmpty()) Minecraft.getInstance().execute(() -> { gone.forEach(BUG.pictures::remove); gone.forEach(IDEA.pictures::remove); OWN.removeAll(gone); });
            when = found;
            files = sorted;
            looked = true;
        });
    }

    /// Closes the menu, takes one, and comes back with it picked.
    private void shoot() {
        Minecraft mc = Minecraft.getInstance();
        unfocus();
        mc.setScreen(null);
        // (the menu's blur has to be gone from the picture)
        CodeExecuterHandler.runLater(8, () -> Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
            Path to = folder().resolve("foe-report-" + new SimpleDateFormat("yyyy-MM-dd_HH.mm.ss").format(new Date()) + ".png");
            Util.ioPool().execute(() -> {
                boolean done = false;
                try (image) {
                    Files.createDirectories(to.getParent());
                    image.writeToFile(to);
                    done = true;
                } catch (java.io.IOException | RuntimeException e) {
                    LoggerHandler.info("Report: couldn't save a screenshot: " + e);
                }
                boolean saved = done;
                mc.execute(() -> {
                    if (saved && d.pictures.size() < PICTURES) d.pictures.add(to);
                    if (!saved) d.why = "The screenshot couldn't be saved";
                    // (something else was opened in the meantime: that stays)
                    if (mc.screen == null) mc.setScreen(FoeMainScreen.atReport(null, bug));
                    else FoeChat.info("Your screenshot is with your report: " + (bug ? "/foe report" : "/foe suggest"), FoeChat.AQUA);
                });
            });
        }));
    }

    /// The small pictures, made one after the other and kept while there aren't many; null for one that isn't there yet.
    private static final LinkedHashMap<Path, Identifier> THUMBS = new LinkedHashMap<>(16, 0.75f, true);
    private static final java.util.Set<Path> ASKED = new java.util.HashSet<>(), BROKEN = new java.util.HashSet<>();
    private static final int KEPT = 48;
    private static int thumbW = 0, count = 0;

    private static Identifier thumb(Path f) {
        int tw = (int) Math.max(PW, Math.round(PW * MenuScale.gui()));
        if (tw != thumbW) {     // another GUI scale: made again, so they're sharp
            thumbW = tw;
            for (Identifier i : THUMBS.values()) Minecraft.getInstance().getTextureManager().release(i);
            THUMBS.clear();
            ASKED.clear();
        }
        Identifier is = THUMBS.get(f);
        if (is != null || BROKEN.contains(f) || !ASKED.add(f)) return is;
        int th = Math.round(tw * PH / (float) PW);
        MAKER.execute(() -> {
            NativeImage made = null;
            try (NativeImage full = ReportSender.read(f)) {
                // the middle of it, as wide as the page shows them
                int fw = full.getWidth(), fh = full.getHeight(), cw = Math.min(fw, Math.round(fh * tw / (float) th)), ch = Math.min(fh, Math.round(cw * th / (float) tw));
                made = shrink(full, (fw - cw) / 2, (fh - ch) / 2, cw, ch, tw, th);
            } catch (Exception | OutOfMemoryError e) {
                LoggerHandler.info("Report: couldn't read " + f.getFileName() + ": " + e);
            }
            NativeImage small = made;
            Minecraft.getInstance().execute(() -> {
                ASKED.remove(f);
                if (small == null) { BROKEN.add(f); return; }
                if (tw != thumbW) { small.close(); return; }
                Identifier id = Identifier.fromNamespaceAndPath(FishOnMCExtras.ID, "report/" + count++);
                Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "FOE+ report picture", small));
                THUMBS.put(f, id);
                while (THUMBS.size() > KEPT) {
                    var oldest = THUMBS.entrySet().iterator();
                    Minecraft.getInstance().getTextureManager().release(oldest.next().getValue());
                    oldest.remove();
                }
            });
        });
        return null;
    }

    /// One at a time: a big screenshot takes a lot of memory while it's read.
    private static final java.util.concurrent.Executor MAKER = new java.util.concurrent.Executor() {
        private final java.util.ArrayDeque<Runnable> todo = new java.util.ArrayDeque<>();
        private boolean busy = false;

        @Override
        public synchronized void execute(Runnable r) {
            todo.add(r);
            if (!busy) next();
        }

        private synchronized void next() {
            Runnable r = todo.poll();
            busy = r != null;
            if (r != null) Util.ioPool().execute(() -> { try { r.run(); } finally { next(); } });
        }
    };

    /// Each small pixel the average of the ones it covers.
    private static NativeImage shrink(NativeImage in, int x0, int y0, int w, int h, int tw, int th) {
        NativeImage out = new NativeImage(tw, th, false);
        for (int ty = 0; ty < th; ty++) for (int tx = 0; tx < tw; tx++) {
            int xa = x0 + tx * w / tw, xb = Math.max(xa + 1, x0 + (tx + 1) * w / tw), ya = y0 + ty * h / th, yb = Math.max(ya + 1, y0 + (ty + 1) * h / th);
            int sx = Math.max(1, (xb - xa) / 6), sy = Math.max(1, (yb - ya) / 6);
            long r = 0, g = 0, b = 0, n = 0;
            for (int py = ya; py < yb; py += sy) for (int px = xa; px < xb; px += sx) {
                int c = in.getPixel(Math.min(px, in.getWidth() - 1), Math.min(py, in.getHeight() - 1));
                r += c >> 16 & 0xFF; g += c >> 8 & 0xFF; b += c & 0xFF; n++;
            }
            out.setPixel(tx, ty, 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n));
        }
        return out;
    }
    //endregion
}
